package com.example.diagnostics

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import com.example.permissions.AgentPermissionType
import com.example.permissions.PermissionHelper
import com.example.security.AppLockStore

/**
 * «موثوقية الخلفية» (1.0.63): أكبر سبب عملي لموت وكلاء الهاتف هو
 * قيود البطارية والخلفية — النظام يقتل العملية أو يجمّدها فتتوقف
 * مهمة جارية أو تذكير مجدول بلا صوت. هذه قائمة فحص بحالات مقاسة
 * فعليًا من النظام لا ادعاءات: إعفاء تحسين البطارية، خدمة إمكانية
 * الوصول، الإشعارات، الظهور فوق التطبيقات، المنبهات الدقيقة إن
 * انطبقت على إصدار الجهاز، وقفل التطبيق إن فُعّل (لا يتعارض مع
 * عمل الخلفية). المنطق النقي هنا ([BackgroundReliability]) منفصل
 * عن الفحص الفعلي ([BackgroundReliabilityProbe]) ليُختبر وحده.
 *
 * حدود صادقة: التشغيل التلقائي الذي يقيّده بعض المصنّعين لا يمكن
 * كشفه تلقائيًا من داخل التطبيق — الشاشة ترشد إليه نصًا فقط ولا
 * تدّعي كشفًا غير موجود. الفحص عند الدخول وعند العودة من
 * الإعدادات؛ لا طلبات أذونات مفاجئة عند الفتح.
 */
enum class ReliabilityItemId {
    BATTERY,
    ACCESSIBILITY,
    NOTIFICATIONS,
    OVERLAY,
    EXACT_ALARMS,
    APP_LOCK
}

enum class ReliabilityStatus {
    READY,
    NEEDS_ACTION,
    NOT_APPLICABLE
}

/** مدخلات مقاسة فعليًا من النظام (انظر [BackgroundReliabilityProbe]). */
data class ReliabilityInput(
    val sdkInt: Int,
    val batteryExempt: Boolean,
    val accessibilityEnabled: Boolean,
    val notificationsEnabled: Boolean,
    val overlayGranted: Boolean,
    val exactAlarmsGranted: Boolean,
    val appLockEnabled: Boolean
)

data class ReliabilityCheck(
    val id: ReliabilityItemId,
    val status: ReliabilityStatus,
    /** بند حرج: نقصه قد يوقف مهام الخلفية فعلًا. */
    val critical: Boolean
)

data class ReliabilitySummary(
    val ready: Int,
    /** البنود المنطبقة فقط — «لا ينطبق» لا يُحسب ضد علي. */
    val applicable: Int,
    val criticalMissing: List<ReliabilityItemId>
) {
    val allReady: Boolean get() = applicable > 0 && ready == applicable
}

object BackgroundReliability {

    /** المنبهات الدقيقة مقيدة بإذن خاص من أندرويد 12 (API 31). */
    const val EXACT_ALARMS_MIN_SDK = 31

    fun evaluate(input: ReliabilityInput): List<ReliabilityCheck> = listOf(
        ReliabilityCheck(
            id = ReliabilityItemId.BATTERY,
            status = if (input.batteryExempt) {
                ReliabilityStatus.READY
            } else {
                ReliabilityStatus.NEEDS_ACTION
            },
            critical = true
        ),
        ReliabilityCheck(
            id = ReliabilityItemId.ACCESSIBILITY,
            status = if (input.accessibilityEnabled) {
                ReliabilityStatus.READY
            } else {
                ReliabilityStatus.NEEDS_ACTION
            },
            critical = true
        ),
        ReliabilityCheck(
            id = ReliabilityItemId.NOTIFICATIONS,
            status = if (input.notificationsEnabled) {
                ReliabilityStatus.READY
            } else {
                ReliabilityStatus.NEEDS_ACTION
            },
            critical = false
        ),
        ReliabilityCheck(
            id = ReliabilityItemId.OVERLAY,
            status = if (input.overlayGranted) {
                ReliabilityStatus.READY
            } else {
                ReliabilityStatus.NEEDS_ACTION
            },
            critical = false
        ),
        ReliabilityCheck(
            id = ReliabilityItemId.EXACT_ALARMS,
            status = when {
                input.sdkInt < EXACT_ALARMS_MIN_SDK ->
                    ReliabilityStatus.NOT_APPLICABLE
                input.exactAlarmsGranted -> ReliabilityStatus.READY
                else -> ReliabilityStatus.NEEDS_ACTION
            },
            critical = false
        ),
        ReliabilityCheck(
            id = ReliabilityItemId.APP_LOCK,
            // القفل اختياري: مطفأً لا يُحسب نقصًا، ومفعّلًا لا
            // يتعارض مع عمل الخلفية (يحمي الواجهة فقط).
            status = if (input.appLockEnabled) {
                ReliabilityStatus.READY
            } else {
                ReliabilityStatus.NOT_APPLICABLE
            },
            critical = false
        )
    )

    fun summarize(checks: List<ReliabilityCheck>): ReliabilitySummary =
        ReliabilitySummary(
            ready = checks.count { it.status == ReliabilityStatus.READY },
            applicable = checks.count {
                it.status != ReliabilityStatus.NOT_APPLICABLE
            },
            criticalMissing = checks
                .filter {
                    it.critical &&
                        it.status == ReliabilityStatus.NEEDS_ACTION
                }
                .map { it.id }
        )

    /** «٤ من ٥ جاهز» بأرقام حقيقية من الفحص. */
    fun summaryLineAr(summary: ReliabilitySummary): String =
        "${toArabicDigits(summary.ready)} من " +
            "${toArabicDigits(summary.applicable)} جاهز"

    /**
     * تحذير صريح إن نقص بند حرج، وإلا null. يسمّي البنود الناقصة
     * بعينها — لا تحذير عامًا بلا سبب.
     */
    fun criticalWarningAr(summary: ReliabilitySummary): String? {
        if (summary.criticalMissing.isEmpty()) return null
        val names = summary.criticalMissing.joinToString(" و") { id ->
            when (id) {
                ReliabilityItemId.BATTERY -> "إعفاء تحسين البطارية"
                ReliabilityItemId.ACCESSIBILITY -> "خدمة إمكانية الوصول"
                else -> "بند حرج"
            }
        }
        return "تنبيه: $names غير جاهز — مهام الخلفية قد " +
            "تتوقف أو تُقتل من النظام حتى يُصلح."
    }

    fun toArabicDigits(value: Int): String =
        value.toString().map { c ->
            if (c in '0'..'9') '٠' + (c - '0') else c
        }.joinToString("")
}

/**
 * الفحص الفعلي من النظام وفتح صفحات الإعدادات الصحيحة. كل زر
 * يفتح صفحة النظام الرسمية مباشرة مع بديل آمن عند غيابها
 * (صفحة تفاصيل التطبيق أخيرًا) — لا طلب إذن مفاجئ من هنا.
 */
object BackgroundReliabilityProbe {

    fun probe(context: Context): ReliabilityInput {
        val power = context.getSystemService(Context.POWER_SERVICE)
            as? PowerManager
        val alarm = context.getSystemService(Context.ALARM_SERVICE)
            as? AlarmManager
        return ReliabilityInput(
            sdkInt = Build.VERSION.SDK_INT,
            batteryExempt = power?.isIgnoringBatteryOptimizations(
                context.packageName
            ) ?: false,
            accessibilityEnabled =
                PermissionHelper.isAccessibilityEnabled(context),
            notificationsEnabled = NotificationManagerCompat
                .from(context)
                .areNotificationsEnabled(),
            overlayGranted =
                PermissionHelper.isOverlayPermissionGranted(context),
            exactAlarmsGranted =
                if (Build.VERSION.SDK_INT >=
                    BackgroundReliability.EXACT_ALARMS_MIN_SDK
                ) {
                    alarm?.canScheduleExactAlarms() ?: false
                } else {
                    true
                },
            appLockEnabled = AppLockStore(context).isEnabled()
        )
    }

    /**
     * يفتح صفحة إعدادات النظام للبند. قفل التطبيق إعداد داخلي
     * (في «حول») لا صفحة نظام له — يرجع false وتتولى الواجهة
     * التنقل. بقية البنود تعيد استعمال مسارات [PermissionHelper]
     * المجرّبة، والبطارية حوار النظام المباشر لهذا التطبيق.
     */
    fun openSettings(context: Context, id: ReliabilityItemId): Boolean =
        when (id) {
            ReliabilityItemId.BATTERY -> openBatterySettings(context)
            ReliabilityItemId.ACCESSIBILITY ->
                PermissionHelper.openPermissionSettings(
                    context, AgentPermissionType.ACCESSIBILITY
                )
            ReliabilityItemId.NOTIFICATIONS ->
                PermissionHelper.openPermissionSettings(
                    context, AgentPermissionType.NOTIFICATIONS
                )
            ReliabilityItemId.OVERLAY ->
                PermissionHelper.openPermissionSettings(
                    context, AgentPermissionType.OVERLAY
                )
            ReliabilityItemId.EXACT_ALARMS ->
                PermissionHelper.openPermissionSettings(
                    context, AgentPermissionType.EXACT_ALARMS
                )
            ReliabilityItemId.APP_LOCK -> false
        }

    fun openAppDetails(context: Context): Boolean = try {
        context.startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                "package:${context.packageName}".toUri()
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        )
        true
    } catch (_: Exception) {
        false
    }

    // BatteryLife: تحذير سياسة متجر Play؛ التوزيع عبر GitHub
    // والوكيل يحتاج العمل في الخلفية فعلًا (انظر تعليق البيان).
    @SuppressLint("BatteryLife")
    private fun openBatterySettings(context: Context): Boolean {
        val pkgUri = "package:${context.packageName}".toUri()
        // الحوار المباشر لهذا التطبيق أولًا (يتطلب إذن
        // REQUEST_IGNORE_BATTERY_OPTIMIZATIONS المعلن في البيان)،
        // ثم قائمة إعفاءات البطارية العامة، ثم تفاصيل التطبيق.
        val candidates = listOf(
            Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                pkgUri
            ),
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        )
        for (intent in candidates) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                    return true
                }
            } catch (_: Exception) {
                // جرّب البديل التالي
            }
        }
        return openAppDetails(context)
    }
}
