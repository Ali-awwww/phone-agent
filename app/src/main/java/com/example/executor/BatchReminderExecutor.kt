package com.example.executor

/**
 * Batch reminder execution, extracted for end-to-end proof (v1.0.30,
 * item 148 — remainder).
 *
 * v1.0.29 proved the router (one command → `CreateMultipleTasksOrReminders`
 * with 3 items) and the alarm-code uniqueness (3 row ids → 3 distinct
 * codes via `alarmRequestCodeForRowId`), but the Row + AlarmManager run
 * lived inside `CommandsViewModel`, which the harness cannot run. This
 * module is the extracted seam: pure logic over two narrow interfaces,
 * so the harness can prove with a fake store + a fake scheduler that
 * ONE command produces THREE Room rows AND THREE scheduled alarms —
 * the demonstrable proof the agent does not silently drop reminders
 * where Gemini does (RESEARCH-1.0.28 §148).
 *
 * Contract:
 * - Every item is attempted; one failing insert never drops the others.
 * - A scheduled alarm always carries the row's own code
 *   (`alarmCodeForRow`, production: `alarmRequestCodeForRowId` =
 *   `rowId.toInt()`), so equal due times still yield distinct alarms.
 * - A failed insert is reported on its own result — never silently
 *   swallowed, never counted as scheduled.
 */
data class BatchReminderItem(
    val title: String,
    val dueAtMillis: Long
)

/** Row store seam (production: Room `AgentTaskDao` insert). Null = the
 * row was not saved. */
interface ReminderRowStore {
    fun insert(title: String, dueAtMillis: Long): Long?
}

/** Alarm seam (production: `AlarmManager` exact-alarm scheduling).
 * Returns false when the alarm could not be scheduled. */
interface ReminderAlarmScheduler {
    fun schedule(rowId: Long, dueAtMillis: Long, requestCode: Int): Boolean
}

data class BatchReminderResult(
    val title: String,
    val rowId: Long?,
    val requestCode: Int?,
    val scheduled: Boolean
)

fun executeBatchReminders(
    items: List<BatchReminderItem>,
    store: ReminderRowStore,
    scheduler: ReminderAlarmScheduler,
    alarmCodeForRow: (Long) -> Int = { it.toInt() }
): List<BatchReminderResult> {
    return items.map { item ->
        val rowId = runCatching { store.insert(item.title, item.dueAtMillis) }.getOrNull()
        if (rowId == null) {
            BatchReminderResult(item.title, null, null, false)
        } else {
            val code = alarmCodeForRow(rowId)
            val scheduled = runCatching {
                scheduler.schedule(rowId, item.dueAtMillis, code)
            }.getOrDefault(false)
            BatchReminderResult(item.title, rowId, code, scheduled)
        }
    }
}
