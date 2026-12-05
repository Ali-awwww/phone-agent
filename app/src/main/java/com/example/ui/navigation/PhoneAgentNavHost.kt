package com.example.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.example.ui.components.AgentSafetyWarningBanner
import com.example.ui.components.AppleBackground
import com.example.ui.screens.ActionLogScreen
import com.example.ui.screens.AppsScreen
import com.example.ui.screens.CommandsScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.TestLoopScreen
import com.example.ui.theme.AppleBgNavy
import com.example.ui.theme.AppleSeparator
import com.example.ui.theme.AppleTeal
import com.example.ui.theme.AppleCardSecondary
import com.example.ui.theme.AppleCardSurface
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary
import com.example.ui.viewmodel.ActionLogViewModel
import com.example.ui.viewmodel.AppsViewModel
import com.example.ui.viewmodel.CommandsViewModel
import com.example.ui.viewmodel.PermissionsViewModel
import com.example.ui.viewmodel.TestLoopViewModel

sealed class AgentDestination(
    val route: String,
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    data object Commands : AgentDestination(
        route = "commands",
        labelRes = R.string.nav_commands,
        selectedIcon = Icons.Rounded.Mic,
        unselectedIcon = Icons.Outlined.Mic
    )

    data object Apps : AgentDestination(
        route = "apps",
        labelRes = R.string.nav_apps,
        selectedIcon = Icons.Rounded.Apps,
        unselectedIcon = Icons.Outlined.Apps
    )

    /** تبويب حلقة «اختبر وبلّغ» (v1.0.16). */
    data object TestLoop : AgentDestination(
        route = "testloop",
        labelRes = R.string.nav_testloop,
        selectedIcon = Icons.Rounded.BugReport,
        unselectedIcon = Icons.Outlined.BugReport
    )

    data object Logs : AgentDestination(
        route = "logs",
        labelRes = R.string.nav_logs,
        selectedIcon = Icons.Rounded.History,
        unselectedIcon = Icons.Outlined.History
    )

    data object Permissions : AgentDestination(
        route = "permissions",
        labelRes = R.string.nav_permissions,
        selectedIcon = Icons.Rounded.Shield,
        unselectedIcon = Icons.Outlined.Shield
    )
}

@Composable
fun PhoneAgentApp(
    appContainer: AppContainer,
    applicationContext: android.content.Context
) {
    val navController = rememberNavController()
    val destinations = listOf(
        AgentDestination.Commands,
        AgentDestination.Apps,
        AgentDestination.TestLoop,
        AgentDestination.Logs,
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
        factory = CommandsViewModel.Factory(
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

    AppleBackground {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (!useRail) {
                        Surface(
                            color = Color(0xFF0B0B13),
                            border = BorderStroke(1.dp, AppleSeparator.copy(alpha = 0.30f))
                        ) {
                            NavigationBar(containerColor = Color.Transparent) {
                                destinations.forEach { dest ->
                                    val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                                    val label = stringResource(dest.labelRes)
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateTo(dest.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = label
                                            )
                                        },
                                        label = { Text(label) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = AppleTeal,
                                            selectedTextColor = AppleTeal,
                                            indicatorColor = AppleTeal.copy(alpha = 0.14f),
                                            unselectedIconColor = AppleTextSecondary,
                                            unselectedTextColor = AppleTextSecondary
                                        ),
                                        modifier = Modifier.testTag("nav_tab_${dest.route}")
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(containerColor = Color(0xFF0B0B13)) {
                            destinations.forEach { dest ->
                                val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                                val label = stringResource(dest.labelRes)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTo(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = AppleTeal,
                                        selectedTextColor = AppleTeal,
                                        indicatorColor = AppleTeal.copy(alpha = 0.14f),
                                        unselectedIconColor = AppleTextSecondary,
                                        unselectedTextColor = AppleTextSecondary
                                    ),
                                    modifier = Modifier.testTag("nav_rail_${dest.route}")
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.fillMaxSize()) {
                        // شريط التحذير الأصفر ثابت وظاهر دائماً في كل الشاشات الخمس (بما فيها شاشة الدردشة)
                        AgentSafetyWarningBanner()
                        HorizontalDivider(color = AppleSeparator.copy(alpha = 0.25f), thickness = 0.5.dp)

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
                                    appContainer = appContainer
                                )
                            }
                            composable(AgentDestination.Apps.route) {
                                AppsScreen(
                                    viewModel = appsViewModel,
                                    onStartGameplayFromApps = {
                                        navigateTo(AgentDestination.Commands.route)
                                        commandsViewModel.analyzeAndPlanCommand("العب لعبة")
                                    },
                                    onOpenPermissionsTab = { navigateTo(AgentDestination.Permissions.route) }
                                )
                            }
                            composable(AgentDestination.TestLoop.route) {
                                TestLoopScreen(viewModel = testLoopViewModel)
                            }
                            composable(AgentDestination.Logs.route) {
                                ActionLogScreen(viewModel = actionLogViewModel)
                            }
                            composable(AgentDestination.Permissions.route) {
                                PermissionsScreen(viewModel = permissionsViewModel)
                            }
                        }
                    }
                }
            }
        }
    }
}
