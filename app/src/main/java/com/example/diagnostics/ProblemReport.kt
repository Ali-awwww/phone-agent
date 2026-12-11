package com.example.diagnostics

import com.example.data.ai.ModelCallPurpose
import com.example.data.ai.UsagePeriodSummary
import com.example.security.SensitiveDataScrubber

/**
 * تقرير مشكلة احترافي (1.0.58): نص عربي واحد يجمع ما يلزم
 * لتشخيص عطل دون تسريب — نسخة التطبيق، أندرويد والجهاز (طراز
 * فقط)، الثيم الحالي، حالة الأذونات الأساسية (ممنوح/غير
 * ممنوح فقط)، آخر قياس إقلاع، ملخص استهلاك آخر ٧ أيام بأرقام
 * حقيقية، وآخر أعطال منقّاة، ووصف اختياري من علي.
 *
 * حدود صارمة بالبناء لا بالوعد: لا مفاتيح ولا رموز ولا نصوص
 * شاشات ولا حقائق ذاكرة في بنية البيانات أصلًا، وكل نص حر
 * (الوصف، الطراز، الثيم، الأعطال) يمر بمنقّي الأسرار نفسه
 * المستعمل في سجل الأعطال قبل خروجه. المعاينة في الواجهة
 * تعرض النص نفسه الذي سيُشارك حرفيًا.
 * منطق نقي بلا Android — قابل للاختبار مباشرة.
 */
data class EssentialPermissionState(
    val nameAr: String,
    val granted: Boolean
)

data class ProblemReportData(
    val versionName: String,
    val versionCode: Int,
    val androidRelease: String,
    val sdkInt: Int,
    /** طراز الجهاز فقط (Build.MODEL) — لا معرّفات جهاز. */
    val deviceModel: String,
    val themeNameAr: String,
    val essentialPermissions: List<EssentialPermissionState>,
    val startupSamplesMs: List<Long>,
    /** ملخص آخر ٧ أيام، أو null إن تعذّرت قراءته. */
    val usage7Days: UsagePeriodSummary?,
    val crashes: List<CrashRecord>,
    val userDescription: String
)

object ProblemReport {

    fun build(data: ProblemReportData, formatTime: (Long) -> String): String {
        val sb = StringBuilder()
        sb.appendLine("تقرير مشكلة — وكيل الهاتف")
        sb.appendLine(
            "الإصدار: ${data.versionName} (بناء ${data.versionCode})"
        )
        sb.appendLine(
            "أندرويد: ${SensitiveDataScrubber.scrub(data.androidRelease)} " +
                "(API ${data.sdkInt}) • الجهاز: " +
                SensitiveDataScrubber.scrub(data.deviceModel)
                    .ifBlank { "غير معروف" }
        )
        sb.appendLine(
            "الثيم الحالي: " +
                SensitiveDataScrubber.scrub(data.themeNameAr)
                    .ifBlank { "غير معروف" }
        )

        sb.appendLine()
        sb.appendLine("وصف المشكلة (من المستخدم):")
        val description = SensitiveDataScrubber.scrub(data.userDescription)
        sb.appendLine(description.ifBlank { "بلا وصف." })

        sb.appendLine()
        sb.appendLine("الأذونات الأساسية:")
        if (data.essentialPermissions.isEmpty()) {
            sb.appendLine("- غير متاحة.")
        } else {
            data.essentialPermissions.forEach { permission ->
                sb.appendLine(
                    "- ${SensitiveDataScrubber.scrub(permission.nameAr)}: " +
                        if (permission.granted) "ممنوح" else "غير ممنوح"
                )
            }
        }

        sb.appendLine()
        sb.appendLine("الإقلاع: ${StartupMetrics.summaryAr(data.startupSamplesMs)}")

        sb.appendLine()
        sb.appendLine("استهلاك النموذج آخر ٧ أيام:")
        sb.appendLine(usageLineAr(data.usage7Days))

        sb.appendLine()
        if (data.crashes.isEmpty()) {
            sb.appendLine("الأعطال المسجلة: لا أعطال مسجلة على هذا الجهاز.")
        } else {
            sb.appendLine(
                "آخر الأعطال المسجلة (${data.crashes.size}، منقّاة من الأسرار):"
            )
            data.crashes.forEach { record ->
                sb.appendLine()
                sb.appendLine(formatTime(record.atMs))
                sb.appendLine(SensitiveDataScrubber.scrub(record.summary))
                sb.appendLine(SensitiveDataScrubber.scrub(record.stack))
            }
        }

        sb.appendLine()
        sb.append(
            "ملاحظة: هذا التقرير لا يحمل مفاتيح ولا رموزًا ولا " +
                "نصوص شاشات ولا حقائق ذاكرة — أرقام وحالات فقط، " +
                "والوصف والأعطال منقّاة من الأسرار."
        )
        return sb.toString().trimEnd()
    }

    private fun usageLineAr(usage: UsagePeriodSummary?): String {
        if (usage == null) return "تعذّرت قراءة ملخص الاستهلاك."
        if (usage.calls == 0) {
            return "لا نداءات نموذج مسجلة في آخر ٧ أيام " +
                "(التجميع الدائم يبدأ من إصدار 1.0.56)."
        }
        val byPurpose = ModelCallPurpose.entries.joinToString("، ") { purpose ->
            "${purpose.labelAr} ${usage.callsByPurpose[purpose] ?: 0}"
        }
        val tokens = if (usage.callsWithTokens > 0) {
            "التوكنات المُبلَّغة من الخادم: ${usage.totalTokens} " +
                "(من ${usage.callsWithTokens} من ${usage.calls} نداءات)"
        } else {
            "التوكنات غير مُقاسة بعد (لم يبلّغها الخادم)"
        }
        return "النداءات: ${usage.calls} ($byPurpose)، " +
            "تحويل احتياطي: ${usage.fallbackCalls}. $tokens."
    }
}
