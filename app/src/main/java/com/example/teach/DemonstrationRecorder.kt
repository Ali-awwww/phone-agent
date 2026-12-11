// التعلّم بالتقليد — المُسجِّل — v1.0.29 (teach).
//
// يسجّل من تدفق أحداث Accessibility نفسه (RESEARCH §10):
//  - TYPE_VIEW_CLICKED → خطوة CLICK بهوية العقدة (نص / وصف /
//    معرّف مورد / صنف) — لا إحداثيات أبداً.
//  - TYPE_WINDOW_STATE_CHANGED → خطوة WAIT_FOR_SCREEN ببصمة
//    الشاشة الجديدة (بنية فقط، بلا تسميات).
//
// بصمة «بعد» كل خطوة يملؤها الحدث التالي (تغيّر الشاشة أو
// النقرة التالية) — فلا التقاط مؤجَّل ولا انتظار داخل الحدث.
//
// قواعد الإيقاف:
//  - أحداث تطبيقنا نفسه تُتجاهل (زر «إيقاف التسجيل» فيها)؛
//  - شاشة حساسة (حقل كلمة مرور / OTP / دفع) توقف التسجيل فوراً
//    ولا يُسجَّل منها شيء؛
//  - سقف 40 خطوة / 5 دقائق.
//  - النقر بلا عقدة مصدر (زر الرجوع مثلاً) لا يُسجَّل كنقرة —
//    تغيّر الشاشة الذي يليه هو ما يُسجَّل.
package com.example.teach

import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.reports.structureHash
import com.example.service.GameScreenObservation

class DemonstrationRecorder(
    private val appPackageName: String,
    /** التقاط الشاشة الحية (عناصر + لقطة) — من الخدمة. */
    private val captureScreen: () -> GameScreenObservation?,
) {

    @Volatile
    var isRecording: Boolean = false
        private set

    /** سبب توقف مبكر يُعرض لعلي (شاشة حساسة / سقف الخطوات / المهلة). */
    var stoppedEarlyReasonAr: String? = null
        private set

    private var startedAtMs: Long = 0L
    private var lastHash: String = ""
    private val steps = mutableListOf<LearnedStep>()

    fun start(): Boolean {
        if (isRecording) return false
        steps.clear()
        stoppedEarlyReasonAr = null
        lastHash = captureScreen()?.let { structureHash(it.elements) }.orEmpty()
        startedAtMs = System.currentTimeMillis()
        isRecording = true
        return true
    }

    /** يوقف التسجيل ويعيد الخطوات المسجَّلة (قد تكون فارغة). */
    fun stop(): List<LearnedStep> {
        isRecording = false
        return steps.toList()
    }

    fun recordedStepCount(): Int = steps.size

    /**
     * تُستدعى من onAccessibilityEvent في الخدمة قبل بوابة العملية
     * النشطة — فالتعليم عملية بحد ذاته.
     */
    fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!isRecording || event == null) return
        if (event.packageName?.toString() == appPackageName) return
        if (System.currentTimeMillis() - startedAtMs > LearnedProcedureLimits.MAX_RECORD_MS) {
            stoppedEarlyReasonAr = "انتهت مهلة التسجيل (5 دقائق) — حُفظ ما سُجِّل حتى الآن."
            isRecording = false
            return
        }
        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED -> recordClick(event)
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> recordScreenChange()
            // بقية أنواع الأحداث لا تُسجَّل بقصد.
            else -> Unit
        }
    }

    private fun recordClick(event: AccessibilityEvent) {
        if (steps.size >= LearnedProcedureLimits.MAX_STEPS) {
            stoppedEarlyReasonAr =
                "بلغ التسجيل سقف الخطوات (${LearnedProcedureLimits.MAX_STEPS}) — حُفظ ما سُجِّل حتى الآن."
            isRecording = false
            return
        }
        val source = event.source ?: return
        try {
            val text = source.text?.toString().orEmpty()
            val desc = source.contentDescription?.toString().orEmpty()
            val resourceId = source.viewIdResourceName.orEmpty()
            val className = source.className?.toString().orEmpty()
            // نقرة بلا أي هوية لا تُعاد حلّها حياً — تُتجاهل.
            if (text.isBlank() && desc.isBlank() && resourceId.isBlank()) return
            // نقرة مكررة على العقدة نفسها مباشرة (ارتداد حدث) — تُدمج.
            val last = steps.lastOrNull()
            if (last != null && last.action == LearnedAction.CLICK &&
                last.text == text && last.contentDescription == desc &&
                last.resourceId == resourceId
            ) {
                return
            }
            steps.add(
                LearnedStep(
                    action = LearnedAction.CLICK,
                    text = text,
                    contentDescription = desc,
                    resourceId = resourceId,
                    className = className,
                    screenHashBefore = lastHash,
                    screenHashAfter = "",
                    // v1.0.31 (P0-2): حزمة الخطوة — لكشف شاشة النظام
                    // المتغيرة (مشاركة/إشعارات) عند التشغيل.
                    packageName = event.packageName?.toString().orEmpty()
                )
            )
        } finally {
            runCatching { source.recycle() }
        }
    }

    private fun recordScreenChange() {
        val observation = captureScreen() ?: return
        // شاشة حساسة: إيقاف فوري بلا تسجيل منها.
        if (observation.snapshot.hasSensitiveSecurityField) {
            stoppedEarlyReasonAr =
                "توقف التسجيل عند شاشة حساسة (كلمة مرور أو رمز أو دفع) — لم يُسجَّل منها شيء."
            isRecording = false
            return
        }
        val hash = structureHash(observation.elements)
        if (hash.isBlank() || hash == lastHash) return
        // املأ بصمة «بعد» للخطوة السابقة، ثم سجّل الانتظار للشاشة الجديدة.
        val lastIndex = steps.lastIndex
        if (lastIndex >= 0 && steps[lastIndex].screenHashAfter.isBlank()) {
            steps[lastIndex] = steps[lastIndex].copy(screenHashAfter = hash)
        }
        if (steps.size < LearnedProcedureLimits.MAX_STEPS) {
            steps.add(
                LearnedStep(
                    action = LearnedAction.WAIT_FOR_SCREEN,
                    screenHashBefore = lastHash,
                    screenHashAfter = hash,
                    // v1.0.31 (P0-2): حزمة الشاشة الجديدة (أو حزمة
                    // آخر نقرة إن لم تُعرف).
                    packageName = observation.snapshot.packageName
                        .takeIf { it.isNotBlank() }
                        ?: steps.lastOrNull()?.packageName.orEmpty()
                )
            )
        }
        lastHash = hash
    }
}
