package com.example.testloop

/**
 * آلة حالات المراقبة — قلب حلقة «اختبر وبلّغ».
 *
 * خالصة Kotlin تماماً (بلا أي اعتماد على أندرويد) لتُختبر على JVM مباشرة.
 * الساعة تُمرَّر من الخارج (nowMs) فيكون السلوك حتمياً وقابلاً للاختبار.
 *
 * الحالات:
 * - LAUNCHING: بعد الإطلاق، بانتظار ظهور التطبيق في المقدمة (مهلة GRACE_WINDOW_MS).
 * - WATCHING: التطبيق حيّ في المقدمة؛ نراقب حتى تنتهي مدة المراقبة أو يخرج.
 * - FINISHED: انتهى الاختبار بسبب واحد من: ALIVE / CRASHED /
 *   EXITED_UNEXPECTEDLY / LAUNCH_FAILED.
 *
 * تعريف الخروج بدقة (مهم على Infinix/XOS حيث تتبدّل النوافذ بسرعة):
 * - يُحسب الخروج فقط إن غاب التطبيق عن المقدمة لقراءتين متتاليتين
 *   (CONFIRM_EXIT_POLLS × POLL_INTERVAL_MS = ثانية واحدة) — قراءة واحدة
 *   عابرة (تبديل نافذة لحظي، حوار نظام عابر) لا تُنهي الاختبار.
 * - قراءة بحزمة فارغة (نافذة انتقالية بلا حزمة) تُتجاهل ولا تُحسب غياباً.
 * - إن ظهر حوار انهيار في أي قراءة → CRASHED فوراً (انهيار مؤكد)، سواء
 *   كان التطبيق ما زال في المقدمة أم غادرها.
 * - إن انتهت مدة المراقبة والتطبيق في المقدمة → ALIVE (ناجح).
 * - مدة البقاء حياً = آخر لحظة رُئي فيها التطبيق في المقدمة ناقص أول ظهور —
 *   لا لحظة اكتشاف الخروج (لأن الخروج يُكتشف بعد ثانية تأكيد).
 */
class TestLoopStateMachine(
    private val targetPackage: String,
    private val watchDurationMs: Long,
    private val graceMs: Long = TestLoopConfig.GRACE_WINDOW_MS,
    private val confirmExitPolls: Int = TestLoopConfig.CONFIRM_EXIT_POLLS,
    private val launchedAtMs: Long = 0L
) {
    enum class State { LAUNCHING, WATCHING, FINISHED }

    enum class FinishReason { ALIVE, CRASHED, EXITED_UNEXPECTEDLY, LAUNCH_FAILED }

    data class TickResult(
        val state: State,
        val finishReason: FinishReason?,
        /** مدة بقاء التطبيق حياً بالمللي ثانية حتى لحظة هذه القراءة. */
        val aliveMs: Long
    )

    private var state: State = State.LAUNCHING
    private var finishReason: FinishReason? = null
    private var firstSeenAtMs: Long? = null
    private var lastSeenForegroundAtMs: Long? = null
    private var awayPolls: Int = 0

    val currentState: State get() = state
    val isFinished: Boolean get() = state == State.FINISHED

    /**
     * قراءة واحدة من المراقبة.
     * @param foregroundPackage حزمة النافذة الأمامية الآن ("" إن تعذّرت قراءتها).
     * @param crashDialogVisible هل ظهر حوار انهيار على الشاشة الآن؟
     * @param nowMs الساعة الحالية بالمللي ثانية (يمرّرها المنسّق).
     */
    fun onTick(
        foregroundPackage: String,
        crashDialogVisible: Boolean,
        nowMs: Long
    ): TickResult {
        if (state == State.FINISHED) {
            return TickResult(state, finishReason, currentAliveMs(nowMs))
        }

        // التطبيق مرئي في المقدمة في هذه القراءة — يُسجَّل أولاً قبل أي قرار
        // إنهاء، حتى تشمل مدة البقاء حياً هذه القراءة نفسها (مثال: حوار انهيار
        // يظهر والتطبيق في المقدمة — مدة البقاء حتى لحظة الانهيار، لا حتى
        // القراءة السابقة).
        if (foregroundPackage == targetPackage) {
            if (firstSeenAtMs == null) firstSeenAtMs = nowMs
            lastSeenForegroundAtMs = nowMs
            if (state == State.LAUNCHING) state = State.WATCHING
        }

        if (crashDialogVisible) {
            finish(FinishReason.CRASHED)
            return TickResult(state, finishReason, currentAliveMs(nowMs))
        }

        when (state) {
            State.LAUNCHING -> {
                if (nowMs - launchedAtMs > graceMs) {
                    // مهلة الإطلاق انتهت دون أن يظهر التطبيق — سواء كانت القراءات
                    // لحزم أخرى أو فارغة (نافذة انتقالية). لا ننتظر إلى الأبد.
                    finish(FinishReason.LAUNCH_FAILED)
                }
                // داخل المهلة: قراءة فارغة أو حزمة أخرى تعني «لم يظهر بعد» — ننتظر.
            }
            State.WATCHING -> {
                if (foregroundPackage == targetPackage) {
                    awayPolls = 0
                    val firstSeen = firstSeenAtMs ?: nowMs
                    if (nowMs - firstSeen >= watchDurationMs) {
                        finish(FinishReason.ALIVE)
                    }
                } else if (foregroundPackage.isBlank()) {
                    // نافذة انتقالية — تُتجاهل ولا تُحسب غياباً.
                } else {
                    awayPolls++
                    if (awayPolls >= confirmExitPolls) {
                        finish(FinishReason.EXITED_UNEXPECTEDLY)
                    }
                }
            }
            State.FINISHED -> {
                // لا يُوصل إليها — الإرجاع المبكر أعلاه يغطي الحالة المنتهية.
            }
        }
        return TickResult(state, finishReason, currentAliveMs(nowMs))
    }

    /**
     * ترقية متأخرة بعد انتهاء المراقبة (v1.0.17 — ملاحظة المراجع 1):
     * المنسّق يلتقط الشاشة أثناء المراقبة فقط عندما يغادر التطبيق المقدمة؛
     * حوار انهيار يظهر بعد ثانية تأكيد الخروج (أو فوق التطبيق وهو ما زال
     * في المقدمة) كان يُصنَّف EXITED_UNEXPECTEDLY. بعد انتهاء الحلقة يلتقط
     * المنسّق لقطة أخيرة وينادي هذه الدالة: إن كانت الآلة منتهية بخروج
     * مفاجئ وظهر حوار انهيار فعلاً، تُرقّى النتيجة إلى CRASHED.
     * لا تغيّر شيئاً في أي نتيجة أخرى، وآمنة على آلة غير منتهية (لا تفعل شيئاً).
     */
    fun noteCrashDialogAfterExit(
        crashDialogVisible: Boolean,
        nowMs: Long
    ): TickResult {
        if (state == State.FINISHED &&
            finishReason == FinishReason.EXITED_UNEXPECTEDLY &&
            crashDialogVisible
        ) {
            finish(FinishReason.CRASHED)
        }
        return TickResult(state, finishReason, currentAliveMs(nowMs))
    }

    private fun currentAliveMs(nowMs: Long): Long {
        val firstSeen = firstSeenAtMs ?: return 0L
        val lastSeen = lastSeenForegroundAtMs ?: return 0L
        return if (state == State.FINISHED && finishReason == FinishReason.ALIVE) {
            watchDurationMs
        } else {
            (lastSeen - firstSeen).coerceAtLeast(0L)
        }
    }

    private fun finish(reason: FinishReason) {
        finishReason = reason
        state = State.FINISHED
    }
}
