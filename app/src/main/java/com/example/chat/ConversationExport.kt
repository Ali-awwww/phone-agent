package com.example.chat

import com.example.security.SensitiveDataScrubber

/**
 * 1.0.68: «تصدير المحادثة بأمان» — منطق نقي لبناء نص التصدير.
 *
 * المحادثة ملك علي: يأخذها معه نصًا عربيًا مرتبًا زمنيًا من الرسائل
 * المحمّلة فعليًا فقط، وكل نص يمر بمنقّي الأسرار القائم قبل أي خروج.
 * لا حذف ولا أرشفة مرتبطة بالتصدير أبدًا.
 *
 * قرارات موثقة:
 * - المعاينة لقطة لحظة فتحها: النص يُبنى مرة واحدة من قائمة الرسائل
 *   لحظة الضغط، ورسالة تصل بعدها لا تدخل المصدَّر — مصرّح بذلك في
 *   الترويسة نفسها وفي حوار المعاينة، فلا يشارك علي نصًا لم يره.
 * - حد حجم مصرّح ([MAX_EXPORT_CHARS] حرف): إن طالت المحادثة يُقصّ من
 *   الأقدم ويُصرّح بعدد المقصوص في الترويسة — لا قص صامت أبدًا.
 *   رسالة واحدة أطول من الحد تُقصّ وحدها مع علامة صريحة داخلها.
 * - رسائل أقدم غير محمّلة: التصدير للمحمّل فقط ويُصرّح أن
 *   «تحميل رسائل أقدم» يوسّعه.
 */
object ConversationExport {

    /** حد حجم النص المصدَّر بالحروف (مشاركة آمنة عبر منتقي النظام). */
    const val MAX_EXPORT_CHARS = 100_000

    data class ExportMessage(
        val isUser: Boolean,
        val text: String,
        val createdAtMs: Long
    )

    data class Result(
        val text: String,
        /** عدد الرسائل داخل النص فعلًا (بعد أي قص مصرّح). */
        val includedCount: Int,
        /** عدد الرسائل المحمّلة التي بُني منها التصدير. */
        val loadedCount: Int,
        /** عدد الرسائل الأقدم المقصوصة لحد الحجم (0 = لا قص). */
        val truncatedCount: Int,
        val isEmpty: Boolean
    )

    /**
     * يبني نص التصدير كاملًا. [formatTime] ينسّق أي وقت (تصدير/رسالة)
     * حتى يبقى المنطق نقيًا قابلًا للاختبار بلا منطقة زمنية.
     */
    fun build(
        messages: List<ExportMessage>,
        hasOlderUnloaded: Boolean,
        exportedAtMs: Long,
        formatTime: (Long) -> String,
        maxChars: Int = MAX_EXPORT_CHARS
    ): Result {
        val sorted = messages.sortedBy { it.createdAtMs }
        if (sorted.isEmpty()) {
            val text = buildString {
                appendLine("محادثة وكيل الهاتف")
                appendLine("تاريخ التصدير: ${formatTime(exportedAtMs)}")
                appendLine("لا رسائل في المحادثة بعد — لا شيء لتصديره.")
            }.trimEnd()
            return Result(text, 0, 0, 0, isEmpty = true)
        }

        // سطور الرسائل منقّاة أولًا؛ القص من الأقدم عند تجاوز الحد.
        val lines = sorted.map { messageLine(it, formatTime) }.toMutableList()
        var truncated = 0
        fun header(included: List<ExportMessage>, truncatedCount: Int): String =
            headerText(
                included = included,
                loadedCount = sorted.size,
                truncatedCount = truncatedCount,
                hasOlderUnloaded = hasOlderUnloaded,
                exportedAtMs = exportedAtMs,
                formatTime = formatTime
            )

        var included = sorted
        while (lines.size > 1 &&
            header(included, truncated).length + 2 +
            lines.sumOf { it.length + 2 } > maxChars
        ) {
            lines.removeAt(0)
            included = included.drop(1)
            truncated++
        }
        // رسالة واحدة أطول من الحد كله: قصّها وحدها بعلامة صريحة.
        var body = lines.joinToString("\n\n")
        val headerNow = header(included, truncated)
        val room = maxChars - headerNow.length - 2
        if (body.length > room && room > 0) {
            val marker = "\n[قُصّ باقي هذه الرسالة لحد حجم التصدير]"
            body = body.take((room - marker.length).coerceAtLeast(0)) + marker
        }
        return Result(
            text = headerNow + "\n\n" + body,
            includedCount = included.size,
            loadedCount = sorted.size,
            truncatedCount = truncated,
            isEmpty = false
        )
    }

    private fun headerText(
        included: List<ExportMessage>,
        loadedCount: Int,
        truncatedCount: Int,
        hasOlderUnloaded: Boolean,
        exportedAtMs: Long,
        formatTime: (Long) -> String
    ): String = buildString {
        appendLine("محادثة وكيل الهاتف")
        appendLine("تاريخ التصدير: ${formatTime(exportedAtMs)}")
        appendLine(
            "الرسائل المصدَّرة: ${included.size} من $loadedCount رسالة محمّلة"
        )
        if (included.isNotEmpty()) {
            appendLine(
                "المدى الزمني: من ${formatTime(included.first().createdAtMs)}" +
                    " إلى ${formatTime(included.last().createdAtMs)}"
            )
        }
        if (hasOlderUnloaded) {
            appendLine(
                "تنبيه: توجد رسائل أقدم غير محمّلة — هذا التصدير " +
                    "للمحمّل فقط، و«تحميل رسائل أقدم» في المحادثة يوسّعه."
            )
        }
        if (truncatedCount > 0) {
            appendLine(
                "تنبيه: قُصّت $truncatedCount رسالة من الأقدم لأن النص " +
                    "تجاوز حد حجم التصدير ($MAX_EXPORT_CHARS حرف)."
            )
        }
        appendLine(
            "هذا النص لقطة لحظة المعاينة: رسائل تصل بعدها لا تدخل فيه. " +
                "كل النصوص منقّاة من الأسرار قبل التصدير."
        )
        append("———")
    }

    private fun messageLine(
        message: ExportMessage,
        formatTime: (Long) -> String
    ): String {
        val sender = if (message.isUser) "أنت" else "الوكيل"
        val scrubbed = SensitiveDataScrubber.scrub(message.text).trim()
        val body = when {
            scrubbed.isNotEmpty() -> scrubbed
            message.text.isBlank() -> "[رسالة فارغة]"
            else -> "[نص محجوب بعد تنقية الأسرار]"
        }
        return "[$sender — ${formatTime(message.createdAtMs)}]\n$body"
    }
}
