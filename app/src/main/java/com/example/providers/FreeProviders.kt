package com.example.providers

import com.example.data.ai.ModelTokenUsage

/**
 * مزوّدات مجانية متعددة (1.0.71) — طلب علي صراحة: «ابنِ
 * مزوّدات مجانية متعددة مع تبديل تلقائي عند نفاد الحصة»،
 * وعلي لا يدفع مالًا للـAPI فالمجاني فقط ولا اقتراح مدفوع.
 *
 * السلسلة: Gemini الحالي عبر Firebase أساسي لأنه يرى صور
 * الشاشة ويستدعي الأدوات؛ عند نفاد حصته (429) أو فشل مؤقت
 * مصنّف يبدّل الوكيل تلقائيًا لمزوّد احتياطي نصي
 * OpenAI-compatible بمفتاح علي نفسه (إعدادات جاهزة Groq
 * وOpenRouter بنماذج :free، وقابل لإضافة أي مزوّد مجاني
 * بـbase URL + نموذج + مفتاح بلا تحديث تطبيق)، مع إخبار
 * علي صراحة بالتبديل وسببه، وعودة للأساسي بعد تهدئة
 * موثقة. مهام الرؤية والصوت لا تُرسل لنموذج نصي أبدًا.
 *
 * هذا الملف منطق نقي بلا Android — قابل للاختبار مباشرة.
 * التخزين المشفّر في [ProviderStore]، والنداء في
 * [OpenAiCompatibleClient]، والتنسيق في [ProviderRouter].
 */

/** إعداد مزوّد احتياطي واحد — بلا مفتاح هنا أبدًا. */
data class FreeProviderConfig(
    val id: String,
    val nameAr: String,
    /** عنوان أساسي OpenAI-compatible، ينتهي عادة بـ/v1. */
    val baseUrl: String,
    val model: String,
    /** جاهز مسبقًا (Groq/OpenRouter) لا يُحذف، يُعطَّل فقط. */
    val preset: Boolean,
    val enabled: Boolean = true
)

/** حالة مزوّد كما تُعرض لعلي — من وقائع مسجلة فقط. */
enum class ProviderStatus(val labelAr: String) {
    READY("جاهز"),
    NO_KEY("بلا مفتاح"),
    QUOTA_COOLDOWN("نفدت حصته — في تهدئة"),
    AUTH_ERROR("خطأ مفتاح"),
    DISABLED("معطّل")
}

/** تصنيف خطأ نداء نموذج — يقرر التبديل من عدمه. */
enum class ProviderErrorKind {
    /** نفاد حصة/خنق (429): بدّل واحترم التهدئة. */
    QUOTA,

    /** مفتاح خاطئ/مرفوض (401/403): لا تبديل صامت — سمِّ المشكلة. */
    AUTH,

    /** فشل مؤقت (5xx/مهلة/شبكة/ضغط): بدّل. */
    TRANSIENT,

    /** خطأ دائم/إعداد (404 نموذج، طلب مرفوض): لا تبديل صامت. */
    PERMANENT
}

/**
 * حالة تشغيل مسجلة لمزوّد: عدّادات حقيقية وآخر وقائع.
 * التوكنات فقط مما أبلغه الخادم؛ غيابها «غير مقاسة» لا صفر مخترع.
 */
data class ProviderRuntimeState(
    val cooldownUntilMs: Long = 0L,
    val authError: Boolean = false,
    val lastSuccessMs: Long = 0L,
    val lastFailureMs: Long = 0L,
    /** آخر سبب فشل بلغة عربية منقّاة — بلا مفاتيح أبدًا. */
    val lastErrorAr: String = "",
    val calls: Int = 0,
    val callsWithTokens: Int = 0,
    val promptTokens: Long = 0L,
    val candidatesTokens: Long = 0L,
    val totalTokens: Long = 0L
) {
    fun recordSuccess(tokens: ModelTokenUsage?, nowMs: Long): ProviderRuntimeState =
        copy(
            cooldownUntilMs = 0L,
            authError = false,
            lastSuccessMs = nowMs,
            lastErrorAr = "",
            calls = calls + 1,
            callsWithTokens = callsWithTokens + if (tokens != null) 1 else 0,
            promptTokens = promptTokens + (tokens?.promptTokens ?: 0),
            candidatesTokens = candidatesTokens +
                (tokens?.candidatesTokens ?: 0),
            totalTokens = totalTokens + (tokens?.totalTokens ?: 0)
        )

    fun recordFailure(
        kind: ProviderErrorKind,
        errorAr: String,
        nowMs: Long
    ): ProviderRuntimeState = copy(
        cooldownUntilMs = if (kind == ProviderErrorKind.QUOTA) {
            nowMs + FreeProviders.PROVIDER_COOLDOWN_MS
        } else {
            cooldownUntilMs
        },
        authError = authError || kind == ProviderErrorKind.AUTH,
        lastFailureMs = nowMs,
        lastErrorAr = errorAr
    )
}

/** لقطة عرض مزوّد واحد في الشاشة والاستهلاك. */
data class ProviderUiState(
    val config: FreeProviderConfig,
    val status: ProviderStatus,
    /** مفتاح محجوب «••••abcd» أو فارغ إن لا مفتاح. */
    val maskedKey: String,
    val state: ProviderRuntimeState
)

/** رد مزوّد احتياطي ناجح. */
data class ProviderReply(
    val providerId: String,
    val providerNameAr: String,
    val model: String,
    val text: String,
    /** توكنات كما أبلغها الخادم، أو null إن غابت. */
    val tokens: ModelTokenUsage?
) {
    /** اسم العرض في عدّاد الاستهلاك: المزوّد والنموذج معًا. */
    val displayModel: String get() = "$providerNameAr · $model"
}

/** فشل نداء مزوّد مصنّف — رسالته عربية منقّاة بلا مفتاح. */
class ProviderCallException(
    val kind: ProviderErrorKind,
    val providerNameAr: String,
    val httpStatus: Int?,
    messageAr: String
) : Exception(messageAr)

object FreeProviders {

    /**
     * تهدئة Gemini بعد نفاد حصته: خلالها تذهب النداءات
     * النصية للاحتياطي أولًا، وبعدها يُجرَّب الأساسي أولًا
     * من جديد (العودة للأساسي). ربع ساعة توازن بين احترام
     * حصة الدقيقة/الساعة وعدم هجر الأساسي طويلًا.
     */
    const val GEMINI_COOLDOWN_MS = 15 * 60_000L

    /** تهدئة مزوّد احتياطي نفدت حصته قبل إعادة تجربته. */
    const val PROVIDER_COOLDOWN_MS = 15 * 60_000L

    const val GROQ_ID = "groq"
    const val OPENROUTER_ID = "openrouter"

    /**
     * إعدادات جاهزة مجانية — علي يُدخل مفتاحه فقط، والنموذج
     * قابل للتعديل إن تغيّرت عروض المجاني. لا مدفوع هنا.
     */
    val PRESETS: List<FreeProviderConfig> = listOf(
        FreeProviderConfig(
            id = GROQ_ID,
            nameAr = "Groq",
            baseUrl = "https://api.groq.com/openai/v1",
            model = "openai/gpt-oss-120b",
            preset = true
        ),
        FreeProviderConfig(
            id = OPENROUTER_ID,
            nameAr = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1",
            // موجّه النماذج المجانية عند OpenRouter — يختار
            // نموذج :free متاحًا؛ قابل للتعديل لنموذج بعينه.
            model = "openrouter/free",
            preset = true
        )
    )

    /**
     * صفحة إنشاء المفتاح الرسمية للمزوّدات الجاهزة فقط
     * (1.0.86، زر «احصل على مفتاح») — روابط رسمية متحقق
     * منها، والمخصص بلا صفحة معروفة فيعيد null فلا زر.
     * الزر يفتح المتصفح فقط؛ لا يُرسل أي مفتاح لأي مكان.
     */
    fun keyPageUrl(config: FreeProviderConfig): String? =
        when (config.id) {
            GROQ_ID -> "https://console.groq.com/keys"
            OPENROUTER_ID -> "https://openrouter.ai/keys"
            else -> null
        }

    /** حدود صادقة تُعرض في الشاشة والدليل كما هي. */
    const val LIMITS_AR =
        "حصص المجاني تتغير وتُخنق بلا إشعار (Groq نحو 30 طلبًا " +
            "بالدقيقة و1000 باليوم و200 ألف توكن يوميًا للنموذج " +
            "الكبير؛ OpenRouter المجاني نحو 50 طلبًا باليوم). " +
            "المزوّدات الاحتياطية نصية: لا ترى صور الشاشة، فمهام " +
            "الرؤية والصوت تبقى على Gemini وتنتظره أو تُصرَّح " +
            "بحدّها. والطبقات المجانية قد تسجّل الطلبات أو " +
            "تدرّب عليها — طبقات منع الأسرار في الوكيل تعمل على " +
            "أي مزوّد كما هي، ومفاتيحك مشفرة على هاتفك ولا " +
            "تخرج في نسخة احتياطية أو تقرير أو تصدير."

    /**
     * حجب مفتاح للعرض: آخر 4 أحرف كحد أقصى، والمفتاح
     * القصير (٨ فأقل) يُحجب كاملًا حتى لا ينكشف أغلبه.
     */
    fun maskKey(key: String): String {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.length <= 8) return "••••"
        // عزل اتجاه حتى لا ينعكس ترتيب النقاط والأرقام في RTL.
        return "\u2066••••" + trimmed.takeLast(4) + "\u2069"
    }

    /**
     * تحقق إعداد مزوّد قبل الحفظ — رسالة عربية عند الرفض،
     * أو null إن صالح. HTTPS فقط: مفتاح علي لا يسافر مكشوفًا.
     */
    fun validateConfig(
        nameAr: String,
        baseUrl: String,
        model: String
    ): String? {
        if (nameAr.isBlank()) return "اسم المزوّد فارغ."
        val url = baseUrl.trim()
        if (!url.startsWith("https://", ignoreCase = true)) {
            return "العنوان يجب أن يبدأ بـhttps:// حتى لا يسافر مفتاحك مكشوفًا."
        }
        val host = url.removePrefix("https://")
            .removePrefix("HTTPS://")
            .substringBefore('/')
        if (host.isBlank() || !host.contains('.')) {
            return "عنوان المزوّد غير مكتمل — مثال: https://api.groq.com/openai/v1"
        }
        if (model.isBlank()) return "اسم النموذج فارغ."
        if (model.any { it.isWhitespace() }) {
            return "اسم النموذج لا يحتوي مسافات."
        }
        return null
    }

    /** تطبيع عنوان أساسي: بلا شرطة أخيرة وبلا مسار الإكمال. */
    fun normalizeBaseUrl(baseUrl: String): String =
        baseUrl.trim().trimEnd('/')
            .removeSuffix("/chat/completions")
            .trimEnd('/')

    /** حالة مزوّد للعرض من وقائع مسجلة وساعة الآن. */
    fun statusOf(
        config: FreeProviderConfig,
        hasKey: Boolean,
        state: ProviderRuntimeState,
        nowMs: Long
    ): ProviderStatus = when {
        !config.enabled -> ProviderStatus.DISABLED
        !hasKey -> ProviderStatus.NO_KEY
        state.authError -> ProviderStatus.AUTH_ERROR
        state.cooldownUntilMs > nowMs -> ProviderStatus.QUOTA_COOLDOWN
        else -> ProviderStatus.READY
    }

    /**
     * ترتيب سلسلة الاحتياطي القابلة للتجربة الآن: مفعّل +
     * بمفتاح + بلا خطأ مفتاح + خارج التهدئة، بترتيب القائمة
     * كما رتّبها علي/الإعدادات الجاهزة.
     */
    fun readyChain(
        configs: List<FreeProviderConfig>,
        hasKey: (String) -> Boolean,
        stateOf: (String) -> ProviderRuntimeState,
        nowMs: Long
    ): List<FreeProviderConfig> = configs.filter { config ->
        statusOf(config, hasKey(config.id), stateOf(config.id), nowMs) ==
            ProviderStatus.READY
    }

    /** هل يستحق هذا الخطأ التبديل لمزوّد آخر؟ */
    fun isSwitchable(kind: ProviderErrorKind): Boolean =
        kind == ProviderErrorKind.QUOTA ||
            kind == ProviderErrorKind.TRANSIENT

    /** تصنيف رد HTTP من مزوّد احتياطي. */
    fun classifyHttp(status: Int, body: String): ProviderErrorKind {
        val lower = body.lowercase()
        return when {
            status == 429 ||
                lower.contains("rate limit") ||
                lower.contains("quota") ||
                lower.contains("resource_exhausted") ->
                ProviderErrorKind.QUOTA
            status == 401 || status == 403 ||
                lower.contains("invalid api key") ||
                lower.contains("incorrect api key") ||
                lower.contains("unauthorized") ->
                ProviderErrorKind.AUTH
            status in 500..599 || status == 408 ->
                ProviderErrorKind.TRANSIENT
            else -> ProviderErrorKind.PERMANENT
        }
    }

    /**
     * تصنيف استثناء نداء الأساسي (Gemini/Firebase) أو شبكة.
     * نفاد الحصة عند Gemini يصل عادة 429/RESOURCE_EXHAUSTED
     * في رسالة الاستثناء — قبل 1.0.71 كان يوقف النداء كله.
     */
    fun classifyThrowable(error: Throwable?): ProviderErrorKind {
        if (error == null) return ProviderErrorKind.PERMANENT
        if (error is ProviderCallException) return error.kind
        var current: Throwable? = error
        val visited = HashSet<Throwable>()
        var sawTransient = false
        while (current != null && visited.add(current)) {
            val msg = current.message.orEmpty().lowercase()
            val name = current::class.java.name
            when {
                msg.contains("429") ||
                    msg.contains("resource_exhausted") ||
                    msg.contains("quota") ||
                    msg.contains("rate limit") ||
                    msg.contains("too many requests") ->
                    return ProviderErrorKind.QUOTA
                msg.contains("401") || msg.contains("403") ||
                    msg.contains("api key not valid") ||
                    msg.contains("invalid api key") ||
                    msg.contains("permission denied") ->
                    return ProviderErrorKind.AUTH
                msg.contains("503") || msg.contains("502") ||
                    msg.contains("504") || msg.contains("500") ||
                    msg.contains("unavailable") ||
                    msg.contains("overloaded") ||
                    msg.contains("high demand") ||
                    msg.contains("timed out") ||
                    msg.contains("timeout") ||
                    msg.contains("unable to resolve host") ||
                    msg.contains("network") ||
                    name.contains("AppCheck") ||
                    msg.contains("app check") ||
                    msg.contains("app-check") ||
                    current is java.io.IOException ->
                    sawTransient = true
            }
            current = current.cause
        }
        return if (sawTransient) {
            ProviderErrorKind.TRANSIENT
        } else {
            ProviderErrorKind.PERMANENT
        }
    }

    /** سبب تبديل بلغة علي — يُقال صراحة لا يُخفى. */
    fun switchReasonAr(kind: ProviderErrorKind): String = when (kind) {
        ProviderErrorKind.QUOTA -> "نفدت حصة Gemini المجانية مؤقتًا"
        ProviderErrorKind.TRANSIENT -> "تعذّر الوصول إلى Gemini مؤقتًا"
        ProviderErrorKind.AUTH -> "رُفض مفتاح/تحقق Gemini"
        ProviderErrorKind.PERMANENT -> "فشل نداء Gemini"
    }

    /**
     * نزع أسوار Markdown عن رد نموذج نصي طلبنا منه JSON —
     * نماذج مجانية كثيرة تردّ ```json رغم التعليمات.
     */
    fun stripJsonFences(text: String): String {
        var result = text.trim()
        if (result.startsWith("```")) {
            result = result.removePrefix("```json")
                .removePrefix("```JSON")
                .removePrefix("```")
                .trim()
            if (result.endsWith("```")) {
                result = result.removeSuffix("```").trim()
            }
        }
        return result
    }
}
