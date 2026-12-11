package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.permissions.AgentPermissionType
import com.example.permissions.PermissionHelper
import com.example.model.AppFolder
import com.example.organizer.AppOrganizer
import com.example.organizer.InstalledAppInfo
import com.example.ui.components.ApplePanelCard
import com.example.ui.components.GroupedSegment
import com.example.ui.components.StatusKind
import com.example.ui.components.StatusPill
import com.example.ui.components.uiNumber
import com.example.ui.components.EmptyState
import com.example.ui.components.LoadingState
import com.example.ui.components.GameAccessibilityGateDialog
import com.example.ui.components.MarkdownText
import com.example.ui.components.PlayFeatureInfoDialog
import com.example.ui.components.PlayWithAgentPromoCard
import com.example.ui.theme.AppleBgNavy
import com.example.ui.theme.AppleSeparator
import com.example.ui.theme.AppleTeal
import com.example.ui.theme.AppleOnTeal
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTealSoft
import com.example.ui.theme.AppleCardSecondary
import com.example.ui.theme.AppleCardSurface
import com.example.ui.theme.AppleTextSecondary
import com.example.ui.theme.StatusCancelled
import com.example.ui.theme.StatusCyanInfoContainer
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusPendingContainer
import com.example.ui.viewmodel.AppsViewModel
import com.example.ui.viewmodel.SummarizeBlockedReason
import com.ali.theme.aliPersonalityShape
import com.ali.theme.aliAccentBorder
import com.ali.theme.aliButtonShape
import com.ali.theme.aliCardBorderStroke
import com.ali.theme.aliChipShape
import com.example.ui.theme.AppleAccentRule
import com.example.ui.components.DialogSecondaryAction

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppsScreen(
    viewModel: AppsViewModel,
    onStartGameplayFromApps: () -> Unit = {},
    onOpenPermissionsTab: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var moveDialogApp by remember { mutableStateOf<InstalledAppInfo?>(null) }
    var showPlayFeatureDialog by remember { mutableStateOf(false) }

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
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = stringResource(R.string.apps_title),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = AppleTextPrimary
                    )
                    AppleAccentRule()
                    Text(
                        text = uiNumber(state.filteredApps.size) + " تطبيق",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppleTextSecondary
                    )
                }

                FilterChip(
                    selected = state.showHiddenApps,
                    onClick = { viewModel.toggleShowHidden() },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_hidden_apps"),
                    shape = aliChipShape(),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = AppleCardSurface,
                        labelColor = AppleTextPrimary,
                        selectedContainerColor = AppleTeal,
                        selectedLabelColor = AppleOnTeal
                    ),
                    border = aliCardBorderStroke() ?: (BorderStroke(0.8.dp, if (state.showHiddenApps) AppleTeal else AppleSeparator)),
                    leadingIcon = {
                        Icon(
                            imageVector = if (state.showHiddenApps) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    label = {
                        Text(
                            if (state.showHiddenApps) stringResource(R.string.apps_hide_hidden)
                            else stringResource(R.string.apps_show_hidden)
                        )
                    }
                )
            }

            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::updateSearchQuery,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("apps_search_input"),
                placeholder = { Text(stringResource(R.string.apps_search_hint), color = AppleTextSecondary) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = AppleTeal) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AppleTeal,
                    unfocusedBorderColor = AppleSeparator.copy(alpha = 0.7f),
                    focusedContainerColor = AppleCardSurface,
                    unfocusedContainerColor = AppleCardSurface,
                    focusedTextColor = AppleTextPrimary,
                    unfocusedTextColor = AppleTextPrimary
                ),
                singleLine = true,
                shape = aliButtonShape()
            )

            // تنظيف الواجهة: التصنيف إجراء ثانوي، لا زر أساسي بعرض الشاشة.
            OutlinedButton(
                onClick = { viewModel.autoCategorizeWithGemini() },
                enabled = !state.isAutoCategorizing && state.allApps.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("auto_categorize_button"),
                shape = aliButtonShape(),
                border = aliAccentBorder() ?: BorderStroke(1.dp, AppleSeparator),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AppleTeal)
            ) {
                if (state.isAutoCategorizing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = AppleTextPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("جاري تصنيف التطبيقات بالذكاء الاصطناعي...", fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.apps_auto_categorize), fontWeight = FontWeight.Bold)
                }
            }

            state.statusMessage?.let { msg ->
                Surface(
                    shape = aliPersonalityShape(14.dp),
                    color = StatusCyanInfoContainer,
                    border = aliCardBorderStroke() ?: (BorderStroke(0.8.dp, AppleTeal.copy(alpha = 0.65f)))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppleTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        DialogSecondaryAction(onClick = { viewModel.clearStatusMessage() }) {
                            Text("حسناً", color = AppleTeal)
                        }
                    }
                }
            }

            // FlowRow لا LazyRow: شرائح المجلدات كانت تنقصّ عند حافة
            // الشاشة وتختفي بلا مؤشر تمرير (لقطات 2026-12-11).
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                run {
                    FilterChip(
                        selected = state.selectedFolder == null,
                        onClick = { viewModel.selectFolder(null) },
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = aliChipShape(),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = AppleCardSurface,
                            labelColor = AppleTextPrimary,
                            selectedContainerColor = AppleTeal,
                            selectedLabelColor = AppleOnTeal
                        ),
                        border = aliCardBorderStroke() ?: (BorderStroke(0.8.dp, if (state.selectedFolder == null) AppleTeal else AppleSeparator)),
                        leadingIcon = {
                            Icon(Icons.Rounded.Apps, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        label = { Text("الكل") }
                    )
                }
                AppFolder.entries.forEach { folder ->
                    val count = state.folderCounts[folder] ?: 0
                    val selected = state.selectedFolder == folder
                    FilterChip(
                        selected = selected,
                        onClick = { viewModel.selectFolder(folder) },
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = aliChipShape(),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = AppleCardSurface,
                            labelColor = AppleTextPrimary,
                            selectedContainerColor = AppleTeal,
                            selectedLabelColor = AppleOnTeal
                        ),
                        border = aliCardBorderStroke() ?: (BorderStroke(0.8.dp, if (selected) AppleTeal else AppleSeparator)),
                        leadingIcon = {
                            Icon(folder.icon, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        label = { Text("${folder.titleAr} ($count)") }
                    )
                }
            }

            if (state.isLoading) {
                LoadingState(
                    message = "جارٍ تحميل التطبيقات…",
                    modifier = Modifier.weight(1f)
                )
            } else if (state.filteredApps.isEmpty()) {
                EmptyState(
                    icon = Icons.Rounded.Apps,
                    message = "لا توجد تطبيقات مطابقة لبحثك في هذا المجلد.",
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    itemsIndexed(state.filteredApps, key = { _, it -> it.packageName }) { index, app ->
                        val onOpenApp = remember(app, viewModel, context) {
                            { viewModel.openApp(context, app) }
                        }
                        val onTrySummarize = remember(app, viewModel, context) {
                            {
                                if (!PermissionHelper.isAccessibilityEnabled(context)) {
                                    viewModel.setSummarizeBlockedReason(SummarizeBlockedReason.ACCESSIBILITY)
                                } else if (!PermissionHelper.isOverlayPermissionGranted(context)) {
                                    viewModel.setSummarizeBlockedReason(SummarizeBlockedReason.OVERLAY)
                                } else {
                                    viewModel.tryAndSummarizeApp(app)
                                }
                            }
                        }
                        val onMoveApp = remember(app) {
                            { moveDialogApp = app }
                        }
                        val onToggleHideApp = remember(app, viewModel) {
                            { viewModel.toggleHideApp(app) }
                        }
                        GroupedSegment(index = index, count = state.filteredApps.size) {
                            AppItemCard(
                                app = app,
                                onOpen = onOpenApp,
                                onTryAndSummarize = onTrySummarize,
                                onMoveClick = onMoveApp,
                                onToggleHide = onToggleHideApp
                            )
                        }
                    }
                }
            }
        }
    }

    moveDialogApp?.let { app ->
        AlertDialog(
            onDismissRequest = { moveDialogApp = null },
            containerColor = AppleCardSurface,
            shape = aliPersonalityShape(28.dp),
            title = { Text("نقل «${app.label}» إلى مجلد", color = AppleTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppFolder.entries.forEach { folder ->
                        FilledTonalButton(
                            border = aliAccentBorder(),
                            onClick = {
                                viewModel.moveAppToFolder(app, folder)
                                moveDialogApp = null
                            },
                            shape = aliButtonShape(),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = AppleCardSecondary,
                                contentColor = AppleTextPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(folder.icon, contentDescription = null, tint = AppleTeal)
                            Spacer(Modifier.width(8.dp))
                            Text(folder.titleAr)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                DialogSecondaryAction(onClick = { moveDialogApp = null }) {
                    Text("إغلاق", color = AppleTeal)
                }
            }
        )
    }

    state.summarizeBlockedReason?.let { blockedReason ->
        val title = when (blockedReason) {
            SummarizeBlockedReason.ACCESSIBILITY -> "إذن إمكانية الوصول مطلوب"
            SummarizeBlockedReason.OVERLAY -> "إذن العرض فوق التطبيقات مطلوب"
        }
        val message = when (blockedReason) {
            SummarizeBlockedReason.ACCESSIBILITY -> "فعّل إمكانية الوصول أولاً حتى يستطيع الوكيل قراءة شاشة التطبيق."
            SummarizeBlockedReason.OVERLAY -> "اسمح بالعرض فوق التطبيقات الأخرى حتى تظهر أزرار التحكم العائمة (إيقاف/استئناف/أكمل بنفسي) فوق التطبيق."
        }
        val buttonText = when (blockedReason) {
            SummarizeBlockedReason.ACCESSIBILITY -> "فتح إعدادات إمكانية الوصول"
            SummarizeBlockedReason.OVERLAY -> "فتح إعدادات العرض فوق التطبيقات"
        }
        AlertDialog(
            onDismissRequest = { viewModel.setSummarizeBlockedReason(null) },
            containerColor = AppleCardSurface,
            shape = aliPersonalityShape(28.dp),
            title = { Text(title, color = AppleTextPrimary) },
            text = { Text(message, color = AppleTextPrimary) },
            confirmButton = {
                Button(
                    border = aliAccentBorder(),
                    onClick = {
                        viewModel.setSummarizeBlockedReason(null)
                        val type = when (blockedReason) {
                            SummarizeBlockedReason.ACCESSIBILITY -> AgentPermissionType.ACCESSIBILITY
                            SummarizeBlockedReason.OVERLAY -> AgentPermissionType.OVERLAY
                        }
                        PermissionHelper.openPermissionSettings(context, type)
                    },
                    shape = aliButtonShape(),
                    colors = ButtonDefaults.buttonColors(containerColor = AppleTeal, contentColor = AppleOnTeal)
                ) {
                    Text(buttonText, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                DialogSecondaryAction(onClick = { viewModel.setSummarizeBlockedReason(null) }) {
                    Text("إلغاء", color = AppleTeal)
                }
            }
        )
    }

    if (state.summarizingAppName != null) {
        AlertDialog(
            onDismissRequest = { viewModel.cancelSummarizing() },
            containerColor = AppleCardSurface,
            shape = aliPersonalityShape(28.dp),
            title = { Text("جاري استكشاف وتلخيص «${state.summarizingAppName}»", color = AppleTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(color = AppleTeal)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = state.summarizingStep ?: "يفتح الوكيل التطبيق ويقرأ شاشته عبر Gemini لتلخيص محتواه بأمان...",
                                color = AppleTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "الزمن المنقضي: ${state.summarizingElapsedSeconds} ثانية",
                                style = MaterialTheme.typography.labelSmall,
                                color = AppleTextSecondary
                            )
                        }
                    }
                    Text(
                        text = "قد يستغرق التشغيل الكامل نحو دقيقتين، يمكنك الإلغاء في أي وقت.",
                        style = MaterialTheme.typography.labelSmall,
                        color = AppleTealSoft
                    )
                }
            },
            confirmButton = {
                Button(
                    border = aliAccentBorder(),
                    onClick = { viewModel.cancelSummarizing() },
                    shape = aliButtonShape(),
                    colors = ButtonDefaults.buttonColors(containerColor = StatusCancelled, contentColor = Color.White)
                ) {
                    Text("إلغاء", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    state.appSummaryResult?.let { (appName, summary) ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissSummaryDialog() },
            containerColor = AppleCardSurface,
            shape = aliPersonalityShape(28.dp),
            icon = { Icon(Icons.Rounded.Summarize, contentDescription = null, tint = AppleTeal) },
            title = { Text("ملخص تطبيق «$appName»", color = AppleTextPrimary) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MarkdownText(text = summary, color = AppleTextPrimary)
                }
            },
            confirmButton = {
                Button(
                    border = aliAccentBorder(),
                    onClick = { viewModel.dismissSummaryDialog() },
                    shape = aliButtonShape(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppleTeal,
                        contentColor = AppleOnTeal
                    )
                ) {
                    Text("تم", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showPlayFeatureDialog) {
        PlayFeatureInfoDialog(
            onDismiss = { showPlayFeatureDialog = false },
            onStartGameplay = {
                showPlayFeatureDialog = false
                onStartGameplayFromApps()
            },
            onOpenPermissions = {
                showPlayFeatureDialog = false
                onOpenPermissionsTab()
            }
        )
    }

    state.gameGateBlockedState?.let { (appLabel, explanationAr) ->
        GameAccessibilityGateDialog(
            appLabel = appLabel,
            explanationAr = explanationAr,
            onOpenAccessibilitySettings = {
                viewModel.dismissGameGateDialog()
                PermissionHelper.openPermissionSettings(context, AgentPermissionType.ACCESSIBILITY)
            },
            onOpenPermissionsTab = {
                viewModel.dismissGameGateDialog()
                onOpenPermissionsTab()
            },
            onDismiss = { viewModel.dismissGameGateDialog() }
        )
    }
}

@Composable
private fun AppItemCard(
    app: InstalledAppInfo,
    onOpen: () -> Unit,
    onTryAndSummarize: () -> Unit,
    onMoveClick: () -> Unit,
    onToggleHide: () -> Unit
) {
    // v1.0.35 (U-12): «read more» expansion for the app summary.
    var isSummaryExpanded by remember(app.packageName) { mutableStateOf(false) }
    // v1.0.35 fix round 2 (F1): لا نستخدم lineCount — فهو مقيّد بـ maxLines (3) من
    // الإطار نفسه فلا يتجاوز 3 أبداً. الإشارة الصحيحة هي hasVisualOverflow
    // (تُحسب من didExceedMaxLines، أي من ellipsis السطر الأخير الظاهر).
    var summaryOverflows by remember(app.packageName) { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppDrawableIcon(
                    packageName = app.packageName,
                    icon = app.icon,
                    label = app.label
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = AppleTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(text = app.folder.titleAr, kind = StatusKind.INFO)
                        if (app.isUnused) {
                            StatusPill(text = "غير مستخدم", kind = StatusKind.WARN)
                        }
                        if (app.isHidden) {
                            StatusPill(text = "مخفي", kind = StatusKind.NEUTRAL)
                        }
                    }
                }
            }

            if (!app.lastSummary.isNullOrBlank()) {
                Surface(
                    shape = aliPersonalityShape(8.dp),
                    color = AppleBgNavy,
                    border = aliCardBorderStroke() ?: (BorderStroke(1.dp, AppleSeparator))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = app.lastSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppleTextSecondary,
                            maxLines = if (isSummaryExpanded) Int.MAX_VALUE else 3,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { summaryOverflows = it.hasVisualOverflow },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp)
                        )
                        if (isSummaryExpanded || summaryOverflows) {
                            TextButton(
                                shape = aliButtonShape(),
                                onClick = { isSummaryExpanded = !isSummaryExpanded },
                                modifier = Modifier.heightIn(min = 48.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    text = if (isSummaryExpanded) "عرض أقل" else "عرض المزيد",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = AppleTeal
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    border = aliAccentBorder(),
                    onClick = onOpen,
                    shape = aliButtonShape(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppleTeal,
                        contentColor = AppleOnTeal
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.apps_open), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                FilledTonalButton(
                    border = aliAccentBorder(),
                    onClick = onTryAndSummarize,
                    shape = aliButtonShape(),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = AppleCardSecondary,
                        contentColor = AppleTeal
                    ),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(Icons.Rounded.Summarize, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.apps_try_and_summarize), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                // نقل/إخفاء أيقونتان بوصف صوتي كامل — صف إجراءات
                // واحد مرتب بدل صفين (1.0.76)، بلا حذف أي فعل.
                val moveFolderDesc = stringResource(R.string.apps_move_folder)
                val hideDesc = stringResource(R.string.apps_hide)
                val unhideDesc = stringResource(R.string.apps_unhide)
                OutlinedButton(
                    onClick = onMoveClick,
                    shape = aliButtonShape(),
                    border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleSeparator)),
                    modifier = Modifier
                        .width(52.dp)
                        .height(48.dp)
                        .semantics { contentDescription = moveFolderDesc },
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(Icons.Rounded.DriveFileMove, contentDescription = null, modifier = Modifier.size(20.dp), tint = AppleTextPrimary)
                }

                OutlinedButton(
                    onClick = onToggleHide,
                    shape = aliButtonShape(),
                    border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleSeparator)),
                    modifier = Modifier
                        .width(52.dp)
                        .height(48.dp)
                        .semantics {
                            contentDescription = if (app.isHidden) unhideDesc else hideDesc
                        },
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(
                        imageVector = if (app.isHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = AppleTextPrimary
                    )
                }
            }
    }
}

@Composable
private fun AppDrawableIcon(packageName: String, icon: ImageBitmap?, label: String) {
    val cachedBitmap = icon ?: AppOrganizer.getCachedIcon(packageName)
    val squircle = aliPersonalityShape(14.dp)
    if (cachedBitmap != null) {
        Image(
            bitmap = cachedBitmap,
            contentDescription = "أيقونة $label",
            modifier = Modifier
                .size(50.dp)
                .clip(squircle)
                .border(0.75.dp, AppleSeparator, squircle)
        )
    } else {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(squircle)
                .background(AppleCardSecondary)
                .border(0.75.dp, AppleSeparator, squircle),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Apps,
                contentDescription = "أيقونة $label",
                tint = AppleTeal
            )
        }
    }
}
