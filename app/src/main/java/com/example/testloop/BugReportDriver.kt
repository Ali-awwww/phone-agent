package com.example.testloop

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.example.service.PhoneAgentAccessibilityService
import kotlinx.coroutines.delay

/**
 * قائد واجهة النظام لأخذ تقرير الأخطاء — بلا روت، بلا Shizuku، بلا logcat.
 *
 * المسار (موثّق من Android Developers — «Capture and read bug reports»):
 * الإعدادات ← خيارات المطوّر ← «أخذ تقرير أخطاء» ← اختيار النوع
 * (تقرير تفاعلي) ← «تقرير» ← انتظار إشعار «تم التقاط التقرير» ← النقر
 * على الإشعار ← تفتح شاشة المشاركة النظامية.
 *
 * إن لم تكن خيارات المطوّر مفعّلة، يفعّلها القائد بنفسه من واجهة النظام
 * (حول الهاتف ← النقر على «رقم الإصدار» 7 مرات) ثم يعيد المحاولة.
 *
 * كل خطوة تُسجَّل: عند الفشل يُعاد اسم الخطوة بالعربية في التقرير، فلا
 * يوجد فشل صامت أبداً. التسميات العربية لنظام XOS غير مؤكدة على الجهاز
 * (لم تُقرأ من هاتف علي بعد)، لذلك تُجرَّب قائمة مرشحين مرتبة لكل عنصر،
 * ويعتمد النقر على أولوية المطابقة الدقيقة في الخدمة.
 */
class BugReportDriver(
    private val context: Context
) {
    data class Attempt(
        /** true إن فُتحت شاشة مشاركة تقرير الأخطاء فعلاً. */
        val shareOpened: Boolean,
        /** خطوة الفشل بالعربية (فارغة عند النجاح). */
        val failedStepAr: String = ""
    )

    companion object {
        /** مرشحو عنصر «أخذ تقرير أخطاء» في خيارات المطوّر (بالترتيب). */
        val TAKE_BUG_REPORT_LABELS: List<String> = listOf(
            "أخذ تقرير أخطاء",
            "Take bug report",
            "إنشاء تقرير الأخطاء",
            "Bug report",
            "تقرير الأخطاء"
        )

        /**
         * مرشحو خيار نوع التقرير في الحوار — تُنقَر مباشرة.
         * (F3 — v1.0.18: أُضيف «تقرير كامل»/«Full report» إلى قائمة النقر
         * نفسها، فلا يعتمد اختيارها على إنقاذ زر التأكيد؛ الحوار الذي يعرض
         * «تقرير كامل» وحده كان يُكتشف لكن لا يُنقَر فيه شيء، فيبقى مفتوحاً
         * حتى تنتهي مهلة التوليد. «أخذ تقرير أخطاء» ليست هنا عمداً — فهي
         * أيضاً تسمية عنصر القائمة في شاشة خيارات المطوّر، وإضافتها كانت
         * ستنقر أزرار تأكيد على شاشة خاطئة.)
         */
        val INTERACTIVE_REPORT_LABELS: List<String> = listOf(
            "تقرير تفاعلي",
            "Interactive report",
            "تقرير كامل",
            "Full report"
        )

        /**
         * مرشحو كشف حوار نوع التقرير (v1.0.17 — ملاحظة المراجع 2):
         * الحوار قد يعرض «تقرير كامل» بدل «تقرير تفاعلي» في بعض نسخ XOS؛
         * عندها كان الكشف القديم يعيد دون نقر فيبقى الحوار مفتوحاً ولا يبدأ
         * التوليد أبداً. عمداً ليست «أخذ تقرير أخطاء» هنا — فهي أيضاً تسمية
         * عنصر القائمة في شاشة خيارات المطوّر، وإضافتها كانت ستجعل الكشف
         * يظن الحوار ظاهراً بينما ما زلنا في القائمة، فينقر أزرار تأكيد
         * على شاشة خاطئة.
         */
        val REPORT_TYPE_DIALOG_LABELS: List<String> = listOf(
            "تقرير تفاعلي",
            "Interactive report",
            "تقرير كامل",
            "Full report"
        )

        /** مرشحو زر تأكيد التقرير في الحوار (بالترتيب — الدقيق أولاً). */
        val CONFIRM_REPORT_LABELS: List<String> = listOf(
            "Report",
            "إبلاغ",
            "موافق",
            "OK",
            "إرسال التقرير",
            "تقرير"
        )

        /** مرشحو «رقم الإصدار» في شاشة «حول الهاتف». */
        val BUILD_NUMBER_LABELS: List<String> = listOf(
            "رقم الإصدار",
            "Build number",
            "رقم البناء"
        )

        /** مرشحو إشعار اكتمال التقرير في ستارة الإشعارات. */
        val BUG_REPORT_NOTIFICATION_LABELS: List<String> = listOf(
            "Bug report",
            "تقرير الأخطاء",
            "تقرير أخطاء",
            "تم التقاط التقرير"
        )
    }

    /**
     * ينفّذ المسار كاملاً ويعيد النتيجة. لا يرمي استثناءات — أي فشل يُعاد
     * كـ Attempt فاشل مع خطوته، ليظهر في تقرير الاختبار.
     */
    suspend fun takeBugReport(
        service: PhoneAgentAccessibilityService,
        onProgress: ((String) -> Unit)? = null
    ): Attempt {
        // ملاحظة: لا runCatching هنا عمداً — CancellationException يجب أن
        // تنتشر (إلغاء الاختبار من المستخدم)، لا أن تتحول إلى «فشل» صامت.
        return try {
            execute(service, onProgress)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Attempt(
                shareOpened = false,
                failedStepAr = "خطأ غير متوقع أثناء أخذ التقرير: ${e.localizedMessage}"
            )
        }
    }

    private suspend fun execute(
        service: PhoneAgentAccessibilityService,
        onProgress: ((String) -> Unit)?
    ): Attempt {
        onProgress?.invoke("جارٍ فتح خيارات المطوّر…")
        openDeveloperOptions()
        delay(1500L)

        var clicked = clickFirstMatch(service, TAKE_BUG_REPORT_LABELS)
        if (!clicked) {
            // خيارات المطوّر غير مفعّلة غالباً — فعّلها من واجهة النظام وأعد المحاولة.
            onProgress?.invoke("خيارات المطوّر غير ظاهرة — جارٍ تفعيلها…")
            val enabled = enableDeveloperOptions(service)
            if (!enabled) {
                return Attempt(
                    shareOpened = false,
                    failedStepAr = "تعذّر تفعيل خيارات المطوّر (النقر على «رقم الإصدار» 7 مرات لم يُظهرها)"
                )
            }
            openDeveloperOptions()
            delay(1500L)
            clicked = clickFirstMatch(service, TAKE_BUG_REPORT_LABELS)
        }
        if (!clicked) {
            return Attempt(
                shareOpened = false,
                failedStepAr = "لم يُعثر على «أخذ تقرير أخطاء» في خيارات المطوّر بعد التمرير"
            )
        }

        // حوار اختيار نوع التقرير (قد لا يظهر في بعض نسخ XOS — عندها يبدأ التوليد مباشرة).
        onProgress?.invoke("جارٍ اختيار نوع التقرير…")
        delay(1200L)
        confirmReportDialog(service)

        // انتظار اكتمال التوليد ثم النقر على الإشعار لفتح شاشة المشاركة.
        onProgress?.invoke("جارٍ توليد تقرير الأخطاء — قد يستغرق 3 دقائق…")
        val deadlineMs = System.currentTimeMillis() + TestLoopConfig.BUG_REPORT_WAIT_MS
        while (System.currentTimeMillis() < deadlineMs) {
            delay(TestLoopConfig.BUG_REPORT_POLL_MS)
            if (tapBugReportNotification(service)) {
                delay(1200L)
                return Attempt(shareOpened = true)
            }
        }
        return Attempt(
            shareOpened = false,
            failedStepAr = "انتهت مهلة انتظار اكتمال التقرير (3 دقائق) دون ظهور إشعاره — قد يكون ما زال يُولَّد؛ افتح ستارة الإشعارات لاحقاً وانقر إشعار التقرير"
        )
    }

    /** يفتح شاشة خيارات المطوّر مباشرة عبر نية النظام (بلا حاجة للتنقل اليدوي). */
    private fun openDeveloperOptions() {
        val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    /** يفعّل خيارات المطوّر: حول الهاتف ← النقر على رقم الإصدار 7 مرات. */
    private suspend fun enableDeveloperOptions(service: PhoneAgentAccessibilityService): Boolean {
        val intent = Intent(Settings.ACTION_DEVICE_INFO_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) } .onFailure { return false }
        delay(1500L)
        repeat(7) {
            if (!clickFirstMatch(service, BUILD_NUMBER_LABELS, maxScrolls = 2)) return false
            delay(400L)
        }
        delay(1000L)
        service.navigateBack()
        delay(800L)
        return true
    }

    /**
     * حوار نوع التقرير: يختار «تقرير تفاعلي» ثم يضغط زر التأكيد.
     * بعد كل نقرة يتحقق أن الحوار اختفى فعلاً قبل الانتقال — النقر على
     * تسمية الخيار نفسه لا يُنهي الحوار، فيُجرَّب المرشح التالي.
     */
    private suspend fun confirmReportDialog(service: PhoneAgentAccessibilityService) {
        val snapshot = service.captureCurrentScreen()
        val texts = snapshot?.visibleTexts.orEmpty()
        // حوار نوع التقرير ظاهر؟ (تفاعلي أو كامل — v1.0.17: كان الكشف يقبل
        // التفاعلي فقط، فيعيد دون نقر إن عرضت XOS «تقرير كامل» وحده.)
        val dialogVisible = texts.any { text ->
            REPORT_TYPE_DIALOG_LABELS.any { label ->
                CrashDialogPhrases.normalizeForMatch(text)
                    .contains(CrashDialogPhrases.normalizeForMatch(label))
            }
        }
        if (!dialogVisible) return // لا حوار — التوليد بدأ مباشرة.

        clickFirstMatch(service, INTERACTIVE_REPORT_LABELS, maxScrolls = 0)
        delay(700L)
        for (label in CONFIRM_REPORT_LABELS) {
            if (service.findAndClickByText(label)) {
                delay(1000L)
                val after = service.captureCurrentScreen()?.visibleTexts.orEmpty()
                // ما زال حوار نوع التقرير ظاهراً؟ (أي خيار — تفاعلي أو كامل.)
                val stillThere = after.any { text ->
                    REPORT_TYPE_DIALOG_LABELS.any { reportLabel ->
                        CrashDialogPhrases.normalizeForMatch(text)
                            .contains(CrashDialogPhrases.normalizeForMatch(reportLabel))
                    }
                }
                if (!stillThere) return
            }
        }
    }

    /** يفتح ستارة الإشعارات وينقر إشعار اكتمال التقرير إن وُجد. */
    private suspend fun tapBugReportNotification(service: PhoneAgentAccessibilityService): Boolean {
        if (!service.openNotifications()) return false
        delay(900L)
        val snapshot = service.captureCurrentScreen()
        val texts = snapshot?.visibleTexts.orEmpty()
        val notificationVisible = BUG_REPORT_NOTIFICATION_LABELS.any { label ->
            texts.any { it.contains(label, ignoreCase = true) }
        }
        if (!notificationVisible) {
            service.navigateBack()
            return false
        }
        for (label in BUG_REPORT_NOTIFICATION_LABELS) {
            if (service.findAndClickByText(label)) return true
        }
        service.navigateBack()
        return false
    }

    /**
     * ينقر أول مرشح يطابق عنصراً ظاهراً، مع التمرير للأسفل عند الحاجة
     * (عنصر «أخذ تقرير أخطاء» قد يكون أسفل شاشة خيارات المطوّر).
     */
    private suspend fun clickFirstMatch(
        service: PhoneAgentAccessibilityService,
        candidates: List<String>,
        maxScrolls: Int = TestLoopConfig.SETTINGS_MAX_SCROLLS
    ): Boolean {
        repeat(maxScrolls + 1) { attempt ->
            for (label in candidates) {
                if (service.findAndClickByText(label)) return true
            }
            if (attempt < maxScrolls) {
                if (!service.scrollForward()) return false
                delay(700L)
            }
        }
        return false
    }
}
