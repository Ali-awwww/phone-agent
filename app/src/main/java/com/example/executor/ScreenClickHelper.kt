package com.example.executor

import com.example.service.PhoneAgentAccessibilityService
import kotlinx.coroutines.delay

/**
 * مساعد نقر مشترك (v1.0.23).
 *
 * ينقر أول مرشح يطابق عنصراً ظاهراً، مع التمرير للأسفل عند الحاجة.
 * النمط نفسه في BugReportDriver.clickFirstMatch (v1.0.16) — وُضع هنا
 * كدالة مشتركة بدل نسخها في كل سائق جديد، تطبيقاً لقاعدة «لا تكرار»:
 * أي سائق جديد (Play Store، مهمة لعبة...) يستدعيها ولا يعيد كتابتها.
 * ملاحظة للمراجع: نسخة BugReportDriver الخاصة ما زالت في مكانها على main
 * (لم تُمس في هذا الإصدار لتقليل حجم الدلتا) — توحيدها مع هذه الدالة
 * عمل تنظيف مقترح لإصدار لاحق، لا شرطاً لهذا الإصدار.
 */
suspend fun clickFirstMatch(
    service: PhoneAgentAccessibilityService,
    candidates: List<String>,
    maxScrolls: Int = 5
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
