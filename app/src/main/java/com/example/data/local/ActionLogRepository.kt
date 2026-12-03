package com.example.data.local

import com.example.security.PrivacyPreferences
import com.example.security.SensitiveDataScrubber
import kotlinx.coroutines.flow.Flow

class ActionLogRepository(
    private val dao: ActionLogDao,
    private val privacyPreferences: PrivacyPreferences? = null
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
        undoPayload: String? = null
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
        // it back to updateStatus, which is a no-op for a missing row)
        // instead of throwing.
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
                    isUndone = false
                )
            )
        }.getOrDefault(-1L)
    }

    suspend fun updateStatus(id: Long, status: ActionStatus, canUndo: Boolean = false) {
        dao.updateStatus(id, status.name, canUndo)
    }

    suspend fun markUndone(id: Long) {
        dao.markUndone(id, ActionStatus.UNDONE.name)
    }

    suspend fun getLogsSince(sinceTimestamp: Long): List<ActionLogEntity> {
        return dao.getLogsSince(sinceTimestamp)
    }

    suspend fun clearAll() {
        dao.clearAllLogs()
    }
}
