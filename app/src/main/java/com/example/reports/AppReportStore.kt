package com.example.reports

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.example.data.local.AppReportDao
import com.example.data.local.AppReportEntity
import com.example.organizer.AppNameMatcher
import com.example.organizer.InstalledAppInfo
import com.example.service.PhoneAgentAccessibilityService
import com.example.service.ScreenStateBridge

/**
 * مخزن تقارير التطبيقات — البند 159، v1.0.29 (Q4b).
 *
 * - المفتاح (packageName, versionCode) عبر PackageManager
 *   (`longVersionCode`/`versionName` — النمط نفسه في PlayStoreDriver).
 * - `getReport`: كسول — تقرير جديد طازج يُعاد كما هو؛ القديم أو
 *   المفقود يُبنى بالزحف عند أول دخول للتطبيق (لا زحف استباقي لكل
 *   التطبيقات المثبتة — بطارية و2G).
 * - `markStale`: عند PACKAGE_REPLACED (في packageChangeReceiver)
 *   وعند تناقض بنيوي أثناء مهمة (§1.3) — التقرير القديم يُحتفظ به
 *   احتياطاً حتى يُبنى الجديد؛ وإعادة الاستكشاف كسولة عند الدخول
 *   التالي (لا عامل خلفية دائم — قرار تصميم موثق في BUILD-1.0.29.md).
 * - نص الموجّه: تقرير + أسماء التطبيق المعروفة (ثنائية اللغة من
 *   AppNameMatcher.aliasesForApp) حتى لا يفشل Gemini حيث ينجح
 *   المطابق المحلي.
 */
class AppReportStore(
    private val context: Context,
    private val dao: AppReportDao
) {
    private val crawler = AppReportCrawler()

    data class AppVersion(val versionCode: Long, val versionName: String)

    fun versionInfo(packageName: String): AppVersion? {
        return runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
            AppVersion(
                // longVersionCode من API 28؛ قبلها versionCode يكفي.
                versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info.longVersionCode
                } else {
                    @Suppress("DEPRECATION") info.versionCode.toLong()
                },
                versionName = info.versionName.orEmpty()
            )
        }.getOrNull()
    }

    /**
     * التقرير المخزَّن فقط (بلا زحف) — لوقت التخطيط: قبل فتح التطبيق
     * لا يمكن الزحف (التطبيق ليس في المقدمة)، فالخطة تستخدم ما هو
     * مخزَّن من دخول سابق أو تعمل بلا تقرير (مسار الاحتياط الحي).
     */
    suspend fun getStoredReport(packageName: String): AppReport? {
        val version = versionInfo(packageName) ?: return null
        val stored = dao.getReport(packageName, version.versionCode) ?: return null
        if (stored.isStale) return null
        return AppReport.fromJson(stored.reportJson)
    }

    /**
     * تقرير التطبيق — طازج من Room إن وجد، وإلا زحف كسول (يتطلب
     * الخدمة والتطبيق في المقدمة). بلا خدمة أو بلا تطبيق أمامنا:
     * يعيد آخر تقرير قديم كاحتياط (معلَّماً) أو null بصراحة.
     */
    suspend fun getReport(
        packageName: String,
        appLabel: String,
        service: PhoneAgentAccessibilityService? = ScreenStateBridge.getService(),
        onProgress: ((String) -> Unit)? = null
    ): AppReport? {
        val version = versionInfo(packageName) ?: return null
        val stored = dao.getReport(packageName, version.versionCode)
        if (stored != null && !stored.isStale) {
            return AppReport.fromJson(stored.reportJson)
        }
        val staleFallback = stored?.let { AppReport.fromJson(it.reportJson)?.copy(isStale = true) }
            ?: dao.getLatestForPackage(packageName)?.let {
                AppReport.fromJson(it.reportJson)?.copy(isStale = true)
            }
        if (service == null) {
            Log.w(TAG, "No accessibility service — returning stale report (if any) for $packageName")
            return staleFallback
        }
        return try {
            val built = crawler.crawl(packageName, version.versionCode, version.versionName, service, onProgress)
            dao.upsert(
                AppReportEntity(
                    packageName = packageName,
                    versionCode = version.versionCode,
                    versionName = version.versionName,
                    reportJson = built.toJson(),
                    builtAtMs = built.builtAtMs,
                    isStale = false,
                    partial = built.partial
                )
            )
            built
        } catch (e: Exception) {
            Log.w(TAG, "Report crawl failed for $packageName — stale fallback", e)
            staleFallback
        }
    }

    /**
     * تقرير قبل الدخول (v1.0.30 — البند 159 تلقائياً): عندما يكون
     * التطبيق المستهدف في المقدمة أصلاً وقت التخطيط، نضمن تقريراً
     * طازجاً قبل أن يخطط Gemini — يزحف إن لم يوجد تقرير طازج
     * (`shouldCrawlBeforeEntry`)، وإلا يعيد المخزَّن. التطبيق ليس
     * في المقدمة → المخزَّن فقط (الزحف مستحيل قبل فتحه)؛ يُبنى
     * التقرير بعد OPEN_APP كما في 1.0.29.
     */
    suspend fun ensureReportBeforeEntry(
        packageName: String,
        appLabel: String,
        foregroundPackage: String?,
        service: PhoneAgentAccessibilityService? = ScreenStateBridge.getService()
    ): AppReport? {
        val stored = getStoredReport(packageName)
        if (!shouldCrawlBeforeEntry(
                foregroundPackage = foregroundPackage,
                targetPackage = packageName,
                hasFreshReport = stored != null,
                hasStaleReport = false
            )
        ) {
            return stored
        }
        return getReport(packageName, appLabel, service)
    }

    /** علّم تقرير الحزمة قديماً (استُبدلت الحزمة أو تناقض بنيوي). */
    suspend fun markStale(packageName: String) {
        runCatching { dao.markStale(packageName) }
    }

    /** نص التقرير + أسماء التطبيق المعروفة — للموجّه. */
    fun reportPromptText(report: AppReport, appLabel: String): String {
        val base = report.toPromptText(appLabel)
        if (base.isBlank()) return ""
        val aliases = AppNameMatcher.aliasesForApp(
            InstalledAppInfo(packageName = report.packageName, label = appLabel)
        )
        return if (aliases.size <= 1) {
            base
        } else {
            base + "\nأسماء يُعرف بها هذا التطبيق (عربي/إنجليزي/تحويل صوتي): ${aliases.joinToString("، ")}"
        }
    }

    companion object {
        private const val TAG = "AppReportStore"
    }
}
