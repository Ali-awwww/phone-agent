package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import com.example.update.ManualUpdateStatus
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.permissions.AgentPermissionItem
import com.example.permissions.AgentPermissionType
import com.example.permissions.PermissionHelper
import com.example.assistant.AssistantRoleHelper
import com.example.ui.components.ApplePanelCard
import com.example.ui.components.HadithOfDayCard
import com.example.ui.components.HadithOfDayDialog
import com.example.ui.theme.ApplePrimaryButton
import com.example.ui.theme.AppleSecondaryButton
import com.example.ui.theme.AppleTextAction
import com.example.ui.components.MemoryAndHabitsManagementSection
import com.example.ui.theme.AppleSeparator
import com.example.ui.theme.AppleTeal
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleCardSecondary
import com.example.ui.theme.AppleCardSurface
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary
import com.example.ui.theme.StatusCancelled
import com.example.ui.theme.StatusCyanInfoContainer
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusPendingContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.ui.viewmodel.PermissionsViewModel

@Composable
fun PermissionsScreen(
    viewModel: PermissionsViewModel,
    modifier: Modifier = Modifier
) {
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val habits by viewModel.habits.collectAsStateWithLifecycle()
    val isPrivacyMode by viewModel.isPrivacyModeEnabled.collectAsStateWithLifecycle()
    val predictiveLearningEnabled by viewModel.predictiveLearningEnabled.collectAsStateWithLifecycle()
    val anonymizedHabitGeminiConsent by viewModel.anonymizedHabitGeminiConsent.collectAsStateWithLifecycle()
    val morningRoutineApproved by viewModel.morningRoutineApproved.collectAsStateWithLifecycle()
    val assistantRoleAvailable by viewModel.assistantRoleAvailable.collectAsStateWithLifecycle()
    val assistantRoleHeld by viewModel.assistantRoleHeld.collectAsStateWithLifecycle()
    val grants by viewModel.grants.collectAsStateWithLifecycle()
    val wakeWordEnabled by viewModel.wakeWordEnabled.collectAsStateWithLifecycle()
    val wakeWordModelPresent by viewModel.wakeWordModelPresent.collectAsStateWithLifecycle()
    val wakeWordStatsAr by viewModel.wakeWordStatsAr.collectAsStateWithLifecycle()
    // v1.0.29 (arrow): السهم المرئي للتنفيذ — مفتاح الإظهار/الإخفاء.
    val arrowEnabled by viewModel.arrowEnabled.collectAsStateWithLifecycle()
    // v1.0.30 (145): جسر MCP عند الطلب فقط — الحالة من ViewModel.
    val mcpBridgeState by viewModel.mcpBridgeState.collectAsStateWithLifecycle()
    val hadithEnabled by viewModel.hadithEnabled.collectAsStateWithLifecycle()
    val hadithMorningHour by viewModel.hadithMorningHour.collectAsStateWithLifecycle()
    val hadithStatusAr by viewModel.hadithStatusAr.collectAsStateWithLifecycle()
    val todayHadith by viewModel.todayHadith.collectAsStateWithLifecycle()
    var showHadithDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var pendingRuntimeType by remember { mutableStateOf<AgentPermissionType?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // v1.0.29 (32): طلب دور المساعد الافتراضي — نافذة النظام فقط؛
    // النتيجة تُحدَّث عند العودة (الدور يمنحه المستخدم، لا التطبيق).
    val roleRequestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { viewModel.refreshAssistantRole() }

    val runtimePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted && pendingRuntimeType != null) {
            // إذا تم رفض الإذن نهائياً نفتح إعدادات التطبيق مباشرة ليتمكن المستخدم من تفعيله
            PermissionHelper.openPermissionSettings(context, pendingRuntimeType!!)
        }
        pendingRuntimeType = null
        viewModel.refresh()
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = stringResource(R.string.permissions_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = AppleTextPrimary
                        )
                        Text(
                            text = stringResource(R.string.permissions_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppleTextSecondary
                        )
                    }

                    IconButton(
                        onClick = { viewModel.refresh() },
                        modifier = Modifier.testTag("refresh_permissions_button")
                    ) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "تحديث حالة الأذونات",
                            tint = AppleTeal
                        )
                    }
                }
            }

            item {
                ApplePanelCard(
                    containerColor = AppleCardSurface,
                    borderColor = AppleTeal.copy(alpha = 0.45f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Apps,
                                contentDescription = null,
                                tint = AppleTeal,
                                modifier = Modifier.size(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text(
                                    text = stringResource(R.string.our_apps_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = AppleTextPrimary
                                )
                                Text(
                                    text = stringResource(R.string.our_apps_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AppleTextSecondary
                                )
                            }
                        }

                        Button(
                            onClick = {
                                PermissionHelper.openExternalBrowser(
                                    context,
                                    PermissionHelper.OUR_APPS_SHOWCASE_URL
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("our_apps_button"),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = com.example.ui.theme.AppleTeal,
                                contentColor = AppleTextPrimary
                            )
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.our_apps_button),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            item {
                val manualStatus by viewModel.manualUpdateStatus.collectAsStateWithLifecycle()
                UpdatesSectionCard(
                    currentVersion = viewModel.currentAppVersion,
                    status = manualStatus,
                    onCheckForUpdates = { viewModel.checkForUpdatesManually() },
                    onDownloadUpdate = { apkUrl ->
                        PermissionHelper.openExternalBrowser(context, apkUrl)
                    }
                )
            }

            // v1.0.29 (33): كلمة التنبيه «يا وكيل» — بطاقة جديدة.
            item {
                WakeWordCard(
                    enabled = wakeWordEnabled,
                    modelPresent = wakeWordModelPresent,
                    statsAr = wakeWordStatsAr,
                    onToggle = { viewModel.setWakeWordEnabled(it) }
                )
            }

            // v1.0.29 (arrow): السهم المرئي للتنفيذ — بطاقة جديدة.
            item {
                ExecutionArrowCard(
                    enabled = arrowEnabled,
                    onToggle = { viewModel.setArrowEnabled(it) }
                )
            }

            // v1.0.29 (32): المساعد الافتراضي — بطاقة جديدة.
            item {
                AssistantRoleCard(
                    available = assistantRoleAvailable,
                    held = assistantRoleHeld,
                    onRequestRole = {
                        val intent = AssistantRoleHelper.createRequestRoleIntent(context)
                        if (intent != null) {
                            roleRequestLauncher.launch(intent)
                        } else {
                            context.startActivity(AssistantRoleHelper.createDefaultAppsSettingsIntent())
                        }
                        viewModel.refreshAssistantRole()
                    },
                    onOpenDefaultAppsSettings = {
                        context.startActivity(AssistantRoleHelper.createDefaultAppsSettingsIntent())
                    }
                )
            }

            // v1.0.29 (36): حديث اليوم — بطاقة جديدة (مفتاح + ساعة
            // الصباح + حالة آخر إشعار + عرض حديث اليوم).
            item {
                HadithOfDayCard(
                    enabled = hadithEnabled,
                    morningHour = hadithMorningHour,
                    statusAr = hadithStatusAr,
                    todayHadith = todayHadith,
                    onToggle = { viewModel.setHadithEnabled(it) },
                    onHourChange = { viewModel.setHadithMorningHour(it) },
                    onShowToday = { showHadithDialog = true }
                )
            }

            item {
                ApplePanelCard(
                    containerColor = AppleCardSurface,
                    borderColor = if (isPrivacyMode) StatusSuccess.copy(alpha = 0.7f) else AppleTeal.copy(alpha = 0.45f),
                    modifier = Modifier.testTag("privacy_mode_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = if (isPrivacyMode) StatusSuccess else AppleTeal,
                                    modifier = Modifier.size(28.dp)
                                )
                                Column(modifier = Modifier.weight(1f, fill = false)) {
                                    Text(
                                        text = stringResource(R.string.privacy_mode_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = AppleTextPrimary
                                    )
                                    Text(
                                        text = stringResource(R.string.privacy_mode_subtitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AppleTextSecondary
                                    )
                                }
                            }

                            Switch(
                                checked = isPrivacyMode,
                                onCheckedChange = { viewModel.setPrivacyMode(it) },
                                modifier = Modifier.testTag("privacy_mode_switch")
                            )
                        }

                        Surface(
                            shape = androidx.compose.foundation.shape.CircleShape,
                            color = if (isPrivacyMode) StatusSuccessContainer else StatusPendingContainer,
                            border = BorderStroke(
                                0.8.dp,
                                if (isPrivacyMode) StatusSuccess.copy(alpha = 0.7f) else StatusPending.copy(alpha = 0.7f)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (isPrivacyMode) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = StatusSuccess,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Text(
                                    text = if (isPrivacyMode) {
                                        stringResource(R.string.privacy_mode_enabled_badge)
                                    } else {
                                        stringResource(R.string.privacy_mode_disabled_badge)
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isPrivacyMode) StatusSuccess else StatusPending,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.privacy_mode_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppleTextSecondary
                        )
                    }
                }
            }

            item {
                MemoryAndHabitsManagementSection(
                    memories = memories,
                    habits = habits,
                    isPrivacyModeEnabled = isPrivacyMode,
                    predictiveLearningEnabled = predictiveLearningEnabled,
                    anonymizedHabitGeminiConsent = anonymizedHabitGeminiConsent,
                    morningRoutineApproved = morningRoutineApproved,
                    onTogglePredictiveLearning = { viewModel.setPredictiveLearningEnabled(it) },
                    onToggleAnonymizedGeminiConsent = { viewModel.setAnonymizedHabitGeminiConsent(it) },
                    onResetMorningRoutineApproval = { viewModel.resetMorningRoutineApproval() },
                    onForgetMemoryFact = { id -> viewModel.forgetMemoryFact(id) },
                    onClearAllMemory = { viewModel.clearAllUserMemory() },
                    onClearAllHabits = { viewModel.clearAllHabits() }
                )
            }

            // v1.0.29 (161): إدارة المنح — قائمة منح التدرّج مع إبطال لكل منحة.
            item {
                GrantsManagementCard(
                    grants = grants,
                    grantDisplayName = { viewModel.grantDisplayName(it) },
                    onRevokeGrant = { viewModel.revokeGrant(it) }
                )
            }

            // v1.0.30 (145 — جسر MCP عند الطلب فقط): لا خادم دائم؛
            // يُشغَّل من هنا فقط ويتوقف من هنا، ويستمع على هذا الجهاز
            // فقط. الرمز يُولَّد لكل جلسة — لا تشاركه إلا مع أداة تثق بها.
            item {
                ApplePanelCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "جسر MCP (عند الطلب فقط)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = AppleTextPrimary,
                            softWrap = true,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            text = "يسمح لأداة خارجية على هذا الجهاز بقراءة الشاشة وفتح تطبيق عبر الجسر. لا خادم دائم: يعمل فقط بينما تتركه مشغّلاً هنا، ويتوقف نهائياً عند الإيقاف. الإجراءات التي تحتاج موافقتك (كإرسال رسالة) لا تُعرض عبر الجسر أبداً.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppleTextSecondary,
                            softWrap = true,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (mcpBridgeState.running) {
                            Text(
                                text = "يعمل الآن — المنفذ: ${mcpBridgeState.port}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppleTextPrimary,
                                softWrap = true,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Text(
                                text = "الرمز: ${mcpBridgeState.token}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppleTextPrimary,
                                softWrap = true,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Button(
                                onClick = { viewModel.stopMcpBridge() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("stop_mcp_bridge_button"),
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AppleTeal,
                                    contentColor = AppleTextPrimary
                                )
                            ) {
                                Text("إيقاف الجسر", fontWeight = FontWeight.Bold, softWrap = true)
                            }
                        } else {
                            Button(
                                onClick = { viewModel.startMcpBridge() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("start_mcp_bridge_button"),
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AppleTeal,
                                    contentColor = AppleTextPrimary
                                )
                            ) {
                                Text("تشغيل الجسر", fontWeight = FontWeight.Bold, softWrap = true)
                            }
                        }
                    }
                }
            }

            item {
                ApplePanelCard(
                    containerColor = StatusCyanInfoContainer,
                    borderColor = AppleTeal.copy(alpha = 0.4f)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = AppleTeal,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = "خصوصيتك أولاً: تحفظ سجلاتك وإعدادات المجلدات محلياً على جهازك، ولا يتم تنفيذ أي إجراء حساس دون موافقتك.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppleTextPrimary,
                            softWrap = true,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }

            items(permissions, key = { it.type.name }) { item ->
                PermissionItemCard(
                    item = item,
                    onEnableClick = {
                        when {
                            item.type == AgentPermissionType.MICROPHONE && !item.isGranted -> {
                                pendingRuntimeType = AgentPermissionType.MICROPHONE
                                runtimePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                            item.type == AgentPermissionType.NOTIFICATIONS &&
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !item.isGranted -> {
                                pendingRuntimeType = AgentPermissionType.NOTIFICATIONS
                                runtimePermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            else -> {
                                PermissionHelper.openPermissionSettings(context, item.type)
                            }
                        }
                    }
                )
            }

            item {
                ApplePanelCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "كيف تفعّل خدمة إمكانية الوصول خطوة بخطوة؟",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = AppleTextPrimary
                        )
                        Text(
                            text = "1. اضغط على «تفعيل الآن» بجانب خدمة إمكانية الوصول.\n" +
                                "2. اختر «التطبيقات المثبتة» أو ابحث عن «وكيل الهاتف - المساعد الذكي».\n" +
                                "3. فعّل المفتاح ثم اضغط «سماح» للتأكيد.\n" +
                                "4. عد للتطبيق وستتغير الحالة تلقائياً إلى «مفعّل».",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppleTextSecondary
                        )
                    }
                }
            }
        }
    // v1.0.29 (36): حوار حديث اليوم — من بطاقة حديث اليوم.
    if (showHadithDialog) {
        todayHadith?.let { hadith ->
            HadithOfDayDialog(
                hadith = hadith,
                onDismiss = { showHadithDialog = false }
            )
        }
    }

    }
}

@Composable
private fun PermissionItemCard(
    item: AgentPermissionItem,
    onEnableClick: () -> Unit
) {
    val icon = when (item.type) {
        AgentPermissionType.ACCESSIBILITY -> Icons.Rounded.AccessibilityNew
        AgentPermissionType.OVERLAY -> Icons.Rounded.Layers
        AgentPermissionType.QUERY_ALL_PACKAGES -> Icons.Rounded.Apps
        AgentPermissionType.USAGE_ACCESS -> Icons.Rounded.BarChart
        AgentPermissionType.MICROPHONE -> Icons.Rounded.Mic
        AgentPermissionType.NOTIFICATIONS -> Icons.Rounded.NotificationsActive
        AgentPermissionType.EXACT_ALARMS -> Icons.Rounded.Alarm
        AgentPermissionType.STORAGE_ALL_FILES -> Icons.Rounded.FolderOpen
    }

    ApplePanelCard(
        borderColor = if (item.isGranted) StatusSuccess.copy(alpha = 0.6f) else AppleSeparator
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = AppleTeal,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = item.titleAr,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = AppleTextPrimary,
                        softWrap = true,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                Surface(
                    shape = androidx.compose.foundation.shape.CircleShape,
                    color = if (item.isGranted) StatusSuccessContainer else StatusPendingContainer,
                    border = BorderStroke(
                        0.8.dp,
                        if (item.isGranted) StatusSuccess.copy(alpha = 0.7f) else StatusPending.copy(alpha = 0.7f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (item.isGranted) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = StatusSuccess,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = if (item.isGranted) {
                                stringResource(R.string.permission_enabled)
                            } else {
                                stringResource(R.string.permission_disabled)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (item.isGranted) StatusSuccess else StatusPending,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }

            Text(
                text = item.explanationAr,
                style = MaterialTheme.typography.bodyMedium,
                color = AppleTextSecondary
            )

            if (!item.isGranted) {
                Button(
                    onClick = onEnableClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("enable_perm_${item.type.name}"),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = com.example.ui.theme.AppleTeal,
                        contentColor = AppleTextPrimary
                    )
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.permission_enable_button), fontWeight = FontWeight.Bold)
                }
            } else {
                OutlinedButton(
                    onClick = onEnableClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_perm_${item.type.name}"),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, AppleSeparator)
                ) {
                    Text(stringResource(R.string.permission_settings_button), color = AppleTeal)
                }
            }
        }
    }
}

@Composable
private fun UpdatesSectionCard(
    currentVersion: String,
    status: ManualUpdateStatus,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    ApplePanelCard(
        containerColor = AppleCardSurface,
        borderColor = AppleTeal.copy(alpha = 0.5f),
        modifier = modifier.testTag("updates_section_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // v1.0.29 text-wrap fix (Ali's screenshot): the header Row
            // holds icon + title ONLY. The check button sits BELOW the
            // title, full-width — it never squeezes the title again, so
            // «التحديثات» can never break mid-word, and the description
            // below has the whole card width and wraps freely.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = AppleTeal,
                    modifier = Modifier.size(28.dp)
                )
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = "التحديثات",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = AppleTextPrimary,
                        softWrap = true
                    )
                    Text(
                        text = "الإصدار الحالي: v$currentVersion",
                        style = MaterialTheme.typography.bodySmall,
                        color = AppleTextSecondary,
                        softWrap = true
                    )
                }
            }

            ApplePrimaryButton(
                text = if (status is ManualUpdateStatus.Checking) "جارٍ الفحص..." else "التحقق من وجود تحديث",
                onClick = onCheckForUpdates,
                enabled = status !is ManualUpdateStatus.Checking,
                modifier = Modifier.testTag("check_update_manual_button")
            )

            when (status) {
                is ManualUpdateStatus.Idle -> {
                    Text(
                        text = "يتم التحقق تلقائياً من التحديثات يومياً عبر معرض التطبيقات. يمكنك أيضاً الفحص يدوياً في أي وقت.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AppleTextSecondary,
                        softWrap = true
                    )
                }
                is ManualUpdateStatus.Checking -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                        color = AppleCardSecondary,
                        border = BorderStroke(0.8.dp, AppleSeparator)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = AppleTeal
                            )
                            Text(
                                text = "جارٍ الاتصال بمعرض التطبيقات والتحقق من التحديثات...",
                                style = MaterialTheme.typography.bodySmall,
                                color = AppleTeal,
                                softWrap = true,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    }
                }
                is ManualUpdateStatus.UpToDate -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                        color = StatusSuccessContainer,
                        border = BorderStroke(0.8.dp, StatusSuccess.copy(alpha = 0.7f))
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = StatusSuccess,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "أنت تستخدم أحدث إصدار متاح (v${status.currentVersion}).",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = StatusSuccess,
                                softWrap = true,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    }
                }
                is ManualUpdateStatus.UpdateAvailable -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                        color = StatusSuccessContainer,
                        border = BorderStroke(1.dp, StatusSuccess)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = StatusSuccess,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "يوجد تحديث جديد: ${status.info.latestVersion}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = StatusSuccess,
                                    softWrap = true,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                            Text(
                                text = status.info.changelogLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = AppleTextPrimary
                            )
                            Button(
                                onClick = { onDownloadUpdate(status.info.apkUrl) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("manual_download_update_button"),
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = com.example.ui.theme.AppleTeal,
                                    contentColor = AppleTextPrimary
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("تحديث الآن (تنزيل APK)", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                is ManualUpdateStatus.Error -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                        color = com.example.ui.theme.StatusCancelledContainer,
                        border = BorderStroke(0.8.dp, com.example.ui.theme.StatusCancelled.copy(alpha = 0.7f))
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = com.example.ui.theme.StatusCancelled,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = status.messageAr,
                                style = MaterialTheme.typography.bodySmall,
                                color = com.example.ui.theme.StatusCancelled,
                                softWrap = true,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    }
                }
            }
        }
    }
}


// ---------- v1.0.29 (32): المساعد الافتراضي ----------
//
// Long-press home opens the agent — but ONLY after Ali picks the app
// once in system settings. HONEST LIMIT (BUILD-1.0.29.md): the app
// cannot grant itself the role; this card only launches the system
// request dialog (RoleManager) or opens the default-apps settings.
// Text-wrap-guard: Column layout — title, description, note, then the
// button full-width below; nothing squeezes anything.
@Composable
private fun AssistantRoleCard(
    available: Boolean,
    held: Boolean,
    onRequestRole: () -> Unit,
    onOpenDefaultAppsSettings: () -> Unit
) {
    ApplePanelCard(
        containerColor = AppleCardSurface,
        borderColor = if (held) StatusSuccess.copy(alpha = 0.6f) else AppleTeal.copy(alpha = 0.45f),
        modifier = Modifier.testTag("assistant_role_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Apps,
                    contentDescription = null,
                    tint = if (held) StatusSuccess else AppleTeal,
                    modifier = Modifier.size(28.dp)
                )
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = stringResource(R.string.assistant_role_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = AppleTextPrimary,
                        softWrap = true
                    )
                    Text(
                        text = stringResource(R.string.assistant_role_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = AppleTextSecondary,
                        softWrap = true
                    )
                }
                Surface(
                    shape = androidx.compose.foundation.shape.CircleShape,
                    color = if (held) StatusSuccessContainer else StatusPendingContainer,
                    border = BorderStroke(
                        0.8.dp,
                        if (held) StatusSuccess.copy(alpha = 0.7f) else StatusPending.copy(alpha = 0.7f)
                    )
                ) {
                    Text(
                        text = if (held) stringResource(R.string.assistant_role_held_badge)
                        else stringResource(R.string.assistant_role_not_held_badge),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (held) StatusSuccess else StatusPending,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = stringResource(R.string.assistant_role_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = AppleTextSecondary,
                softWrap = true
            )

            Text(
                text = stringResource(R.string.assistant_role_limit_note),
                style = MaterialTheme.typography.bodySmall,
                color = AppleTextSecondary,
                softWrap = true
            )

            if (held) {
                AppleSecondaryButton(
                    text = stringResource(R.string.assistant_role_open_settings_button),
                    onClick = onOpenDefaultAppsSettings
                )
            } else if (available) {
                ApplePrimaryButton(
                    text = stringResource(R.string.assistant_role_set_button),
                    onClick = onRequestRole,
                    modifier = Modifier.testTag("request_assistant_role_button")
                )
            } else {
                AppleSecondaryButton(
                    text = stringResource(R.string.assistant_role_open_settings_button),
                    onClick = onOpenDefaultAppsSettings
                )
            }
        }
    }
}

// ---------- v1.0.29 (161): إدارة المنح ----------
//
// Claude Code `/permissions` style: every graduated grant (SESSION +
// ALWAYS) listed with a per-grant revoke. ONCE approvals never appear
// here — they are spent by their own step and never stored.
@Composable
private fun GrantsManagementCard(
    grants: List<com.example.policy.GraduatedApprovalStore.Grant>,
    grantDisplayName: (String) -> String,
    onRevokeGrant: (String) -> Unit
) {
    ApplePanelCard(
        containerColor = AppleCardSurface,
        borderColor = AppleTeal.copy(alpha = 0.45f),
        modifier = Modifier.testTag("grants_management_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.grants_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = AppleTextPrimary,
                softWrap = true
            )
            Text(
                text = stringResource(R.string.grants_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = AppleTextSecondary,
                softWrap = true
            )
            if (grants.isEmpty()) {
                Text(
                    text = stringResource(R.string.grants_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppleTextSecondary,
                    softWrap = true
                )
            } else {
                grants.forEach { grant ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = grantDisplayName(grant.fingerprint),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = AppleTextPrimary,
                                softWrap = true
                            )
                            Text(
                                text = if (grant.scope == com.example.policy.ApprovalScope.ALWAYS)
                                    stringResource(R.string.grants_always_badge)
                                else
                                    stringResource(R.string.grants_session_badge),
                                style = MaterialTheme.typography.bodySmall,
                                color = AppleTextSecondary,
                                softWrap = true
                            )
                        }
                        AppleTextAction(
                            text = stringResource(R.string.grants_revoke_button),
                            onClick = { onRevokeGrant(grant.fingerprint) },
                            tint = StatusCancelled
                        )
                    }
                }
            }
        }
    }
}

// ---------- v1.0.29 (33): كلمة التنبيه «يا وكيل» ----------
//
// المفتاح + الحالة الصريحة. لا يوجد "استماع وهمي": إن لم يوجد نموذج
// مدرَّب بعد يظهر «النموذج غير موجود» ولا تمسك الخدمة الميكروفون.
// الكشف على الجهاز فقط — لا يُرسَل أي صوت إلى أي خادم.
// Text-wrap-guard: Column — العنوان ثم الوصف ثم المفتاح أسفله.
@Composable
private fun WakeWordCard(
    enabled: Boolean,
    modelPresent: Boolean,
    statsAr: String,
    onToggle: (Boolean) -> Unit
) {
    ApplePanelCard(
        containerColor = AppleCardSurface,
        borderColor = if (enabled && modelPresent) StatusSuccess.copy(alpha = 0.6f)
        else AppleTeal.copy(alpha = 0.45f),
        modifier = Modifier.testTag("wake_word_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = null,
                    tint = if (enabled && modelPresent) StatusSuccess else AppleTeal,
                    modifier = Modifier.size(28.dp)
                )
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = stringResource(R.string.wakeword_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = AppleTextPrimary,
                        softWrap = true
                    )
                    Text(
                        text = stringResource(R.string.wakeword_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = AppleTextSecondary,
                        softWrap = true
                    )
                }
                Surface(
                    shape = androidx.compose.foundation.shape.CircleShape,
                    color = if (enabled && modelPresent) StatusSuccessContainer else StatusPendingContainer,
                    border = BorderStroke(
                        0.8.dp,
                        if (enabled && modelPresent) StatusSuccess.copy(alpha = 0.7f) else StatusPending.copy(alpha = 0.7f)
                    )
                ) {
                    Text(
                        text = when {
                            !enabled -> stringResource(R.string.wakeword_off_badge)
                            !modelPresent -> stringResource(R.string.wakeword_no_model_badge)
                            else -> stringResource(R.string.wakeword_on_badge)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (enabled && modelPresent) StatusSuccess else StatusPending,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = stringResource(R.string.wakeword_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = AppleTextSecondary,
                softWrap = true
            )

            if (enabled && !modelPresent) {
                Text(
                    text = stringResource(R.string.wakeword_no_model_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusPending,
                    softWrap = true
                )
            }

            if (statsAr.isNotBlank()) {
                Text(
                    text = statsAr,
                    style = MaterialTheme.typography.bodySmall,
                    color = AppleTextSecondary,
                    softWrap = true
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.wakeword_toggle_label),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = AppleTextPrimary,
                    softWrap = true,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("wake_word_switch")
                )
            }
        }
    }
}

@Composable
private fun ExecutionArrowCard(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit
) {
    // v1.0.29 (arrow): السهم المرئي للتنفيذ — مفتاح الإظهار/الإخفاء.
    // يظهر السهم أثناء التنفيذ فقط، ويشير إلى العنصر الذي سيعمل
    // عليه الوكيل قبل كل فعل؛ لا يلمس شيئاً ولا يغطّي الهدف.
    ApplePanelCard(
        containerColor = AppleCardSurface,
        borderColor = if (enabled) StatusSuccess.copy(alpha = 0.6f)
        else AppleTeal.copy(alpha = 0.45f),
        modifier = Modifier.testTag("execution_arrow_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Navigation,
                    contentDescription = null,
                    tint = if (enabled) StatusSuccess else AppleTeal,
                    modifier = Modifier.size(28.dp)
                )
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = stringResource(R.string.arrow_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = AppleTextPrimary,
                        softWrap = true
                    )
                    Text(
                        text = stringResource(R.string.arrow_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = AppleTextSecondary,
                        softWrap = true
                    )
                }
            }

            Text(
                text = stringResource(R.string.arrow_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = AppleTextSecondary,
                softWrap = true
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.arrow_toggle_label),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = AppleTextPrimary,
                    softWrap = true,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("execution_arrow_switch")
                )
            }
        }
    }
}
