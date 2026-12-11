package com.example.widget

import com.example.executor.InterruptedTask

/**
 * نص حالة الودجت — منطق نقي قابل للاختبار. المصدر لقطة نجاة
 * المهمة (TaskSurvivalStore): تُكتب عند بدء التنفيذ وكل خطوة
 * وتُمسح عند الانتهاء داخل العملية. لقطة قديمة (موت عملية)
 * لا تُعرض «يعمل» كذبًا: بعد عتبة الحداثة يعود النص «جاهز».
 */
object WidgetStatus {

    /** لقطة أحدث من هذه المدة = تنفيذ جارٍ فعلًا على الأرجح. */
    const val FRESH_WINDOW_MS = 15 * 60 * 1000L

    /** تنفيذ جارٍ فعلًا على الأرجح (لقطة حديثة) — للودجت والبلاطة. */
    fun isRunning(task: InterruptedTask?, nowMs: Long): Boolean {
        if (task == null) return false
        val ageMs = nowMs - task.updatedAtMs
        return ageMs in 0..FRESH_WINDOW_MS
    }

    fun statusAr(task: InterruptedTask?, nowMs: Long): String {
        if (task == null) return "جاهز لأمرك"
        if (!isRunning(task, nowMs)) return "جاهز لأمرك"
        val total = task.totalSteps.coerceAtLeast(1)
        val step = task.stepNumber.coerceIn(1, total)
        return "يعمل الآن — الخطوة $step من $total"
    }
}
