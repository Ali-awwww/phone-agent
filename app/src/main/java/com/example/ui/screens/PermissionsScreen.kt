package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.AssignmentTurnedIn
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import com.example.update.ManualUpdateStatus
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.ui.components.DangerAction
import com.example.ui.components.GroupButtons
import com.example.ui.components.GroupDivider
import com.example.ui.components.GroupedContainer
import com.example.ui.components.PrimaryAction
import com.example.ui.components.SecondaryAction
import com.example.ui.components.SettingRow
import com.example.ui.components.SettingSwitchRow
import com.example.ui.components.StatRow
import com.example.ui.components.StatusKind
import com.example.ui.components.WhyExpander
import com.example.ui.components.uiNumber
import com.example.ui.components.HadithOfDayCard
import com.example.ui.components.HadithOfDayDialog
import com.example.ui.theme.ApplePrimaryButton
import com.example.ui.theme.AppleSecondaryButton
import com.example.ui.theme.AppleTextAction
import com.example.ui.components.MemoryAndHabitsManagementSection
import com.example.ui.theme.AppleSeparator
import com.example.ui.theme.AppleTeal
import com.example.ui.theme.AppleOnTeal
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleCardSecondary
import com.example.ui.theme.AppleCardSurface
import com.example.ui.theme.AppleTextSecondary
import com.example.ui.theme.StatusCancelled
import com.example.ui.theme.StatusCyanInfoContainer
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusPendingContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.ui.viewmodel.PermissionsViewModel
import com.ali.theme.AliLinearProgress
import com.ali.theme.aliPersonalityShape
import com.ali.theme.aliAccentBorder
import com.ali.theme.aliButtonShape
import com.ali.theme.aliCardBorderStroke
import com.example.ui.theme.AppleAccentRule
import kotlinx.coroutines.launch

@Composable
fun PermissionsScreen(
    viewModel: PermissionsViewModel,
    modifier: Modifier = Modifier,
    onOpenTestLoop: () -> Unit = {},
    onOpenBenchmark: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    onOpenWakeEnrollment: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onOpenUsage: () -> Unit = {},
    onOpenGuide: () -> Unit = {},
    onOpenLearned: () -> Unit = {},
    onOpenReliability: () -> Unit = {},
    onOpenPending: () -> Unit = {},
    onOpenGlobalSearch: () -> Unit = {},
    onOpenWeeklySummary: () -> Unit = {},
    onOpenProviders: () -> Unit = {},
    onOpenConnectors: () -> Unit = {},
    onOpenHealth: () -> Unit = {},
    onOpenGuidedSetup: () -> Unit = {},
    // مركز الإعدادات والأدوات (1.0.73): أقسام «حول» تُفتح
    // بقفزة لقسمها (lock/quiet/backup/retention/problem).
    onOpenAboutSection: (String) -> Unit = {},
    // 1.0.89 خريطة التطبيق: بطاقة بعينها تُصفّى ببحث
    // الإعدادات القائم وتُبرز (سماح دائم/اقتراحات لك).
    appMapHighlightId: String? = null
) {
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val habits by viewModel.habits.collectAsStateWithLifecycle()
    val isPrivacyMode by viewModel.isPrivacyModeEnabled.collectAsStateWithLifecycle()
    val predictiveLearningEnabled by viewModel.predictiveLearningEnabled.collectAsStateWithLifecycle()
    val morningRoutineApproved by viewModel.morningRoutineApproved.collectAsStateWithLifecycle()
    val assistantRoleAvailable by viewModel.assistantRoleAvailable.collectAsStateWithLifecycle()
    val assistantRoleHeld by viewModel.assistantRoleHeld.collectAsStateWithLifecycle()
    val grants by viewModel.grants.collectAsStateWithLifecycle()
    val wakeWordEnabled by viewModel.wakeWordEnabled.collectAsStateWithLifecycle()
    val wakeWordModelPresent by viewModel.wakeWordModelPresent.collectAsStateWithLifecycle()
    val wakeWordStatsAr by viewModel.wakeWordStatsAr.collectAsStateWithLifecycle()
    val wakeSensitivity by viewModel.wakeSensitivity.collectAsStateWithLifecycle()
    // v1.0.29 (arrow): السهم المرئي للتنفيذ — مفتاح الإظهار/الإخفاء.
    val arrowEnabled by viewModel.arrowEnabled.collectAsStateWithLifecycle()
    // v1.0.30 (145): جسر MCP عند الطلب فقط — الحالة من ViewModel.
    val mcpBridgeState by viewModel.mcpBridgeState.collectAsStateWithLifecycle()
    val hadithEnabled by viewModel.hadithEnabled.collectAsStateWithLifecycle()
    val hadithMorningHour by viewModel.hadithMorningHour.collectAsStateWithLifecycle()
    val hadithStatusAr by viewModel.hadithStatusAr.collectAsStateWithLifecycle()
    val todayHadith by viewModel.todayHadith.collectAsStateWithLifecycle()
    var showHadithDialog by remember { mutableStateOf(false) }
    // 1.0.94 خطة القمة 1: إفصاح بارز قبل تفعيل الوصول
    // وحذف شامل واحد بتأكيد مزدوج.
    var showAccessibilityDisclosure by remember {
        mutableStateOf(false)
    }
    var showDeleteAllData by remember { mutableStateOf(false) }
    var deleteAllBusy by remember { mutableStateOf(false) }
    var deleteAllResultAr by remember {
        mutableStateOf<String?>(null)
    }
    val deleteScope =
        androidx.compose.runtime.rememberCoroutineScope()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var pendingRuntimeType by remember { mutableStateOf<AgentPermissionType?>(null) }

    // بحث الأقسام (1.0.56): الشاشة ١٥ قسمًا — حقل يصفّيها بكلماتها.
    var settingsQuery by remember { mutableStateOf("") }
    LaunchedEffect(appMapHighlightId) {
        when (appMapHighlightId) {
            "permanent-allow" -> settingsQuery = "سماح دائم"
            "suggestions" -> settingsQuery = "اقتراحات لك"
        }
    }
    fun showSection(keywords: String): Boolean =
        matchesSettingsQuery(settingsQuery, keywords)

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

    // إعداد أول تشغيل موجَّه (1.0.74): بطاقة الترحيب القديمة
    // بخطوتين صارت مسار سبع خطوات بحالات مقاسة وتخطي
    // واستئناف محفوظين — توسعة لا تكرار، وبطاقة «البدء على
    // مراحل» لا تظهر إلا بعد إكماله حتى لا يتكرر الشرح.
    val guidedStore = remember(context) {
        com.example.onboarding.GuidedSetupStore(context)
    }
    var guidedSaved by remember {
        mutableStateOf(guidedStore.saved())
    }
    // تحديث عند العودة من شاشة الإعداد أو إعدادات النظام.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                guidedSaved = guidedStore.saved()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    val guidedMeasured = remember(permissions) {
        val reliability = runCatching {
            com.example.diagnostics.BackgroundReliabilityProbe
                .probe(context)
        }.getOrNull()
        val hasBackupKey = runCatching {
            val store =
                com.example.providers.ProviderStore(context)
            store.configs().any { store.hasKey(it.id) }
        }.getOrDefault(false)
        com.example.onboarding.GuidedSetupMeasured(
            accessibilityEnabled = reliability
                ?.accessibilityEnabled ?: permissions.any {
                it.type == AgentPermissionType.ACCESSIBILITY &&
                    it.isGranted
            },
            notificationsEnabled = reliability
                ?.notificationsEnabled ?: permissions.any {
                it.type == AgentPermissionType.NOTIFICATIONS &&
                    it.isGranted
            },
            batteryExempt = reliability?.batteryExempt ?: false,
            backupProviderKeyPresent = hasBackupKey
        )
    }
    val guidedStates = com.example.onboarding.GuidedSetupPolicy
        .states(guidedMeasured, guidedSaved)
    val guidedVisible = !guidedSaved.completed ||
        !com.example.onboarding.GuidedSetupPolicy
            .allResolved(guidedStates)

    // حالات مختصرة لبنود مركز الإعدادات والأدوات (1.0.73):
    // وقائع رخيصة فقط — تفضيلات وعدّادات محمّلة أصلًا وقائمة
    // ملفات نسخ صغيرة — بلا شبكة ولا فحص ثقيل ولا مفاتيح
    // ولو محجوبة. تعذّر مصدر يترك بندَه بوصفه فقط.
    val centerStatuses = remember(
        permissions, memories.size, habits.size,
        guidedSaved, guidedMeasured
    ) {
        val statuses = mutableMapOf<
            com.example.ui.SettingsCenterAction, String>()
        com.example.ui.SettingsCenterStatus.permissionsReady(
            permissions.count { it.isGranted }, permissions.size
        )?.let {
            statuses[com.example.ui.SettingsCenterAction.HEALTH] = it
        }
        runCatching {
            val store = com.example.providers.ProviderStore(context)
            val nowMs = System.currentTimeMillis()
            val configs = store.configs().filter { it.enabled }
            val ready = configs.count { config ->
                com.example.providers.FreeProviders.statusOf(
                    config, store.hasKey(config.id),
                    store.state(config.id), nowMs
                ) == com.example.providers.ProviderStatus.READY
            }
            val withKey = configs.count { store.hasKey(it.id) }
            statuses[com.example.ui.SettingsCenterAction.PROVIDERS] =
                com.example.ui.SettingsCenterStatus.providers(
                    ready, withKey
                )
        }
        runCatching {
            val states = com.example.connectors
                .ConnectorStore(context).uiStates()
            statuses[com.example.ui.SettingsCenterAction.CONNECTORS] =
                com.example.ui.SettingsCenterStatus.connectors(
                    states.size,
                    states.sumOf { it.enabledToolCount }
                )
        }
        statuses[com.example.ui.SettingsCenterAction.LEARNED] =
            com.example.ui.SettingsCenterStatus.learned(
                memories.size, habits.size
            )
        runCatching {
            statuses[com.example.ui.SettingsCenterAction.ABOUT_LOCK] =
                com.example.ui.SettingsCenterStatus.appLock(
                    com.example.security.AppLockStore(context)
                        .isEnabled()
                )
        }
        runCatching {
            val settings = com.example.quiet.QuietHoursStore(context)
                .settings()
            statuses[com.example.ui.SettingsCenterAction.ABOUT_QUIET] =
                com.example.ui.SettingsCenterStatus.quiet(
                    enabled = settings.enabled,
                    activeNow = com.example.quiet.QuietHoursPolicy
                        .isActive(
                            settings,
                            com.example.quiet.QuietHoursPolicy
                                .nowMinuteOfDay()
                        ),
                    startText = com.example.quiet.QuietHoursPolicy
                        .formatMinute(settings.startMinute),
                    endText = com.example.quiet.QuietHoursPolicy
                        .formatMinute(settings.endMinute)
                )
        }
        runCatching {
            val status = com.example.backup.AutoBackupStore(context)
                .status()
            statuses[com.example.ui.SettingsCenterAction.ABOUT_BACKUP] =
                com.example.ui.SettingsCenterStatus.autoBackup(
                    enabled = status.enabled,
                    count = status.count,
                    latestAgeAr = status.latestAtMs?.let {
                        com.example.ui.SettingsCenterStatus.ageAr(
                            System.currentTimeMillis() - it
                        )
                    },
                    hasRecentFailure = status.lastFailureAtMs != null
                )
        }
        statuses[com.example.ui.SettingsCenterAction.GUIDED_SETUP] =
            com.example.onboarding.GuidedSetupPolicy.statusLineAr(
                com.example.onboarding.GuidedSetupPolicy.states(
                    guidedMeasured, guidedSaved
                ),
                guidedSaved
            )
        statuses[com.example.ui.SettingsCenterAction.ABOUT] =
            "الإصدار ${com.example.BuildConfig.VERSION_NAME}"
        statuses
    }


    // 1.0.85 «اقتراحات لك»: وقائع محلية قائمة فقط، وتعذّر
    // مصدر يعني افتراض الرضا فلا اقتراح كاذب. اقتراح فقط.
    val suggestions = remember(
        permissions, memories.size, habits.size
    ) {
        val hasReadyProvider = runCatching {
            val store = com.example.providers.ProviderStore(context)
            val nowMs = System.currentTimeMillis()
            store.configs().filter { it.enabled }.any { config ->
                com.example.providers.FreeProviders.statusOf(
                    config, store.hasKey(config.id),
                    store.state(config.id), nowMs
                ) == com.example.providers.ProviderStatus.READY
            }
        }.getOrDefault(true)
        val connectorStates = runCatching {
            com.example.connectors.ConnectorStore(context)
                .uiStates()
        }.getOrNull()
        val appLockEnabled = runCatching {
            com.example.security.AppLockStore(context).isEnabled()
        }.getOrDefault(true)
        com.example.ui.SuggestionsPolicy.suggest(
            hasReadyProvider = hasReadyProvider,
            connectorCount = connectorStates?.size ?: 1,
            enabledConnectorTools = connectorStates
                ?.sumOf { it.enabledToolCount } ?: 1,
            appLockEnabled = appLockEnabled,
            habitsCount = habits.size
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                // 1.0.92: وسم لاختبارات التفاعل (تمرير وبحث).
                .testTag("settings_screen_list"),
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
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = AppleTextPrimary
                        )
                        AppleAccentRule()
                        Text(
                            text = stringResource(R.string.permissions_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppleTextSecondary
                        )
                    }

                    IconButton(
                        onClick = { viewModel.refresh() },
                        modifier = Modifier.size(48.dp).testTag("refresh_permissions_button")
                    ) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "تحديث حالة الأذونات",
                            tint = AppleTeal
                        )
                    }
                }
            }

            // بحث الأقسام: يصفّي بطاقات الشاشة الطويلة بكلماتها.
            item {
                OutlinedTextField(
                    value = settingsQuery,
                    onValueChange = { settingsQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_search_field"),
                    placeholder = { Text("ابحث في الإعدادات…") },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = AppleTeal
                        )
                    },
                    trailingIcon = if (settingsQuery.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = { settingsQuery = "" },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "مسح البحث",
                                    tint = AppleTeal
                                )
                            }
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    shape = aliButtonShape()
                )
            }
            if (settingsQuery.isNotBlank() &&
                permissions.none {
                    matchesSettingsQuery(
                        settingsQuery,
                        "أذونات إذن " + it.titleAr + " " + it.explanationAr
                    )
                } &&
                !showSection("تهيئة بداية ترحيب خطوات أساسية إعداد أول تشغيل موجه") &&
                !showSection("كلمة تنبيه يا وكيل صوت ميكروفون عينات") &&
                !showSection("سهم تنفيذ مرئي") &&
                !showSection("مساعد افتراضي دور") &&
                !showSection("حديث اليوم") &&
                !showSection("خصوصية وضع إخفاء") &&
                !showSection("ذاكرة حقائق عادات تعلم روتين") &&
                !showSection("منح موافقة دائما إبطال") &&
                !showSection("جسر MCP أداة خارجية") &&
                !showSection("تفعيل خدمة إمكانية وصول شرح") &&
                com.example.ui.SettingsCenterCatalog
                    .filter(settingsQuery).isEmpty() &&
                !showSection("تطبيقاتنا معرض") &&
                !showSection("تحديث إصدار نسخة") &&
                !showSection("ثقة خصوصية شو بشوف ما بشوف") &&
                !showSection("اقتراحات لك موصلات مزود قفل عادات")
            ) {
                item {
                    com.example.ui.components.EmptyState(
                        icon = Icons.Rounded.Search,
                        message = "لا قسم يطابق «$settingsQuery» — جرّب كلمة أخرى أو امسح البحث."
                    )
                }
            }





            // إعداد أول تشغيل موجَّه (1.0.74): بطاقة الترحيب
            // القديمة بخطوتين صارت مدخل مسار سبع خطوات بحالات
            // مقاسة وتقدم واضح وتخطي واستئناف محفوظين — توسعة
            // لا تكرار. «سأكمل لاحقًا» ينكمش بها لصف استئناف،
            // وبعد الإكمال تختفي وتُعاد فتحها من مركز
            // الإعدادات والأدوات (مجموعة المساعدة).
            if (showSection(
                    "تهيئة بداية ترحيب خطوات أساسية إمكانية وصول " +
                        "إشعارات إعداد أول تشغيل موجه"
                )
            ) {
            item {
                if (guidedVisible) {
                    val policy =
                        com.example.onboarding.GuidedSetupPolicy
                    val resolved = policy.resolvedCount(guidedStates)
                    val resume = policy.resumeStep(
                        guidedStates, guidedSaved
                    )
                    // بطاقة مضغوطة (1.0.86): إن أُنجزت الخطوات
                    // الأساسية المقاسة (وصول/إشعارات/بطارية) لا
                    // تهيمن البطاقة على الشاشة — صف واحد يفتح
                    // الإعداد، و«سأكمل لاحقًا» داخل شاشته كما هو.
                    val basicsDone =
                        guidedMeasured.accessibilityEnabled &&
                            guidedMeasured.notificationsEnabled &&
                            guidedMeasured.batteryExempt
                    if (basicsDone) {
                        GroupedContainer(
                            modifier = Modifier
                                .testTag("onboarding_card")
                        ) {
                            SettingRow(
                                title = "إعداد أول تشغيل موجَّه",
                                icon = Icons.Rounded.AutoAwesome,
                                subtitle = policy.statusLineAr(
                                    guidedStates, guidedSaved
                                ) + " — الأساسيات جاهزة",
                                showChevron = true,
                                testTag = "onboarding_next_button",
                                onClick = {
                                    guidedStore.markStarted(resume)
                                    guidedSaved = guidedStore.saved()
                                    onOpenGuidedSetup()
                                }
                            )
                        }
                    } else GroupedContainer(
                        modifier = Modifier.testTag("onboarding_card")
                    ) {
                        SettingRow(
                            title = if (guidedSaved.started) {
                                "إعداد أول تشغيل موجَّه"
                            } else {
                                "أهلًا بك في Agent ai"
                            },
                            icon = Icons.Rounded.AutoAwesome,
                            subtitle = if (guidedSaved.later) {
                                "توقفت عند خطوة «" + resume.titleAr +
                                    "» — أكمل متى شئت"
                            } else {
                                "سبع خطوات قصيرة بحالات مقاسة — " +
                                    policy.statusLineAr(
                                        guidedStates, guidedSaved
                                    )
                            }
                        )
                        WhyExpander(
                            text = "الخطوات: ترحيب بحدود صادقة، " +
                                "إمكانية الوصول، الإشعارات، استثناء " +
                                "البطارية، ثيم بمعاينة، مزوّد احتياطي " +
                                "مجاني اختياري، وأول أمر آمن كمسودة. " +
                                "تخطَّ أي خطوة — الوكيل يعمل بلا " +
                                "إكمال الإعداد وبلا حجب لاستعمال التطبيق."
                        )
                        AliLinearProgress(
                            progress = resolved.toFloat() /
                                policy.steps.size,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        )
                        GroupButtons {
                            PrimaryAction(
                                text = if (guidedSaved.started) {
                                    "أكمل الإعداد — " +
                                        policy.progressLineAr(resume)
                                } else {
                                    "ابدأ الإعداد الموجَّه"
                                },
                                onClick = {
                                    guidedStore.markStarted(resume)
                                    guidedSaved = guidedStore.saved()
                                    onOpenGuidedSetup()
                                },
                                testTag = "onboarding_next_button"
                            )
                            if (!guidedSaved.later) {
                                SecondaryAction(
                                    text = "سأكمل لاحقًا",
                                    onClick = {
                                        guidedStore.markLater(resume)
                                        guidedSaved =
                                            guidedStore.saved()
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    testTag = "onboarding_dismiss_button"
                                )
                            }
                        }
                    }
                }
            }
            }

            // Slice 3: staged permission onboarding — essentials
            // first, the rest only when a feature needs them.
            // تُخفى أثناء ظهور بطاقة الإعداد الموجَّه: الشرح نفسه مكررًا.
            if (!guidedVisible) item {
                GroupedContainer(
                    modifier = Modifier.testTag("staged_permissions_card")
                ) {
                    SettingRow(
                        title = "البدء على مراحل",
                        icon = Icons.Rounded.Shield,
                        subtitle = "امنح الأساسيين للبدء، والباقي عند الحاجة فقط"
                    )
                    WhyExpander(
                        text = "الأساسيان للبدء: خدمة إمكانية الوصول " +
                            "(ليقرأ الشاشة وينفّذ) والإشعارات (ليخبرك). " +
                            "عند الحاجة فقط: النافذة العائمة لسهم التنفيذ " +
                            "واللعب، الميكروفون للصوت، إحصائيات الاستخدام " +
                            "لتنظيم التطبيقات، وإدارة الملفات لفحص " +
                            "المجلدات. لا تمنح الباقي دفعة واحدة — امنح " +
                            "كل إذن حين تطلب الميزة."
                    )
                }
            }

            // نسخة Play (1.0.99): إفصاح صريح بالحدود قبل
            // الأذونات، لا كسر صامت لأي قدرة. في نسخة
            // GitHub لا يظهر شيء.
            if (com.example.distribution.DistributionFlavor.isPlay) item {
                com.example.ui.components.PlayFlavorDisclosureCard()
            }

            // عناصر الأذونات نفسها مباشرة بعد التهيئة: كانت بعد ثماني
            // بطاقات ميزات فلا يظهر أول إذن في أول شاشة (لقطات 2026-12-11).
            item {
                val visiblePermissions = permissions.filter {
                    matchesSettingsQuery(
                        settingsQuery,
                        "أذونات إذن " + it.titleAr + " " + it.explanationAr
                    )
                }
                if (visiblePermissions.isNotEmpty()) {
                    GroupedContainer(
                        title = "الأذونات",
                        count = permissions.count { it.isGranted }
                            .toString() + " من " + permissions.size +
                            " مفعّل"
                    ) {
                        visiblePermissions.forEachIndexed { index, item ->
                            if (index > 0) GroupDivider()
                            PermissionItemRow(
                                item = item,
                                onEnableClick = {
                                    when {
                                        item.type ==
                                            AgentPermissionType.MICROPHONE &&
                                            !item.isGranted -> {
                                            pendingRuntimeType =
                                                AgentPermissionType.MICROPHONE
                                            runtimePermissionLauncher.launch(
                                                Manifest.permission.RECORD_AUDIO
                                            )
                                        }
                                        item.type ==
                                            AgentPermissionType.NOTIFICATIONS &&
                                            Build.VERSION.SDK_INT >=
                                            Build.VERSION_CODES.TIRAMISU &&
                                            !item.isGranted -> {
                                            pendingRuntimeType =
                                                AgentPermissionType.NOTIFICATIONS
                                            runtimePermissionLauncher.launch(
                                                Manifest.permission
                                                    .POST_NOTIFICATIONS
                                            )
                                        }
                                        item.type ==
                                            AgentPermissionType
                                                .ACCESSIBILITY &&
                                            !item.isGranted -> {
                                            // إفصاح بارز وموافقة
                                            // صريحة قبل إعدادات
                                            // النظام (1.0.94).
                                            showAccessibilityDisclosure =
                                                true
                                        }
                                        else -> {
                                            PermissionHelper
                                                .openPermissionSettings(
                                                    context, item.type
                                                )
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // v1.0.29 (33): كلمة التنبيه «يا وكيل» — بطاقة جديدة.
            if (showSection("كلمة تنبيه يا وكيل صوت ميكروفون عينات استيقاظ بلوتوث سماعة بطارية ويدجت")) {
            item {
                WakeWordCard(
                    enabled = wakeWordEnabled,
                    modelPresent = wakeWordModelPresent,
                    statsAr = wakeWordStatsAr,
                    sensitivity = wakeSensitivity,
                    onToggle = { viewModel.setWakeWordEnabled(it) },
                    onSensitivity = { viewModel.setWakeSensitivity(it) }
                )
            }
            }

            // v1.0.29 (arrow): السهم المرئي للتنفيذ — بطاقة جديدة.
            if (showSection("سهم تنفيذ مرئي ضغطات حركة")) {
            item {
                ExecutionArrowCard(
                    enabled = arrowEnabled,
                    onToggle = { viewModel.setArrowEnabled(it) }
                )
            }
            }

            // v1.0.29 (32): المساعد الافتراضي — بطاقة جديدة.
            if (showSection("مساعد افتراضي دور نظام")) {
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
            }

            // v1.0.29 (36): حديث اليوم — بطاقة جديدة (مفتاح + ساعة
            // الصباح + حالة آخر إشعار + عرض حديث اليوم).
            if (showSection("حديث اليوم صباح إشعار")) {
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
            }

            if (showSection("خصوصية وضع إخفاء تفاصيل سجلات")) {
            item {
                GroupedContainer(
                    modifier = Modifier.testTag("privacy_mode_card")
                ) {
                    SettingSwitchRow(
                        title = stringResource(R.string.privacy_mode_title),
                        icon = Icons.Rounded.Shield,
                        subtitle = stringResource(
                            R.string.privacy_mode_subtitle
                        ) + " — " + if (isPrivacyMode) {
                            stringResource(R.string.privacy_mode_enabled_badge)
                        } else {
                            stringResource(R.string.privacy_mode_disabled_badge)
                        },
                        checked = isPrivacyMode,
                        onCheckedChange = { viewModel.setPrivacyMode(it) },
                        testTag = "privacy_mode_switch"
                    )
                    WhyExpander(
                        text = stringResource(R.string.privacy_mode_desc)
                    )
                }
            }
            }

            if (showSection("ذاكرة حقائق عادات تعلم تنبؤي روتين صباحي نسيان")) {
            item {
                MemoryAndHabitsManagementSection(
                    memories = memories,
                    habits = habits,
                    isPrivacyModeEnabled = isPrivacyMode,
                    predictiveLearningEnabled = predictiveLearningEnabled,
                    morningRoutineApproved = morningRoutineApproved,
                    onTogglePredictiveLearning = { viewModel.setPredictiveLearningEnabled(it) },
                    onResetMorningRoutineApproval = { viewModel.resetMorningRoutineApproval() },
                    onForgetMemoryFact = { id -> viewModel.forgetMemoryFact(id) },
                    onClearAllMemory = { viewModel.clearAllUserMemory() },
                    onClearAllHabits = { viewModel.clearAllHabits() }
                )
            }
            }

            // v1.0.29 (161): إدارة المنح — قائمة منح التدرّج مع إبطال لكل منحة.
            if (showSection("سماح دائم منح موافقة دائما تدرج إلغاء أمان")) {
            item {
              Box(
                modifier = if (
                    appMapHighlightId == "permanent-allow"
                ) {
                    Modifier
                        .border(
                            width = 2.dp,
                            color = MaterialTheme
                                .colorScheme.primary,
                            shape = MaterialTheme.shapes.large
                        )
                        .testTag("permanent_allow_highlighted")
                } else {
                    Modifier
                }
              ) {
                GrantsManagementCard(
                    grants = grants,
                    grantDisplayName = { viewModel.grantDisplayName(it) },
                    onRevokeGrant = { viewModel.revokeGrant(it) },
                    onRevokeAllGrants = { viewModel.revokeAllGrants() }
                )
              }
            }
            }

            // v1.0.30 (145 — جسر MCP عند الطلب فقط): لا خادم دائم؛
            // يُشغَّل من هنا فقط ويتوقف من هنا، ويستمع على هذا الجهاز
            // فقط. الرمز يُولَّد لكل جلسة — لا تشاركه إلا مع أداة تثق بها.
            if (showSection("جسر MCP أداة خارجية منفذ رمز")) {
            item {
                GroupedContainer {
                    SettingRow(
                        title = "جسر MCP (عند الطلب فقط)",
                        icon = Icons.Rounded.Extension,
                        subtitle = "أداة خارجية على هذا الجهاز تقرأ " +
                            "الشاشة وتفتح تطبيقًا عبر الجسر",
                        statusText = if (mcpBridgeState.running) {
                            "يعمل الآن"
                        } else {
                            "متوقف"
                        },
                        statusKind = if (mcpBridgeState.running) {
                            StatusKind.OK
                        } else {
                            StatusKind.NEUTRAL
                        }
                    )
                    WhyExpander(
                        text = "لا خادم دائم: يعمل فقط بينما تتركه " +
                            "مشغّلًا هنا، ويتوقف نهائيًا عند الإيقاف. " +
                            "الإجراءات التي تحتاج موافقتك (كإرسال " +
                            "رسالة) لا تُعرض عبر الجسر أبدًا. الرمز " +
                            "يُولَّد لكل جلسة — لا تشاركه إلا مع أداة " +
                            "تثق بها."
                    )
                    if (mcpBridgeState.running) {
                        StatRow(
                            "المنفذ", mcpBridgeState.port.toString()
                        )
                        StatRow("الرمز", mcpBridgeState.token)
                    }
                    GroupButtons {
                        if (mcpBridgeState.running) {
                            DangerAction(
                                text = "إيقاف الجسر",
                                onClick = { viewModel.stopMcpBridge() },
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "stop_mcp_bridge_button"
                            )
                        } else {
                            PrimaryAction(
                                text = "تشغيل الجسر",
                                onClick = { viewModel.startMcpBridge() },
                                testTag = "start_mcp_bridge_button"
                            )
                        }
                    }
                }
            }
            }

            if (showSection("خصوصية محلي جهاز موافقة إجراء حساس")) {
            item {
                GroupedContainer {
                    SettingRow(
                        title = "خصوصيتك أولًا",
                        icon = Icons.Rounded.Shield,
                        subtitle = "سجلاتك وإعداداتك محلية على جهازك، " +
                            "ولا إجراء حساس دون موافقتك"
                    )
                }
            }
            }

            if (showSection("تفعيل خدمة إمكانية وصول خطوة بخطوة شرح")) {
            item {
                GroupedContainer {
                    SettingRow(
                        title = "تفعيل إمكانية الوصول خطوة بخطوة",
                        icon = Icons.Rounded.AccessibilityNew,
                        subtitle = "أربع خطوات من زر «تفعيل الآن» حتى " +
                            "تتغير الحالة إلى «مفعّل»"
                    )
                    WhyExpander(
                        label = "الخطوات",
                        text = "1. اضغط على «تفعيل الآن» بجانب خدمة " +
                            "إمكانية الوصول.\n" +
                            "2. اختر «التطبيقات المثبتة» أو ابحث عن " +
                            "«Agent ai - المساعد الذكي».\n" +
                            "3. فعّل المفتاح ثم اضغط «سماح» للتأكيد.\n" +
                            "4. عد للتطبيق وستتغير الحالة تلقائيًا " +
                            "إلى «مفعّل»."
                    )
                }
            }
            }

            // مركز الإعدادات والأدوات (1.0.73): كانت بطاقة
            // «أدوات متقدمة» قائمة مسطّحة من ١٤ زرًا متشابهًا
            // وأقسام «حول» لا تُبلغ إلا بالتمرير داخلها. صارت
            // كل وجهة في مجموعة عربية بسيطة بصف أيقونة وعنوان
            // ووصف وحالة مختصرة حقيقية إن رخيصة، داخل هذه
            // الشاشة نفسها لأن بحث الإعدادات أعلاها أصلًا —
            // نقل وتجميع فقط، لا قدرة حُذفت وكل مسار كما هو.
            // ثقة مرئية (1.0.80): «شو بشوف وشو ما بشوف»
            // ظاهرة أعلى مركز الإعدادات — إبراز للقائم
            // (السجل وزر الإيقاف) لا إعادة بناء.
            if (showSection(
                    "ثقة خصوصية شو بشوف ما بشوف سجل إيقاف"
                )
            ) {
                item {
                    com.example.ui.components
                        .TrustVisibilityCard()
                }
            }

            if (suggestions.isNotEmpty() &&
                showSection("اقتراحات لك موصلات مزود قفل عادات")
            ) {
                item {
                  Box(
                    modifier = if (
                        appMapHighlightId == "suggestions"
                    ) {
                        Modifier
                            .border(
                                width = 2.dp,
                                color = MaterialTheme
                                    .colorScheme.primary,
                                shape = MaterialTheme.shapes.large
                            )
                            .testTag("suggestions_highlighted")
                    } else {
                        Modifier
                    }
                  ) {
                    com.example.ui.components.SuggestionsCard(
                        suggestions = suggestions,
                        onOpen = { action ->
                            when (action) {
                                com.example.ui.SettingsCenterAction
                                    .PROVIDERS -> onOpenProviders()
                                com.example.ui.SettingsCenterAction
                                    .CONNECTORS -> onOpenConnectors()
                                com.example.ui.SettingsCenterAction
                                    .ABOUT_LOCK ->
                                    onOpenAboutSection("lock")
                                com.example.ui.SettingsCenterAction
                                    .LEARNED -> onOpenLearned()
                                else -> Unit
                            }
                        }
                    )
                  }
                }
            }

            val centerGroups =
                com.example.ui.SettingsCenterCatalog.filter(settingsQuery)
            if (centerGroups.isNotEmpty()) {
            item {
                Column {
                    Text(
                        text = "مركز الإعدادات والأدوات",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = AppleTextPrimary
                    )
                    Text(
                        text = "كل أدوات الوكيل وإعداداته مجمّعة بحاويات مرتبة",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppleTextSecondary
                    )
                    centerGroups.forEach { group ->
                        GroupedContainer(title = group.titleAr) {
                            group.items.forEachIndexed { index, centerItem ->
                                if (index > 0) GroupDivider()
                                SettingsCenterRow(
                                    item = centerItem,
                                    statusAr = centerStatuses[
                                        centerItem.action
                                    ],
                        onClick = {
                            when (centerItem.action) {
                                com.example.ui
                                    .SettingsCenterAction
                                    .HEALTH -> onOpenHealth()
                                com.example.ui
                                    .SettingsCenterAction
                                    .RELIABILITY ->
                                    onOpenReliability()
                                com.example.ui
                                    .SettingsCenterAction
                                    .PENDING -> onOpenPending()
                                com.example.ui
                                    .SettingsCenterAction
                                    .DIAGNOSTICS ->
                                    onOpenDiagnostics()
                                com.example.ui
                                    .SettingsCenterAction
                                    .PROVIDERS ->
                                    onOpenProviders()
                                com.example.ui
                                    .SettingsCenterAction
                                    .CONNECTORS ->
                                    onOpenConnectors()
                                com.example.ui
                                    .SettingsCenterAction
                                    .USAGE -> onOpenUsage()
                                com.example.ui
                                    .SettingsCenterAction
                                    .WEEKLY_SUMMARY ->
                                    onOpenWeeklySummary()
                                com.example.ui
                                    .SettingsCenterAction
                                    .BENCHMARK ->
                                    onOpenBenchmark()
                                com.example.ui
                                    .SettingsCenterAction
                                    .TEST_LOOP ->
                                    onOpenTestLoop()
                                com.example.ui
                                    .SettingsCenterAction
                                    .LEARNED -> onOpenLearned()
                                com.example.ui
                                    .SettingsCenterAction
                                    .GLOBAL_SEARCH ->
                                    onOpenGlobalSearch()
                                com.example.ui
                                    .SettingsCenterAction
                                    .WAKE_ENROLL ->
                                    onOpenWakeEnrollment()
                                com.example.ui
                                    .SettingsCenterAction
                                    .ABOUT_LOCK ->
                                    onOpenAboutSection("lock")
                                com.example.ui
                                    .SettingsCenterAction
                                    .ABOUT_QUIET ->
                                    onOpenAboutSection("quiet")
                                com.example.ui
                                    .SettingsCenterAction
                                    .ABOUT_BACKUP ->
                                    onOpenAboutSection("backup")
                                com.example.ui
                                    .SettingsCenterAction
                                    .ABOUT_RETENTION ->
                                    onOpenAboutSection(
                                        "retention"
                                    )
                                com.example.ui
                                    .SettingsCenterAction
                                    .DELETE_ALL_DATA ->
                                    showDeleteAllData = true
                                com.example.ui
                                    .SettingsCenterAction
                                    .GUIDED_SETUP ->
                                    onOpenGuidedSetup()
                                com.example.ui
                                    .SettingsCenterAction
                                    .GUIDE -> onOpenGuide()
                                com.example.ui
                                    .SettingsCenterAction
                                    .ABOUT_PROBLEM ->
                                    onOpenAboutSection(
                                        "problem"
                                    )
                                com.example.ui
                                    .SettingsCenterAction
                                    .ABOUT -> onOpenAbout()
                            }
                        }
                                )
                            }
                        }
                    }
                }
            }
            }

            if (showSection("تطبيقاتنا معرض تحديثات تطبيقات علي")) {
            item {
                GroupedContainer {
                    SettingRow(
                        title = stringResource(R.string.our_apps_title),
                        icon = Icons.Rounded.Apps,
                        subtitle = stringResource(R.string.our_apps_subtitle)
                    )
                    GroupButtons {
                        SecondaryAction(
                            text = stringResource(R.string.our_apps_button),
                            onClick = {
                                PermissionHelper.openExternalBrowser(
                                    context,
                                    PermissionHelper.OUR_APPS_SHOWCASE_URL
                                )
                            },
                            icon = Icons.AutoMirrored.Rounded.OpenInNew,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "our_apps_button"
                        )
                    }
                }
            }
            }
            if (showSection("تحديث إصدار نسخة جديدة تنزيل")) {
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

    // إفصاح الوصول (1.0.94): موافقة صريحة ثم إعدادات
    // النظام. المفعّلة أصلًا لا تمر هنا أصلًا.
    if (showAccessibilityDisclosure) {
        com.example.ui.components.AccessibilityDisclosureDialog(
            onConsent = {
                showAccessibilityDisclosure = false
                PermissionHelper.openPermissionSettings(
                    context,
                    AgentPermissionType.ACCESSIBILITY
                )
            },
            onDismiss = {
                showAccessibilityDisclosure = false
            }
        )
    }

    // حذف كل بياناتي (1.0.94): تأكيد مزدوج داخل الحوار،
    // والحذف على IO، والنتيجة بأرقام حقيقية وفشل مصرّح.
    if (showDeleteAllData) {
        com.example.ui.components.DeleteAllDataDialog(
            busy = deleteAllBusy,
            onDismiss = { showDeleteAllData = false },
            onFinalConfirm = {
                if (!deleteAllBusy) {
                    deleteAllBusy = true
                    deleteScope.launch(
                        kotlinx.coroutines.Dispatchers.IO
                    ) {
                        val result = runCatching {
                            com.example.privacy
                                .DeleteAllDataStore(context)
                                .wipeAll()
                        }
                        kotlinx.coroutines.withContext(
                            kotlinx.coroutines.Dispatchers.Main
                        ) {
                            deleteAllBusy = false
                            showDeleteAllData = false
                            deleteAllResultAr = result.fold(
                                onSuccess = { it.summaryAr() },
                                onFailure = {
                                    "تعذّر إتمام الحذف الشامل. " +
                                        "امسح بيانات التطبيق من " +
                                        "إعدادات النظام لحذف " +
                                        "مضمون، أو أعد المحاولة."
                                }
                            )
                            viewModel.refresh()
                        }
                    }
                }
            }
        )
    }
    deleteAllResultAr?.let { resultAr ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { deleteAllResultAr = null },
            modifier = Modifier.testTag("delete_all_data_result"),
            title = {
                Text(
                    "نتيجة الحذف الشامل",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    resultAr + " سيُعاد فتح التطبيق الآن " +
                        "لتصفية أي حالة باقية في الذاكرة " +
                        "(كمنح سماح محمّلة) فلا تعود بعد الحذف."
                )
            },
            confirmButton = {
                com.example.ui.components.DialogPrimaryAction(
                    onClick = {
                        deleteAllResultAr = null
                        // إعادة فتح نظيفة: حالة الذاكرة
                        // (منح/محادثة/ثيم محمّل) لا تُكتب
                        // فوق الحذف ولا تبقى فعّالة.
                        val launch = context.packageManager
                            .getLaunchIntentForPackage(
                                context.packageName
                            )
                        if (launch != null) {
                            launch.addFlags(
                                android.content.Intent
                                    .FLAG_ACTIVITY_NEW_TASK or
                                    android.content.Intent
                                        .FLAG_ACTIVITY_CLEAR_TASK
                            )
                            context.startActivity(launch)
                        }
                        android.os.Process.killProcess(
                            android.os.Process.myPid()
                        )
                    },
                    modifier = Modifier.testTag(
                        "delete_all_data_result_ok"
                    )
                ) {
                    Text("تمام — أعد فتح التطبيق")
                }
            }
        )
    }

    }
}

@Composable
private fun PermissionItemRow(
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
    // صف موحد داخل حاوية الأذونات: رقاقة أيقونة وعنوان ووصف
    // سطرين وشارة حالة بمكان ثابت، والشرح الكامل خلف «لماذا؟».
    val technicalName = item.titleAr
        .substringAfter(" (", "")
        .removeSuffix(")")
    SettingRow(
        title = item.titleAr.substringBefore(" ("),
        icon = icon,
        subtitle = if (technicalName.isNotBlank()) {
            technicalName + " — " + item.explanationAr
        } else {
            item.explanationAr
        },
        statusText = if (item.isGranted) {
            stringResource(R.string.permission_enabled)
        } else {
            stringResource(R.string.permission_disabled)
        },
        statusKind = if (item.isGranted) StatusKind.OK else StatusKind.WARN
    )
    // زر إعدادات صغير بجانب العنوان (1.0.86): كان زرًا
    // عريضًا كاملًا لكل إذن فيطول القسم — الآن مضغوط
    // بمحاذاة بداية الصف وارتفاعه ≥48dp كما هو.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        SecondaryAction(
            text = if (!item.isGranted) {
                stringResource(R.string.permission_enable_button)
            } else {
                stringResource(R.string.permission_settings_button)
            },
            onClick = onEnableClick,
            icon = Icons.Rounded.Settings,
            testTag = if (!item.isGranted) {
                "enable_perm_${item.type.name}"
            } else {
                "settings_perm_${item.type.name}"
            }
        )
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
    GroupedContainer(
        modifier = modifier.testTag("updates_section_card")
    ) {
        if (com.example.distribution.DistributionFlavor.isPlay) {
            // نسخة Play: التحديث عبر المتجر فقط، لا تنزيل
            // APK من داخل التطبيق (سياسة Play + إفصاح صادق).
            SettingRow(
                title = "التحديثات",
                icon = Icons.Rounded.SystemUpdate,
                subtitle = "الإصدار الحالي: " + uiNumber("v" + currentVersion) +
                    " — التحديثات في نسخة Google Play تأتي عبر " +
                    "المتجر فقط، بلا تنزيل APK من داخل التطبيق."
            )
            return@GroupedContainer
        }
        SettingRow(
            title = "التحديثات",
            icon = Icons.Rounded.SystemUpdate,
            subtitle = "الإصدار الحالي: " + uiNumber("v" + currentVersion),
            statusText = when (status) {
                is ManualUpdateStatus.Checking -> "جارٍ الفحص"
                is ManualUpdateStatus.UpToDate -> "محدّث"
                is ManualUpdateStatus.UpdateAvailable -> "تحديث متاح"
                is ManualUpdateStatus.Error -> "تعذّر الفحص"
                is ManualUpdateStatus.Idle -> null
            },
            statusKind = when (status) {
                is ManualUpdateStatus.UpToDate -> StatusKind.OK
                is ManualUpdateStatus.UpdateAvailable -> StatusKind.INFO
                is ManualUpdateStatus.Error -> StatusKind.ERROR
                else -> StatusKind.NEUTRAL
            }
        )
        when (status) {
            is ManualUpdateStatus.Idle -> WhyExpander(
                text = "يتم التحقق تلقائياً من التحديثات يومياً عبر " +
                    "معرض التطبيقات. يمكنك أيضاً الفحص يدوياً في أي وقت."
            )
            is ManualUpdateStatus.Checking -> SettingRow(
                title = "جارٍ الاتصال بمعرض التطبيقات والتحقق من التحديثات",
                icon = Icons.Rounded.Refresh
            )
            is ManualUpdateStatus.UpToDate -> SettingRow(
                title = "أنت تستخدم أحدث إصدار متاح",
                icon = Icons.Rounded.CheckCircle,
                subtitle = uiNumber("v" + status.currentVersion)
            )
            is ManualUpdateStatus.UpdateAvailable -> {
                SettingRow(
                    title = "يوجد تحديث جديد: " +
                        uiNumber(status.info.latestVersion),
                    icon = Icons.Rounded.AutoAwesome,
                    subtitle = status.info.changelogLine
                )
                GroupButtons {
                    PrimaryAction(
                        text = "تحديث الآن (تنزيل APK)",
                        onClick = { onDownloadUpdate(status.info.apkUrl) },
                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        testTag = "manual_download_update_button"
                    )
                }
            }
            is ManualUpdateStatus.Error -> SettingRow(
                title = status.messageAr,
                icon = Icons.Rounded.ErrorOutline
            )
        }
        GroupButtons {
            SecondaryAction(
                text = if (status is ManualUpdateStatus.Checking) {
                    "جارٍ الفحص..."
                } else {
                    "التحقق من وجود تحديث"
                },
                onClick = onCheckForUpdates,
                enabled = status !is ManualUpdateStatus.Checking,
                modifier = Modifier.fillMaxWidth(),
                testTag = "check_update_manual_button"
            )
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
    GroupedContainer(modifier = Modifier.testTag("assistant_role_card")) {
        SettingRow(
            title = stringResource(R.string.assistant_role_title),
            icon = Icons.Rounded.Apps,
            subtitle = stringResource(R.string.assistant_role_subtitle),
            statusText = if (held) {
                stringResource(R.string.assistant_role_held_badge)
            } else {
                stringResource(R.string.assistant_role_not_held_badge)
            },
            statusKind = if (held) StatusKind.OK else StatusKind.WARN
        )
        WhyExpander(
            text = stringResource(R.string.assistant_role_desc) + " " +
                stringResource(R.string.assistant_role_limit_note)
        )
        GroupButtons {
            if (!held && available) {
                PrimaryAction(
                    text = stringResource(R.string.assistant_role_set_button),
                    onClick = onRequestRole,
                    testTag = "request_assistant_role_button"
                )
            } else {
                SecondaryAction(
                    text = stringResource(
                        R.string.assistant_role_open_settings_button
                    ),
                    onClick = onOpenDefaultAppsSettings,
                    modifier = Modifier.fillMaxWidth()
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
internal fun GrantsManagementCard(
    grants: List<com.example.policy.GraduatedApprovalStore.Grant>,
    grantDisplayName: (String) -> String,
    onRevokeGrant: (String) -> Unit,
    onRevokeAllGrants: () -> Unit = {}
) {
    var confirmRevokeAll by remember { mutableStateOf(false) }
    GroupedContainer(
        title = stringResource(R.string.grants_title),
        count = if (grants.isEmpty()) null else grants.size.toString(),
        modifier = Modifier.testTag("grants_management_card")
    ) {
        WhyExpander(text = stringResource(R.string.grants_subtitle))
        if (grants.isEmpty()) {
            SettingRow(
                title = stringResource(R.string.grants_empty),
                icon = Icons.Rounded.Shield
            )
        } else {
            grants.forEachIndexed { index, grant ->
                if (index > 0) GroupDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = grantDisplayName(grant.fingerprint),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = AppleTextPrimary
                        )
                        Text(
                            text = if (
                                grant.scope ==
                                com.example.policy.ApprovalScope.ALWAYS
                            ) {
                                stringResource(R.string.grants_always_badge)
                            } else {
                                stringResource(R.string.grants_session_badge)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = AppleTextSecondary
                        )
                        Text(
                            text = if (grant.grantedAtMs > 0L) {
                                stringResource(
                                    R.string.grants_granted_at,
                                    "\u2066" + java.text.SimpleDateFormat(
                                        "yyyy-MM-dd HH:mm",
                                        java.util.Locale.US
                                    ).format(
                                        java.util.Date(grant.grantedAtMs)
                                    ) + "\u2069"
                                )
                            } else {
                                stringResource(
                                    R.string.grants_granted_at_unknown
                                )
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = AppleTextSecondary
                        )
                    }
                    DangerAction(
                        text = stringResource(R.string.grants_revoke_button),
                        onClick = { onRevokeGrant(grant.fingerprint) },
                        // 1.0.92: وسم لكل منح لاختبارات التفاعل.
                        testTag = "grant_revoke_${grant.fingerprint}"
                    )
                }
            }
            GroupDivider()
            GroupButtons {
                DangerAction(
                    text = stringResource(R.string.grants_revoke_all_button),
                    onClick = { confirmRevokeAll = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("grants_revoke_all_button")
                )
            }
        }
    }
    if (confirmRevokeAll) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmRevokeAll = false },
            title = {
                Text(
                    stringResource(R.string.grants_revoke_all_confirm_title)
                )
            },
            text = {
                Text(
                    stringResource(R.string.grants_revoke_all_confirm_body)
                )
            },
            confirmButton = {
                DangerAction(
                    text = stringResource(R.string.grants_revoke_all_button),
                    onClick = {
                        confirmRevokeAll = false
                        onRevokeAllGrants()
                    },
                    modifier = Modifier.testTag("grants_revoke_all_confirm")
                )
            },
            dismissButton = {
                SecondaryAction(
                    text = "تراجع",
                    onClick = { confirmRevokeAll = false }
                )
            }
        )
    }
}

// ---------- v1.0.29 (33): كلمة التنبيه «يا وكيل» ----------
//
// المفتاح + الحالة الصريحة. لا يوجد "استماع وهمي": إن لم يوجد نموذج
// مدرَّب بعد يظهر «النموذج غير موجود» ولا تمسك الخدمة الميكروفون.
// الكشف على الجهاز فقط — لا يُرسَل أي صوت إلى أي خادم.
// Text-wrap-guard: Column — العنوان ثم الوصف ثم المفتاح أسفله.
@Composable
internal fun WakeWordCard(
    enabled: Boolean,
    modelPresent: Boolean,
    statsAr: String,
    sensitivity: com.example.wakeword.WakeSensitivity =
        com.example.wakeword.WakeSensitivity.BALANCED,
    onToggle: (Boolean) -> Unit,
    onSensitivity: (com.example.wakeword.WakeSensitivity) -> Unit = {}
) {
    GroupedContainer(modifier = Modifier.testTag("wake_word_card")) {
        SettingSwitchRow(
            title = stringResource(R.string.wakeword_title),
            icon = Icons.Rounded.Mic,
            subtitle = stringResource(R.string.wakeword_subtitle) +
                " — " + when {
                    !enabled -> stringResource(R.string.wakeword_off_badge)
                    !modelPresent ->
                        stringResource(R.string.wakeword_no_model_badge)
                    else -> stringResource(R.string.wakeword_on_badge)
                },
            checked = enabled,
            onCheckedChange = onToggle,
            testTag = "wake_word_switch"
        )
        GroupDivider()
        // 1.1.15: إفصاح ظاهر لا خلف «لماذا؟» — بلا ويدجت،
        // إشعار دائم مؤشر، وبطارية بلا رقم مخترع.
        SettingRow(
            title = "بلا ويدجت دائم — إشعار الاستماع فيه زر إيقاف",
            subtitle = "يستهلك بطارية أكثر — لا رقم مقاس " +
                "بعد، راقبه من إعدادات بطارية هاتفك. الصوت " +
                "عبر سماعة بلوتوث إن وُجدت وإلا الهاتف."
        )
        GroupDivider()
        SettingRow(
            title = "حساسية التنبيه: " + sensitivity.labelAr,
            subtitle = sensitivity.hintAr +
                if (!modelPresent) {
                    " — تُطبَّق عند توفر النموذج المدرَّب"
                } else {
                    ""
                }
        )
        GroupButtons {
            com.example.wakeword.WakeSensitivity.entries.forEach { option ->
                val label = option.labelAr + " — " + option.hintAr
                if (option == sensitivity) {
                    PrimaryAction(
                        text = label,
                        onClick = { onSensitivity(option) },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "wake_sensitivity_" +
                            option.name.lowercase()
                    )
                } else {
                    SecondaryAction(
                        text = label,
                        onClick = { onSensitivity(option) },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "wake_sensitivity_" +
                            option.name.lowercase()
                    )
                }
            }
        }
        WhyExpander(
            text = stringResource(R.string.wakeword_desc) +
                " خصوصية الصوت بصراحة: كشف «يا وكيل» يعمل على " +
                "جهازك فقط ولا يُرسَل صوت للكشف أبدًا، وعيناتك " +
                "محفوظة في تخزين التطبيق الخاص على هاتفك. أما " +
                "تفريغ أمرك بعد فتح الميكروفون فيمر بمحرّك تعرّف " +
                "النظام (قد يحتاج شبكة حسب جهازك)، وإن تعذّر " +
                "يُرسَل التسجيل لمزوّدك المختار لتفريغه — فقط عند " +
                "استعمالك الصوت، لا استماع خلفيًا بلا مفتاحك. " +
                "بلا ويدجت دائم: التشغيل من هنا بخدمة أمامية " +
                "وإشعار دائم هو مؤشر الاستماع المرئي، وفيه زر " +
                "«إيقاف الاستماع» بلمسة واحدة. إفصاح البطارية " +
                "بصراحة: الاستماع الدائم يبقي الميكروفون والكاشف " +
                "يعملان فيستهلك بطارية أكثر من الوضع العادي — " +
                "لا رقم مقاس عندنا بعد، فراقب استهلاك التطبيق " +
                "من إعدادات بطارية هاتفك وقرّر. صوتك عبر سماعة " +
                "بلوتوث موصولة إن وُجدت، وإلا عبر الهاتف، " +
                "والوجهة تظهر أثناء الاستماع." +
                if (enabled && !modelPresent) {
                    " " + stringResource(R.string.wakeword_no_model_note)
                } else {
                    ""
                } +
                if (statsAr.isNotBlank()) " " + statsAr else ""
        )
    }
}

@Composable
private fun ExecutionArrowCard(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit
) {
    GroupedContainer(modifier = Modifier.testTag("execution_arrow_card")) {
        SettingSwitchRow(
            title = stringResource(R.string.arrow_title),
            icon = Icons.Rounded.Navigation,
            subtitle = stringResource(R.string.arrow_subtitle),
            checked = enabled,
            onCheckedChange = onToggle,
            testTag = "execution_arrow_switch"
        )
        WhyExpander(text = stringResource(R.string.arrow_desc))
    }
}

/** أيقونة كل بند في مركز الإعدادات والأدوات (1.0.73). */
private fun settingsCenterIcon(
    action: com.example.ui.SettingsCenterAction
): androidx.compose.ui.graphics.vector.ImageVector = when (action) {
    com.example.ui.SettingsCenterAction.HEALTH ->
        Icons.Rounded.Favorite
    com.example.ui.SettingsCenterAction.RELIABILITY ->
        Icons.Rounded.BatteryChargingFull
    com.example.ui.SettingsCenterAction.PENDING ->
        Icons.Rounded.HourglassEmpty
    com.example.ui.SettingsCenterAction.DIAGNOSTICS ->
        Icons.Rounded.BugReport
    com.example.ui.SettingsCenterAction.PROVIDERS ->
        Icons.Rounded.Extension
    com.example.ui.SettingsCenterAction.CONNECTORS ->
        Icons.Rounded.Extension
    com.example.ui.SettingsCenterAction.USAGE ->
        Icons.Rounded.BarChart
    com.example.ui.SettingsCenterAction.WEEKLY_SUMMARY ->
        Icons.Rounded.Summarize
    com.example.ui.SettingsCenterAction.BENCHMARK ->
        Icons.Rounded.Speed
    com.example.ui.SettingsCenterAction.TEST_LOOP ->
        Icons.Rounded.AssignmentTurnedIn
    com.example.ui.SettingsCenterAction.LEARNED ->
        Icons.Rounded.Psychology
    com.example.ui.SettingsCenterAction.GLOBAL_SEARCH ->
        Icons.Rounded.Search
    com.example.ui.SettingsCenterAction.WAKE_ENROLL ->
        Icons.Rounded.Mic
    com.example.ui.SettingsCenterAction.ABOUT_LOCK ->
        Icons.Rounded.Lock
    com.example.ui.SettingsCenterAction.ABOUT_QUIET ->
        Icons.Rounded.NightsStay
    com.example.ui.SettingsCenterAction.ABOUT_BACKUP ->
        Icons.Rounded.Backup
    com.example.ui.SettingsCenterAction.ABOUT_RETENTION ->
        Icons.Rounded.DeleteSweep
    com.example.ui.SettingsCenterAction.DELETE_ALL_DATA ->
        Icons.Rounded.DeleteSweep
    com.example.ui.SettingsCenterAction.GUIDED_SETUP ->
        Icons.Rounded.AutoAwesome
    com.example.ui.SettingsCenterAction.GUIDE ->
        Icons.Rounded.School
    com.example.ui.SettingsCenterAction.ABOUT_PROBLEM ->
        Icons.Rounded.ErrorOutline
    com.example.ui.SettingsCenterAction.ABOUT ->
        Icons.Rounded.Settings
}

/**
 * صف بند في المركز: أيقونة + عنوان + وصف، وحالة مختصرة
 * حقيقية بسطرها إن وُجدت. الهدف كله قابل للنقر ≥48dp
 * ووصفه الصوتي العنوان والوصف والحالة.
 */
@Composable
private fun SettingsCenterRow(
    item: com.example.ui.SettingsCenterItem,
    statusAr: String?,
    onClick: () -> Unit
) {
    // صف موحد داخل حاوية مجموعته: رقاقة أيقونة وعنوان ووصف
    // سطر واحد وحالة مختصرة بسطر الوصف وشيفرون بمكان ثابت.
    SettingRow(
        title = item.titleAr,
        icon = settingsCenterIcon(item.action),
        subtitle = if (!statusAr.isNullOrBlank()) {
            item.descriptionAr + " — " + statusAr
        } else {
            item.descriptionAr
        },
        showChevron = true,
        testTag = item.testTag,
        onClick = onClick
    )
}
