package com.example.executor

import androidx.core.net.toUri

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.example.service.PhoneAgentAccessibilityService
import kotlinx.coroutines.delay

/**
 * سائق Play Store (v1.0.23) — يقود واجهة المتجر عبر خدمة إمكانية الوصول.
 *
 * يستخدم فقط ما هو مثبَت أصلاً في التطبيق:
 * - فتح الروابط العميقة market:// (نية VIEW عادية — بلا إذن جديد).
 * - النقر بالنص مع التطبيع العربي (findAndClickByText) وقوائم التسميات
 *   المرشحة (نمط BugReportDriver).
 * - قراءة الشاشة (captureCurrentScreen / captureDetailedScreenForGame).
 * - معرفة التطبيق في المقدمة (getActivePackageName).
 *
 * ما لا يفعله أبداً:
 * - لا تثبيت صامت (مستحيل — بحث §3.1) ولا تجاوز Play Protect ولا نقر
 *   «شراء» (الحارس في الخدمة يوقف النقر في الشاشات الحساسة أصلاً).
 * - لا يعتمد على بث ACTION_PACKAGE_ADDED (بحث §3.3: وصوله غير مؤكد) —
 *   الاكتمال باستطلاع PackageManager + نصوص صفحة التفاصيل.
 * - لا ينقر «أول نتيجة بحث» أبداً — النتائج تُعرض على علي ليختار.
 */
class PlayStoreDriver(
    private val context: Context
) {
    /** نتيجة محاولة نقر زر «تثبيت» عبر الوكيل. */
    enum class InstallTapResult {
        /** نقر الوكيل الزر (مسار Q1 — مفتاحه متوقف افتراضياً). */
        TAPPED_BY_AGENT,
        /** مفتاح Q1 متوقف: الوكيل لا ينقر — علي يضغط بيده. */
        DISABLED_BY_FLAG,
        /** لم يُعثر على زر «تثبيت» على الصفحة (تسمية مختلفة؟ تطبيق مدفوع؟). */
        NOT_FOUND,
        /** الخدمة رفضت النقر لوجود حقل حساس على الشاشة. */
        SENSITIVE_BLOCKED,
        /** v1.0.29 (Q4a): الصفحة/التطبيق أمامنا ليس التطبيق الموافَق
         * عليه — موافقة على X لا تأذن بتثبيت Y. رفض قبل أي نقر. */
        NOT_APPROVED_FOR_THIS_APP
    }

    /** نتيجة انتظار اكتمال التثبيت. */
    sealed interface InstallWaitOutcome {
        /** اكتمل التثبيت وتحقّق منه (استطلاع الحزمة و/أو زر «فتح»). */
        data object Installed : InstallWaitOutcome

        /** انتهت المهلة (10 دقائق) دون اكتمال. */
        data object TimedOut : InstallWaitOutcome

        /** توقف بقاعدة صادقة (دفع / حماية / دخول / تحقق / إذن / حساسة). */
        data class Stopped(val rule: StopRule, val detailAr: String = "") : InstallWaitOutcome
    }

    /** هل التطبيق مثبّت أصلاً؟ (PackageManager — المصدر الموثوق الوحيد). */
    fun isInstalled(packageName: String): Boolean {
        if (packageName.isBlank()) return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
            true
        }.getOrDefault(false)
    }

    /** يفتح صفحة تفاصيل تطبيق في المتجر. يعيد false إن تعذّر فتح الرابط. */
    fun openDetailsPage(packageName: String): Boolean {
        if (!isValidPackageName(packageName)) return false
        val intent = Intent(Intent.ACTION_VIEW, PlayStoreLabels.detailsUri(packageName).toUri()).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    /** يفتح بحث المتجر باسم التطبيق. يعيد false إن تعذّر فتح الرابط. */
    fun openSearch(query: String): Boolean {
        if (query.isBlank()) return false
        val intent = Intent(Intent.ACTION_VIEW, PlayStoreLabels.searchUri(query).toUri()).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    /**
     * يقرأ أول نتائج بحث المتجر من الشاشة الحالية (أسماء فقط، حتى 3).
     * يُستدعى بعد فتح البحث وانتظار تحميل النتائج — لا ينقر أي نتيجة.
     */
    suspend fun readSearchResults(service: PhoneAgentAccessibilityService): List<String> {
        delay(3000L)
        val snapshot = runCatching { service.captureCurrentScreen() }.getOrNull() ?: return emptyList()
        val texts = snapshot.visibleTexts + snapshot.clickableLabels
        return extractTopSearchResults(texts, limit = 3)
    }

    /**
     * ينتظر ظهور صفحة التفاصيل (المقدمة = المتجر) حتى المهلة.
     * يعيد أيضاً أول شرط توقف يظهر على الشاشة أثناء الانتظار.
     */
    suspend fun waitForStorePage(
        service: PhoneAgentAccessibilityService,
        timeoutMs: Long = GenericTaskConfig.STORE_PAGE_TIMEOUT_MS
    ): StopRule? {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val foreground = runCatching { service.getActivePackageName() }.getOrDefault("")
            if (foreground == GenericTaskConfig.PLAY_STORE_PACKAGE) return null
            val texts = runCatching { service.captureCurrentScreen()?.visibleTexts.orEmpty() }.getOrDefault(emptyList())
            detectStopConditionFromTexts(texts)?.let { return it }
            delay(1000L)
        }
        return StopRule.STEP_TIMEOUT
    }

    /**
     * محاولة نقر زر «تثبيت» عبر الوكيل — المسار المشروط بقرار علي (Q1).
     *
     * الافتراضي (المفتاح false): لا نقر إطلاقاً — يعيد DISABLED_BY_FLAG
     * فوراً دون لمس الشاشة، فينتقل المنسّق إلى انتظار ضغطة علي بيده.
     * عند تفعيل المفتاح بقرار صريح من علي فقط: يُنقر الزر بقوائم التسميات
     * المرشحة، مع رفض النقر إن وُجد حقل حساس على الشاشة.
     *
     * v1.0.29 (Q4a — علي 2026-12-04): المفتاح مفعّل، لكن النقر مشروط
     * ببوابة `isInstallTapAllowedFor`: التطبيق الموافَق عليه (`approved`)
     * هو وحده ما يُنقر — فإن كانت الصفحة أمامنا لتطبيق آخر (أو كان
     * التطبيق المطلوب غير الموافَق عليه) عاد NOT_APPROVED_FOR_THIS_APP
     * دون أي نقر. `installing` هو التطبيق المطلوب في هذه المهمة؛
     * افتراضياً هو التطبيق الموافَق عليه نفسه.
     */
    suspend fun clickInstallIfAllowed(
        service: PhoneAgentAccessibilityService,
        approved: InstallTarget,
        installing: InstallTarget = approved
    ): InstallTapResult {
        if (!GenericTaskConfig.AGENTIC_INSTALL_TAP_ENABLED) {
            return InstallTapResult.DISABLED_BY_FLAG
        }
        val snapshot = runCatching { service.captureCurrentScreen() }.getOrNull()
        if (snapshot?.hasSensitiveSecurityField == true) {
            return InstallTapResult.SENSITIVE_BLOCKED
        }
        val texts = snapshot?.visibleTexts.orEmpty()
        if (!isInstallTapAllowedFor(approved, installing, texts)) {
            return InstallTapResult.NOT_APPROVED_FOR_THIS_APP
        }
        // تطبيق مدفوع؟ لا ننقر «شراء» أبداً — حتى مع تفعيل المفتاح.
        if (screenContainsAny(texts, PlayStoreLabels.PAYMENT_TEXTS)) {
            return InstallTapResult.SENSITIVE_BLOCKED
        }
        val clicked = clickFirstMatch(service, PlayStoreLabels.INSTALL_LABELS, maxScrolls = 2)
        return if (clicked) InstallTapResult.TAPPED_BY_AGENT else InstallTapResult.NOT_FOUND
    }

    /**
     * يراقب اكتمال التثبيت حتى المهلة (10 دقائق):
     * - إن عُرفت الحزمة: استطلاع PackageManager كل ثانيتين (الطريق الموثوق).
     * - دائماً: قراءة صفحة التفاصيل — ظهور «فتح» / «مثبّت» دليل اكتمال من
     *   الشاشة (يفيد حين تكون الحزمة غير معروفة — «ثبّت هذا التطبيق»).
     * - في كل جولة: فحص شروط التوقف (دفع / حماية / دخول / تحقق) وإيقاف
     *   فوري بأول قاعدة تظهر.
     * - التقدّم يُبلَّغ عبر onProgress بنص عربي قصير (عند تغيّر الحالة فقط
     *   لا كل جولة — حتى لا تُغرق المحادثة).
     */
    suspend fun waitForInstallCompletion(
        service: PhoneAgentAccessibilityService,
        packageName: String?,
        onProgress: ((String) -> Unit)? = null
    ): InstallWaitOutcome {
        val deadlineMs = System.currentTimeMillis() + GenericTaskConfig.INSTALL_TIMEOUT_MS
        var lastReportedState = ""
        while (System.currentTimeMillis() < deadlineMs) {
            // 1. اكتمال عبر PackageManager (عند معرفة الحزمة).
            if (!packageName.isNullOrBlank() && isInstalled(packageName)) {
                return InstallWaitOutcome.Installed
            }
            // 2. قراءة الشاشة: شروط توقف أولاً، ثم دلائل الاكتمال، ثم التقدم.
            val snapshot = runCatching { service.captureCurrentScreen() }.getOrNull()
            val texts = snapshot?.visibleTexts.orEmpty() + (snapshot?.clickableLabels.orEmpty())
            detectStopConditionFromTexts(texts)?.let { rule ->
                val detail = if (rule == StopRule.PLAY_PROTECT) {
                    texts.firstOrNull { t ->
                        PlayStoreLabels.PLAY_PROTECT_TEXTS.any { p -> t.contains(p, ignoreCase = true) }
                    }.orEmpty()
                } else ""
                return InstallWaitOutcome.Stopped(rule, detail)
            }
            if (snapshot?.hasSensitiveSecurityField == true) {
                return InstallWaitOutcome.Stopped(StopRule.SENSITIVE_SCREEN)
            }
            // زر «فتح» على صفحة التفاصيل = التطبيق مثبّت — بشرط غياب زر
            // «تثبيت» نفسه (وإلا فالصفحة ما زالت قبل التثبيت، وكلمة «فتح»
            // قد تكون من وصف التطبيق أو اسم المتجر). إن عُرفت الحزمة
            // يُؤكَّد عبر PackageManager قبل إعلان النجاح.
            // FIX ROUND 1 (D9/D10): الكشف عبر looksInstalledOnStorePage
            // (مطابقة دقيقة لكل تسمية) بدل التعبير الجزئي القديم — التعبير
            // القديم كان يطابق «تثبيت» داخل «إلغاء التثبيت» و«Play» داخل
            // «Google Play» فيخطئ في الاتجاهين معاً.
            if (looksInstalledOnStorePage(texts)) {
                // زر «فتح» على صفحة التفاصيل = التطبيق مثبّت. إن عُرفت الحزمة
                // يُؤكَّد عبر PackageManager قبل إعلان النجاح.
                if (packageName.isNullOrBlank() || isInstalled(packageName)) {
                    return InstallWaitOutcome.Installed
                }
            }
            val stateAr = when {
                screenContainsAny(texts, PlayStoreLabels.DOWNLOADING_TEXTS) -> "جارٍ تنزيل التطبيق وتثبيته…"
                screenContainsExactLabel(texts, PlayStoreLabels.INSTALL_LABELS) -> "بانتظار ضغطتك على «تثبيت» في المتجر…"
                else -> "بانتظار اكتمال التثبيت…"
            }
            if (stateAr != lastReportedState) {
                lastReportedState = stateAr
                onProgress?.invoke(stateAr)
            }
            delay(GenericTaskConfig.INSTALL_POLL_MS)
        }
        return InstallWaitOutcome.TimedOut
    }

    /** يفتح تطبيقاً مثبّتاً عبر نية إطلاقه (زر «افتح» بعد التثبيت). */
    fun openInstalledApp(packageName: String): Boolean {
        if (!isValidPackageName(packageName)) return false
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: return false
        return runCatching { context.startActivity(launchIntent) }.isSuccess
    }
}
