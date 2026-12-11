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
    val updatedAtMs: Long
) {
    fun describeAr(): String =
        "توقفت مهمة «$commandAr» عند الخطوة $stepNumber من $totalSteps " +
            "(ربما أُغلق التطبيق أو قتله النظام). أعيد تنفيذها من البداية؟"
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

/** SharedPreferences-backed interrupted-task + narration store. */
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
            updatedAtMs = prefs.getLong(KEY_UPDATED, 0L)
        )
    }

    fun clear() {
        prefs.edit {
            remove(KEY_COMMAND)
            remove(KEY_STEP)
            remove(KEY_TOTAL)
            remove(KEY_STARTED)
            remove(KEY_UPDATED)
        }
    }

    fun isNarrationEnabled(): Boolean = prefs.getBoolean(KEY_NARRATION, false)

    fun setNarrationEnabled(enabled: Boolean) {
        prefs.edit {
            putBoolean(KEY_NARRATION, enabled)
        }
    }

    private companion object {
        const val PREFS = "task_survival"
        const val KEY_COMMAND = "command"
        const val KEY_STEP = "step"
        const val KEY_TOTAL = "total"
        const val KEY_STARTED = "started"
        const val KEY_UPDATED = "updated"
        const val KEY_NARRATION = "narration_enabled"
    }
}
