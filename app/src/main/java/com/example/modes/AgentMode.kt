package com.example.modes

/**
 * وضع الوكيل — v1.0.31 (شريحة الأوضاع).
 *
 * بقي الوضع العادي وحده: حُذفت أوضاع التعلّم والتنظيف والسفر
 * (RESEARCH-1.0.31-MODES §9 D1). لم تُحذف أي قدرة معها — كل
 * منها كان نكهة موجّه + تقرير تفعيل لمرة واحدة، وقدراته تعيش
 * في NORMAL (الشرح عبر «شرح ذكي»، التنظيف عبر أداة إدارة
 * الملفات، السفر عبر المحادثة العادية). أوضاع اللعب الجديدة
 * ليست هنا: إنها أوضاع فرعية داخل وضع اللعب (PlaySubMode في
 * com.example.game)، لا إدخالات في هذا التعداد.
 *
 * fromName / fromToolName باقيتان كاحتياطي ترقية: قيمة قديمة
 * مخزّنة («LEARNING»…) تعود إلى NORMAL بلا استثناء أبداً.
 */
enum class AgentMode(
    val toolName: String,
    val titleAr: String,
    val shortBadgeAr: String,
    val descriptionAr: String,
    val promptInstructionAr: String
) {
    NORMAL(
        toolName = "normal_mode",
        titleAr = "الوضع العادي",
        shortBadgeAr = "عادي",
        descriptionAr = "الوضع الافتراضي المتوازن لجميع الأوامر والمهام.",
        promptInstructionAr = ""
    );

    companion object {
        fun fromName(raw: String?): AgentMode {
            return entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: NORMAL
        }

        fun fromToolName(toolName: String?): AgentMode? {
            return entries.firstOrNull { it.toolName == toolName }
        }
    }
}
