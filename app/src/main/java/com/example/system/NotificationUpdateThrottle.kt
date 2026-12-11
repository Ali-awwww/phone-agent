package com.example.system

/**
 * خنق تحديثات إشعار التنفيذ: نص الخطوة الحالية مفيد، لكن إعادة
 * نشر الإشعار كل لحظة إزعاج واستهلاك. تحديث فقط إن تغيّر النص
 * ومرّت مهلة دنيا — منطق نقي قابل للاختبار.
 */
object NotificationUpdateThrottle {

    const val MIN_INTERVAL_MS = 2_000L

    fun shouldUpdate(
        lastUpdateMs: Long,
        nowMs: Long,
        lastText: String?,
        newText: String
    ): Boolean {
        if (newText.isBlank() || newText == lastText) return false
        if (lastUpdateMs <= 0L) return true
        return nowMs - lastUpdateMs >= MIN_INTERVAL_MS
    }
}
