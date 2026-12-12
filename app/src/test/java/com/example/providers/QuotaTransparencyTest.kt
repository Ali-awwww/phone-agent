package com.example.providers

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.ModelCallPurpose
import com.example.data.ai.ModelUsageCounter
import com.example.data.ai.ModelUsageDaily
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 1.1.13: عدّاد إجراءات وحصص شفاف بلا حد مدفوع —
 * محاولات اليوم لكل مزوّد وآخر نفاد حصة، إعلان من نفد
 * ومن تولّى، ورسالة نفاد الكل الصادقة. بلا شبكة حقيقية.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QuotaTransparencyTest {

    private val context: Context =
        ApplicationProvider.getApplicationContext()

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
        prefsName = "test_quota_${prefsCounter++}_" +
            System.nanoTime()
    )

    private class FakeClient(
        val behavior: (FreeProviderConfig) -> ProviderReply
    ) : ProviderChatClient {
        val calledIds = mutableListOf<String>()
        override suspend fun chat(
            config: FreeProviderConfig,
            apiKey: String,
            systemAr: String,
            userPrompt: String,
            maxOutputTokens: Int
        ): ProviderReply {
            calledIds += config.id
            return behavior(config)
        }
    }

    private fun replyOf(config: FreeProviderConfig) = ProviderReply(
        providerId = config.id,
        providerNameAr = config.nameAr,
        model = config.model,
        text = "رد الاحتياطي",
        tokens = null
    )

    private fun quotaFailure(config: FreeProviderConfig) =
        ProviderCallException(
            ProviderErrorKind.QUOTA, config.nameAr, 429,
            "مزوّد ${config.nameAr}: نفدت الحصة (429)"
        )

    // منتصف نهار محلي ثابت حتى لا يعبر العدّ حد اليوم.
    private val noon: Long =
        ModelUsageDaily.dayStartMs(1_800_000_000_000L) + 12 * 3_600_000L

    @Test
    fun `attempts today count success and failure and reset next day`() {
        var state = ProviderRuntimeState()
        state = state.recordSuccess(null, noon)
        state = state.recordFailure(
            ProviderErrorKind.QUOTA, "نفدت", noon + 60_000L
        )
        state = state.recordFailure(
            ProviderErrorKind.TRANSIENT, "شبكة", noon + 120_000L
        )
        assertEquals(3, state.attemptsOn(noon + 180_000L))
        assertEquals(1, state.calls)
        assertEquals(noon + 60_000L, state.lastQuotaMs)
        // اليوم التالي: العدّ صفر قبل أي محاولة، وأول
        // محاولة فيه تبدأ من واحد لا من ثلاثة.
        val tomorrow = noon + 86_400_000L
        assertEquals(0, state.attemptsOn(tomorrow))
        val next = state.recordSuccess(null, tomorrow)
        assertEquals(1, next.attemptsOn(tomorrow))
        // آخر نفاد يبقى مسجلًا عبر الأيام حتى نفاد جديد.
        assertEquals(noon + 60_000L, next.lastQuotaMs)
    }

    @Test
    fun `store persists attempts last quota and gemini counter`() {
        val store = newStore()
        store.saveKey("groq", "gsk_quota123456")
        store.recordSuccess("groq", null, noon)
        store.recordFailure(
            "groq", ProviderErrorKind.QUOTA, "نفدت", noon + 1_000L
        )
        val state = store.state("groq")
        assertEquals(2, state.attemptsOn(noon + 2_000L))
        assertEquals(noon + 1_000L, state.lastQuotaMs)

        store.recordGeminiLogicalCall(noon)
        store.recordGeminiLogicalCall(noon + 1_000L)
        store.recordGeminiQuota(noon + 2_000L)
        store.setGeminiCooldown(noon + 900_000L)
        val gemini = store.geminiQuotaState(noon + 3_000L)
        assertEquals(2, gemini.callsToday)
        assertEquals(noon + 2_000L, gemini.lastQuotaMs)
        assertTrue(gemini.inCooldown(noon + 3_000L))
        // غدًا يتصفّر عدّ اليوم ولا يتصفّر آخر نفاد.
        val tomorrow = store.geminiQuotaState(noon + 86_400_000L)
        assertEquals(0, tomorrow.callsToday)
        assertEquals(noon + 2_000L, tomorrow.lastQuotaMs)
    }

    @Test
    fun `counter forwards model name once per logical call`() {
        val forwarded = mutableListOf<String>()
        val counter = ModelUsageCounter(
            onRecorded = { _, _, _, modelUsed ->
                forwarded += modelUsed
            }
        )
        counter.recordCall(
            "gemini-3.8-flash", "سريع", false,
            ModelCallPurpose.PLANNING
        )
        counter.recordCall(
            "Groq · openai/gpt-oss-120b", "سريع", true,
            ModelCallPurpose.PLANNING
        )
        assertEquals(
            listOf(
                "gemini-3.8-flash", "Groq · openai/gpt-oss-120b"
            ),
            forwarded
        )
    }

    @Test
    fun `router announces who exhausted and who takes over`() =
        runBlocking {
            val store = newStore()
            store.saveKey("groq", "gsk_one1234567")
            store.saveKey("openrouter", "sk-or-two12345")
            val client = FakeClient { config ->
                if (config.id == "groq") throw quotaFailure(config)
                replyOf(config)
            }
            val router = ProviderRouter(store, client) { noon }
            val statuses = mutableListOf<String>()
            val reply = router.tryProviders(
                "نظام", "سؤال", "نفدت حصة Gemini المجانية مؤقتًا",
                onStatusUpdate = { statuses += it }
            )
            assertEquals("openrouter", reply.providerId)
            assertTrue(
                statuses.any {
                    it.contains("نفدت حصة Groq") &&
                        it.contains("أجرّب OpenRouter")
                }
            )
            assertTrue(
                statuses.any { it.contains("أكملت بمزوّد OpenRouter") }
            )
            assertEquals(1, store.state("groq").attemptsOn(noon))
            assertEquals(noon, store.state("groq").lastQuotaMs)
            assertEquals(
                1, store.state("openrouter").attemptsOn(noon)
            )
            assertFalse(
                statuses.joinToString().contains("gsk_one")
            )
        }

    @Test
    fun `all exhausted message names retry time and free next step`() =
        runBlocking {
            val store = newStore()
            store.saveKey("groq", "gsk_one1234567")
            val client = FakeClient { config ->
                throw quotaFailure(config)
            }
            val router = ProviderRouter(store, client) { noon }
            router.startGeminiCooldown()
            try {
                router.tryProviders(
                    "نظام", "سؤال", "نفدت حصة Gemini المجانية مؤقتًا"
                )
                fail("كان يجب أن يرمي")
            } catch (e: ProviderCallException) {
                val message = e.message.orEmpty()
                assertTrue(message.contains("Groq"))
                assertTrue(message.contains("أقرب إعادة تجربة"))
                assertTrue(message.contains("مزوّدًا مجانيًا آخر"))
                assertTrue(message.contains("لا حد مدفوع"))
                assertFalse(message.contains("gsk_one"))
            }
            // نفاد Gemini سجّل وقته مع بدء التهدئة.
            assertEquals(
                noon, store.geminiQuotaState(noon).lastQuotaMs
            )
        }

    @Test
    fun `no ready provider in cooldown is not blamed on keys`() =
        runBlocking {
            val store = newStore()
            store.saveKey("groq", "gsk_one1234567")
            store.recordFailure(
                "groq", ProviderErrorKind.QUOTA, "نفدت", noon
            )
            val client = FakeClient { replyOf(it) }
            val router = ProviderRouter(store, client) { noon + 1_000L }
            try {
                router.tryProviders("نظام", "سؤال", "سبب")
                fail("كان يجب أن يرمي")
            } catch (e: IllegalStateException) {
                val message = e.message.orEmpty()
                assertTrue(message.contains("لا مزوّد احتياطي جاهز"))
                assertTrue(message.contains("تهدئة نفاد حصة"))
                assertTrue(message.contains("حتى"))
            }
            assertTrue(client.calledIds.isEmpty())
        }

    @Test
    fun `no paid limit text is explicit`() {
        assertTrue(
            FreeProviders.NO_PAID_LIMIT_AR
                .contains("لا حد مدفوع هنا")
        )
        assertTrue(
            FreeProviders.NO_PAID_LIMIT_AR
                .contains("أبدّل للتالي تلقائيًا")
        )
    }
}
