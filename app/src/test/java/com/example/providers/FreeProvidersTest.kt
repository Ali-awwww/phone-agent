package com.example.providers

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.backup.SettingsBackupCodec
import com.example.data.ai.GeminiModelClient
import com.example.data.ai.GeminiRepository
import com.example.data.ai.ModelTokenUsage
import com.example.security.AppCheckTokenClient
import com.example.security.SensitiveDataScrubber
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/**
 * 1.0.71: مزوّدات مجانية متعددة مع تبديل تلقائي عند نفاد
 * الحصة — كلها ببدائل وهمية، بلا شبكة حقيقية لمزوّد خارجي.
 * النداء الحي بمفتاح علي يتحقق على هاتفه.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FreeProvidersTest {

    private val context: Context =
        ApplicationProvider.getApplicationContext()

    /** شفرة وهمية قابلة للعكس — تثبت أن المخزن لا يحفظ خامًا. */
    private class FakeCipher : ProviderKeyCipher {
        override fun encrypt(plain: String): String =
            "enc:" + plain.reversed()
        override fun decrypt(encrypted: String): String? =
            encrypted.removePrefix("enc:").reversed()
                .takeIf { encrypted.startsWith("enc:") }
    }

    private var prefsCounter = 0
    private fun newStore(): ProviderStore = ProviderStore(
        context,
        FakeCipher(),
        prefsName = "test_providers_${prefsCounter++}_" +
            System.nanoTime()
    )

    private class FakeClient(
        val behavior: (FreeProviderConfig) -> ProviderReply
    ) : ProviderChatClient {
        val calledIds = mutableListOf<String>()
        val prompts = mutableListOf<String>()
        override suspend fun chat(
            config: FreeProviderConfig,
            apiKey: String,
            systemAr: String,
            userPrompt: String,
            maxOutputTokens: Int
        ): ProviderReply {
            calledIds += config.id
            prompts += userPrompt
            return behavior(config)
        }
    }

    private fun replyOf(
        config: FreeProviderConfig,
        text: String = "رد الاحتياطي"
    ) = ProviderReply(
        providerId = config.id,
        providerNameAr = config.nameAr,
        model = config.model,
        text = text,
        tokens = ModelTokenUsage(10, 5, 15)
    )

    private fun failure(
        config: FreeProviderConfig,
        kind: ProviderErrorKind
    ) = ProviderCallException(
        kind, config.nameAr, null,
        "مزوّد ${config.nameAr}: فشل ${kind.name}"
    )

    // ---------- منطق نقي ----------

    @Test
    fun `presets are groq then openrouter free over https`() {
        val presets = FreeProviders.PRESETS
        assertEquals(listOf("groq", "openrouter"), presets.map { it.id })
        assertTrue(presets.all { it.baseUrl.startsWith("https://") })
        assertTrue(presets[1].model.contains("free"))
    }

    @Test
    fun `maskKey shows last four at most`() {
        assertEquals("\u2066••••wxyz\u2069", FreeProviders.maskKey("gsk_secretwxyz"))
        assertEquals("••••", FreeProviders.maskKey("ab"))
        assertEquals("", FreeProviders.maskKey("  "))
    }

    @Test
    fun `validateConfig requires https and model`() {
        assertNull(
            FreeProviders.validateConfig(
                "مزود", "https://api.example.com/v1", "model-free"
            )
        )
        assertTrue(
            FreeProviders.validateConfig(
                "مزود", "http://api.example.com/v1", "m"
            ) != null
        )
        assertTrue(
            FreeProviders.validateConfig(
                "مزود", "https://api.example.com/v1", " "
            ) != null
        )
        assertTrue(
            FreeProviders.validateConfig(
                " ", "https://api.example.com/v1", "m"
            ) != null
        )
    }

    @Test
    fun `classifyHttp maps quota auth transient permanent`() {
        assertEquals(
            ProviderErrorKind.QUOTA,
            FreeProviders.classifyHttp(429, "")
        )
        assertEquals(
            ProviderErrorKind.AUTH,
            FreeProviders.classifyHttp(401, "")
        )
        assertEquals(
            ProviderErrorKind.AUTH,
            FreeProviders.classifyHttp(403, "invalid api key")
        )
        assertEquals(
            ProviderErrorKind.TRANSIENT,
            FreeProviders.classifyHttp(503, "")
        )
        assertEquals(
            ProviderErrorKind.PERMANENT,
            FreeProviders.classifyHttp(400, "bad request")
        )
    }

    @Test
    fun `classifyThrowable maps gemini failures`() {
        assertEquals(
            ProviderErrorKind.QUOTA,
            FreeProviders.classifyThrowable(
                RuntimeException("429 RESOURCE_EXHAUSTED quota")
            )
        )
        assertEquals(
            ProviderErrorKind.AUTH,
            FreeProviders.classifyThrowable(
                RuntimeException("401 API key not valid")
            )
        )
        assertEquals(
            ProviderErrorKind.TRANSIENT,
            FreeProviders.classifyThrowable(IOException("network down"))
        )
        assertEquals(
            ProviderErrorKind.PERMANENT,
            FreeProviders.classifyThrowable(
                IllegalArgumentException("bad shape")
            )
        )
        assertTrue(FreeProviders.isSwitchable(ProviderErrorKind.QUOTA))
        assertTrue(
            FreeProviders.isSwitchable(ProviderErrorKind.TRANSIENT)
        )
        assertFalse(FreeProviders.isSwitchable(ProviderErrorKind.AUTH))
        assertFalse(
            FreeProviders.isSwitchable(ProviderErrorKind.PERMANENT)
        )
    }

    @Test
    fun `readyChain order skips unready and returns after cooldown`() {
        val now = 1_000_000L
        val configs = FreeProviders.PRESETS + FreeProviderConfig(
            id = "custom-1", nameAr = "مخصص",
            baseUrl = "https://api.example.com/v1",
            model = "free-model", preset = false
        )
        val states = mapOf(
            "groq" to ProviderRuntimeState(
                cooldownUntilMs = now + 60_000L
            ),
            "openrouter" to ProviderRuntimeState(authError = true)
        )
        val chainDuring = FreeProviders.readyChain(
            configs, { true }, { states[it] ?: ProviderRuntimeState() },
            now
        )
        assertEquals(listOf("custom-1"), chainDuring.map { it.id })

        // بعد انقضاء التهدئة يعود Groq لمقدمة السلسلة.
        val chainAfter = FreeProviders.readyChain(
            configs, { true }, { states[it] ?: ProviderRuntimeState() },
            now + 61_000L
        )
        assertEquals(
            listOf("groq", "custom-1"), chainAfter.map { it.id }
        )

        // بلا مفاتيح: سلسلة فارغة = سلوك اليوم على Gemini.
        assertTrue(
            FreeProviders.readyChain(
                configs, { false },
                { ProviderRuntimeState() }, now
            ).isEmpty()
        )
    }

    @Test
    fun `statusOf names every state honestly`() {
        val config = FreeProviders.PRESETS[0]
        val now = 5_000L
        assertEquals(
            ProviderStatus.NO_KEY,
            FreeProviders.statusOf(
                config, false, ProviderRuntimeState(), now
            )
        )
        assertEquals(
            ProviderStatus.READY,
            FreeProviders.statusOf(
                config, true, ProviderRuntimeState(), now
            )
        )
        assertEquals(
            ProviderStatus.AUTH_ERROR,
            FreeProviders.statusOf(
                config, true,
                ProviderRuntimeState(authError = true), now
            )
        )
        assertEquals(
            ProviderStatus.QUOTA_COOLDOWN,
            FreeProviders.statusOf(
                config, true,
                ProviderRuntimeState(cooldownUntilMs = now + 1), now
            )
        )
        assertEquals(
            ProviderStatus.DISABLED,
            FreeProviders.statusOf(
                config.copy(enabled = false), true,
                ProviderRuntimeState(), now
            )
        )
    }

    @Test
    fun `scrubber masks new provider key formats everywhere`() {
        val samples = listOf(
            "المفتاح gsk_abcdefghijklmnopqrstuvwx انتهى",
            "key sk-or-v1-0123456789abcdef0123456789abcdef",
            "AIzaSyA0123456789abcdefghijklmnopqrstu",
            "sk-proj-0123456789abcdefghijklmnopqrstuv",
            "مفتاح api: mysecretvalue123"
        )
        for (sample in samples) {
            val scrubbed = SensitiveDataScrubber.scrub(sample)
            assertFalse(
                "تسرب في: $scrubbed",
                scrubbed.contains("abcdefghijklmnopqrst") ||
                    scrubbed.contains("0123456789abcdef") ||
                    scrubbed.contains("mysecretvalue123")
            )
        }
    }

    @Test
    fun `provider prefs stay outside backup whitelist`() {
        assertFalse(
            SettingsBackupCodec.ALLOWED_PREF_FILES
                .contains(ProviderStore.PREFS)
        )
    }

    // ---------- المخزن ----------

    @Test
    fun `store keeps key encrypted masked and deletable`() {
        val store = newStore()
        store.saveKey("groq", "gsk_topsecretvalue9999")
        assertEquals("gsk_topsecretvalue9999", store.keyFor("groq"))
        assertEquals("\u2066••••9999\u2069", store.maskedKey("groq"))
        assertTrue(store.hasKey("groq"))

        // الخام لا يظهر في ملف التفضيلات نفسه.
        val prefs = context.getSharedPreferences(
            storePrefsName(store), Context.MODE_PRIVATE
        )
        val raw = prefs.all.values.joinToString(" ")
        assertFalse(raw.contains("gsk_topsecretvalue9999"))

        store.deleteKey("groq")
        assertFalse(store.hasKey("groq"))
        assertNull(store.keyFor("groq"))
        assertEquals("", store.maskedKey("groq"))
    }

    private fun storePrefsName(store: ProviderStore): String {
        // اسم ملف الاختبار معروف من ترتيب الإنشاء — نقرأه من
        // انعكاس الحقل حتى لا نضيف واجهة إنتاج للاختبار.
        val field = ProviderStore::class.java
            .getDeclaredField("prefs")
        field.isAccessible = true
        val prefs = field.get(store) as android.content.SharedPreferences
        // Robolectric يحتفظ بالاسم في حقل داخلي؛ بديل آمن:
        // نبحث في ملفات التفضيلات عن ملف الاختبار الأحدث.
        val dir = java.io.File(context.dataDir, "shared_prefs")
        return dir.listFiles()
            ?.filter { it.name.startsWith("test_providers_") }
            ?.maxByOrNull { it.lastModified() }
            ?.nameWithoutExtension
            ?: error("no test prefs file; prefs=$prefs")
    }

    @Test
    fun `new key clears auth error and counters accumulate`() {
        val store = newStore()
        store.saveKey("groq", "gsk_badkey0001")
        store.recordFailure(
            "groq", ProviderErrorKind.AUTH, "مفتاح مرفوض", 1_000L
        )
        assertEquals(
            ProviderStatus.AUTH_ERROR,
            store.uiStates(2_000L)
                .first { it.config.id == "groq" }.status
        )
        store.saveKey("groq", "gsk_goodkey0002")
        assertEquals(
            ProviderStatus.READY,
            store.uiStates(2_000L)
                .first { it.config.id == "groq" }.status
        )

        store.recordSuccess("groq", ModelTokenUsage(10, 5, 15), 3_000L)
        store.recordSuccess("groq", null, 4_000L)
        val state = store.state("groq")
        assertEquals(2, state.calls)
        assertEquals(1, state.callsWithTokens)
        assertEquals(15L, state.totalTokens)

        store.recordFailure(
            "groq", ProviderErrorKind.QUOTA, "نفدت الحصة", 5_000L
        )
        assertTrue(
            store.state("groq").cooldownUntilMs >
                5_000L + FreeProviders.PROVIDER_COOLDOWN_MS - 1_000L
        )
        assertEquals(
            ProviderStatus.QUOTA_COOLDOWN,
            store.uiStates(6_000L)
                .first { it.config.id == "groq" }.status
        )
    }

    @Test
    fun `custom provider can be added and deleted with its key`() {
        val store = newStore()
        val custom = FreeProviderConfig(
            id = "custom-9", nameAr = "مزودي",
            baseUrl = "https://api.example.com/v1",
            model = "free-1", preset = false
        )
        store.saveConfig(custom)
        store.saveKey("custom-9", "secret-custom-1234")
        assertEquals(
            listOf("groq", "openrouter", "custom-9"),
            store.configs().map { it.id }
        )
        store.deleteCustom("custom-9")
        assertEquals(
            listOf("groq", "openrouter"),
            store.configs().map { it.id }
        )
        assertFalse(store.hasKey("custom-9"))
    }

    // ---------- الموجّه ----------

    @Test
    fun `router switches on quota announces and counts`() = runBlocking {
        val store = newStore()
        store.saveKey("groq", "gsk_keyone1111")
        store.saveKey("openrouter", "sk-or-v1-keytwo2222")
        val client = FakeClient { config ->
            if (config.id == "groq") {
                throw failure(config, ProviderErrorKind.QUOTA)
            }
            replyOf(config, "أكملت من الاحتياطي الثاني")
        }
        val router = ProviderRouter(store, client) { 10_000L }
        val statuses = mutableListOf<String>()
        val reply = router.tryProviders(
            systemAr = "نظام",
            userPrompt = "سؤال",
            switchReasonAr = "نفدت حصة Gemini المجانية مؤقتًا",
            onStatusUpdate = { statuses += it }
        )
        assertEquals("openrouter", reply.providerId)
        assertEquals(listOf("groq", "openrouter"), client.calledIds)
        assertTrue(statuses.any { it.contains("أبدّل") })
        assertTrue(statuses.any { it.contains("نفدت حصة Gemini") })
        assertTrue(statuses.any { it.contains("أكملت بمزوّد") })
        // Groq دخل تهدئة، وعدّاد OpenRouter سجّل النداء.
        assertTrue(store.state("groq").cooldownUntilMs > 10_000L)
        assertEquals(1, store.state("openrouter").calls)
        assertEquals(15L, store.state("openrouter").totalTokens)
        // لا مفتاح في أي رسالة حالة.
        assertFalse(statuses.joinToString().contains("gsk_keyone"))
        assertFalse(statuses.joinToString().contains("keytwo2222"))
    }

    @Test
    fun `router names auth error immediately then tries next`() =
        runBlocking {
            val store = newStore()
            store.saveKey("groq", "gsk_wrongkey3333")
            store.saveKey("openrouter", "sk-or-v1-goodkey4444")
            val client = FakeClient { config ->
                if (config.id == "groq") {
                    throw failure(config, ProviderErrorKind.AUTH)
                }
                replyOf(config)
            }
            val router = ProviderRouter(store, client) { 20_000L }
            val statuses = mutableListOf<String>()
            val reply = router.tryProviders(
                "نظام", "سؤال", "سبب",
                onStatusUpdate = { statuses += it }
            )
            assertEquals("openrouter", reply.providerId)
            assertTrue(
                statuses.any {
                    it.contains("Groq") && it.contains("AUTH")
                }
            )
            assertTrue(store.state("groq").authError)
        }

    @Test
    fun `router all fail names providers without leaking keys`() =
        runBlocking {
            val store = newStore()
            store.saveKey("groq", "gsk_leakcheck5555")
            val client = FakeClient { config ->
                throw failure(config, ProviderErrorKind.TRANSIENT)
            }
            val router = ProviderRouter(store, client) { 30_000L }
            try {
                router.tryProviders("نظام", "سؤال", "نفدت حصة Gemini")
                fail("كان يجب أن يرمي")
            } catch (e: ProviderCallException) {
                assertTrue(e.message.orEmpty().contains("Groq"))
                assertFalse(
                    e.message.orEmpty().contains("leakcheck5555")
                )
            }
        }

    @Test
    fun `router without keys has no ready provider`() = runBlocking {
        val store = newStore()
        val client = FakeClient { replyOf(it) }
        val router = ProviderRouter(store, client) { 40_000L }
        assertFalse(router.hasReadyProvider())
        try {
            router.tryProviders("نظام", "سؤال", "سبب")
            fail("كان يجب أن يرمي")
        } catch (e: IllegalStateException) {
            assertTrue(e.message.orEmpty().contains("لا مزوّد"))
        }
        assertTrue(client.calledIds.isEmpty())
    }

    // ---------- تكامل المستودع ----------

    private class FakeGemini(
        var generalBehavior: () -> String = { "رد Gemini" },
        var toolBehavior: () -> String = { "" }
    ) : GeminiModelClient {
        var generalCalls = 0
        var toolCalls = 0
        override suspend fun generatePlanJson(prompt: String) = "{}"
        override suspend fun generateAudioPlanJson(
            audioBytes: ByteArray, mimeType: String, prompt: String
        ): String = throw RuntimeException("429 RESOURCE_EXHAUSTED")
        override suspend fun generateVerificationJson(
            prompt: String
        ) = "{}"
        override suspend fun generateCategorizationJson(
            prompt: String
        ) = "{}"
        override suspend fun generateGeneralArabicText(
            prompt: String
        ): String {
            generalCalls++
            return generalBehavior()
        }
        override suspend fun generateToolCallJson(
            prompt: String, bitmap: Bitmap?,
            connectorDeclarations:
                List<com.example.connectors.ConnectorToolDeclaration>
        ): String {
            toolCalls++
            return toolBehavior()
        }
    }

    private val fakeAppCheck = object : AppCheckTokenClient {
        override suspend fun getToken(forceRefresh: Boolean) = "token"
        override suspend fun clearStoredTokens() = Unit
    }

    private fun repository(
        gemini: FakeGemini,
        router: ProviderRouter?
    ) = GeminiRepository(
        appCheckClient = fakeAppCheck,
        modelClient = gemini,
        retryDelayMs = 1L,
        delayFn = {},
        providerRouter = router
    )

    @Test
    fun `gemini quota switches to provider and starts cooldown`() =
        runBlocking {
            val store = newStore()
            store.saveKey("groq", "gsk_switchkey6666")
            val client = FakeClient { replyOf(it, "ملخص من Groq") }
            val router = ProviderRouter(store, client) { 50_000L }
            val gemini = FakeGemini(generalBehavior = {
                throw RuntimeException("429 RESOURCE_EXHAUSTED quota")
            })
            val statuses = mutableListOf<String>()
            val meta = repository(gemini, router)
                .summarizeAppScreensWithMeta(
                    appName = "الساعة",
                    packageName = "com.android.deskclock",
                    capturedScreenTexts = listOf("منبه 7:00"),
                    onStatusUpdate = { statuses += it }
                )
            assertEquals("ملخص من Groq", meta.value)
            assertTrue(meta.modelUsed.contains("Groq"))
            assertTrue(meta.usedFallback)
            assertEquals(listOf("groq"), client.calledIds)
            assertTrue(statuses.any { it.contains("أبدّل") })
            assertTrue(store.geminiCooldownUntilMs() > 50_000L)
            assertEquals(1, store.state("groq").calls)
        }

    @Test
    fun `without keys gemini quota behaves exactly as today`() =
        runBlocking {
            val store = newStore()
            val client = FakeClient { replyOf(it) }
            val router = ProviderRouter(store, client) { 60_000L }
            val gemini = FakeGemini(generalBehavior = {
                throw RuntimeException("429 RESOURCE_EXHAUSTED quota")
            })
            try {
                repository(gemini, router).summarizeAppScreens(
                    "الساعة", "com.android.deskclock",
                    listOf("منبه")
                )
                fail("كان يجب أن يرمي خطأ Gemini كما اليوم")
            } catch (e: RuntimeException) {
                assertTrue(e.message.orEmpty().contains("429"))
            }
            assertTrue(client.calledIds.isEmpty())
            assertEquals(0L, store.geminiCooldownUntilMs())
        }

    @Test
    fun `gemini auth error never switches silently`() = runBlocking {
        val store = newStore()
        store.saveKey("groq", "gsk_authkey7777")
        val client = FakeClient { replyOf(it) }
        val router = ProviderRouter(store, client) { 70_000L }
        val gemini = FakeGemini(generalBehavior = {
            throw RuntimeException("401 API key not valid")
        })
        try {
            repository(gemini, router).summarizeAppScreens(
                "الساعة", "com.android.deskclock", listOf("منبه")
            )
            fail("كان يجب أن يرمي")
        } catch (e: RuntimeException) {
            assertTrue(e.message.orEmpty().contains("401"))
        }
        assertTrue(client.calledIds.isEmpty())
    }

    @Test
    fun `during gemini cooldown provider first then primary returns`() =
        runBlocking {
            val store = newStore()
            store.saveKey("groq", "gsk_coolkey8888")
            var now = 100_000L
            val client = FakeClient { replyOf(it, "من الاحتياطي") }
            val router = ProviderRouter(store, client) { now }
            store.setGeminiCooldown(now + 60_000L)
            val gemini = FakeGemini()
            val repo = repository(gemini, router)

            val during = repo.summarizeAppScreens(
                "الساعة", "com.android.deskclock", listOf("منبه")
            )
            assertEquals("من الاحتياطي", during)
            assertEquals(0, gemini.generalCalls)

            // انقضت التهدئة: عودة للأساسي أولًا بلا احتياطي.
            now += 61_000L
            val after = repo.summarizeAppScreens(
                "الساعة", "com.android.deskclock", listOf("منبه")
            )
            assertEquals("رد Gemini", after)
            assertEquals(1, gemini.generalCalls)
            assertEquals(1, client.calledIds.size)
            assertEquals(0L, store.geminiCooldownUntilMs())
        }

    @Test
    fun `vision screenshot never goes to text provider`() = runBlocking {
        val store = newStore()
        store.saveKey("groq", "gsk_visionkey9999")
        val client = FakeClient { replyOf(it) }
        val router = ProviderRouter(store, client) { 80_000L }
        val gemini = FakeGemini(toolBehavior = {
            throw RuntimeException("429 RESOURCE_EXHAUSTED quota")
        })
        val bitmap = Bitmap.createBitmap(
            8, 8, Bitmap.Config.ARGB_8888
        )
        try {
            repository(gemini, router).decideNextToolCallWithMeta(
                goal = "العب",
                completedStepsAr = emptyList(),
                liveScreenSummary = "شاشة لعبة",
                appReportText = "",
                screenshot = bitmap
            )
            fail("كان يجب أن يرمي بحد الرؤية الصريح")
        } catch (e: IllegalStateException) {
            assertTrue(
                e.message.orEmpty().contains("لا يرى الشاشة")
            )
            assertTrue(
                e.message.orEmpty().contains("لم تُرسل")
            )
        }
        assertTrue(client.calledIds.isEmpty())
    }

    @Test
    fun `audio never goes to text provider`() = runBlocking {
        val store = newStore()
        store.saveKey("groq", "gsk_audiokey0000")
        val client = FakeClient { replyOf(it) }
        val router = ProviderRouter(store, client) { 90_000L }
        val gemini = FakeGemini()
        try {
            repository(gemini, router).transcribeAndPlanAudio(
                byteArrayOf(1, 2, 3), "audio/mp4",
                listOf("يوتيوب")
            )
            fail("كان يجب أن يرمي بحد الصوت الصريح")
        } catch (e: IllegalStateException) {
            assertTrue(
                e.message.orEmpty().contains("لا يسمع الصوت")
            )
        }
        assertTrue(client.calledIds.isEmpty())
    }

    @Test
    fun `get key button opens official key page per preset`() {
        // 1.0.86: زر «احصل على مفتاح» — صفحة رسمية متحقق
        // منها لكل جاهز، والمخصص بلا زر (null).
        val groq = FreeProviders.PRESETS
            .first { it.id == FreeProviders.GROQ_ID }
        val openRouter = FreeProviders.PRESETS
            .first { it.id == FreeProviders.OPENROUTER_ID }
        assertEquals(
            "https://console.groq.com/keys",
            FreeProviders.keyPageUrl(groq)
        )
        assertEquals(
            "https://openrouter.ai/keys",
            FreeProviders.keyPageUrl(openRouter)
        )
        assertNull(
            FreeProviders.keyPageUrl(
                groq.copy(id = "custom-1", preset = false)
            )
        )
        // 1.0.91: مخصص بصفحة صالحة يحصل على الزرين،
        // وبصفحة غير صالحة لا زر، والجاهز لا تُستبدل رسميته.
        val custom = groq.copy(
            id = "custom-2", preset = false,
            keyPageUrl = "https://example.com/keys"
        )
        assertEquals(
            "https://example.com/keys",
            FreeProviders.keyPageUrl(custom)
        )
        assertNull(
            FreeProviders.keyPageUrl(
                custom.copy(keyPageUrl = "http://example.com/keys")
            )
        )
        assertEquals(
            "https://console.groq.com/keys",
            FreeProviders.keyPageUrl(
                groq.copy(keyPageUrl = "https://evil.example/keys")
            )
        )
    }

    @Test
    fun `key page url validation is strict https`() {
        assertTrue(
            FreeProviders.isValidKeyPageUrl(
                "https://console.example.com/account/keys"
            )
        )
        listOf(
            "http://example.com/keys",
            "https://user:pass@example.com/keys",
            "https://example.com:8443/keys",
            "https://example.com/keys?token=secret",
            "https://example.com/keys#frag",
            "https://example/keys",
            "https://exa mple.com/keys",
            "example.com/keys",
            ""
        ).forEach { bad ->
            assertFalse(bad, FreeProviders.isValidKeyPageUrl(bad))
        }
        assertTrue(
            FreeProviders.validateConfig(
                "مزود", "https://api.example.com/v1", "m",
                "http://example.com/keys"
            ) != null
        )
        assertNull(
            FreeProviders.validateConfig(
                "مزود", "https://api.example.com/v1", "m",
                "https://example.com/keys"
            )
        )
    }

    @Test
    fun `test diagnosis classifies every case with a fix`() {
        assertEquals(
            ProviderDiagnosisKind.KEY_REJECTED,
            FreeProviders.diagnoseHttpKind(401, "invalid api key")
        )
        assertEquals(
            ProviderDiagnosisKind.QUOTA,
            FreeProviders.diagnoseHttpKind(429, "rate limit")
        )
        assertEquals(
            ProviderDiagnosisKind.MODEL_NOT_FOUND,
            FreeProviders.diagnoseHttpKind(
                404, "model free-1 does not exist"
            )
        )
        assertEquals(
            ProviderDiagnosisKind.BAD_URL,
            FreeProviders.diagnoseHttpKind(404, "not found")
        )
        assertEquals(
            ProviderDiagnosisKind.NETWORK,
            FreeProviders.diagnoseHttpKind(503, "")
        )
        assertEquals(
            ProviderDiagnosisKind.UNKNOWN,
            FreeProviders.diagnoseHttpKind(400, "bad request")
        )
        // كل تشخيص بخطوة إصلاح وبلا أي سر أو رد خام.
        ProviderDiagnosisKind.entries.forEach { kind ->
            val d = FreeProviders.diagnosis(kind, "مزودي", "free-1")
            assertTrue(d.titleAr.isNotBlank())
            assertTrue(d.fixAr.isNotBlank())
            assertFalse(d.messageAr().contains("gsk_"))
            assertFalse(d.messageAr().contains("sk-"))
        }
    }

    @Test
    fun `custom key page persists with config not key`() {
        val store = newStore()
        store.saveConfig(
            FreeProviderConfig(
                id = "custom-page", nameAr = "مخصصي",
                baseUrl = "https://api.example.com/v1",
                model = "free-1", preset = false,
                keyPageUrl = " https://example.com/keys "
            )
        )
        assertEquals(
            "https://example.com/keys",
            store.config("custom-page")?.keyPageUrl
        )
        // غير الصالحة لا تُحفظ أصلًا ولو مرّت من الواجهة.
        store.saveConfig(
            store.config("custom-page")!!.copy(
                keyPageUrl = "https://example.com/keys?token=x"
            )
        )
        assertEquals("", store.config("custom-page")?.keyPageUrl)
    }

    @Test
    fun `settings tab renamed and search still finds items`() {
        // 1.0.86: التبويب «الإعدادات» لا «الأذونات»، وبحث
        // الإعدادات ما زال يجد الأذونات وبنود المركز.
        val nav = context.getString(
            com.example.R.string.nav_permissions
        )
        val title = context.getString(
            com.example.R.string.permissions_title
        )
        assertEquals("الإعدادات", nav)
        assertEquals("الإعدادات", title)
        assertTrue(
            com.example.ui.screens.matchesSettingsQuery(
                "أذونات", "أذونات إذن خدمة إمكانية الوصول"
            )
        )
        assertTrue(
            com.example.ui.SettingsCenterCatalog
                .filter("مفتاح").isNotEmpty()
        )
    }
}
