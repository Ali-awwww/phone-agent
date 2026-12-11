package com.example.providers

import com.example.security.SensitiveDataScrubber
import kotlinx.coroutines.CancellationException

/**
 * موجّه سلسلة المزوّدات المجانية (1.0.71): Gemini أساسي في
 * GeminiRepository، وهذا الموجّه يجرب الاحتياطيين النصيين
 * بترتيب السلسلة عند نفاد حصة الأساسي أو فشله المؤقت.
 *
 * قواعد ثابتة:
 * - كل تبديل يُقال لعلي صراحة عبر onStatusUpdate مع سببه —
 *   لا تبديل صامت أبدًا، وخطأ المفتاح يُسمّى بمزوّده.
 * - مزوّد نفدت حصته يدخل تهدئة موثقة ويُتخطى حتى تنقضي؛
 *   خطأ مفتاح يوقف تجربته حتى يبدّل علي المفتاح.
 * - عدّاد كل مزوّد يُسجَّل نجاحًا وفشلًا بأرقام حقيقية.
 * - بلا مفاتيح إضافية لا يُجرَّب شيء ويعمل الوكيل كما اليوم.
 */
class ProviderRouter(
    private val store: ProviderStore,
    private val client: ProviderChatClient = OpenAiCompatibleClient(),
    private val clock: () -> Long = { System.currentTimeMillis() }
) {

    fun hasReadyProvider(): Boolean = store.hasReadyProvider(clock())

    /** هل الأساسي Gemini في تهدئة نفاد حصة الآن؟ */
    fun geminiInCooldown(): Boolean =
        store.geminiCooldownUntilMs() > clock()

    /** بدء تهدئة الأساسي بعد نفاد حصته — عودة تلقائية بعدها. */
    fun startGeminiCooldown() {
        store.setGeminiCooldown(clock() + FreeProviders.GEMINI_COOLDOWN_MS)
    }

    /** نجاح الأساسي ينهي تهدئته فورًا (عودة مثبتة لا منتظرة). */
    fun clearGeminiCooldown() {
        store.clearGeminiCooldown()
    }

    /**
     * تجربة الاحتياطيين الجاهزين بترتيب السلسلة لنداء نصي.
     * النجاح يعيد الرد بعد إخبار علي؛ فشل الجميع يرمي رسالة
     * صادقة تسمّي كل مزوّد وسببه بلا مفاتيح.
     */
    suspend fun tryProviders(
        systemAr: String,
        userPrompt: String,
        switchReasonAr: String,
        onStatusUpdate: (suspend (String) -> Unit)? = null,
        maxOutputTokens: Int = 2048
    ): ProviderReply {
        val chain = FreeProviders.readyChain(
            store.configs(), store::hasKey, store::state, clock()
        )
        check(chain.isNotEmpty()) {
            "لا مزوّد احتياطي جاهز — تحقق من المفاتيح في «المزوّدات المجانية»."
        }
        onStatusUpdate?.invoke(
            "$switchReasonAr — أبدّل لمزوّد مجاني احتياطي " +
                "(${chain.first().nameAr}) وأكمل نصيًا."
        )
        val failures = mutableListOf<String>()
        for (config in chain) {
            val key = store.keyFor(config.id)
            if (key == null) {
                // مفتاح محفوظ تعذّر فكه (Keystore تغيّر): خطأ
                // إعداد صريح لا صامت، ويُتخطى لغيره.
                val message = "مزوّد ${config.nameAr}: تعذّر فك " +
                    "مفتاحه المحفوظ — أعد إدخاله في «المزوّدات المجانية»."
                store.recordFailure(
                    config.id, ProviderErrorKind.AUTH, message, clock()
                )
                failures += message
                onStatusUpdate?.invoke(message)
                continue
            }
            try {
                val reply = client.chat(
                    config, key, systemAr, userPrompt, maxOutputTokens
                )
                store.recordSuccess(config.id, reply.tokens, clock())
                onStatusUpdate?.invoke(
                    "أكملت بمزوّد ${reply.providerNameAr} المجاني " +
                        "(${reply.model}) — نصي لا يرى الشاشة."
                )
                return reply
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProviderCallException) {
                store.recordFailure(
                    config.id, e.kind,
                    SensitiveDataScrubber.scrub(e.message.orEmpty()),
                    clock()
                )
                failures += e.message.orEmpty()
                // خطأ مفتاح/إعداد يُسمّى فورًا ولا يُبتلع،
                // ثم تُجرَّب بقية السلسلة إن وجدت.
                if (!FreeProviders.isSwitchable(e.kind)) {
                    onStatusUpdate?.invoke(e.message.orEmpty())
                }
            } catch (e: Exception) {
                val kind = FreeProviders.classifyThrowable(e)
                val message = "مزوّد ${config.nameAr}: فشل غير " +
                    "متوقع — ${SensitiveDataScrubber.scrub(e.message.orEmpty()).take(120)}"
                store.recordFailure(config.id, kind, message, clock())
                failures += message
            }
        }
        throw ProviderCallException(
            kind = ProviderErrorKind.TRANSIENT,
            providerNameAr = "المزوّدات الاحتياطية",
            httpStatus = null,
            messageAr = "تعذّر إكمال النداء: $switchReasonAr، " +
                "والاحتياطي لم ينجح — " + failures.joinToString("؛ ")
        )
    }

    /**
     * اختبار مفتاح مزوّد بنداء حي صغير من شاشته — النتيجة
     * تُسجَّل في حالته وعدّاده كأي نداء حقيقي، بلا ادعاء.
     */
    suspend fun testProvider(config: FreeProviderConfig): ProviderReply {
        val key = store.keyFor(config.id)
            ?: throw ProviderCallException(
                ProviderErrorKind.AUTH,
                config.nameAr,
                null,
                "مزوّد ${config.nameAr} بلا مفتاح محفوظ بعد."
            )
        return try {
            val reply = client.chat(
                config,
                key,
                "أنت مساعد يرد بالعربية بإيجاز.",
                "اختبار اتصال سريع: رد بكلمة واحدة «متصل».",
                maxOutputTokens = 16
            )
            store.recordSuccess(config.id, reply.tokens, clock())
            reply
        } catch (e: CancellationException) {
            throw e
        } catch (e: ProviderCallException) {
            store.recordFailure(
                config.id, e.kind,
                SensitiveDataScrubber.scrub(e.message.orEmpty()),
                clock()
            )
            throw e
        }
    }
}
