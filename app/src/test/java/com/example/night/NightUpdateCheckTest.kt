package com.example.night

import com.example.update.AppUpdateInfo
import com.example.update.AppUpdateManager
import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * وكيل الهاتف v1.0.22 — اختبارات فحص التحديث الليلي N3 (منطق نقي،
 * kotlinc + JUnit).
 *
 * N3 لا يملك منطق مقارنة خاصاً به: يستدعي AppUpdateManager نفسه
 * المستخدم عند فتح التطبيق. هذان الاختباران يثبتان:
 * 1. أن المقارنة المعاد استخدامها صحيحة — ومنها فخ رقم البناء بعد "+"
 *    (درس Muslim Assistant: 1.3.8+323 > 1.3.7+322).
 * 2. أن تحويل بطاقة المدير إلى نتيجة ليلية صادق (لا بطاقة = لا تحديث،
 *    لا فحص بلا شبكة = checked=false).
 * 3. (جولة إصلاح v1.0.22 — B1): أن المحلّل يقرأ شكل الردّ الحيّ
 *    فعلاً — كائن JSON فيه `apps[]` — لا مصفوفة؛ وأن الحمولة
 *    التالفة فشل لا «لا يوجد تحديث».
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NightUpdateCheckTest {

    // ---- isNewerVersion (من AppUpdateManager — يُعاد استخدامه كما هو) ----

    @Test
    fun `newer remote version is detected`() {
        assertTrue(AppUpdateManager.isNewerVersion("v1.0.23", "1.0.22"))
        assertTrue(AppUpdateManager.isNewerVersion("1.0.23", "1.0.22"))
        assertTrue(AppUpdateManager.isNewerVersion("1.1.0", "1.0.22"))
    }

    @Test
    fun `same version is not an update — the v1-0-14 false card bug stays fixed`() {
        assertFalse(AppUpdateManager.isNewerVersion("v1.0.22", "1.0.22"))
        assertFalse(AppUpdateManager.isNewerVersion("1.0.22", "1.0.22"))
    }

    @Test
    fun `older remote version is not an update`() {
        assertFalse(AppUpdateManager.isNewerVersion("v1.0.21", "1.0.22"))
        assertFalse(AppUpdateManager.isNewerVersion("1.0.9", "1.0.22"))
    }

    @Test
    fun `build number after plus is compared after the version parts`() {
        // فخ Muslim Assistant: الوسم يحمل رقم بناء بعد "+".
        assertTrue(AppUpdateManager.isNewerVersion("1.3.8+323", "1.3.7+322"))
        assertFalse(AppUpdateManager.isNewerVersion("1.3.7+999", "1.3.8+1"))
        assertFalse(AppUpdateManager.isNewerVersion("v1.0.22+5", "1.0.22"))
    }

    @Test
    fun `multi-part versions compare numerically not lexicographically`() {
        assertTrue(AppUpdateManager.isNewerVersion("1.0.10", "1.0.9"))
        assertFalse(AppUpdateManager.isNewerVersion("1.0.9", "1.0.10"))
    }

    // ---- nightUpdateOutcomeFromCard (تحويل بطاقة المدير إلى نتيجة ليلية) ----

    @Test
    fun `card with an update maps to available with its version`() {
        val outcome = nightUpdateOutcomeFromCard(
            AppUpdateInfo(
                latestVersion = "v1.0.23",
                changelogLine = "تحسينات",
                apkUrl = "https://example.invalid/app.apk",
                isUpdateAvailable = true
            )
        )
        assertTrue(outcome.checked)
        assertTrue(outcome.available)
        assertEquals("v1.0.23", outcome.latestVersion)
    }

    @Test
    fun `no card maps to no update available`() {
        val outcome = nightUpdateOutcomeFromCard(null)
        assertTrue(outcome.checked)
        assertFalse(outcome.available)
        assertEquals(null, outcome.latestVersion)
    }

    // ---- nightUpdateOutcome (نجاح/فشل الفحص — F2) ----

    @Test
    fun `successful check with no card is honestly up to date`() {
        val outcome = nightUpdateOutcome(checkSucceeded = true, info = null)
        assertTrue(outcome.checked)
        assertFalse(outcome.available)
        assertFalse(outcome.checkFailed)
    }

    @Test
    fun `failed check is never reported as up to date`() {
        val outcome = nightUpdateOutcome(checkSucceeded = false, info = null)
        assertFalse(outcome.checked)
        assertFalse(outcome.available)
        assertTrue(outcome.checkFailed)
    }

    // ---- parseShowcaseResponse (شكل الردّ الحيّ — B1) ----
    //
    // الحمولة المسجلة qa22-api.json هي نسخة حرفية من الردّ الحيّ
    // لـ /api/latest كما جُلب 2026-12-02 18:07 (كائن فيه apps[]،
    // إدخال وكيل الهاتف فيه tag=v1.0.21). القيم مثبّتة عمداً: إن
    // تغيّر شكل الردّ في المستقبل يجب أن يفشل هذا الاختبار لا أن
    // يصمت الفحص.

    private fun recordedLivePayload(): String {
        val stream = javaClass.getResourceAsStream("/qa22-api.json")
            ?: error("test resource qa22-api.json missing from classpath")
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    @Test
    fun `recorded live object payload parses to the phone-agent entry`() {
        val info = AppUpdateManager.parseShowcaseResponse(recordedLivePayload())
        assertNotNull("the recorded live payload must yield the phone-agent entry", info)
        assertEquals("v1.0.21", info!!.latestVersion)
        assertEquals(
            "https://github.com/Ali-awwww/phone-agent/releases/download/v1.0.21/app-release.apk",
            info.apkUrl
        )
        assertTrue(info.changelogLine.isNotBlank())
        // التسجيلة أقدم من 1.0.22، فليست تحديثاً — لكن المهم أنها
        // قُرئت أصلاً (قبل الإصلاح كان التحليل يرمي هنا).
        assertEquals(
            AppUpdateManager.isNewerVersion("v1.0.21", AppUpdateManager.CURRENT_VERSION),
            info.isUpdateAvailable
        )
    }

    // الوسم مثبّت بعيداً في المستقبل عمداً: يجب أن يبقى أحدث من CURRENT_VERSION في كل إصدار، وإلا فشل هذا الاختبار عند كل رفع نسخة.
    @Test
    fun `object payload with a newer tag reports an update`() {
        val payload = """{"ok":true,"apps":[{"repo":"phone-agent","name":"وكيل الهاتف","tag":"v9.9.9","apkUrl":"https://example.invalid/app.apk","body":"- شيء جديد"}]}"""
        val info = AppUpdateManager.parseShowcaseResponse(payload)
        assertNotNull(info)
        assertEquals("v9.9.9", info!!.latestVersion)
        assertEquals("https://example.invalid/app.apk", info.apkUrl)
        assertTrue(info.isUpdateAvailable)
    }

    @Test
    fun `object payload without the phone-agent entry yields null not a false up to date`() {
        val payload = """{"ok":true,"apps":[{"repo":"sibaq-al-maalumat","tag":"v1.5.13"}]}"""
        assertNull(AppUpdateManager.parseShowcaseResponse(payload))
        assertNull(AppUpdateManager.parseShowcaseResponse("""{"ok":true}"""))
    }

    @Test
    fun `malformed payload throws instead of reporting up to date`() {
        assertThrows(JSONException::class.java) {
            AppUpdateManager.parseShowcaseResponse("not json{{")
        }
        assertThrows(JSONException::class.java) {
            AppUpdateManager.parseShowcaseResponse("")
        }
    }
}
