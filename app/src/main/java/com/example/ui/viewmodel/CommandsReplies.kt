package com.example.ui.viewmodel

import com.example.network.NetworkTier

// Slice 5: pure reply/report text builders extracted from the
// CommandsViewModel companion object. The companion keeps delegating
// wrappers, so existing callers and tests are unchanged. This object is
// the single source of the wording.

internal object CommandsReplies {

    // v1.0.36 (A-02/A-03): نصوص الردود القصيرة — دوال نقية تُفحص
    // مباشرة في الاختبار؛ الصياغة هنا هي المصدر الوحيد للرد.
    fun morningRoutineApprovalPrompt(): String =
        "«الروتين الصباحي» جاهز — موافقة واحدة فقط لتشغيله بأمر واحد. سأعرض مهامك وتذكيرات اليوم دون تنفيذ أي إجراء محظور."

    fun storeAlreadyInstalledReply(appQuery: String): String =
        "تطبيق «$appQuery» مثبّت أصلاً — قل «افتح $appQuery» لفتحه."

    fun storeSearchFailedReply(appQuery: String): String =
        "تعذّر فتح بحث المتجر لـ «$appQuery» — تأكد من اتصال الشبكة وأن المتجر يعمل."

    fun storeResultsUnreadableReply(appQuery: String): String =
        "بحث المتجر عن «$appQuery» مفتوح — اختر التطبيق، افتح صفحته ثم قل «ثبّت هذا التطبيق»، أو أرسل اسم حزمته (com.…)."

    fun storeResultsFoundReply(appQuery: String, listed: String): String =
        "وجدت في المتجر لـ «$appQuery»:\n$listed\nاختر التطبيق الصحيح — أرسل اسم حزمته (com.…\u200e) أو افتح صفحته ثم قل «ثبّت هذا التطبيق». لن أثبّت أول نتيجة تلقائياً أبداً."

    fun resolveTimeoutSeconds(tier: NetworkTier): Int = when (tier) {
        NetworkTier.WEAK_E_2G -> (com.example.data.ai.WEAK_NETWORK_COMMAND_TIMEOUT_MS / 1000L).toInt()
        else -> (com.example.data.ai.TOTAL_GEMINI_COMMAND_TIMEOUT_MS / 1000L).toInt()
    }

    fun buildTruthReport(
        succeeded: List<String>,
        unverified: List<String> = emptyList(),
        failed: List<String> = emptyList(),
        rolledBack: List<String> = emptyList()
    ): String? {
        if (succeeded.isEmpty() && unverified.isEmpty() && failed.isEmpty() && rolledBack.isEmpty()) {
            return null
        }
        return buildString {
            var hasPrevious = false
            if (succeeded.isNotEmpty()) {
                appendLine("✅ ما نجح فعلياً:")
                succeeded.forEach { appendLine("• $it") }
                hasPrevious = true
            }
            if (unverified.isNotEmpty()) {
                if (hasPrevious) appendLine()
                appendLine("⚠️ ما تعذّر التحقق منه:")
                unverified.forEach { appendLine("• $it") }
                hasPrevious = true
            }
            if (failed.isNotEmpty()) {
                if (hasPrevious) appendLine()
                appendLine("❌ ما فشل ولماذا:")
                failed.forEach { appendLine("• $it") }
                hasPrevious = true
            }
            if (rolledBack.isNotEmpty()) {
                if (hasPrevious) appendLine()
                appendLine("↩️ ما تم التراجع عنه:")
                rolledBack.forEach { appendLine("• $it") }
            }
        }.trim()
    }
}
