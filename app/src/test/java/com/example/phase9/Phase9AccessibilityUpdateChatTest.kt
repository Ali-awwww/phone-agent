package com.example.phase9

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.permissions.AgentPermissionType
import com.example.permissions.PermissionHelper
import com.example.service.PhoneAgentAccessibilityService
import com.example.update.AppUpdateInfo
import com.example.update.AppUpdateManager
import com.example.update.ManualUpdateStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase9AccessibilityUpdateChatTest {

    private lateinit var context: Context
    private lateinit var appUpdateManager: AppUpdateManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(AppUpdateManager.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        appUpdateManager = AppUpdateManager(context)
    }

    @Test
    fun testVersionComparison_numericalLogic() {
        // Higher patch
        assertTrue(AppUpdateManager.isNewerVersion("v1.0.12", "1.0.11"))
        assertTrue(AppUpdateManager.isNewerVersion("1.0.12", "1.0.11"))
        assertTrue(AppUpdateManager.isNewerVersion("v1.0.13", "1.0.12"))

        // Higher minor
        assertTrue(AppUpdateManager.isNewerVersion("v1.1.0", "1.0.12"))

        // Higher major
        assertTrue(AppUpdateManager.isNewerVersion("v2.0.0", "1.0.12"))

        // Equal version
        assertFalse(AppUpdateManager.isNewerVersion("v1.0.11", "1.0.11"))
        assertFalse(AppUpdateManager.isNewerVersion("1.0.12", "1.0.12"))
        assertFalse(AppUpdateManager.isNewerVersion("v1.0.12", "1.0.12"))

        // Lower version
        assertFalse(AppUpdateManager.isNewerVersion("v1.0.10", "1.0.11"))
        assertFalse(AppUpdateManager.isNewerVersion("v1.0.9", "1.0.12"))
    }

    @Test
    fun testUpdateTimeoutIs75Seconds() {
        // البند 149 (v1.0.29): المهلة 30 ثانية ← 75 ثانية — الجلب على
        // 2G+VPN عند علي كان يتجاوز 30 ثانية ويفشل.
        assertEquals(75_000, AppUpdateManager.TIMEOUT_MS)
        assertEquals("https://apps-showcase.pages.dev/api/latest", AppUpdateManager.API_URL)
    }

    @Test
    fun testShowcaseResponseParsing_detectsPhoneAgent() {
        val sampleJson = """
            {"ok":true,"apps": [
              {
                "repo": "sibaq-al-maalumat",
                "name": "سباق المعلومات",
                "tag": "v1.5.7",
                "apkUrl": "https://example.com/sibaq.apk",
                "body": "changelog sibaq"
              },
              {
                "repo": "phone-agent",
                "name": "وكيل الهاتف",
                "tag": "v1.0.13",
                "apkUrl": "https://github.com/Ali-awwww/phone-agent/releases/download/v1.0.13/app-release.apk",
                "body": "## وكيل الهاتف v1.0.13\n\n- فحص التحديث داخل التطبيق ورابط إمكانية الوصول بنقرة واحدة.\n- سطر ثان للتفاصيل."
              }
            ]}
        """.trimIndent()
        
        val parsed = AppUpdateManager.parseShowcaseResponse(sampleJson)
        assertNotNull(parsed)
        assertEquals("v1.0.13", parsed?.latestVersion)
        assertEquals("https://github.com/Ali-awwww/phone-agent/releases/download/v1.0.13/app-release.apk", parsed?.apkUrl)
        assertTrue(parsed?.changelogLine?.contains("فحص التحديث داخل التطبيق") == true)
    }

    @Test
    fun testShowcaseResponseParsing_noPhoneAgentReturnsNull() {
        val sampleJson = """
            {"ok":true,"apps": [
              {
                "repo": "other-app",
                "name": "تطبيق آخر",
                "tag": "v1.0.0",
                "apkUrl": "https://example.com/app.apk",
                "body": "nothing"
              }
            ]}
        """.trimIndent()
        
        val parsed = AppUpdateManager.parseShowcaseResponse(sampleJson)
        assertNull(parsed)
    }

    @Test
    fun testExtractFirstChangelogLine() {
        val body = """
            ## وكيل الهاتف v1.0.12
            
            - أداة فحص وإدارة الملفات مع بطاقة التحديث المباشر بنقرة واحدة.
            - سطر إضافي غير مطلوب في العرض المقتضب.
            
            للتثبيت: حمل app-release.apk
            - SHA-256: 123456
        """.trimIndent()
        
        val line = AppUpdateManager.extractFirstChangelogLine(body)
        assertTrue(line.contains("أداة فحص وإدارة الملفات"))
        assertFalse(line.startsWith("-"))
        assertFalse(line.startsWith("#"))
    }

    @Test
    fun testMuteForTodayLogic() {
        assertFalse(appUpdateManager.isMutedForToday())
        appUpdateManager.muteForToday()
        assertTrue(appUpdateManager.isMutedForToday())
        assertTrue(appUpdateManager.isCardDismissedThisSession.value)
        assertNull(appUpdateManager.updateCardInfo.value)
    }

    @Test
    fun testAccessibilityOneClickSettingsDirectIntent() {
        var started = false
        val customContext = object : android.content.ContextWrapper(context) {
            override fun startActivity(intent: android.content.Intent?) {
                started = true
            }
        }
        val launched = PermissionHelper.openAccessibilityServiceSettings(customContext)
        assertTrue(launched)
        assertTrue(started)
    }

    @Test
    fun testPermissionHelperOpenPermissionSettingsCallsAccessibilityDirectly() {
        var started = false
        val customContext = object : android.content.ContextWrapper(context) {
            override fun startActivity(intent: android.content.Intent?) {
                started = true
            }
        }
        val result = PermissionHelper.openPermissionSettings(customContext, AgentPermissionType.ACCESSIBILITY)
        assertTrue(result)
        assertTrue(started)
    }

    @Test
    fun testManualUpdateStatusTransitions() {
        assertEquals(ManualUpdateStatus.Idle, appUpdateManager.manualStatus.value)
        
        val upToDate = ManualUpdateStatus.UpToDate("1.0.12")
        assertEquals("1.0.12", upToDate.currentVersion)
        
        val updateAvailable = ManualUpdateStatus.UpdateAvailable(
            AppUpdateInfo("v1.0.13", "ميزات جديدة", "https://example.com/apk", true)
        )
        assertEquals("v1.0.13", updateAvailable.info.latestVersion)
        assertTrue(updateAvailable.info.isUpdateAvailable)
    }
}
