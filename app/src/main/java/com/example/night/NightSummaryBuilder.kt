package com.example.night

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * وكيل الهاتف v1.0.22 — الدفعة 2 (N2): تجهيز ملخص اليوم القادم (قراءة فقط).
 *
 * كود نقي 100% بلا أي استيراد من أندرويد (المدخلات نسخ خفيفة من صفوف
 * Room، على نمط BootReminderTask في الدفعة 1) — قابل للاختبار الوحدوي
 * بـ kotlinc العادي. يقرأ فقط: لا ينفذ شيئاً، لا يرسل شيئاً، لا يغيّر
 * أي مهمة أو رسالة. الكتابة الوحيدة هي صف الملخص نفسه في جدول
 * `night_summaries` (يقوم بها NightWorker، لا هذا الباني).
 *
 * «اليوم» الذي يغطيه الملخص: العمل الليلي يعمل ~04:00، وقد بدأ اليوم
 * التقويمي عند منتصف الليل — فالملخص يغطي اليوم الجاري وقت التجهيز
 * (من 00:00 إلى 24:00)، لا «الغد» حرفياً؛ والروتين الصباحي يقبله
 * فقط إن كان تاريخه هو اليوم نفسه. لذلك:
 * - مهام اليوم وتذكيراته: المعلَّقة (غير مكتملة/ملغاة) التي يقع
 *   استحقاقها الفعلي ضمن اليوم؛ والمتأخرة عنه (استحقاقها قبل بدايته)
 *   في قسم «متأخرة» خاص بها — حتى لا يخفيها الروتين الصباحي إن
 *   استخدم الملخص المجهز بدل القائمة الحية.
 * - آخر رسائل المحادثة (5 كحد أقصى): المرسل + أول 60 حرفاً.
 * - وقت التجهيز مع الملخص نفسه، لتعرض الشاشة «مُجهز 04:00» بصدق؛ وأي
 *   مهمة تُضاف بعده تُقرأ حيّة لا من الملخص (الخطة §7).
 */
data class SummaryTaskInput(
    val title: String,
    val taskType: String,
    val dueAtMillis: Long?,
    val hour: Int?,
    val minute: Int?,
    val isCompleted: Boolean,
    val isCancelled: Boolean
)

data class SummaryMessageInput(
    val sender: String,
    val text: String
)

data class NightSummary(
    /** بداية اليوم (00:00) الذي يغطيه الملخص. */
    val targetDateMillis: Long,
    val preparedAtMillis: Long,
    val taskCount: Int,
    val reminderCount: Int,
    val messageCount: Int,
    val overdueCount: Int,
    /** النص العربي المجهز كاملاً — يعرضه الروتين الصباحي كما هو دون إعادة حساب. */
    val summaryText: String
)

object NightSummaryBuilder {

    /** كم رسالة أخيرة تُضمَّن في الملخص. */
    const val MAX_MESSAGES: Int = 5

    /** كم حرفاً كحد أقصى من نص كل رسالة. */
    const val MAX_MESSAGE_CHARS: Int = 60

    /**
     * يبني ملخص اليوم من المهام والرسائل. [nowMillis] هو وقت التجهيز
     * (ليلاً ~04:00)؛ اليوم المغطى هو اليوم التقويمي الجاري وقتها.
     */
    fun build(
        tasks: List<SummaryTaskInput>,
        messages: List<SummaryMessageInput>,
        nowMillis: Long
    ): NightSummary {
        val dayStart = NightDates.startOfDayMillis(nowMillis)
        val dayEnd = dayStart + 24 * 3_600_000L

        val overdue = ArrayList<SummaryTaskInput>()
        val dayTasks = ArrayList<SummaryTaskInput>()
        val dayReminders = ArrayList<SummaryTaskInput>()
        for (task in tasks) {
            if (task.isCompleted || task.isCancelled) continue
            val due = effectiveDueMillis(task, nowMillis) ?: continue
            when {
                due < dayStart -> overdue.add(task)
                due < dayEnd -> {
                    if (isReminderType(task.taskType)) dayReminders.add(task)
                    else dayTasks.add(task)
                }
                else -> {
                    // بعد اليوم — ليس في هذا الملخص.
                }
            }
        }

        val recentMessages = messages
            .filter { it.text.isNotBlank() }
            .takeLast(MAX_MESSAGES)

        val dateLabel = SimpleDateFormat("EEEE dd/MM", Locale("ar"))
            .format(Date(dayStart))
        val text = buildString {
            appendLine("ملخص اليوم — $dateLabel:")
            if (overdue.isNotEmpty()) {
                appendLine("متأخرة (${overdue.size}):")
                for (task in overdue) {
                    appendLine("• ${task.title} — ${formatDue(task, nowMillis)}")
                }
            }
            if (dayTasks.isNotEmpty()) {
                appendLine("المهام (${dayTasks.size}):")
                for (task in dayTasks) {
                    appendLine("• ${task.title} — ${formatDue(task, nowMillis)}")
                }
            }
            if (dayReminders.isNotEmpty()) {
                appendLine("التذكيرات (${dayReminders.size}):")
                for (task in dayReminders) {
                    appendLine("• ${task.title} — ${formatDue(task, nowMillis)}")
                }
            }
            if (overdue.isEmpty() && dayTasks.isEmpty() && dayReminders.isEmpty()) {
                appendLine("• لا توجد مهام أو تذكيرات اليوم.")
            }
            if (recentMessages.isNotEmpty()) {
                appendLine("آخر الرسائل:")
                for (message in recentMessages) {
                    val senderAr = if (message.sender == "USER") "أنت" else "الوكيل"
                    val snippet = message.text.trim().take(MAX_MESSAGE_CHARS)
                    appendLine("• $senderAr: $snippet")
                }
            }
        }.trim()

        return NightSummary(
            targetDateMillis = dayStart,
            preparedAtMillis = nowMillis,
            taskCount = dayTasks.size,
            reminderCount = dayReminders.size,
            messageCount = recentMessages.size,
            overdueCount = overdue.size,
            summaryText = text
        )
    }

    /** الاستحقاق الفعلي التالي للمهمة: dueAtMillis، أو ساعة/دقيقة عبر القانوني. */
    fun effectiveDueMillis(task: SummaryTaskInput, nowMillis: Long): Long? {
        if (task.dueAtMillis != null) return task.dueAtMillis
        if (task.hour != null && task.minute != null) {
            return BootRescheduleDecider.computeDueMillis(task.hour, task.minute, nowMillis)
        }
        // بلا أي وقت: لا استحقاق يُحسب لها في الملخص (لا تُخترع لها ساعة).
        return null
    }

    /** هل نوع المهمة تذكير/منبه (قيم AgentTaskType: REMINDER/ALARM)؟ */
    fun isReminderType(taskType: String): Boolean =
        taskType == "REMINDER" || taskType == "ALARM"

    private fun formatDue(task: SummaryTaskInput, nowMillis: Long): String {
        val due = effectiveDueMillis(task, nowMillis) ?: return "بلا وقت"
        val cal = Calendar.getInstance().apply { timeInMillis = due }
        val dayStart = NightDates.startOfDayMillis(nowMillis)
        val dayLabel = if (due < dayStart) "متأخر" else "اليوم"
        val time = SimpleDateFormat("HH:mm", Locale("ar")).format(Date(due))
        return "$dayLabel $time"
    }
}
