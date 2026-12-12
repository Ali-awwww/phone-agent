package com.example.data.local

import com.example.security.PrivacyPreferences
import com.example.security.SensitiveDataScrubber
import kotlinx.coroutines.flow.Flow

class ActionLogRepository(
    private val dao: ActionLogDao,
    private val privacyPreferences: PrivacyPreferences? = null,
    private val taskRunDao: TaskRunDao? = null
) {
    val allLogs: Flow<List<ActionLogEntity>> = dao.observeAllLogs()

    fun observePagedLogs(limit: Int = DEFAULT_PAGE_SIZE): Flow<List<ActionLogEntity>> =
        dao.observePagedLogs(limit.coerceAtLeast(1))

    fun observeLogsCount(): Flow<Int> = dao.observeLogsCount()

    companion object {
        const val DEFAULT_PAGE_SIZE = 50
    }

    suspend fun logAction(
        title: String,
        details: String,
        status: ActionStatus,
        actionType: String,
        canUndo: Boolean = false,
        undoPayload: String? = null,
        taskId: String? = null
    ): Long {
        val isPrivacyOn = privacyPreferences?.isPrivacyModeEnabled() == true
        val scrubbedTitle = SensitiveDataScrubber.scrub(title)
        val finalDetails = if (isPrivacyOn) {
            "وضع الخصوصية مفعّل — أُخفيت التفاصيل لحماية خصوصيتك."
        } else {
            SensitiveDataScrubber.scrub(details)
        }
        val scrubbedUndo = undoPayload?.let { SensitiveDataScrubber.scrub(it) }

        // v1.0.25 (F7 root cause): the audit insert must never break the
        // operation it records. On a closed database dao.insertLog throws
        // IllegalStateException, which used to leak out of viewModelScope and
        // fail the task — the ViewModel-level runCatching in
        // ActionLogViewModel only wrapped the callers. Guard the insert
        // here, at the source: a failed audit returns -1L (never a valid
        // Room row id; the one caller that keeps the id, CommandsViewModel
        // L4290 pendingLogId (passed on as pendingApprovalLogId), only feeds
        // it back to updateStatus) instead of throwing.
        // v1.0.26 (100 — correction to the claim above as first written):
        // -1L is safe for a MISSING row because a Room update on a missing
        // row is a silent no-op — but NOT for a CLOSED database, where the
        // update query itself throws before ever reaching the row check.
        // That half is now covered too: updateStatus / markUndone /
        // clearAll / getLogsSince are guarded with the same runCatching
        // pattern below (F2), so a -1L id is safe on both grounds.
        return runCatching {
            dao.insertLog(
                ActionLogEntity(
                    timestamp = System.currentTimeMillis(),
                    title = scrubbedTitle,
                    details = finalDetails,
                    status = status.name,
                    actionType = actionType,
                    canUndo = canUndo,
                    undoPayload = scrubbedUndo,
                    isUndone = false,
                    taskId = taskId
                )
            )
        }.getOrDefault(-1L)
    }

    // v1.0.26 (F2 — same guard class as the F7 logAction fix in v1.0.25):
    // updateStatus / markUndone / clearAll / getLogsSince call the DAO
    // directly, so a database that closes between log creation and
    // approval/timeout (the approval flow calls updateStatus from
    // CommandsViewModel, the last call inside a withContext(NonCancellable)
    // finally block) would throw IllegalStateException out of the caller.
    // Guard them here, at the source, the same way logAction is guarded:
    // a failed audit write is a no-op (getLogsSince returns an empty list)
    // instead of throwing. Signatures unchanged.
    suspend fun updateStatus(id: Long, status: ActionStatus, canUndo: Boolean = false) {
        runCatching { dao.updateStatus(id, status.name, canUndo) }
    }

    suspend fun markUndone(id: Long) {
        runCatching { dao.markUndone(id, ActionStatus.UNDONE.name) }
    }

    suspend fun getLogsSince(sinceTimestamp: Long): List<ActionLogEntity> {
        return runCatching { dao.getLogsSince(sinceTimestamp) }.getOrDefault(emptyList())
    }

    suspend fun clearAll() {
        runCatching { dao.clearAllLogs() }
        // رؤوس المهام تحمل نص الأمر — تمسح مع السجل نفسه حتى
        // لا تبقى أوامر يتيمة بعد «مسح السجل».
        runCatching { taskRunDao?.clearAllRuns() }
    }

    /**
     * 1.0.57: تسجيل رأس تشغيل مهمة (الأمر + وقت البدء) لعرض
     * «المهام» المجمّع. نفس تنقية/خصوصية logAction، وفشل
     * الكتابة لا يكسر التنفيذ أبدًا.
     */
    suspend fun recordTaskRun(taskId: String, commandAr: String, startedAtMs: Long) {
        val runDao = taskRunDao ?: return
        val command = if (privacyPreferences?.isPrivacyModeEnabled() == true) {
            "وضع الخصوصية مفعّل — أُخفي الأمر لحماية خصوصيتك."
        } else {
            SensitiveDataScrubber.scrub(commandAr)
        }
        runCatching {
            runDao.insertRun(
                TaskRunEntity(
                    taskId = taskId,
                    commandAr = command,
                    startedAtMs = startedAtMs
                )
            )
        }
    }

    fun observeTaskRuns(): Flow<List<TaskRunEntity>> =
        taskRunDao?.observeAllRuns() ?: kotlinx.coroutines.flow.flowOf(emptyList())

    /**
     * 1.1.17: ختم سبب فشل/توقف المهمة على رأسها — اسما
     * فئة فقط من المتصل، وفشل الكتابة لا يكسر التنفيذ.
     */
    suspend fun recordTaskFailure(
        taskId: String,
        reasonName: String,
        stageName: String
    ) {
        runCatching {
            taskRunDao?.recordFailure(taskId, reasonName, stageName)
        }
    }

    /** رؤوس مهام منذ وقت — لبطاقة أسباب الفشل (30 يومًا). */
    suspend fun getTaskRunsSince(sinceMs: Long): List<TaskRunEntity> =
        runCatching {
            taskRunDao?.getRunsSince(sinceMs).orEmpty()
        }.getOrDefault(emptyList())
}
