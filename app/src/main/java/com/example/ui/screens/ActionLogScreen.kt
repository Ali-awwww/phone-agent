package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.AssignmentTurnedIn
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.ActionLogEntity
import com.example.data.local.ActionStatus
import com.example.ui.components.ApplePanelCard
import com.example.ui.components.GroupedSegment
import com.example.ui.components.uiNumber
import com.example.ui.components.uiDigits
import com.example.ui.components.uiNumber
import com.example.ui.components.EmptyState
import com.example.ui.components.TrashBinContent
import com.example.ui.theme.AppleSeparator
import com.example.ui.theme.AppleTeal
import com.example.ui.theme.AppleOnTeal
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleCardSecondary
import com.example.ui.theme.AppleCardSurface
import com.example.ui.theme.AppleTextSecondary
import com.example.ui.theme.StatusCancelled
import com.example.ui.theme.StatusCancelledContainer
import com.example.ui.theme.StatusCyanInfoContainer
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusPendingContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.ui.viewmodel.ActionLogViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.ali.theme.aliButtonShape
import com.ali.theme.aliAccentBorder
import com.ali.theme.aliCardBorderStroke
import com.ali.theme.aliChipShape
import com.ali.theme.aliPersonalityShape
import com.example.ui.theme.AppleAccentRule

private enum class LogSection { LOGS, TASKS, TRASH }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActionLogScreen(
    viewModel: ActionLogViewModel,
    modifier: Modifier = Modifier,
    // 1.0.57: إعادة تشغيل أمر مهمة سابقة كمسودة في حقل
    // الإدخال — لا تنفيذ تلقائي (درس المشاركة كمسودة).
    onRerunAsDraft: (String) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showClearLogsConfirmDialog by remember { mutableStateOf(false) }
    var section by remember { mutableStateOf(LogSection.LOGS) }
    // 1.0.58: بحث وفلتر نتيجة المهام — على المحمّل فقط.
    var taskQuery by remember { mutableStateOf("") }
    var taskOutcomeFilter by remember {
        mutableStateOf(com.example.executor.TaskOutcomeFilter.ALL)
    }
    val showTrashSection = section == LogSection.TRASH

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when (section) {
                        LogSection.TRASH -> "سلة المهملات المحلية"
                        LogSection.TASKS -> "المهام"
                        LogSection.LOGS -> stringResource(R.string.logs_title)
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = AppleTextPrimary,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!showTrashSection && state.logs.isNotEmpty()) {
                    TextButton(
                        shape = aliButtonShape(),
                        onClick = { showClearLogsConfirmDialog = true },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("clear_logs_button")
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = StatusCancelled)
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.logs_clear), color = StatusCancelled)
                    }
                }
            }
            AppleAccentRule()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = section == LogSection.LOGS,
                    onClick = { section = LogSection.LOGS },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("tab_action_logs"),
                    shape = aliChipShape(),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = AppleCardSurface,
                        labelColor = AppleTextPrimary,
                        selectedContainerColor = AppleTeal,
                        selectedLabelColor = AppleOnTeal
                    ),
                    border = aliCardBorderStroke() ?: (BorderStroke(0.8.dp, if (section == LogSection.LOGS) AppleTeal else AppleSeparator)),
                    leadingIcon = {
                        Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    label = { Text("الأفعال (" + uiNumber(state.totalCount) + ")", style = MaterialTheme.typography.labelMedium) }
                )
                FilterChip(
                    selected = section == LogSection.TASKS,
                    onClick = { section = LogSection.TASKS },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("tab_tasks"),
                    shape = aliChipShape(),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = AppleCardSurface,
                        labelColor = AppleTextPrimary,
                        selectedContainerColor = AppleTeal,
                        selectedLabelColor = AppleOnTeal
                    ),
                    border = aliCardBorderStroke() ?: (BorderStroke(0.8.dp, if (section == LogSection.TASKS) AppleTeal else AppleSeparator)),
                    leadingIcon = {
                        Icon(Icons.Rounded.AssignmentTurnedIn, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    label = { Text("المهام (" + uiNumber(state.tasks.size) + ")", style = MaterialTheme.typography.labelMedium) }
                )
                FilterChip(
                    selected = showTrashSection,
                    onClick = {
                        section = LogSection.TRASH
                        viewModel.refreshTrashItems(purgeExpired = true)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("tab_trash_bin"),
                    shape = aliChipShape(),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = AppleCardSurface,
                        labelColor = AppleTextPrimary,
                        selectedContainerColor = AppleTeal,
                        selectedLabelColor = AppleOnTeal
                    ),
                    border = aliCardBorderStroke() ?: (BorderStroke(0.8.dp, if (showTrashSection) AppleTeal else AppleSeparator)),
                    leadingIcon = {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    label = { Text("السلة (" + uiNumber(state.trashItems.size) + ")", style = MaterialTheme.typography.labelMedium) }
                )
            }

            if (showClearLogsConfirmDialog) {
                AlertDialog(
                    shape = aliPersonalityShape(28.dp),
                    onDismissRequest = { showClearLogsConfirmDialog = false },
                    containerColor = AppleCardSurface,
                    titleContentColor = StatusCancelled,
                    textContentColor = AppleTextPrimary,
                    title = {
                        Text(
                            text = "تأكيد مسح سجل التنفيذ",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    text = {
                        Text(
                            text = "سيتم حذف جميع سجلات التنفيذ السابقة نهائياً ولا يمكن التراجع عن ذلك. هل تريد المتابعة؟",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    confirmButton = {
                        Button(
                            border = aliAccentBorder(),
                            shape = aliButtonShape(),
                            onClick = {
                                showClearLogsConfirmDialog = false
                                viewModel.clearAllLogs()
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("confirm_clear_logs_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StatusCancelled,
                                contentColor = Color.White
                            )
                        ) {
                            Text("نعم، امسح السجل", fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        OutlinedButton(
                            shape = aliButtonShape(),
                            onClick = { showClearLogsConfirmDialog = false },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("cancel_clear_logs_button"),
                            border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleSeparator))
                        ) {
                            Text("إلغاء", color = AppleTextPrimary)
                        }
                    }
                )
            }

            if (section == LogSection.LOGS) {
                // FlowRow لا LazyRow: الشرائح الست كانت تنقصّ عند حافة
                // الشاشة وتختفي بلا مؤشر تمرير (لقطات 2026-12-11).
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    run {
                        FilterChip(
                            selected = state.selectedFilter == null,
                            onClick = { viewModel.setFilter(null) },
                            modifier = Modifier.heightIn(min = 48.dp),
                            shape = aliChipShape(),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = AppleCardSurface,
                                labelColor = AppleTextPrimary,
                                selectedContainerColor = AppleTeal,
                                selectedLabelColor = AppleOnTeal
                            ),
                            border = aliCardBorderStroke() ?: (BorderStroke(0.8.dp, if (state.selectedFilter == null) AppleTeal else AppleSeparator)),
                            label = { Text("الكل") }
                        )
                    }
                    val primaryStatuses = listOf(
                        ActionStatus.SUCCESS,
                        ActionStatus.UNVERIFIED,
                        ActionStatus.PENDING_APPROVAL,
                        ActionStatus.CANCELLED,
                        ActionStatus.FAILED
                    )
                    primaryStatuses.forEach { status ->
                        val selected = state.selectedFilter == status
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.setFilter(status) },
                            modifier = Modifier.heightIn(min = 48.dp),
                            shape = aliChipShape(),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = AppleCardSurface,
                                labelColor = AppleTextPrimary,
                                selectedContainerColor = AppleTeal,
                                selectedLabelColor = AppleOnTeal
                            ),
                            border = aliCardBorderStroke() ?: (BorderStroke(0.8.dp, if (selected) AppleTeal else AppleSeparator)),
                            label = { Text(status.labelAr) }
                        )
                    }
                }
            }

            state.feedbackMessage?.let { msg ->
                Surface(
                    shape = aliPersonalityShape(8.dp),
                    color = StatusCyanInfoContainer,
                    border = aliCardBorderStroke() ?: (BorderStroke(1.dp, AppleTeal))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppleTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            shape = aliButtonShape(),onClick = { viewModel.clearFeedback() }) {
                            Text("إغلاق", color = AppleTeal)
                        }
                    }
                }
            }

            if (section == LogSection.TASKS) {
                if (state.tasks.isEmpty()) {
                    EmptyState(
                        icon = Icons.Rounded.AssignmentTurnedIn,
                        message = "لا مهام مجمّعة بعد. المهام المنفذة من " +
                            "إصدار 1.0.56 فصاعدًا تظهر هنا بخطواتها " +
                            "ونتيجتها، والأقدم تبقى في «الأفعال».",
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    val filteredTasks = remember(
                        state.tasks, taskQuery, taskOutcomeFilter
                    ) {
                        com.example.executor.TaskHistory.filter(
                            state.tasks, taskQuery, taskOutcomeFilter
                        )
                    }
                    val taskStats = remember(state.tasks) {
                        com.example.executor.TaskHistory.successStats(
                            state.tasks, System.currentTimeMillis()
                        )
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("tasks_list"),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        item(key = "tasks_stats") {
                            ApplePanelCard {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement =
                                        Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = if (
                                            taskStats.successRatePercent != null
                                        ) {
                                            "نجاح آخر 30 يومًا: " +
                                                "\u2066${taskStats.successRatePercent}%\u2069 " +
                                                "(${taskStats.succeeded} من " +
                                                "${taskStats.totalTasks} مهمة)"
                                        } else {
                                            "إحصاء نجاح آخر 30 يومًا: " +
                                                "لا بيانات كافية بعد " +
                                                "(${taskStats.totalTasks} مهمة " +
                                                "محسوبة)"
                                        },
                                        style = MaterialTheme.typography
                                            .titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = AppleTextPrimary,
                                        modifier = Modifier
                                            .testTag("tasks_stats")
                                    )
                                    Text(
                                        text = "جزئية ${taskStats.partial} • " +
                                            "فاشلة ${taskStats.failed} • " +
                                            "ملغاة ${taskStats.cancelled} • " +
                                            "غير محسومة ${taskStats.other}. " +
                                            "يُحسب فقط ما له رأس مسجل " +
                                            "(من 1.0.57)؛ الأقدم بلا رأس " +
                                            "لا يدخل النسبة." +
                                            if (state.hasMoreLogs) {
                                                " والإحصاء والبحث على " +
                                                    "المحمّل حاليًا — «تحميل " +
                                                    "المزيد» يوسّعهما."
                                            } else {
                                                ""
                                            },
                                        style = MaterialTheme.typography
                                            .bodySmall,
                                        color = AppleTextSecondary
                                    )
                                }
                            }
                        }
                        item(key = "tasks_search") {
                            Column(
                                modifier = Modifier.padding(
                                    top = 10.dp, bottom = 10.dp
                                ),
                                verticalArrangement =
                                    Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = taskQuery,
                                    onValueChange = { taskQuery = it },
                                    modifier = Modifier.fillMaxWidth()
                                        .semantics {
                                            contentDescription =
                                                "بحث في المهام"
                                        }
                                        .testTag("tasks_search_field"),
                                    shape = aliButtonShape(),
                                    singleLine = true,
                                    placeholder = {
                                        Text("ابحث في أمر المهمة أو خطواتها…")
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Search,
                                            contentDescription = null
                                        )
                                    },
                                    trailingIcon = if (taskQuery.isNotEmpty()) {
                                        {
                                            IconButton(
                                                onClick = { taskQuery = "" },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("tasks_search_clear")
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Close,
                                                    contentDescription =
                                                        "مسح البحث"
                                                )
                                            }
                                        }
                                    } else {
                                        null
                                    }
                                )
                                FlowRow(
                                    horizontalArrangement =
                                        Arrangement.spacedBy(8.dp),
                                    verticalArrangement =
                                        Arrangement.spacedBy(8.dp)
                                ) {
                                    com.example.executor.TaskOutcomeFilter
                                        .entries.forEach { filter ->
                                            val selected =
                                                taskOutcomeFilter == filter
                                            FilterChip(
                                                selected = selected,
                                                onClick = {
                                                    taskOutcomeFilter = filter
                                                },
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag(
                                                        "task_filter_" +
                                                            filter.name.lowercase()
                                                    ),
                                                shape = aliChipShape(),
                                                colors = FilterChipDefaults
                                                    .filterChipColors(
                                                        containerColor =
                                                            AppleCardSurface,
                                                        labelColor =
                                                            AppleTextPrimary,
                                                        selectedContainerColor =
                                                            AppleTeal,
                                                        selectedLabelColor =
                                                            AppleOnTeal
                                                    ),
                                                border = aliCardBorderStroke()
                                                    ?: (BorderStroke(
                                                        0.8.dp,
                                                        if (selected) AppleTeal
                                                        else AppleSeparator
                                                    )),
                                                label = { Text(filter.labelAr) }
                                            )
                                        }
                                }
                            }
                        }
                        if (filteredTasks.isEmpty()) {
                            item(key = "tasks_filtered_empty") {
                                EmptyState(
                                    icon = Icons.Rounded.Search,
                                    message = "لا مهام تطابق البحث أو " +
                                        "الفلتر في المحمّل حاليًا" +
                                        if (state.hasMoreLogs) {
                                            " — جرّب «تحميل المزيد» " +
                                                "لتوسيع النطاق."
                                        } else {
                                            "."
                                        }
                                )
                            }
                        }
                        itemsIndexed(filteredTasks, key = { _, it -> it.taskId }) { index, task ->
                            GroupedSegment(index = index, count = filteredTasks.size) {
                                TaskHistoryCard(
                                    task = task,
                                    onUndoStep = { viewModel.undoAction(it) },
                                    onRerunAsDraft = onRerunAsDraft
                                )
                            }
                        }
                        if (state.hasMoreLogs) {
                            item(key = "load_more_tasks") {
                                OutlinedButton(
                                    onClick = { viewModel.loadMoreLogs() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .padding(top = 10.dp)
                                        .testTag("load_more_tasks_button"),
                                    shape = aliButtonShape(),
                                    border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleTeal))
                                ) {
                                    Text(
                                        text = "تحميل المزيد من السجل",
                                        color = AppleTeal,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (showTrashSection) {
                TrashBinContent(
                    items = state.trashItems,
                    onRestoreItem = { id -> viewModel.restoreTrashItem(id) },
                    onPermanentDeleteItem = { id -> viewModel.permanentlyDeleteTrashItem(id) },
                    onRestoreAll = { viewModel.restoreAllTrashItems() },
                    onEmptyTrash = { viewModel.emptyTrash() },
                    listMaxHeight = 520.dp,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("action_log_trash_section")
                )
            } else if (state.logs.isEmpty()) {
                EmptyState(
                    icon = Icons.Rounded.History,
                    message = stringResource(R.string.logs_empty),
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("action_logs_list"),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    itemsIndexed(state.logs, key = { _, it -> it.id }) { index, log ->
                        GroupedSegment(index = index, count = state.logs.size) {
                            ActionLogItemCard(
                                log = log,
                                onUndo = { viewModel.undoAction(log) }
                            )
                        }
                    }
                    if (state.hasMoreLogs) {
                        item(key = "load_more_logs") {
                            OutlinedButton(
                                onClick = { viewModel.loadMoreLogs() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .padding(top = 10.dp)
                                        .testTag("load_more_logs_button"),
                                shape = aliButtonShape(),
                                border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleTeal))
                            ) {
                                Text(
                                    text = "تحميل المزيد (${state.logs.size} / ${state.totalCount})",
                                    color = AppleTeal,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionLogItemCard(
    log: ActionLogEntity,
    onUndo: () -> Unit
) {
    val status = ActionStatus.fromName(log.status)
    val (bgColor, fgColor) = when (status) {
        ActionStatus.SUCCESS -> StatusSuccessContainer to StatusSuccess
        ActionStatus.PENDING_APPROVAL, ActionStatus.UNVERIFIED -> StatusPendingContainer to StatusPending
        ActionStatus.CANCELLED, ActionStatus.FAILED -> StatusCancelledContainer to StatusCancelled
        ActionStatus.UNDONE -> AppleCardSecondary to AppleTextSecondary
    }

    val formattedTime = remember(log.timestamp) {
        SimpleDateFormat("HH:mm - dd/MM/yyyy", Locale.forLanguageTag("ar-u-nu-latn"))
            .format(Date(log.timestamp))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = log.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = AppleTextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = androidx.compose.foundation.shape.CircleShape,
                    color = bgColor,
                    border = BorderStroke(0.8.dp, fgColor.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = status.labelAr,
                        style = MaterialTheme.typography.labelSmall,
                        color = fgColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (log.details.isNotBlank()) {
                Text(
                    text = log.details,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppleTextSecondary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = uiNumber(formattedTime),
                    style = MaterialTheme.typography.labelSmall,
                    color = AppleTextSecondary,
                    modifier = Modifier.weight(1f, fill = false)
                )

                if (log.canUndo && !log.isUndone) {
                    OutlinedButton(
                        onClick = onUndo,
                        shape = aliButtonShape(),
                        border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleTeal)),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("undo_action_${log.id}")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = null,
                            tint = AppleTeal,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.logs_undo), color = AppleTeal)
                    }
                }
            }
    }
}

/**
 * بطاقة مهمة مجمّعة (1.0.57): الأمر والنتيجة وعدد الخطوات،
 * وتوسيع يعرض الخطوات بترتيب التنفيذ وحالاتها. إعادة التشغيل
 * كمسودة فقط (لا تنفيذ تلقائي)، ومشاركة التقرير منقّاة.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskHistoryCard(
    task: com.example.executor.TaskHistoryEntry,
    onUndoStep: (ActionLogEntity) -> Unit,
    onRerunAsDraft: (String) -> Unit
) {
    var expanded by remember(task.taskId) { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val (bgColor, fgColor) = when (task.outcome) {
        com.example.executor.TaskOutcome.SUCCESS ->
            StatusSuccessContainer to StatusSuccess
        com.example.executor.TaskOutcome.PARTIAL,
        com.example.executor.TaskOutcome.UNVERIFIED,
        com.example.executor.TaskOutcome.PENDING_APPROVAL ->
            StatusPendingContainer to StatusPending
        com.example.executor.TaskOutcome.FAILED,
        com.example.executor.TaskOutcome.CANCELLED ->
            StatusCancelledContainer to StatusCancelled
        com.example.executor.TaskOutcome.UNDONE ->
            AppleCardSecondary to AppleTextSecondary
    }
    val timeFormat = remember {
        SimpleDateFormat("HH:mm - dd/MM/yyyy", Locale.forLanguageTag("ar-u-nu-latn"))
    }
    val startedText = remember(task.startedAtMs) {
        timeFormat.format(Date(task.startedAtMs))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = task.commandAr
                        ?: "أمر غير مسجل (مهمة قبل 1.0.57)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = AppleTextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = androidx.compose.foundation.shape.CircleShape,
                    color = bgColor,
                    border = BorderStroke(0.8.dp, fgColor.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = task.outcome.labelAr,
                        style = MaterialTheme.typography.labelSmall,
                        color = fgColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = buildString {
                    append(startedText)
                    append(" • ${task.steps.size} خطوة")
                    task.durationMs?.let {
                        append(
                            " • " +
                                com.example.executor.TaskHistory.durationAr(it)
                        )
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = AppleTextSecondary
            )

            if (expanded) {
                task.steps.forEachIndexed { index, step ->
                    val stepStatus = ActionStatus.fromName(step.status)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${index + 1}. ${step.title}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = AppleTextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stepStatus.labelAr,
                                style = MaterialTheme.typography.labelSmall,
                                color = AppleTextSecondary
                            )
                        }
                        if (step.details.isNotBlank()) {
                            Text(
                                text = step.details,
                                style = MaterialTheme.typography.bodySmall,
                                color = AppleTextSecondary
                            )
                        }
                        if (step.canUndo && !step.isUndone) {
                            OutlinedButton(
                                onClick = { onUndoStep(step) },
                                shape = aliButtonShape(),
                                border = aliAccentBorder()
                                    ?: (BorderStroke(1.dp, AppleTeal)),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("undo_action_${step.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                                    contentDescription = null,
                                    tint = AppleTeal,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.logs_undo), color = AppleTeal)
                            }
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { expanded = !expanded },
                    shape = aliButtonShape(),
                    border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleSeparator)),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("task_expand_${task.taskId}")
                ) {
                    Icon(
                        imageVector = if (expanded) {
                            Icons.Rounded.ExpandLess
                        } else {
                            Icons.Rounded.ExpandMore
                        },
                        contentDescription = null,
                        tint = AppleTextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (expanded) "إخفاء الخطوات" else "عرض الخطوات",
                        color = AppleTextPrimary
                    )
                }
                if (task.commandAr != null) {
                    OutlinedButton(
                        onClick = { onRerunAsDraft(task.commandAr) },
                        shape = aliButtonShape(),
                        border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleTeal)),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("task_rerun_${task.taskId}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay,
                            contentDescription = null,
                            tint = AppleTeal,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("إعادة كمسودة", color = AppleTeal)
                    }
                    // 1.0.61: تثبيت أمر المهمة كمفضلة من السجل أيضًا.
                    OutlinedButton(
                        onClick = {
                            val prefs = com.example.ui.ChatUiPreferences(context)
                            val result = com.example.ui.FavoriteCommands.add(
                                prefs.favoriteCommands(), task.commandAr
                            )
                            if (result is com.example.ui.FavoriteCommands.AddResult.Added) {
                                prefs.saveFavoriteCommands(result.favorites)
                            }
                            android.widget.Toast.makeText(
                                context,
                                com.example.ui.FavoriteCommands.addMessageAr(result),
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        },
                        shape = aliButtonShape(),
                        border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleSeparator)),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("task_pin_favorite_${task.taskId}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = AppleTeal,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("تثبيت كمفضلة", color = AppleTextPrimary)
                    }
                }
                OutlinedButton(
                    onClick = {
                        val report = com.example.executor.TaskHistory.reportAr(task) { ms ->
                            timeFormat.format(Date(ms))
                        }
                        val send = android.content.Intent(
                            android.content.Intent.ACTION_SEND
                        ).apply {
                            type = "text/plain"
                            putExtra(android.content.Intent.EXTRA_TEXT, report)
                        }
                        runCatching {
                            context.startActivity(
                                android.content.Intent.createChooser(
                                    send, "مشاركة تقرير المهمة"
                                )
                            )
                        }
                    },
                    shape = aliButtonShape(),
                    border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleSeparator)),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("task_share_${task.taskId}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        tint = AppleTextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("مشاركة", color = AppleTextPrimary)
                }
            }
    }
}
