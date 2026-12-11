package com.example.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 1.0.62 — قفل اختياري للتطبيق: افتراضيًا مطفأ، أول فتح
 * يُقفل، عودة سريعة لا تُقفل، عودة بعد المهلة تُقفل،
 * إصدار قديم لا يُقفل أبدًا، ورسائل خطأ عربية لكل حالة.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppLockPolicyTest {

    private lateinit var context: Context
    private val now = 1_800_000_000_000L
    private val grace = AppLockPolicy.GRACE_MS

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(AppLockStore.PREFS, Context.MODE_PRIVATE)
            .edit().clear().commit()
        AppLockSession.resetForTest()
    }

    @After
    fun tearDown() {
        AppLockSession.resetForTest()
    }

    @Test
    fun `الافتراضي مطفأ والتبديل يُحفظ`() {
        val store = AppLockStore(context)
        assertFalse("القفل يجب أن يكون مطفأً افتراضيًا", store.isEnabled())
        store.setEnabled(true)
        assertTrue(AppLockStore(context).isEnabled())
        store.setEnabled(false)
        assertFalse(AppLockStore(context).isEnabled())
    }

    @Test
    fun `مطفأ لا يُقفل أبدًا`() {
        assertFalse(
            AppLockPolicy.requiresUnlock(
                enabled = false, sdkInt = 34,
                unlockedInThisProcess = false,
                backgroundedAtMs = null, nowMs = now
            )
        )
        assertFalse(
            AppLockPolicy.requiresUnlock(
                enabled = false, sdkInt = 34,
                unlockedInThisProcess = true,
                backgroundedAtMs = now - grace * 10, nowMs = now
            )
        )
    }

    @Test
    fun `أول فتح يُقفل وعودة سريعة لا تُقفل وبعد المهلة تُقفل`() {
        // أول فتح في العملية (لم يُفتح بعد).
        assertTrue(
            AppLockPolicy.requiresUnlock(
                enabled = true, sdkInt = 34,
                unlockedInThisProcess = false,
                backgroundedAtMs = null, nowMs = now
            )
        )
        // مفتوح ولم يغادر الواجهة.
        assertFalse(
            AppLockPolicy.requiresUnlock(
                enabled = true, sdkInt = 34,
                unlockedInThisProcess = true,
                backgroundedAtMs = null, nowMs = now
            )
        )
        // عودة أسرع من المهلة.
        assertFalse(
            AppLockPolicy.requiresUnlock(
                enabled = true, sdkInt = 34,
                unlockedInThisProcess = true,
                backgroundedAtMs = now - grace + 1, nowMs = now
            )
        )
        // عودة عند المهلة بالضبط وبعدها.
        assertTrue(
            AppLockPolicy.requiresUnlock(
                enabled = true, sdkInt = 34,
                unlockedInThisProcess = true,
                backgroundedAtMs = now - grace, nowMs = now
            )
        )
        assertTrue(
            AppLockPolicy.requiresUnlock(
                enabled = true, sdkInt = 34,
                unlockedInThisProcess = true,
                backgroundedAtMs = now - grace - 1, nowMs = now
            )
        )
    }

    @Test
    fun `إصدار قديم لا يُقفل والإتاحة صادقة`() {
        for (sdk in listOf(24, 25, 26, 27, 28)) {
            assertFalse(
                AppLockPolicy.requiresUnlock(
                    enabled = true, sdkInt = sdk,
                    unlockedInThisProcess = false,
                    backgroundedAtMs = null, nowMs = now
                )
            )
            assertEquals(
                AppLockAvailability.API_TOO_OLD,
                AppLockPolicy.availability(sdk, deviceSecure = true)
            )
        }
        assertEquals(
            AppLockAvailability.NO_DEVICE_CREDENTIAL,
            AppLockPolicy.availability(34, deviceSecure = false)
        )
        assertEquals(
            AppLockAvailability.AVAILABLE,
            AppLockPolicy.availability(29, deviceSecure = true)
        )
        assertEquals(
            AppLockAvailability.AVAILABLE,
            AppLockPolicy.availability(34, deviceSecure = true)
        )
    }

    @Test
    fun `حالة الجلسة تفتح وتغيب وتموت مع العملية`() {
        // عملية جديدة: لم يُفتح بعد.
        assertTrue(
            AppLockPolicy.requiresUnlock(
                enabled = true, sdkInt = 34,
                unlockedInThisProcess =
                    AppLockSession.unlockedAtMs != null,
                backgroundedAtMs = AppLockSession.backgroundedAtMs,
                nowMs = now
            )
        )
        AppLockSession.markUnlocked(now)
        assertFalse(
            AppLockPolicy.requiresUnlock(
                enabled = true, sdkInt = 34,
                unlockedInThisProcess =
                    AppLockSession.unlockedAtMs != null,
                backgroundedAtMs = AppLockSession.backgroundedAtMs,
                nowMs = now + grace * 5
            )
        )
        AppLockSession.markBackgrounded(now)
        assertFalse(
            AppLockPolicy.requiresUnlock(
                enabled = true, sdkInt = 34,
                unlockedInThisProcess =
                    AppLockSession.unlockedAtMs != null,
                backgroundedAtMs = AppLockSession.backgroundedAtMs,
                nowMs = now + grace - 1
            )
        )
        assertTrue(
            AppLockPolicy.requiresUnlock(
                enabled = true, sdkInt = 34,
                unlockedInThisProcess =
                    AppLockSession.unlockedAtMs != null,
                backgroundedAtMs = AppLockSession.backgroundedAtMs,
                nowMs = now + grace
            )
        )
        // فتح جديد يمسح وقت الغياب.
        AppLockSession.markUnlocked(now + grace)
        assertEquals(null, AppLockSession.backgroundedAtMs)
    }

    @Test
    fun `رسائل الخطأ عربية والإلغاء معروف`() {
        assertTrue(AppLockPolicy.isUserCancel(AppLockPolicy.ERROR_CANCELED))
        assertTrue(
            AppLockPolicy.isUserCancel(AppLockPolicy.ERROR_USER_CANCELED)
        )
        assertTrue(
            AppLockPolicy.isUserCancel(AppLockPolicy.ERROR_NEGATIVE_BUTTON)
        )
        assertFalse(AppLockPolicy.isUserCancel(AppLockPolicy.ERROR_LOCKOUT))
        assertTrue(
            AppLockPolicy.errorMessageAr(AppLockPolicy.ERROR_USER_CANCELED)
                .contains("أُلغي الفتح")
        )
        assertTrue(
            AppLockPolicy.errorMessageAr(AppLockPolicy.ERROR_LOCKOUT)
                .contains("رمز جهازك")
        )
        assertTrue(
            AppLockPolicy.errorMessageAr(
                AppLockPolicy.ERROR_NO_DEVICE_CREDENTIAL
            ).contains("قفل شاشة")
        )
        // كود مجهول: رسالة عامة بخطوة تالية، لا فراغ ولا ادعاء.
        val unknown = AppLockPolicy.errorMessageAr(999)
        assertTrue(unknown.contains("تعذّر التحقق"))
        assertTrue(unknown.contains("«فتح»"))
    }
}
