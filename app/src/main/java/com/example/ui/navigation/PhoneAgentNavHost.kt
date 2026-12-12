package com.example.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.sharp.Apps
import androidx.compose.material.icons.sharp.BugReport
import androidx.compose.material.icons.sharp.History
import androidx.compose.material.icons.sharp.Mic
import androidx.compose.material.icons.sharp.Palette
import androidx.compose.material.icons.sharp.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.local.ChatHistoryRepository
import com.example.data.local.PhoneAgentDatabase
import com.example.di.AppContainer
import com.example.game.GeneralGameEngine
import com.example.overlay.AgentExecutionController
import com.example.overlay.AgentFloatingControlManager
import com.ali.theme.AliBackgroundStyle
import com.ali.theme.AliBottomBar
import com.ali.theme.AliBottomBarItem
import com.ali.theme.AliIconName
import com.ali.theme.AliIconStyle
import com.ali.theme.AliThemeController
import com.ali.theme.LocalAliTheme
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.ActionLogScreen
import com.example.ui.screens.BenchmarkScreen
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.WakeEnrollmentScreen
import com.example.ui.screens.AppsScreen
import com.example.ui.screens.CommandsScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.TestLoopScreen
import com.example.ui.screens.ThemePreviewConfirmBar
import com.example.ui.screens.ThemesScreen
import com.example.ui.viewmodel.ActionLogViewModel
import com.example.ui.viewmodel.AppsViewModel
import com.example.ui.viewmodel.CommandsViewModel
import com.example.ui.viewmodel.CommandsViewModelFactory
import com.example.ui.viewmodel.PermissionsViewModel
import com.example.ui.viewmodel.TestLoopViewModel

sealed class AgentDestination(
    val route: String,
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    /**
     * أيقونة التبويب بأسلوب أيقونات عائلة الثيم الحالي
     * (ممتلئ/خطّي/مستدير/حاد) — شخصية الثيم تصل الشريط نفسه،
     * لا ألوانه فقط (درس فيديو علي 2026-12-10).
     */
    fun iconFor(style: AliIconStyle): ImageVector = when (this) {
        Commands -> when (style) {
            AliIconStyle.FILLED -> Icons.Filled.Mic
            AliIconStyle.OUTLINED -> Icons.Outlined.Mic
            AliIconStyle.ROUNDED -> Icons.Rounded.Mic
            AliIconStyle.SHARP -> Icons.Sharp.Mic
        }
        Apps -> when (style) {
            AliIconStyle.FILLED -> Icons.Filled.Apps
            AliIconStyle.OUTLINED -> Icons.Outlined.Apps
            AliIconStyle.ROUNDED -> Icons.Rounded.Apps
            AliIconStyle.SHARP -> Icons.Sharp.Apps
        }
        TestLoop -> when (style) {
            AliIconStyle.FILLED -> Icons.Filled.BugReport
            AliIconStyle.OUTLINED -> Icons.Outlined.BugReport
            AliIconStyle.ROUNDED -> Icons.Rounded.BugReport
            AliIconStyle.SHARP -> Icons.Sharp.BugReport
        }
        Logs -> when (style) {
            AliIconStyle.FILLED -> Icons.Filled.History
            AliIconStyle.OUTLINED -> Icons.Outlined.History
            AliIconStyle.ROUNDED -> Icons.Rounded.History
            AliIconStyle.SHARP -> Icons.Sharp.History
        }
        Themes -> when (style) {
            AliIconStyle.FILLED -> Icons.Filled.Palette
            AliIconStyle.OUTLINED -> Icons.Outlined.Palette
            AliIconStyle.ROUNDED -> Icons.Rounded.Palette
            AliIconStyle.SHARP -> Icons.Sharp.Palette
        }
        Permissions -> when (style) {
            AliIconStyle.FILLED -> Icons.Filled.Shield
            AliIconStyle.OUTLINED -> Icons.Outlined.Shield
            AliIconStyle.ROUNDED -> Icons.Rounded.Shield
            AliIconStyle.SHARP -> Icons.Sharp.Shield
        }
    }

    data object Commands : AgentDestination(
        route = com.example.appmap.AppRoutes.COMMANDS,
        labelRes = R.string.nav_commands,
        selectedIcon = Icons.Rounded.Mic,
        unselectedIcon = Icons.Outlined.Mic
    )

    data object Apps : AgentDestination(
        route = com.example.appmap.AppRoutes.APPS,
        labelRes = R.string.nav_apps,
        selectedIcon = Icons.Rounded.Apps,
        unselectedIcon = Icons.Outlined.Apps
    )

    /** تبويب حلقة «اختبر وبلّغ» (v1.0.16). */
    data object TestLoop : AgentDestination(
        route = com.example.appmap.AppRoutes.TEST_LOOP,
        labelRes = R.string.nav_testloop,
        selectedIcon = Icons.Rounded.BugReport,
        unselectedIcon = Icons.Outlined.BugReport
    )

    data object Logs : AgentDestination(
        route = com.example.appmap.AppRoutes.LOGS,
        labelRes = R.string.nav_logs,
        selectedIcon = Icons.Rounded.History,
        unselectedIcon = Icons.Outlined.History
    )

    /** تبويب «الثيمات»: منتقي مكتبة ثيمات علي (معاينة قبل التثبيت). */
    data object Themes : AgentDestination(
        route = com.example.appmap.AppRoutes.THEMES,
        labelRes = R.string.nav_themes,
        selectedIcon = Icons.Rounded.Palette,
        unselectedIcon = Icons.Outlined.Palette
    )

    data object Permissions : AgentDestination(
        route = com.example.appmap.AppRoutes.SETTINGS,
        labelRes = R.string.nav_permissions,
        selectedIcon = Icons.Rounded.Shield,
        unselectedIcon = Icons.Outlined.Shield
    )
}

@Composable
fun PhoneAgentApp(
    appContainer: AppContainer,
    applicationContext: android.content.Context,
    themeController: AliThemeController
) {
    val navController = rememberNavController()
    // تنظيف الواجهة (علي 2026-12-11): خمسة تبويبات فقط.
    // «اختبر وبلّغ» أداة متقدمة لا تبويب يومي — مسارها باقٍ
    // ويُفتح من بطاقة «أدوات متقدمة» في الأذونات واختصار الشاشة الرئيسية.
    val destinations = listOf(
        AgentDestination.Commands,
        AgentDestination.Apps,
        AgentDestination.Logs,
        AgentDestination.Themes,
        AgentDestination.Permissions
    )

    val chatHistoryRepository = remember(applicationContext) {
        val db = PhoneAgentDatabase.getInstance(applicationContext)
        ChatHistoryRepository(db.chatMessageDao(), db.agentTaskDao())
    }
    val executionController = remember {
        AgentExecutionController()
    }
    val floatingControlManager = remember(applicationContext) {
        AgentFloatingControlManager(applicationContext)
    }
    val generalGameEngine = remember(applicationContext, appContainer, executionController, floatingControlManager) {
        GeneralGameEngine(
            context = applicationContext,
            geminiRepository = appContainer.geminiRepository,
            actionLogRepository = appContainer.actionLogRepository,
            agentPolicy = appContainer.agentPolicy,
            executionController = executionController,
            floatingControlManager = floatingControlManager,
            sensitiveActionGate = appContainer.sensitiveActionGate
        )
    }

    val commandsViewModel: CommandsViewModel = viewModel(
        factory = CommandsViewModelFactory(
            geminiRepository = appContainer.geminiRepository,
            commandExecutor = appContainer.commandExecutor,
            actionLogRepository = appContainer.actionLogRepository,
            appOrganizer = appContainer.appOrganizer,
            screenVerifier = appContainer.screenVerifier,
            voiceManager = appContainer.voiceAssistantManager,
            chatHistoryRepository = chatHistoryRepository,
            generalGameEngine = generalGameEngine,
            executionController = executionController,
            floatingControlManager = floatingControlManager,
            appContext = applicationContext,
            agentPolicy = appContainer.agentPolicy,
            sensitiveActionGate = appContainer.sensitiveActionGate,
            phoneFileManager = appContainer.phoneFileManager,
            privacyPreferences = appContainer.privacyPreferences,
            userMemoryRepository = appContainer.userMemoryRepository,
            memoryAndHabitPreferences = appContainer.memoryAndHabitPreferences,
            habitLearningEngine = appContainer.habitLearningEngine,
            networkConnectivityMonitor = appContainer.networkConnectivityMonitor,
            queuedCommandDao = appContainer.queuedCommandDao,
            appUpdateManager = appContainer.appUpdateManager,
            modelUsageCounter = appContainer.modelUsageCounter,
            appReportStore = appContainer.appReportStore
        )
    )
    val appsViewModel: AppsViewModel = viewModel(
        factory = AppsViewModel.Factory(appContainer.appOrganizer)
    )
    val testLoopViewModel: TestLoopViewModel = viewModel(
        factory = TestLoopViewModel.Factory(
            appOrganizer = appContainer.appOrganizer,
            testLoopRunner = appContainer.testLoopRunner,
            appContext = applicationContext
        )
    )
    val actionLogViewModel: ActionLogViewModel = viewModel(
        factory = ActionLogViewModel.Factory(
            actionLogRepository = appContainer.actionLogRepository,
            appOrganizer = appContainer.appOrganizer,
            commandExecutor = appContainer.commandExecutor,
            phoneFileManager = appContainer.phoneFileManager
        )
    )
    val permissionsViewModel: PermissionsViewModel = viewModel(
        factory = PermissionsViewModel.Factory(
            context = applicationContext,
            privacyPreferences = appContainer.privacyPreferences,
            userMemoryRepository = appContainer.userMemoryRepository,
            memoryAndHabitPreferences = appContainer.memoryAndHabitPreferences,
            appUpdateManager = appContainer.appUpdateManager,
            sensitiveActionGate = appContainer.sensitiveActionGate
        )
    )

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    // 1.0.89 خريطة التطبيق: إبراز مؤقت لعنصر داخل الشاشة
    // الوجهة (موصّل بعينه/بطاقة سماح دائم/اقتراحات/جلب
    // مفتاح) — يختفي وحده بعد ثوانٍ فلا يبقى وسم دائم.
    var appMapHighlight by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf<
            com.example.ui.viewmodel.AppMapOpenAction?>(null)
    }
    LaunchedEffect(appMapHighlight) {
        if (appMapHighlight != null) {
            kotlinx.coroutines.delay(8_000L)
            appMapHighlight = null
        }
    }
    fun navigateAppMap(
        action: com.example.ui.viewmodel.AppMapOpenAction
    ) {
        val entry = com.example.appmap.AppMap.byId(action.entryId)
            ?: return
        appMapHighlight = action
        navigateTo(entry.route)
    }

    // v1.0.30: فتح من اختصار شاشة رئيسية لإجراء متعلَّم — يُستهلك
    // مرة واحدة: انتقال لتبويب الاختبار وتشغيل الإجراء فوراً.
    LaunchedEffect(Unit) {
        val procedureId = appContainer.pendingRunProcedureId
        if (procedureId != null) {
            appContainer.pendingRunProcedureId = null
            navigateTo(AgentDestination.TestLoop.route)
            testLoopViewModel.runProcedure(procedureId)
        }
    }

    // ودجت/اختصار أيقونة: وجهة دخول تفتح مكانها الصحيح فعلًا.
    // StateFlow فيعمل الدخول والتطبيق مفتوح (onNewIntent) أيضًا.
    LaunchedEffect(Unit) {
        appContainer.pendingEntryDestination.collect { destination ->
            if (destination != null) {
                appContainer.pendingEntryDestination.value = null
                navigateTo(destination.route)
                when (destination) {
                    com.example.system.EntryDestination.VOICE ->
                        commandsViewModel.startVoiceCapture()
                    com.example.system.EntryDestination.PLAY ->
                        commandsViewModel.openPlayFeatureDialog()
                    com.example.system.EntryDestination.COMMANDS ->
                        appContainer.focusCommandInputRequests.value++
                    com.example.system.EntryDestination.THEMES -> Unit
                }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (!useRail) {
                        // شريط مكتبة الثيمات بشخصية العائلة (عائم/شفاف/
                        // كامل العرض + خط تمييز + أيقونات بأسلوب العائلة)
                        // بدل NavigationBar القياسي الذي كان يلوّن فقط.
                        // حشوة شريط تنقل النظام من AliBottomBar نفسه
                        // (applyInsets) فلا حشوة مزدوجة مع Scaffold.
                        val iconStyle = LocalAliTheme.current.identity.iconStyle
                        val selectedIndex = destinations.indexOfFirst { dest ->
                            currentDestination?.hierarchy?.any { it.route == dest.route } == true
                        }.coerceAtLeast(0)
                        AliBottomBar(
                            items = destinations.map { dest ->
                                AliBottomBarItem(
                                    label = stringResource(dest.labelRes),
                                    icon = AliIconName.HOME,
                                    vector = dest.iconFor(iconStyle),
                                    testTag = "nav_tab_${dest.route}",
                                )
                            },
                            selectedIndex = selectedIndex,
                            onSelect = { index -> navigateTo(destinations[index].route) },
                        )
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        val railTheme = LocalAliTheme.current
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface
                                .copy(alpha = railTheme.surfaceAlpha)
                        ) {
                            destinations.forEach { dest ->
                                val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                                val label = stringResource(dest.labelRes)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTo(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = dest.iconFor(railTheme.identity.iconStyle),
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("nav_rail_${dest.route}")
                                )
                            }
                        }
                        // خط فاصل بلون تمييز العائلة (نيون/ذهبي/زجاجي)
                        VerticalDivider(
                            color = when (railTheme.identity.background) {
                                AliBackgroundStyle.CYBER_GRID ->
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
                                AliBackgroundStyle.ARABIC_GIRIH ->
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                                AliBackgroundStyle.GLASS_BLOBS ->
                                    (if (railTheme.dark) Color.White
                                     else MaterialTheme.colorScheme.outline).copy(alpha = 0.4f)
                                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                            }
                        )
                    }

                    Column(modifier = Modifier.fillMaxSize()) {
                        // v1.0.31 (§7.1.2): لا شريط تحذير ثابت بعد اليوم —
                        // التحذير يظهر مرة واحدة كرسالة دردشة عند أول فتح
                        // للمحادثة (ChatUiPreferences + CommandsViewModel).
                        NavHost(
                            navController = navController,
                            startDestination = AgentDestination.Commands.route,
                            modifier = Modifier
                                .fillMaxSize()
                                .weight(1f)
                        ) {
                            composable(AgentDestination.Commands.route) {
                                CommandsScreen(
                                    viewModel = commandsViewModel,
                                    onOpenPermissionsTab = { navigateTo(AgentDestination.Permissions.route) },
                                    appContainer = appContainer,
                                    onOpenGuidedSetup = {
                                        navigateTo(com.example.appmap.AppRoutes.GUIDED_SETUP)
                                    },
                                    onNavigateAppMap = { action ->
                                        navigateAppMap(action)
                                    }
                                )
                            }
                            composable(AgentDestination.Apps.route) {
                                AppsScreen(
                                    viewModel = appsViewModel,
                                    onStartGameplayFromApps = {
                                        navigateTo(AgentDestination.Commands.route)
                                        commandsViewModel.playLastGameOrAsk()
                                    },
                                    onOpenPermissionsTab = { navigateTo(AgentDestination.Permissions.route) }
                                )
                            }
                            composable(AgentDestination.TestLoop.route) {
                                TestLoopScreen(viewModel = testLoopViewModel)
                            }
                            composable(AgentDestination.Logs.route) {
                                ActionLogScreen(
                                    viewModel = actionLogViewModel,
                                    // إعادة أمر مهمة سابقة كمسودة:
                                    // حقل الإدخال + تركيز، بلا تنفيذ
                                    // قبل ضغطة إرسال علي.
                                    onRerunAsDraft = { command ->
                                        navigateTo(AgentDestination.Commands.route)
                                        commandsViewModel.updateInputText(command)
                                        appContainer.focusCommandInputRequests.value++
                                    }
                                )
                            }
                            composable(AgentDestination.Themes.route) {
                                ThemesScreen(controller = themeController)
                            }
                            composable(AgentDestination.Permissions.route) {
                                PermissionsScreen(
                                    viewModel = permissionsViewModel,
                                    onOpenTestLoop = { navigateTo(AgentDestination.TestLoop.route) },
                                    onOpenBenchmark = { navigateTo(com.example.appmap.AppRoutes.BENCHMARK) },
                                    onOpenDiagnostics = { navigateTo(com.example.appmap.AppRoutes.DIAGNOSTICS) },
                                    onOpenWakeEnrollment = { navigateTo(com.example.appmap.AppRoutes.WAKE_ENROLL) },
                                    onOpenAbout = { navigateTo(com.example.appmap.AppRoutes.ABOUT) },
                                    onOpenUsage = { navigateTo(com.example.appmap.AppRoutes.USAGE) },
                                    onOpenGuide = { navigateTo(com.example.appmap.AppRoutes.GUIDE) },
                                    onOpenLearned = { navigateTo(com.example.appmap.AppRoutes.LEARNED) },
                                    onOpenReliability = {
                                        navigateTo(com.example.appmap.AppRoutes.RELIABILITY)
                                    },
                                    onOpenPending = {
                                        navigateTo(com.example.appmap.AppRoutes.PENDING)
                                    },
                                    onOpenGlobalSearch = {
                                        navigateTo(com.example.appmap.AppRoutes.GLOBAL_SEARCH)
                                    },
                                    onOpenWeeklySummary = {
                                        navigateTo(com.example.appmap.AppRoutes.WEEKLY_SUMMARY)
                                    },
                                    onOpenProviders = {
                                        navigateTo(com.example.appmap.AppRoutes.PROVIDERS)
                                    },
                                    onOpenConnectors = {
                                        navigateTo(com.example.appmap.AppRoutes.CONNECTORS)
                                    },
                                    onOpenHealth = {
                                        navigateTo(com.example.appmap.AppRoutes.HEALTH)
                                    },
                                    onOpenGuidedSetup = {
                                        navigateTo(com.example.appmap.AppRoutes.GUIDED_SETUP)
                                    },
                                    onOpenAboutSection = { section ->
                                        navigateTo(
                                            com.example.appmap.AppRoutes.aboutSection(section)
                                        )
                                    },
                                    appMapHighlightId =
                                        appMapHighlight?.takeIf {
                                            it.entryId ==
                                                "permanent-allow" ||
                                                it.entryId ==
                                                "suggestions"
                                        }?.entryId
                                )
                            }
                            // أدوات احترافية متقدمة (ليست تبويبات يومية):
                            // قياس مرجعي، تشخيص/أعطال، عينات كلمة التنبيه.
                            composable(com.example.appmap.AppRoutes.BENCHMARK) {
                                BenchmarkScreen(onRunTask = { task ->
                                    navigateTo(AgentDestination.Commands.route)
                                    commandsViewModel.analyzeAndPlanCommand(task.commandAr)
                                })
                            }
                            composable(com.example.appmap.AppRoutes.DIAGNOSTICS) { DiagnosticsScreen() }
                            composable(com.example.appmap.AppRoutes.WAKE_ENROLL) { WakeEnrollmentScreen() }
                            // «حول» بقسم اختياري (1.0.73): مركز
                            // الإعدادات يقفز لقسمه (قفل/هدوء/نسخ/
                            // احتفاظ/تقرير) وبلا قسم يفتح من أعلاه
                            // كما كان — كل مسار «about» قائم يعمل.
                            composable(
                                com.example.appmap.AppRoutes.ABOUT + "?section={section}",
                                arguments = listOf(
                                    androidx.navigation.navArgument(
                                        "section"
                                    ) {
                                        type = androidx.navigation
                                            .NavType.StringType
                                        nullable = true
                                        defaultValue = null
                                    }
                                )
                            ) { entry ->
                                AboutScreen(
                                    modelUsageDailyStore =
                                        appContainer.modelUsageDailyStore,
                                    initialSection = entry.arguments
                                        ?.getString("section")
                                )
                            }
                            composable(com.example.appmap.AppRoutes.GUIDE) {
                                com.example.ui.screens.GuideScreen()
                            }
                            composable(com.example.appmap.AppRoutes.USAGE) {
                                com.example.ui.screens.UsageScreen(
                                    modelUsageCounter = appContainer.modelUsageCounter,
                                    actionLogRepository = appContainer.actionLogRepository,
                                    modelUsageDailyStore = appContainer.modelUsageDailyStore,
                                    stepTimingStore = appContainer
                                        .stepTimingStore,
                                    providerStates = appContainer
                                        .providerStore.uiStates(),
                                    geminiQuotaState = appContainer
                                        .providerStore
                                        .geminiQuotaState(
                                            System.currentTimeMillis()
                                        )
                                )
                            }
                            composable(com.example.appmap.AppRoutes.RELIABILITY) {
                                com.example.ui.screens.ReliabilityScreen(
                                    onOpenAbout = {
                                        navigateTo(com.example.appmap.AppRoutes.ABOUT)
                                    }
                                )
                            }
                            composable(com.example.appmap.AppRoutes.PENDING) {
                                com.example.ui.screens.PendingCommandsScreen(
                                    queuedCommandDao =
                                        appContainer.queuedCommandDao,
                                    // مسودة فقط كإعادة المهمة:
                                    // حقل الإدخال + تركيز، بلا تنفيذ
                                    // قبل ضغطة إرسال علي.
                                    onRunAsDraft = { command ->
                                        navigateTo(
                                            AgentDestination.Commands.route
                                        )
                                        commandsViewModel
                                            .updateInputText(command)
                                        appContainer
                                            .focusCommandInputRequests
                                            .value++
                                    }
                                )
                            }
                            composable(com.example.appmap.AppRoutes.GLOBAL_SEARCH) {
                                com.example.ui.screens.GlobalSearchScreen(
                                    // مسودة فقط كإعادة المهمة:
                                    // حقل الإدخال + تركيز، بلا تنفيذ
                                    // قبل ضغطة إرسال علي.
                                    onDraft = { command ->
                                        navigateTo(
                                            AgentDestination.Commands.route
                                        )
                                        commandsViewModel
                                            .updateInputText(command)
                                        appContainer
                                            .focusCommandInputRequests
                                            .value++
                                    },
                                    onOpenLearned = {
                                        navigateTo(com.example.appmap.AppRoutes.LEARNED)
                                    },
                                    onOpenDestination = { route ->
                                        navigateTo(route)
                                    }
                                )
                            }
                            composable(com.example.appmap.AppRoutes.WEEKLY_SUMMARY) {
                                com.example.ui.screens
                                    .WeeklySummaryScreen()
                            }
                            composable(com.example.appmap.AppRoutes.PROVIDERS) {
                                com.example.ui.screens.ProvidersScreen(
                                    store = appContainer.providerStore,
                                    router = appContainer.providerRouter,
                                    appMapHighlightId =
                                        appMapHighlight?.takeIf {
                                            it.entryId ==
                                                "guided-key-fetch"
                                        }?.entryId,
                                    appMapHighlightNameAr =
                                        appMapHighlight?.takeIf {
                                            it.entryId == "providers"
                                        }?.highlightAr.orEmpty()
                                )
                            }
                            composable(com.example.appmap.AppRoutes.CONNECTORS) {
                                com.example.ui.screens.ConnectorsScreen(
                                    store = appContainer.connectorStore,
                                    highlightNameAr =
                                        appMapHighlight?.takeIf {
                                            it.entryId == "connectors"
                                        }?.highlightAr.orEmpty()
                                )
                            }
                            composable(com.example.appmap.AppRoutes.HEALTH) {
                                com.example.ui.screens.HealthScreen(
                                    onOpenRoute = { route ->
                                        navigateTo(route)
                                    }
                                )
                            }
                            // إعداد أول تشغيل موجَّه (1.0.74):
                            // سبع خطوات بحالات مقاسة، تخطي
                            // ولاحقًا محفوظان، وأول أمر مسودة
                            // فقط بلا تنفيذ قبل إرسال علي.
                            composable(com.example.appmap.AppRoutes.GUIDED_SETUP) {
                                com.example.ui.screens
                                    .GuidedSetupScreen(
                                        themeController =
                                            themeController,
                                        onOpenProviders = {
                                            navigateTo(com.example.appmap.AppRoutes.PROVIDERS)
                                        },
                                        onDraftCommand = { command ->
                                            navigateTo(
                                                AgentDestination
                                                    .Commands.route
                                            )
                                            commandsViewModel
                                                .updateInputText(command)
                                            appContainer
                                                .focusCommandInputRequests
                                                .value++
                                        },
                                        onFinish = {
                                            navigateTo(
                                                AgentDestination
                                                    .Commands.route
                                            )
                                        },
                                        onLater = {
                                            navigateTo(
                                                AgentDestination
                                                    .Permissions.route
                                            )
                                        },
                                        // لحظة الإبهار (1.0.80):
                                        // النموذج نفسه يفهم
                                        // ويخطط قبل أي إذن —
                                        // معاينة بلا تنفيذ،
                                        // ولا مهمة بلا نموذج.
                                        onWowPlan = { command ->
                                            val apps = runCatching {
                                                appContainer
                                                    .appOrganizer
                                                    .loadInstalledApps(
                                                        emptyMap()
                                                    )
                                                    .map { it.label }
                                            }.getOrDefault(
                                                emptyList()
                                            )
                                            val plan = appContainer
                                                .geminiRepository
                                                .generateCommandPlan(
                                                    userCommand =
                                                        command,
                                                    installedAppNames =
                                                        apps,
                                                    currentScreenSummary =
                                                        "شاشة الإعداد " +
                                                            "الموجَّه " +
                                                            "لأول تشغيل " +
                                                            "— لم تُمنح " +
                                                            "أذونات بعد، " +
                                                            "خطة معاينة " +
                                                            "فقط بلا تنفيذ"
                                                )
                                            com.example.onboarding
                                                .WowPolicy
                                                .previewFromPlan(plan)
                                        }
                                    )
                            }
                            composable(com.example.appmap.AppRoutes.LEARNED) {
                                com.example.ui.screens.LearnedDataScreen(
                                    userMemoryRepository =
                                        appContainer.userMemoryRepository,
                                    learnedProcedureDao =
                                        appContainer.learnedProcedureDao,
                                    gameMemoryStore =
                                        appContainer.gameMemoryStore
                                )
                            }
                        }
                        // شريط تثبيت/إلغاء معاينة الثيم فوق أي شاشة
                        if (themeController.isPreviewing) {
                            ThemePreviewConfirmBar(controller = themeController)
                        }
                    }
                }
            }
    }
}
