package com.example.executor

import androidx.core.content.edit

import android.content.Context

/**
 * Slice 3 — survival & presence (pure logic, unit-testable).
 *
 * - [InterruptedTask]: persisted snapshot of a running plan so a
 *   process death mid-task is surfaced on return («توقفت عند الخطوة
 *   N، أكمل؟») instead of vanishing silently.
 * - [QueuePolicy]: offline queued commands expire / need
 *   re-confirmation instead of executing stale hours later.
 * - [NarrationPolicy]: throttled step narration decisions.
 */
data class InterruptedTask(
    val commandAr: String,
    val stepNumber: Int,
    val totalSteps: Int,
    val startedAtMs: Long,
    val updatedAtMs: Long,
    /** عناوين خطوات نجحت وتحققت فقط — لا نتائج ولا أسرار. */
    val confirmedStepsAr: List<String> = emptyList(),
    /** عنوان الخطوة التي لم يُؤكد إتمامها عند الانقطاع. */
    val unconfirmedStepAr: String = ""
) {
    fun describeAr(): String {
        val confirmed = confirmedStepsAr.lastOrNull()
            ?.let { "آخر خطوة مؤكدة: $it." }
            ?: "لا خطوة مؤكدة بعد."
        val unconfirmed = unconfirmedStepAr.takeIf { it.isNotBlank() }
            ?.let { "غير المؤكد: «$it» — قد يكون تم أو لم يتم." }
            ?: "لا خطوة معلّقة مسجلة."
        return "انقطعت مهمة «$commandAr» عند الخطوة $stepNumber من $totalSteps " +
            "(ربما ماتت العملية أو أُعيد تشغيل الجهاز). $confirmed $unconfirmed " +
            "الاستئناف يعيد ملاحظة الشاشة الحالية أولًا ولا يكرر المؤكد."
    }

    /**
     * أمر استئناف للنموذج صاحب القرار: لا إعادة من البداية ولا
     * تنفيذ أعمى. الخطوة غير المؤكدة تُعامل كاحتمال لا كواقع،
     * وأي خطوة حساسة باقية تمر بموافقاتها المعتادة.
     */
    fun resumeCommandAr(): String {
        val confirmed = if (confirmedStepsAr.isEmpty()) {
            "لا خطوات مؤكدة."
        } else {
            confirmedStepsAr.joinToString("؛ ", prefix = "خطوات مؤكدة لا تكررها أبدًا، خاصة الحساسة منها: ")
        }
        val unconfirmed = unconfirmedStepAr.takeIf { it.isNotBlank() }
            ?.let { "الخطوة غير المؤكدة «$it» قد تكون تمت أو لم تتم؛ تحقق منها من الشاشة الحالية قبل أي فعل ولا تفترض نتيجتها." }
            ?: "لا خطوة معلّقة مسجلة؛ تحقق من الشاشة الحالية أين وصل الهدف."
        return "استأنف بأمان المهمة المنقطعة التالية دون إعادة تنفيذها من البداية. " +
            "الهدف الأصلي: «$commandAr». $confirmed $unconfirmed " +
            "ابدأ بإعادة ملاحظة الشاشة الحالية، ثم قرر ما تبقى فقط؛ " +
            "إن كان الهدف قد تحقق فأخبرني ولا تنفذ شيئًا. " +
            "أي إجراء حساس باقٍ يحتاج موافقتي المعتادة، ولا تنفذ بلا ملاحظة حالية."
    }
}

object QueuePolicy {
    /** Older than this: never auto-execute; ask the user to re-send. */
    const val RECONFIRM_AFTER_MS: Long = 2L * 60 * 60 * 1000
    /** Older than this: expired outright. */
    const val EXPIRE_AFTER_MS: Long = 24L * 60 * 60 * 1000

    enum class Decision { EXECUTE, NEEDS_RECONFIRM, EXPIRED }

    fun decide(createdAtMs: Long, nowMs: Long): Decision {
        val age = nowMs - createdAtMs
        return when {
            age > EXPIRE_AFTER_MS -> Decision.EXPIRED
            age > RECONFIRM_AFTER_MS -> Decision.NEEDS_RECONFIRM
            else -> Decision.EXECUTE
        }
    }
}

object NarrationPolicy {
    const val MIN_GAP_MS: Long = 4_000

    /** Narrate a step start only if enabled and not too chatty. */
    fun shouldNarrate(enabled: Boolean, lastNarratedAtMs: Long, nowMs: Long): Boolean =
        enabled && nowMs - lastNarratedAtMs >= MIN_GAP_MS
}

/**
 * SharedPreferences-backed interrupted-task + narration store.
 *
 * يُحفظ فقط: الأمر الأصلي، رقم/عدد الخطوات، عناوين الخطوات
 * المؤكدة (حتى 10، مقصوصة)، وعنوان الخطوة غير المؤكدة، والوقتان.
 * لا تُحفظ لقطات شاشة ولا نصوص شاشة ولا نتائج موصّلات ولا مفاتيح
 * ولا كلمات مرور/رموز في هذه اللقطة.
 */
class TaskSurvivalStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun saveRunning(task: InterruptedTask) {
        prefs.edit {
            putString(KEY_COMMAND, task.commandAr)
            putInt(KEY_STEP, task.stepNumber)
            putInt(KEY_TOTAL, task.totalSteps)
            putLong(KEY_STARTED, task.startedAtMs)
            putLong(KEY_UPDATED, task.updatedAtMs)
            putString(KEY_CONFIRMED, sanitizeSteps(task.confirmedStepsAr).joinToString("\n"))
            putString(KEY_UNCONFIRMED, sanitizeStep(task.unconfirmedStepAr))
        }
    }

    fun loadInterrupted(): InterruptedTask? {
        val command = prefs.getString(KEY_COMMAND, null)?.takeIf { it.isNotBlank() }
            ?: return null
        return InterruptedTask(
            commandAr = command,
            stepNumber = prefs.getInt(KEY_STEP, 1),
            totalSteps = prefs.getInt(KEY_TOTAL, 1),
            startedAtMs = prefs.getLong(KEY_STARTED, 0L),
            updatedAtMs = prefs.getLong(KEY_UPDATED, 0L),
            confirmedStepsAr = prefs.getString(KEY_CONFIRMED, null)
                ?.lines()?.map(::sanitizeStep)?.filter { it.isNotBlank() }
                ?.takeLast(MAX_CONFIRMED_STEPS).orEmpty(),
            unconfirmedStepAr = sanitizeStep(prefs.getString(KEY_UNCONFIRMED, "").orEmpty())
        )
    }

    fun clear() {
        prefs.edit {
            remove(KEY_COMMAND)
            remove(KEY_STEP)
            remove(KEY_TOTAL)
            remove(KEY_STARTED)
            remove(KEY_UPDATED)
            remove(KEY_CONFIRMED)
            remove(KEY_UNCONFIRMED)
        }
    }

    fun isNarrationEnabled(): Boolean = prefs.getBoolean(KEY_NARRATION, false)

    fun setNarrationEnabled(enabled: Boolean) {
        prefs.edit {
            putBoolean(KEY_NARRATION, enabled)
        }
    }

    private fun sanitizeSteps(steps: List<String>): List<String> =
        steps.map(::sanitizeStep).filter { it.isNotBlank() }
            .takeLast(MAX_CONFIRMED_STEPS)

    private fun sanitizeStep(step: String): String =
        step.replace(Regex("[\\p{Cc}\\n\\r]"), " ")
            .replace(Regex("\\s+"), " ").trim().take(MAX_STEP_CHARS)

    private companion object {
        const val MAX_CONFIRMED_STEPS = 10
        const val MAX_STEP_CHARS = 120
        const val PREFS = "task_survival"
        const val KEY_COMMAND = "command"
        const val KEY_STEP = "step"
        const val KEY_TOTAL = "total"
        const val KEY_STARTED = "started"
        const val KEY_UPDATED = "updated"
        const val KEY_NARRATION = "narration_enabled"
        const val KEY_CONFIRMED = "confirmed_steps"
        const val KEY_UNCONFIRMED = "unconfirmed_step"
    }
}
