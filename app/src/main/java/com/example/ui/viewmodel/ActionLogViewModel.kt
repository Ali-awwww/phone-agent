package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.ActionLogEntity
import com.example.data.local.ActionLogRepository
import com.example.data.local.ActionStatus
import com.example.executor.CommandExecutor
import com.example.files.PhoneFileManager
import com.example.files.TrashItemRecord
import com.example.organizer.AppOrganizer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONObject

data class ActionLogUiState(
    val logs: List<ActionLogEntity> = emptyList(),
    val selectedFilter: ActionStatus? = null,
    val feedbackMessage: String? = null,
    val hasMoreLogs: Boolean = false,
    val totalCount: Int = 0,
    val trashItems: List<TrashItemRecord> = emptyList(),
    /**
     * 1.0.57: مهام مجمّعة من الخطوات المحمّلة المربوطة بمعرّف
     * مهمة + رؤوسها. التجميع من الصفحة المحمّلة فقط — «تحميل
     * المزيد» يوسّعها، ومهمة خطواتها خارج الصفحة قد تظهر
     * ناقصة حتى التحميل (حدّ معلن في الملاحظات).
     */
    val tasks: List<com.example.executor.TaskHistoryEntry> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class ActionLogViewModel(
    private val actionLogRepository: ActionLogRepository,
    private val appOrganizer: AppOrganizer,
    private val commandExecutor: CommandExecutor,
    private val phoneFileManager: PhoneFileManager? = null
) : ViewModel() {

    private val selectedFilter = MutableStateFlow<ActionStatus?>(null)
    private val feedbackMessage = MutableStateFlow<String?>(null)
    private val pageLimit = MutableStateFlow(ActionLogRepository.DEFAULT_PAGE_SIZE)
    private val trashItems = MutableStateFlow<List<TrashItemRecord>>(emptyList())

    val uiState: StateFlow<ActionLogUiState> = combine(
        combine(
            pageLimit.flatMapLatest { limit -> actionLogRepository.observePagedLogs(limit) },
            actionLogRepository.observeLogsCount(),
            selectedFilter,
            feedbackMessage,
            trashItems
        ) { logs, totalCount, filter, feedback, trash ->
            val filtered = if (filter == null) {
                logs
            } else {
                logs.filter { it.status == filter.name }
            }
            // التجميع من السجلات المحمّلة كاملة لا المصفّاة:
            // مرشح الحالة للعرض المسطّح فقط، لا يقطع مهمة.
            ActionLogUiState(
                logs = filtered,
                selectedFilter = filter,
                feedbackMessage = feedback,
                hasMoreLogs = totalCount > logs.size,
                totalCount = totalCount,
                trashItems = trash
            ) to logs
        },
        actionLogRepository.observeTaskRuns()
    ) { (base, loadedLogs), runs ->
        base.copy(
            tasks = com.example.executor.TaskHistory.group(loadedLogs, runs)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ActionLogUiState()
    )

    init {
        refreshTrashItems(purgeExpired = true)
    }

    fun setFilter(filter: ActionStatus?) {
        selectedFilter.value = filter
    }

    fun loadMoreLogs() {
        pageLimit.value += ActionLogRepository.DEFAULT_PAGE_SIZE
    }

    fun refreshTrashItems(purgeExpired: Boolean = false) {
        val fm = phoneFileManager ?: return
        viewModelScope.launch {
            if (purgeExpired) {
                runCatching { fm.purgeExpiredTrash() }
            }
            trashItems.value = runCatching { fm.listTrashItems() }.getOrDefault(emptyList())
        }
    }

    fun restoreTrashItem(id: String) {
        val fm = phoneFileManager ?: return
        viewModelScope.launch {
            // F7 (v1.0.24): استدعاءات السلة محمية — بعد إغلاق قاعدة البيانات
            // (أو أي عطل فيها) كان إدراج سجل التدقيق داخلها يرمي داخل
            // viewModelScope فيتسرّب الاستثناء إلى الاختبار التالي.
            val outcome = runCatching { fm.restoreTrashItem(id) }.getOrNull()
            trashItems.value = runCatching { fm.listTrashItems() }.getOrDefault(emptyList())
            feedbackMessage.value = outcome?.messageAr ?: "تعذّرت استعادة العنصر من سلة المهملات."
        }
    }

    fun restoreAllTrashItems() {
        val fm = phoneFileManager ?: return
        viewModelScope.launch {
            val outcome = runCatching { fm.restoreAllTrashItems() }.getOrNull()
            trashItems.value = runCatching { fm.listTrashItems() }.getOrDefault(emptyList())
            feedbackMessage.value = outcome?.messageAr ?: "تعذّرت استعادة عناصر سلة المهملات."
        }
    }

    fun permanentlyDeleteTrashItem(id: String) {
        val fm = phoneFileManager ?: return
        viewModelScope.launch {
            val deleted = runCatching { fm.permanentlyDeleteTrashItem(id) }.getOrNull()
            trashItems.value = runCatching { fm.listTrashItems() }.getOrDefault(emptyList())
            feedbackMessage.value = when (deleted) {
                true -> "تم الحذف النهائي للعنصر من سلة المهملات."
                false -> "العنصر غير موجود في سلة المهملات."
                null -> "تعذّر حذف العنصر من سلة المهملات."
            }
        }
    }

    fun emptyTrash() {
        val fm = phoneFileManager ?: return
        viewModelScope.launch {
            val outcome = runCatching { fm.emptyTrash() }.getOrNull()
            trashItems.value = runCatching { fm.listTrashItems() }.getOrDefault(emptyList())
            feedbackMessage.value = if (outcome == null) {
                "تعذّر إفراغ سلة المهملات."
            } else if (outcome.purgedCount > 0) {
                "تم إفراغ سلة المهملات وحذف ${outcome.purgedCount} عنصر نهائياً."
            } else {
                "سلة المهملات فارغة بالفعل."
            }
        }
    }

    fun undoAction(log: ActionLogEntity) {
        if (!log.canUndo || log.isUndone || log.undoPayload.isNullOrBlank()) return
        viewModelScope.launch {
            val success = runCatching {
                val json = JSONObject(log.undoPayload)
                when (json.optString("type")) {
                    "UNDO_MOVE_APP" -> {
                        val pkg = json.getString("packageName")
                        val prevFolder = json.getString("previousFolder")
                        appOrganizer.restoreAppFolder(pkg, prevFolder)
                        true
                    }
                    "UNDO_HIDE_APP" -> {
                        val pkg = json.getString("packageName")
                        val wasHidden = json.getBoolean("wasHidden")
                        appOrganizer.restoreAppHiddenState(pkg, wasHidden)
                        true
                    }
                    "CANCEL_REMINDER" -> {
                        val reminderId = json.getInt("reminderId")
                        val alarmCancelled = commandExecutor.cancelScheduledReminder(reminderId)
                        // v1.0.26 (96): a plan-step reminder now has a Room
                        // row (taskId in the undo payload) — cancel it too,
                        // or the boot rescheduler would resurrect the undone
                        // reminder from the surviving row. Old payloads
                        // (session-only, no taskId) have no row to cancel.
                        // v1.0.27 (118b/NB-4): mirror the executeStep
                        // rollback — success only when BOTH halves are
                        // cancelled. A session-only reminder counts as
                        // row-cancelled, exactly like the rollback's
                        // `?: true`.
                        val taskId = json.optLong("taskId", -1L)
                        val rowCancelled = if (taskId > 0) {
                            commandExecutor.cancelReminderTask(taskId)
                        } else {
                            true
                        }
                        alarmCancelled && rowCancelled
                    }
                    // v1.0.27 (117): revoke a graduated approval grant
                    // from its action-log row (the row was logged with
                    // canUndo + this payload when the grant was made;
                    // the button is the existing per-row undo button).
                    "REVOKE_GRANT" -> {
                        val fingerprint = json.getString("fingerprint")
                        commandExecutor.revokeGraduatedApproval(fingerprint)
                    }
                    "UNDO_FILE_TRASH" -> {
                        val fm = phoneFileManager ?: return@runCatching false
                        val arr = json.optJSONArray("trashIds") ?: return@runCatching false
                        val ids = buildList {
                            for (i in 0 until arr.length()) {
                                val id = arr.optString(i)
                                if (id.isNotBlank()) add(id)
                            }
                        }
                        if (ids.isEmpty()) return@runCatching false
                        val outcome = fm.restoreTrashItems(ids)
                        trashItems.value = runCatching { fm.listTrashItems() }.getOrDefault(emptyList())
                        outcome.restoredCount > 0
                    }
                    else -> false
                }
            }.getOrDefault(false)

            if (success) {
                actionLogRepository.markUndone(log.id)
                feedbackMessage.value = "تم التراجع عن الإجراء بأمان."
            } else {
                feedbackMessage.value = "تعذر التراجع عن هذا الإجراء."
            }
        }
    }

    fun clearAllLogs() {
        viewModelScope.launch {
            actionLogRepository.clearAll()
            feedbackMessage.value = "تم مسح سجل الأفعال."
        }
    }

    fun clearFeedback() {
        feedbackMessage.value = null
    }

    class Factory(
        private val actionLogRepository: ActionLogRepository,
        private val appOrganizer: AppOrganizer,
        private val commandExecutor: CommandExecutor,
        private val phoneFileManager: PhoneFileManager? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ActionLogViewModel(
                actionLogRepository = actionLogRepository,
                appOrganizer = appOrganizer,
                commandExecutor = commandExecutor,
                phoneFileManager = phoneFileManager
            ) as T
        }
    }
}
