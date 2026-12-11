package com.example.phase8

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Looper
import android.provider.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.lifecycle.viewModelScope
import com.example.data.ai.GeminiModelClient
import com.example.data.ai.GeminiRepository
import com.example.data.local.ActionLogRepository
import com.example.data.local.ActionStatus
import com.example.data.local.ChatHistoryRepository
import com.example.data.local.PhoneAgentDatabase
import com.example.data.local.UserMemoryRepository
import com.example.executor.ChatIntentRouter
import com.example.executor.ChatRouteIntent
import com.example.executor.CommandExecutor
import com.example.executor.GenericTaskConfig
import com.example.executor.ModelRouteTier
import com.example.executor.ToolRegistry
import com.example.organizer.AppMatchResult
import com.example.organizer.AppNameMatcher
import com.example.files.FileCleanupBatch
import com.example.files.FileScanCategory
import com.example.files.FileTrashManager
import com.example.files.PhoneFileManager
import com.example.files.ScannedFileItem
import com.example.files.TrashItemRecord
import com.example.game.GameAccessGate
import com.example.game.PlaySubMode
import com.example.game.GeneralGameEngine
import com.example.habits.HabitLearningEngine
import com.example.model.AgentPlanStep
import com.example.model.AppFolder
import com.example.model.StepActionType
import com.example.model.StepVerificationStatus
import com.example.modes.AgentMode
import com.example.network.NetworkConnectivityMonitor
import com.example.network.NetworkTier
import com.example.organizer.AppOrganizer
import com.example.organizer.InstalledAppInfo
import com.example.overlay.AgentExecutionController
import com.example.overlay.AgentFloatingControlManager
import com.example.policy.AgentPolicy
import com.example.policy.SensitiveActionGate
import com.example.security.AppCheckTokenClient
import com.example.security.MemoryAndHabitPreferences
import com.example.security.PrivacyPreferences
import com.example.service.PhoneAgentAccessibilityService
import com.example.service.ScreenStateBridge
import com.example.ui.components.FileTrashDialog
import com.example.ui.components.GameAccessibilityGateDialog
import com.example.ui.screens.ActionLogScreen
import com.example.ui.theme.PhoneAgentTheme
import com.example.ui.viewmodel.ActionLogViewModel
import com.example.ui.viewmodel.AppsViewModel
import com.example.ui.viewmodel.CommandsViewModel
import com.example.ui.viewmodel.VerifiedPlayResult
import com.example.verifier.ScreenVerifier
import com.example.voice.VoiceAssistantManager
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase8GameGateModesTrashTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: PhoneAgentDatabase
    private lateinit var privacyPrefs: PrivacyPreferences
    private lateinit var memoryPrefs: MemoryAndHabitPreferences
    private lateinit var userMemoryRepo: UserMemoryRepository
    private lateinit var actionLogRepo: ActionLogRepository
    private lateinit var chatHistoryRepo: ChatHistoryRepository
    private lateinit var habitEngine: HabitLearningEngine
    private lateinit var sandboxDir: File

    // F7 (v1.0.24): بيئة الاختبار الحالية — حتى يلغي tearDown نطاقات
    // ViewModels قبل إغلاق قاعدة البيانات (انظر tearDown).
    private var currentEnv: TestEnv? = null

    // v1.0.25 (F7 failure-path leak, QA-1.0.24 §F7): the isolated DB/VM
    // built by buildIsolatedTrashVm() were locals — if a regression test
    // failed mid-body (before its own cancel/close lines), tearDown never
    // knew about them and the live scope + closed DB leaked into the next
    // test. Track them here and clean them in tearDown (same order:
    // cancel the scope before closing its DB).
    private var isolatedDb: PhoneAgentDatabase? = null
    private var isolatedVm: ActionLogViewModel? = null

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        sandboxDir = Files.createTempDirectory("phase8_sandbox").toFile()
        setAccessibilityEnabled(false)
        ScreenStateBridge.clearSnapshot()

        db = Room.inMemoryDatabaseBuilder(context, PhoneAgentDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        privacyPrefs = PrivacyPreferences(context).apply { setPrivacyModeEnabled(false) }
        memoryPrefs = MemoryAndHabitPreferences(context).apply {
            setActiveAgentMode(AgentMode.NORMAL)
            setPredictiveLearningEnabled(false)
            setMorningRoutineApproved(false)
            setTurnsSinceLastSummary(0)
        }
        userMemoryRepo = UserMemoryRepository(
            memoryDao = db.userMemoryDao(),
            habitDao = db.habitLogDao(),
            summaryDao = db.conversationSummaryDao(),
            privacyPreferences = privacyPrefs
        )
        actionLogRepo = ActionLogRepository(db.actionLogDao(), privacyPrefs)
        chatHistoryRepo = ChatHistoryRepository(db.chatMessageDao(), db.agentTaskDao())
        habitEngine = HabitLearningEngine(
            appContext = context,
            userMemoryRepository = userMemoryRepo,
            actionLogDao = db.actionLogDao(),
            memoryPrefs = memoryPrefs,
            privacyPreferences = privacyPrefs,
            agentPolicy = AgentPolicy()
        )
    }

    @After
    fun tearDown() {
        // F7 (v1.0.24 — تسرب run #35): إلغاء نطاقات ViewModels أولاً، قبل
        // إغلاق قاعدة البيانات. نطاق حي (تجميع uiState في ActionLogViewModel
        // يراقب تدفقات Room، أو إطلاق معلّق في CommandsViewModel) كان يرمي
        // على قاعدة مغلقة داخل viewModelScope، فيتسرّب الاستثناء غير
        // الملتقط إلى الاختبار التالي ويفشله.
        currentEnv?.let { env ->
            env.commandsVm.viewModelScope.cancel()
            env.actionLogVm.viewModelScope.cancel()
            env.appsVm.viewModelScope.cancel()
        }
        currentEnv = null
        // v1.0.25: clean the isolated F7 DB/VM too (see field comment).
        // runCatching: on the success path the test itself already
        // cancelled/closed them; cleanup must never fail tearDown.
        isolatedVm?.let { runCatching { it.viewModelScope.cancel() } }
        isolatedDb?.let { runCatching { it.close() } }
        isolatedVm = null
        isolatedDb = null
        setAccessibilityEnabled(false)
        ScreenStateBridge.clearSnapshot()
        memoryPrefs.setActiveAgentMode(AgentMode.NORMAL)
        db.close()
        sandboxDir.deleteRecursively()
    }

    private fun setAccessibilityEnabled(enabled: Boolean) {
        ScreenStateBridge.detachService()
        val value = if (enabled) {
            ComponentName(context, PhoneAgentAccessibilityService::class.java).flattenToString()
        } else {
            ""
        }
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            value
        )
    }

    private fun registerFakeLauncherApp(
        packageName: String,
        label: String,
        isGameCategory: Boolean = false
    ) {
        val shadowPm = Shadows.shadowOf(context.packageManager)
        val component = ComponentName(packageName, "$packageName.MainActivity")
        val appInfo = ApplicationInfo().apply {
            this.packageName = packageName
            this.name = label
            this.nonLocalizedLabel = label
            if (isGameCategory) {
                @Suppress("DEPRECATION")
                this.flags = this.flags or ApplicationInfo.FLAG_IS_GAME
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    this.category = ApplicationInfo.CATEGORY_GAME
                }
            }
        }
        val pkgInfo = android.content.pm.PackageInfo().apply {
            this.packageName = packageName
            this.applicationInfo = appInfo
        }
        shadowPm.installPackage(pkgInfo)
        val launchIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setPackage(packageName)
            setComponent(component)
        }
        val resolveInfo = android.content.pm.ResolveInfo().apply {
            activityInfo = android.content.pm.ActivityInfo().apply {
                this.packageName = packageName
                this.name = component.className
                this.applicationInfo = appInfo
                this.nonLocalizedLabel = label
            }
            nonLocalizedLabel = label
        }
        shadowPm.addResolveInfoForIntent(launchIntent, resolveInfo)
        shadowPm.addResolveInfoForIntent(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
            resolveInfo
        )
        shadowPm.addResolveInfoForIntent(
            Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                setPackage(packageName)
            },
            resolveInfo
        )
    }

    private data class TestEnv(
        val commandsVm: CommandsViewModel,
        val actionLogVm: ActionLogViewModel,
        val appsVm: AppsViewModel,
        val executor: CommandExecutor,
        val verifier: ScreenVerifier,
        val organizer: AppOrganizer,
        val fileManager: PhoneFileManager,
        val trashManager: FileTrashManager
    )

    private fun buildTestEnv(): TestEnv {
        val fakeAppCheck = object : AppCheckTokenClient {
            override suspend fun getToken(forceRefresh: Boolean) = "test-token"
            override suspend fun clearStoredTokens() {}
        }
        val fakeClient = object : GeminiModelClient {
            override suspend fun generatePlanJson(prompt: String) =
                """{"understandingSummaryAr":"خطة","spokenReplyAr":"تم","steps":[]}"""

            override suspend fun generateAudioPlanJson(
                audioBytes: ByteArray,
                mimeType: String,
                prompt: String
            ) = """{"transcript":"افتح","understandingSummaryAr":"فتح","spokenReplyAr":"حسناً","steps":[]}"""

            override suspend fun generateVerificationJson(prompt: String) =
                """{"verified":true,"explanationAr":"تم"}"""

            override suspend fun generateCategorizationJson(prompt: String) = "{}"
            override suspend fun generateGeneralArabicText(prompt: String) = "رد"
        }
        val networkMonitor = NetworkConnectivityMonitor(context, initialOverride = NetworkTier.NORMAL)
        val geminiRepo = GeminiRepository(
            appCheckClient = fakeAppCheck,
            modelClient = fakeClient,
            privacyPreferences = privacyPrefs,
            networkTierProvider = { networkMonitor.currentTier }
        )
        val policy = AgentPolicy()
        val gate = SensitiveActionGate(policy)
        val verifier = ScreenVerifier(context, geminiRepo)
        val executor = CommandExecutor(
            context = context,
            actionLogRepository = actionLogRepo,
            geminiRepository = geminiRepo,
            screenVerifier = verifier,
            agentPolicy = policy,
            sensitiveActionGate = gate,
            privacyPreferences = privacyPrefs
        )
        val organizer = AppOrganizer(
            context = context,
            appOrganizationDao = db.appOrganizationDao(),
            actionLogRepository = actionLogRepo,
            geminiRepository = geminiRepo,
            privacyPreferences = privacyPrefs
        )
        val trashRoot = File(sandboxDir, "wakeel_trash")
        val trashManager = FileTrashManager(trashRoot, context.packageName)
        val fileManager = PhoneFileManager(
            context = context,
            actionLogRepository = actionLogRepo,
            agentPolicy = policy,
            trashRootDir = trashRoot,
            trashManager = trashManager
        )
        val executionController = AgentExecutionController()
        val floatingManager = AgentFloatingControlManager(context)
        val gameEngine = GeneralGameEngine(
            context = context,
            geminiRepository = geminiRepo,
            actionLogRepository = actionLogRepo,
            agentPolicy = policy,
            executionController = executionController,
            floatingControlManager = floatingManager,
            sensitiveActionGate = gate,
            privacyPreferences = privacyPrefs
        )
        val commandsVm = CommandsViewModel(
            geminiRepository = geminiRepo,
            commandExecutor = executor,
            actionLogRepository = actionLogRepo,
            appOrganizer = organizer,
            screenVerifier = verifier,
            voiceManager = VoiceAssistantManager(context),
            chatHistoryRepository = chatHistoryRepo,
            generalGameEngine = gameEngine,
            executionController = executionController,
            floatingControlManager = floatingManager,
            appContext = context,
            agentPolicy = policy,
            sensitiveActionGate = gate,
            phoneFileManager = fileManager,
            privacyPreferences = privacyPrefs,
            userMemoryRepository = userMemoryRepo,
            memoryAndHabitPreferences = memoryPrefs,
            habitLearningEngine = habitEngine,
            networkConnectivityMonitor = networkMonitor,
            queuedCommandDao = db.queuedCommandDao()
        )
        val actionLogVm = ActionLogViewModel(
            actionLogRepository = actionLogRepo,
            appOrganizer = organizer,
            commandExecutor = executor,
            phoneFileManager = fileManager
        )
        val appsVm = AppsViewModel(organizer)
        return TestEnv(
            commandsVm = commandsVm,
            actionLogVm = actionLogVm,
            appsVm = appsVm,
            executor = executor,
            verifier = verifier,
            organizer = organizer,
            fileManager = fileManager,
            trashManager = trashManager
        ).also { currentEnv = it }
    }

    private suspend fun awaitCondition(
        timeoutMs: Long = 4000L,
        predicate: suspend () -> Boolean
    ) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            delay(25)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    // v1.0.33: awaitCondition لا يقدّم الساعة الافتراضية للمهام
    // المؤجلة على Main (delay(500) في انتظار المقدمة) — idle() وحده
    // لا يكفي (أثبته RED R2: رسالة «تولّيت اللعب الآن» المؤجلة 1200ms
    // لم تظهر أبداً خلال 15 ثانية من idle()). هذا المساعد يقدّم
    // الساعة 500ms في كل دورة فيقدّم التأخيرات فعلياً.
    private suspend fun awaitConditionWithClock(
        timeoutMs: Long = 20000L,
        predicate: suspend () -> Boolean
    ) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(500, TimeUnit.MILLISECONDS)
            if (predicate()) return
            delay(25)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    // ==================== (أ) بوابة الألعاب ====================

    @Test
    fun `item a - GameAccessGate detects games across folder, heuristics, and ApplicationInfo flags`() {
        registerFakeLauncherApp("com.unknown.myapp", "تطبيقي الغامض", isGameCategory = true)
        registerFakeLauncherApp("com.example.notes", "المفكرة", isGameCategory = false)

        assertTrue(GameAccessGate.isGameApp(context, "com.any.pkg", "تطبيق عادي", AppFolder.GAMES))
        assertTrue(GameAccessGate.isGameApp(context, "jp.konami.pesam", "eFootball"))
        assertTrue(GameAccessGate.isGameApp(context, "com.test.board", "لعبة الشطرنج"))
        assertTrue(GameAccessGate.isGameApp(context, "com.unknown.myapp", "تطبيقي الغامض"))
        assertFalse(GameAccessGate.isGameApp(context, "com.example.notes", "المفكرة", AppFolder.TOOLS))
    }

    @Test
    fun `item a - GameAccessGate blocks games with Arabic step-by-step guide when Accessibility OFF and allows when ON`() {
        setAccessibilityEnabled(false)
        val blocked = GameAccessGate.checkBeforeOpeningApp(
            context = context,
            packageName = "com.tencent.ig",
            label = "PUBG Mobile",
            knownFolder = AppFolder.GAMES
        )
        assertFalse(blocked.allowed)
        assertTrue(blocked.isGame)
        assertTrue(blocked.explanationAr.contains("إمكانية الوصول"))
        assertTrue(blocked.explanationAr.contains("1."))
        assertTrue(blocked.explanationAr.contains("2."))
        assertTrue(blocked.explanationAr.contains("3."))

        setAccessibilityEnabled(true)
        val allowed = GameAccessGate.checkBeforeOpeningApp(
            context = context,
            packageName = "com.tencent.ig",
            label = "PUBG Mobile",
            knownFolder = AppFolder.GAMES
        )
        assertTrue(allowed.allowed)
    }

    @Test
    fun `item a - AppsViewModel blocks game launch without startActivity when Accessibility OFF, while opening non-game apps`() {
        val env = buildTestEnv()
        registerFakeLauncherApp("com.pubg.game", "PUBG", isGameCategory = true)
        registerFakeLauncherApp("com.utility.notes", "Notes", isGameCategory = false)
        val shadowApp = Shadows.shadowOf(context as Application)
        shadowApp.clearNextStartedActivities()

        setAccessibilityEnabled(false)
        val gameApp = InstalledAppInfo(
            packageName = "com.pubg.game",
            label = "PUBG",
            folder = AppFolder.GAMES
        )
        env.appsVm.openApp(context, gameApp)
        assertNull(shadowApp.nextStartedActivity)
        assertNotNull(env.appsVm.state.value.gameGateBlockedState)
        assertEquals("PUBG", env.appsVm.state.value.gameGateBlockedState?.first)
        assertTrue(env.appsVm.state.value.gameGateBlockedState?.second?.contains("1.") == true)

        env.appsVm.dismissGameGateDialog()
        assertNull(env.appsVm.state.value.gameGateBlockedState)

        // Non-game app opens even when Accessibility is OFF
        val notesApp = InstalledAppInfo(
            packageName = "com.utility.notes",
            label = "Notes",
            folder = AppFolder.TOOLS
        )
        env.appsVm.openApp(context, notesApp)
        assertNotNull(shadowApp.nextStartedActivity)

        // With Accessibility ON, game also opens
        shadowApp.clearNextStartedActivities()
        setAccessibilityEnabled(true)
        env.appsVm.openApp(context, gameApp)
        assertNotNull(shadowApp.nextStartedActivity)
    }

    @Test
    fun `item a - ScreenVerifier and CommandExecutor block OPEN_APP for games when Accessibility OFF`() = runBlocking {
        val env = buildTestEnv()
        registerFakeLauncherApp("com.chess.app", "Chess Master", isGameCategory = true)
        val gameApp = InstalledAppInfo(
            packageName = "com.chess.app",
            label = "Chess Master",
            folder = AppFolder.GAMES
        )
        val openGameStep = AgentPlanStep(
            stepNumber = 1,
            titleAr = "فتح الشطرنج",
            descriptionAr = "تشغيل لعبة الشطرنج",
            actionType = StepActionType.OPEN_APP,
            targetAppName = "Chess Master"
        )

        setAccessibilityEnabled(false)
        val shadowApp = Shadows.shadowOf(context as Application)
        shadowApp.clearNextStartedActivities()

        val preCheck = env.verifier.verifyBeforeStep(openGameStep, listOf(gameApp))
        assertFalse(preCheck.allowed)
        assertEquals(StepVerificationStatus.VERIFICATION_FAILED, preCheck.verificationStatus)
        assertTrue(preCheck.reasonAr.contains("إمكانية الوصول"))

        val outcome = env.executor.executeStep(openGameStep, listOf(gameApp))
        assertFalse(outcome.success)
        assertNull(shadowApp.nextStartedActivity)
        assertTrue(outcome.messageAr.contains("إمكانية الوصول"))
    }

    @Test
    fun `item a - CommandsViewModel blocks local open app, chat launch, and gameplay picker for games when Accessibility OFF`() = runBlocking {
        val env = buildTestEnv()
        registerFakeLauncherApp("jp.konami.pesam", "eFootball", isGameCategory = true)
        val shadowApp = Shadows.shadowOf(context as Application)
        shadowApp.clearNextStartedActivities()

        setAccessibilityEnabled(false)

        // 1) Local open app command
        env.commandsVm.refreshInstalledAppsCache(forceRefresh = true)
        // 1.0.57: انتظار حقيقي لاكتمال تحديث ذاكرة التطبيقات بدل
        // delay ثابت — على آلة بطيئة كان التحليل يسبق الذاكرة
        // فيذهب للمخطط ولا تُضبط حالة حظر اللعبة أبدًا (سباق).
        awaitCondition {
            env.commandsVm.installedAppsByPackage.value
                .containsKey("jp.konami.pesam")
        }
        env.commandsVm.analyzeAndPlanCommand("افتح ايفتبول")
        awaitCondition { env.commandsVm.state.value.gameGateBlockedState != null }
        assertNull(shadowApp.nextStartedActivity)
        assertNotNull(env.commandsVm.state.value.gameGateBlockedState)
        assertTrue(env.commandsVm.state.value.lastSpokenReply.contains("1."))

        env.commandsVm.dismissGameGateDialog()

        // 2) Direct chat card launch
        val chatLaunched = env.commandsVm.launchAppFromChat("jp.konami.pesam", "eFootball")
        assertFalse(chatLaunched)
        awaitCondition { env.commandsVm.state.value.gameGateBlockedState != null }
        assertNull(shadowApp.nextStartedActivity)

        env.commandsVm.dismissGameGateDialog()

        // 3) Start gameplay goal + named game flow (v1.0.33: the picker
        // is gone; the blocked gate is reached through the new flow)
        env.commandsVm.startGameplayGoal("العب مباراة")
        awaitCondition { env.commandsVm.state.value.gameGateBlockedState != null }
        assertNull(shadowApp.nextStartedActivity)

        env.commandsVm.dismissGameGateDialog()
        env.commandsVm.startGameplayGoal("العب معي في لعبة ايفتبول", "ايفتبول")
        awaitCondition { env.commandsVm.state.value.gameGateBlockedState != null }
        assertNull(shadowApp.nextStartedActivity)

        val logs = actionLogRepo.allLogs.first()
        assertTrue(logs.any { it.actionType == "GAME_GATE_BLOCKED_ACCESSIBILITY" })
    }

    @Test
    fun `item a - GameAccessibilityGateDialog renders step-by-step Arabic instructions and triggers Accessibility settings action`() {
        var openAccessibilityClicked = false
        var openPermissionsClicked = false
        var dismissed = false

        composeRule.setContent {
            PhoneAgentTheme {
                GameAccessibilityGateDialog(
                    appLabel = "eFootball",
                    explanationAr = GameAccessGate.buildStepByStepAccessibilityGuideAr("eFootball"),
                    onOpenAccessibilitySettings = { openAccessibilityClicked = true },
                    onOpenPermissionsTab = { openPermissionsClicked = true },
                    onDismiss = { dismissed = true }
                )
            }
        }

        composeRule.onNodeWithTag("game_accessibility_gate_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("تفعيل إمكانية الوصول مطلوب للألعاب").assertIsDisplayed()
        composeRule.onNodeWithTag("game_gate_open_accessibility_button").performClick()
        assertTrue(openAccessibilityClicked)

        composeRule.onNodeWithTag("game_gate_open_permissions_button").performClick()
        assertTrue(openPermissionsClicked)

        composeRule.onNodeWithTag("game_gate_dismiss_button").performClick()
        assertTrue(dismissed)
    }

    // ==================== (ب) الأوضاع كأدوات (بدون وضع الطفل/الضيف نهائياً) ====================

    @Test
    fun `item b - ToolRegistry registers NO agent modes and contains NO child or guest mode`() {
        // v1.0.31 (D1/D2): التعلّم/التنظيف/السفر حُذفت كأدوات —
        // AgentMode بقي فيه الوضع العادي وحده، ولا أداة أوضاع مسجّلة.
        val allTools = ToolRegistry.getAllTools()
        assertNull(ToolRegistry.getTool("learning_mode"))
        assertNull(ToolRegistry.getTool("cleaning_mode"))
        assertNull(ToolRegistry.getTool("travel_mode"))
        assertEquals(listOf(AgentMode.NORMAL), AgentMode.entries)
        assertNull(AgentMode.fromToolName("learning_mode"))

        val promptDesc = ToolRegistry.getRegistryPromptDescription()
        assertFalse(promptDesc.contains("learning_mode"))
        assertFalse(promptDesc.contains("cleaning_mode"))
        assertFalse(promptDesc.contains("travel_mode"))

        // Verify Child/Guest mode is completely absent
        assertTrue(AgentMode.entries.none {
            it.name.contains("CHILD", ignoreCase = true) ||
                it.name.contains("GUEST", ignoreCase = true) ||
                it.titleAr.contains("طفل") ||
                it.titleAr.contains("ضيف")
        })
        assertTrue(allTools.none {
            it.name.contains("child", ignoreCase = true) ||
                it.name.contains("guest", ignoreCase = true) ||
                it.titleAr.contains("طفل") ||
                it.titleAr.contains("ضيف")
        })
        // PlaySubMode is NOT a tool: three sub-modes, no toolName.
        assertEquals(3, PlaySubMode.entries.size)
        assertEquals(PlaySubMode.SLOW_PLAYER, PlaySubMode.DEFAULT)
    }

    @Test
    fun `item b - ChatIntentRouter routes Arabic voice and text sub-mode phrases to SelectPlaySubMode and ToolRegistry resolves them`() {
        val coachRoute = ChatIntentRouter.classifyIntent("بدل للمدرب")
        assertTrue(coachRoute is ChatRouteIntent.SelectPlaySubMode)
        assertEquals(PlaySubMode.COACH, (coachRoute as ChatRouteIntent.SelectPlaySubMode).mode)
        assertEquals(ModelRouteTier.FLASH, ChatIntentRouter.classifyModelTier("بدل للمدرب"))
        assertEquals("play_sub_mode", ToolRegistry.resolveIntent("بدل للمدرب").toolName)

        val assistantRoute = ChatIntentRouter.classifyIntent("مساعد اللعبة")
        assertTrue(assistantRoute is ChatRouteIntent.SelectPlaySubMode)
        assertEquals(PlaySubMode.GAME_ASSISTANT, (assistantRoute as ChatRouteIntent.SelectPlaySubMode).mode)
        assertEquals("play_sub_mode", ToolRegistry.resolveIntent("مساعد اللعبة").toolName)

        val slowRoute = ChatIntentRouter.classifyIntent("العب ببطء")
        assertTrue(slowRoute is ChatRouteIntent.SelectPlaySubMode)
        assertEquals(PlaySubMode.SLOW_PLAYER, (slowRoute as ChatRouteIntent.SelectPlaySubMode).mode)

        // Old mode phrases no longer switch modes.
        val oldRoute = ChatIntentRouter.classifyIntent("فعّل وضع التعلّم")
        assertFalse(oldRoute is ChatRouteIntent.ActivateAgentMode)

        // «الوضع العادي» still returns to NORMAL (voice path kept).
        val normalRoute = ChatIntentRouter.classifyIntent("الوضع العادي")
        assertTrue(normalRoute is ChatRouteIntent.ActivateAgentMode)
        assertEquals(AgentMode.NORMAL, (normalRoute as ChatRouteIntent.ActivateAgentMode).mode)
    }

    @Test
    fun `item b - CommandsViewModel switches play sub-modes via voice or text and persists them`() = runBlocking {
        val env = buildTestEnv()

        // 1) Coach via command
        env.commandsVm.analyzeAndPlanCommand("بدل للمدرب")
        awaitCondition { env.commandsVm.state.value.playSubMode == PlaySubMode.COACH }
        assertEquals(PlaySubMode.COACH, env.commandsVm.state.value.playSubMode)

        // 2) Game assistant via command
        env.commandsVm.analyzeAndPlanCommand("مساعد اللعبة")
        awaitCondition { env.commandsVm.state.value.playSubMode == PlaySubMode.GAME_ASSISTANT }
        assertEquals(PlaySubMode.GAME_ASSISTANT, env.commandsVm.state.value.playSubMode)

        // 3) Slow player via command
        env.commandsVm.analyzeAndPlanCommand("العب ببطء")
        awaitCondition { env.commandsVm.state.value.playSubMode == PlaySubMode.SLOW_PLAYER }
        assertEquals(PlaySubMode.SLOW_PLAYER, env.commandsVm.state.value.playSubMode)

        // 4) Reset agent mode back to normal still works and logs.
        env.commandsVm.selectAgentMode(AgentMode.NORMAL)
        awaitCondition {
            env.commandsVm.state.value.activeAgentMode == AgentMode.NORMAL &&
                actionLogRepo.allLogs.first().any { it.actionType == "AGENT_MODE_NORMAL" }
        }
        assertEquals(AgentMode.NORMAL, memoryPrefs.getActiveAgentMode())

        val logs = actionLogRepo.allLogs.first()
        assertTrue(logs.any { it.actionType == "AGENT_MODE_NORMAL" })
        assertTrue(logs.none { it.actionType == "AGENT_MODE_LEARNING" })
        assertTrue(logs.none { it.actionType == "AGENT_MODE_TRAVEL" })
        assertTrue(logs.none { it.actionType == "AGENT_MODE_CLEANING" })
    }

    // ==================== (ج) سلة المهملات المحلية (7 أيام + استعادة/تراجع + واجهة عربية) ====================

    @Test
    fun `item c - PhoneFileManager batch deletion creates UNDO_FILE_TRASH log and ActionLogViewModel restores deleted file`() = runBlocking {
        val env = buildTestEnv()
        val userDir = File(sandboxDir, "docs").apply { mkdirs() }
        val file1 = File(userDir, "old_notes.tmp").apply { writeText("important-draft") }
        val file2 = File(userDir, "stale_cache.bak").apply { writeText("backup-data") }

        val batch = FileCleanupBatch(
            batchIndex = 1,
            totalBatches = 1,
            category = FileScanCategory.TEMPORARY,
            titleAr = "دفعة 1/1 — ملفات مؤقتة",
            items = listOf(
                ScannedFileItem(file1.absolutePath, file1.name, file1.length(), FileScanCategory.TEMPORARY, false, 1000L),
                ScannedFileItem(file2.absolutePath, file2.name, file2.length(), FileScanCategory.TEMPORARY, false, 1000L)
            )
        )

        val outcome = env.fileManager.executeApprovedBatch(batch, approvedByUser = true)
        assertEquals(2, outcome.movedToTrashCount)
        assertEquals(2, outcome.trashedRecords.size)
        assertFalse(file1.exists())
        assertFalse(file2.exists())
        assertEquals(2, env.fileManager.listTrashItems().size)

        val logs = actionLogRepo.allLogs.first()
        val batchLog = logs.first { it.actionType == "FILE_TRASH_BATCH" }
        assertTrue(batchLog.canUndo)
        assertFalse(batchLog.isUndone)
        assertTrue(batchLog.undoPayload?.contains("UNDO_FILE_TRASH") == true)

        // Undo via ActionLogViewModel
        env.actionLogVm.undoAction(batchLog)
        awaitCondition {
            file1.exists() && file2.exists() &&
                actionLogRepo.allLogs.first().first { it.id == batchLog.id }.isUndone
        }
        assertTrue(file1.exists())
        assertTrue(file2.exists())
        assertEquals("important-draft", file1.readText())
        assertTrue(env.fileManager.listTrashItems().isEmpty())

        val refreshedLogs = actionLogRepo.allLogs.first()
        val undoneLog = refreshedLogs.first { it.id == batchLog.id }
        assertTrue(undoneLog.isUndone)
    }

    @Test
    fun `item c - CommandsViewModel openTrashDialog, restoreAllTrashItems, emptyTrashPermanently, and 7-day purge work cleanly`() = runBlocking {
        val env = buildTestEnv()
        val userDir = File(sandboxDir, "cleanup").apply { mkdirs() }
        val activeFile = File(userDir, "keep_me.tmp").apply { writeText("keep") }
        val expiredFile = File(userDir, "expired.tmp").apply { writeText("expire") }

        val tNow = System.currentTimeMillis()
        // Move an old file 8 days ago (already expired past 7 days)
        env.trashManager.moveToTrash(
            ScannedFileItem(expiredFile.absolutePath, expiredFile.name, expiredFile.length(), FileScanCategory.TEMPORARY, false, tNow),
            nowMillis = tNow - (8L * 24L * 60L * 60L * 1000L)
        ).getOrThrow()

        // Move a fresh file now
        env.trashManager.moveToTrash(
            ScannedFileItem(activeFile.absolutePath, activeFile.name, activeFile.length(), FileScanCategory.TEMPORARY, false, tNow),
            nowMillis = tNow
        ).getOrThrow()

        assertFalse(activeFile.exists())
        assertFalse(expiredFile.exists())

        // Opening trash dialog auto-purges expired (>=7 days) and shows only the active file
        env.commandsVm.openTrashDialog()
        awaitCondition { env.commandsVm.state.value.showTrashDialog }
        assertEquals(1, env.commandsVm.state.value.trashItems.size)
        assertEquals("keep_me.tmp", env.commandsVm.state.value.trashItems.first().name)

        // Restore all restores activeFile
        env.commandsVm.restoreAllTrashItems()
        awaitCondition { activeFile.exists() && env.commandsVm.state.value.trashItems.isEmpty() }
        assertTrue(activeFile.exists())
        assertFalse(expiredFile.exists())

        // Move again and empty permanently
        env.trashManager.moveToTrash(
            ScannedFileItem(activeFile.absolutePath, activeFile.name, activeFile.length(), FileScanCategory.TEMPORARY, false, tNow),
            nowMillis = tNow
        ).getOrThrow()
        assertFalse(activeFile.exists())
        env.commandsVm.emptyTrashPermanently()
        awaitCondition { env.commandsVm.state.value.trashItems.isEmpty() && env.commandsVm.state.value.lastSpokenReply.contains("إفراغ سلة المهملات") }
        assertFalse(activeFile.exists())
        assertTrue(env.fileManager.listTrashItems().isEmpty())
    }

    @Test
    fun `item c - TrashItemRecord remainingDurationAr formats Arabic remaining days cleanly`() {
        val now = 1_700_000_000_000L
        val dayMs = TrashItemRecord.ONE_DAY_MILLIS
        val base = TrashItemRecord(
            id = "id1",
            originalPath = "/tmp/a.tmp",
            trashPath = "/trash/a.tmp",
            name = "a.tmp",
            isDirectory = false,
            sizeBytes = 128L,
            category = FileScanCategory.TEMPORARY,
            trashedAtMillis = now,
            expiresAtMillis = now + 7 * dayMs
        )
        assertEquals("متبقي 7 أيام", base.remainingDurationAr(now))
        assertEquals("متبقي يومان", base.copy(expiresAtMillis = now + 2 * dayMs).remainingDurationAr(now))
        assertEquals("متبقي يوم واحد", base.copy(expiresAtMillis = now + dayMs).remainingDurationAr(now))
        assertEquals("انتهت المهلة", base.copy(expiresAtMillis = now - 1L).remainingDurationAr(now))
    }

    @Test
    fun `item c - FileTrashDialog and ActionLogScreen Trash tab display items and handle restore clicks`() {
        val now = System.currentTimeMillis()
        val item = TrashItemRecord(
            id = "trash-item-1",
            originalPath = "/storage/emulated/0/Download/report.tmp",
            trashPath = "/trash/trash-item-1/report.tmp",
            name = "report.tmp",
            isDirectory = false,
            sizeBytes = 2048L,
            category = FileScanCategory.TEMPORARY,
            trashedAtMillis = now,
            expiresAtMillis = now + 5L * TrashItemRecord.ONE_DAY_MILLIS
        )
        var restoredId: String? = null
        var restoreAllCalled = false

        composeRule.setContent {
            PhoneAgentTheme {
                FileTrashDialog(
                    items = listOf(item),
                    onRestoreItem = { restoredId = it },
                    onPermanentDeleteItem = {},
                    onRestoreAll = { restoreAllCalled = true },
                    onEmptyTrash = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("file_trash_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("report.tmp").assertIsDisplayed()
        composeRule.onNodeWithTag("restore_trash_item_trash-item-1").performClick()
        assertEquals("trash-item-1", restoredId)

        composeRule.onNodeWithTag("restore_all_trash_button").performClick()
        assertTrue(restoreAllCalled)
    }

    @Test
    fun `item c - ActionLogScreen shows Trash Bin tab and restores trashed item on click`() = runBlocking {
        val env = buildTestEnv()
        val userDir = File(sandboxDir, "screen_trash").apply { mkdirs() }
        val file = File(userDir, "ui_restore.tmp").apply { writeText("ui-restore-ok") }

        val trashed = env.trashManager.moveToTrash(
            ScannedFileItem(file.absolutePath, file.name, file.length(), FileScanCategory.TEMPORARY, false, System.currentTimeMillis())
        ).getOrThrow()
        assertFalse(file.exists())
        env.actionLogVm.refreshTrashItems(purgeExpired = false)

        composeRule.setContent {
            PhoneAgentTheme {
                ActionLogScreen(viewModel = env.actionLogVm)
            }
        }

        awaitCondition { env.actionLogVm.uiState.value.trashItems.size == 1 }
        composeRule.waitForIdle()
        val trashId = trashed.id

        composeRule.onNodeWithTag("tab_trash_bin").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("action_log_trash_section").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_trash_bin").assertTextContains("السلة (1)")
        composeRule.onNodeWithTag("restore_trash_item_$trashId").performClick()

        awaitCondition { file.exists() }
        assertTrue(file.exists())
        assertEquals("ui-restore-ok", file.readText())
    }

    // ==================== (F7 — v1.0.24) انحدار تسرب الاستثناء بعد إغلاق قاعدة البيانات ====================
    //
    // سيناريو run #35: اختبار سابق يترك ViewModels حية، فيغلق tearDown قاعدة
    // البيانات، ثم يرمي إطلاق معلّق في viewModelScope على القاعدة المغلقة
    // (إدراج سجل تدقيق داخل عمليات السلة في PhoneFileManager) فيتسرّب
    // الاستثناء غير الملتقط إلى الاختبار التالي.
    // ملاحظة تشخيصية: مسار init نفسه (refreshTrashItems) كان محمياً أصلاً
    // في main بـ runCatching؛ التسرب الحقيقي كان من مسارات الاستعادة/
    // الإفراغ/الحذف غير المحمية ومن تجميع تدفقات Room في uiState — لذلك
    // الإصلاح هنا طبقتان: إلغاء النطاقات في tearDown + حماية كل استدعاءات
    // السلة في ActionLogViewModel.

    private fun buildIsolatedTrashVm(): Triple<PhoneAgentDatabase, ActionLogViewModel, File> {
        val env = buildTestEnv()
        // قاعدة مستقلة عن قاعدة الاختبار المشتركة — حتى لا نمسّ إغلاقها
        // المزدوج في tearDown ولا اختبارات الفئة الأخرى.
        val localDb = Room.inMemoryDatabaseBuilder(context, PhoneAgentDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val localRepo = ActionLogRepository(localDb.actionLogDao(), privacyPrefs)
        val localTrashRoot = File(sandboxDir, "f7_trash").apply { mkdirs() }
        val localFm = PhoneFileManager(
            context = context,
            actionLogRepository = localRepo,
            agentPolicy = AgentPolicy(),
            trashRootDir = localTrashRoot,
            trashManager = FileTrashManager(localTrashRoot, context.packageName)
        )
        val localVm = ActionLogViewModel(
            actionLogRepository = localRepo,
            appOrganizer = env.organizer,
            commandExecutor = env.executor,
            phoneFileManager = localFm
        )
        // v1.0.25: register the isolated pair so tearDown cleans them even
        // if the calling test fails mid-body.
        isolatedDb = localDb
        isolatedVm = localVm
        return Triple(localDb, localVm, localTrashRoot)
    }

    @Test
    fun `regression f7 - trash actions after database close do not leak an uncaught exception`() = runBlocking {
        val (localDb, localVm, localTrashRoot) = buildIsolatedTrashVm()
        // v1.0.25 (§7.5): seed REAL trash items before closing the DB, so
        // every operation below actually reaches its audit insert — on an
        // empty trash only restoreTrashItem logs at all (restoreAll /
        // permanentlyDelete / emptyTrash skip the insert when nothing
        // happened), so the old "missing-id"-only version never exercised
        // their DB paths. FileTrashManager is file-only (manifest on disk),
        // so seeding needs no DB. Pattern from FileTrashManagerTest.
        val seedDir = File(sandboxDir, "f7_seed").apply { mkdirs() }
        val seedTrash = FileTrashManager(localTrashRoot, context.packageName)
        fun seed(name: String): TrashItemRecord {
            val file = File(seedDir, name).apply { writeText("seed $name") }
            val item = ScannedFileItem(
                path = file.absolutePath,
                name = file.name,
                sizeBytes = file.length(),
                category = FileScanCategory.TEMPORARY,
                isDirectory = false,
                lastModifiedMillis = 10_000L
            )
            return seedTrash.moveToTrash(item).getOrThrow()
        }
        val recordA = seed("f7_seed_a.txt")
        val recordB = seed("f7_seed_b.txt")
        val recordC = seed("f7_seed_c.txt")
        // Explicit pre-condition (file system, no DB): the trash really
        // holds the 3 seeded items and their originals are gone.
        assertEquals(3, seedTrash.listActiveItems().size)
        assertFalse(File(seedDir, "f7_seed_a.txt").exists())
        assertFalse(File(seedDir, "f7_seed_b.txt").exists())
        assertFalse(File(seedDir, "f7_seed_c.txt").exists())

        localDb.close()
        // كل عمليات السلة بعد الإغلاق — كل واحدة تصل إلى إدراج سجل التدقيق
        // الآن (استعادة عنصر حقيقي، حذف نهائي لعنصر حقيقي، استعادة الكل
        // وفيها عنصر، إفراغ وفيه عنصر أُعيد زرعه أدناه): بلا حماية كان
        // الإدراج على القاعدة المغلقة يرمي داخل viewModelScope فيفشل هذا
        // الاختبار (Robolectric يفشل الاختبار على أي استثناء غير ملتقط في
        // خيط آخر). الوصول إلى النهاية بعد الانتظار هو إثبات عدم التسرب —
        // لا يُجمع uiState هنا عمداً لأن تجميعه نفسه يراقب تدفقات Room على
        // قاعدة مغلقة. Each op is serialised with awaitCondition on its
        // file-system effect before the next starts (the ViewModel launches
        // are async; restoreAll racing ahead of the delete would restore B
        // first and break the asserts below).
        localVm.refreshTrashItems(purgeExpired = true)
        localVm.restoreTrashItem(recordA.id)
        awaitCondition { File(seedDir, "f7_seed_a.txt").exists() }
        localVm.restoreTrashItem("missing-id")
        localVm.permanentlyDeleteTrashItem(recordB.id)
        awaitCondition { seedTrash.listActiveItems().none { it.id == recordB.id } }
        localVm.restoreAllTrashItems()
        awaitCondition { File(seedDir, "f7_seed_c.txt").exists() }
        // restoreAll empties the trash, so emptyTrash would purge 0 items
        // and skip its audit insert — re-seed one real item (file-only, no
        // DB needed even after the close) so emptyTrash hits the DB too.
        seed("f7_seed_d.txt")
        localVm.emptyTrash()
        awaitCondition { seedTrash.listActiveItems().isEmpty() }
        composeRule.waitForIdle()
        delay(500)
        // Explicit post-close asserts (file system only — uiState cannot be
        // collected on a closed DB): each operation really ran, not just
        // no-opped on missing ids.
        assertTrue("restored item A must be back at its original path", File(seedDir, "f7_seed_a.txt").exists())
        assertTrue("restored item C must be back at its original path", File(seedDir, "f7_seed_c.txt").exists())
        assertFalse("permanently deleted item B must not come back", File(seedDir, "f7_seed_b.txt").exists())
        assertFalse("emptied item D must not come back", File(seedDir, "f7_seed_d.txt").exists())
        assertTrue("trash must be empty after restore-all + empty", seedTrash.listActiveItems().isEmpty())
        localVm.viewModelScope.cancel()
    }

    @Test
    fun `regression f7 - cancelling a viewmodel scope before closing its database leaves no leaking coroutine`() = runBlocking {
        val (localDb, localVm, _) = buildIsolatedTrashVm()
        val collected = mutableListOf<Int>()
        val collectJob = launch {
            localVm.uiState.collect { collected.add(it.trashItems.size) }
        }
        composeRule.waitForIdle()
        // The collector runs on the runBlocking event loop: it only executes
        // when this coroutine suspends, and waitForIdle() above is a blocking
        // call, not a suspension point — so asserting immediately is a race
        // (run #38 failed here; runs 34/36 passed by scheduling luck).
        // Wait with the file's own awaitCondition helper until the first
        // emission has actually landed, then assert.
        awaitCondition { collected.isNotEmpty() }
        assertTrue("uiState subscription never emitted", collected.isNotEmpty())
        // ترتيب tearDown المُصلح على هذه النسخة: الإلغاء أولاً، ثم الإغلاق.
        // بلا الإلغاء كان تجميع تدفقات Room في uiState يرمي على القاعدة
        // المغلقة أثناء ضخ الخيط الرئيسي هنا فيفشل الاختبار.
        localVm.viewModelScope.cancel()
        localDb.close()
        composeRule.waitForIdle()
        delay(200)
        collectJob.cancel()
    }

    // ==================== v1.0.33 (R1b/R2/R4/R5/R8) ====================

    @Test
    fun `v1033 R1b - bare play request asks for the game name and never opens a picker`() = runBlocking {
        val env = buildTestEnv()
        setAccessibilityEnabled(true)
        val shadowApp = Shadows.shadowOf(context as Application)
        shadowApp.clearNextStartedActivities()
        env.commandsVm.startGameplayGoal("العب لعبة")
        awaitCondition(timeoutMs = 8000L) {
            env.commandsVm.state.value.lastSpokenReply.contains("أي لعبة تريد أن ألعب معك؟")
        }
        assertEquals(
            "أي لعبة تريد أن ألعب معك؟ اذكر اسمها.",
            env.commandsVm.state.value.lastSpokenReply
        )
        assertFalse(env.commandsVm.state.value.isGameplayRunning)
        assertNull(shadowApp.nextStartedActivity)
    }

    @Test
    fun `v1033 R2 - unverified launch reports failure and never claims the agent took over play`() = runBlocking {
        val env = buildTestEnv()
        registerFakeLauncherApp("com.chess.app", "Chess Master", isGameCategory = true)
        setAccessibilityEnabled(true)
        ScreenStateBridge.attachService(PhoneAgentAccessibilityService())
        env.commandsVm.selectPlaySubMode(PlaySubMode.SLOW_PLAYER)
        val shadowApp = Shadows.shadowOf(context as Application)
        shadowApp.clearNextStartedActivities()
        val installed = listOf(
            InstalledAppInfo(
                packageName = "com.chess.app",
                label = "Chess Master",
                folder = AppFolder.GAMES
            )
        )
        env.commandsVm.startGameplayGoal(
            goal = "العب معي في لعبة Chess Master",
            gameQuery = "Chess Master",
            installedApps = installed,
            launchTimeoutMs = 1500L
        )
        awaitConditionWithClock(timeoutMs = 20000L) {
            env.commandsVm.state.value.lastSpokenReply.contains("لم تظهر في المقدمة")
        }
        assertTrue(env.commandsVm.state.value.lastSpokenReply.contains("لم تظهر في المقدمة"))
        assertFalse(env.commandsVm.state.value.isGameplayRunning)
        assertFalse(
            chatHistoryRepo.messagesFlow.first().any { it.text.contains("تولّيت اللعب الآن") }
        )
        assertFalse(
            chatHistoryRepo.messagesFlow.first().any { it.text.contains("تم تشغيل") }
        )
        // The launch itself was attempted against the right package —
        // only the foreground verification failed.
        assertEquals("com.chess.app", shadowApp.nextStartedActivity?.component?.packageName)
    }

    @Test
    fun `v1033 R4 - startActivity success with wrong foreground yields LaunchFailed`() = runBlocking {
        val env = buildTestEnv()
        registerFakeLauncherApp("com.chess.app", "Chess Master", isGameCategory = true)
        setAccessibilityEnabled(true)
        ScreenStateBridge.attachService(PhoneAgentAccessibilityService())
        val result = env.commandsVm.launchGameVerified(
            packageName = "com.chess.app",
            label = "Chess Master",
            timeoutMs = 1200L,
            foregroundProvider = { "com.other.app" }
        )
        assertTrue(result is VerifiedPlayResult.LaunchFailed)
        assertTrue((result as VerifiedPlayResult.LaunchFailed).reasonAr.contains("لم تظهر في المقدمة"))
        assertFalse(env.commandsVm.state.value.isGameplayRunning)
    }

    @Test
    fun `v1033 R5 - saved GAME_ASSISTANT mode never claims a match is running`() = runBlocking {
        val env = buildTestEnv()
        registerFakeLauncherApp("jp.konami.pesam", "eFootball", isGameCategory = true)
        setAccessibilityEnabled(true)
        ScreenStateBridge.attachService(PhoneAgentAccessibilityService())
        env.commandsVm.selectPlaySubMode(PlaySubMode.GAME_ASSISTANT)
        awaitCondition(timeoutMs = 8000L) {
            env.commandsVm.state.value.playSubMode == PlaySubMode.GAME_ASSISTANT
        }
        val installed = listOf(
            InstalledAppInfo(
                packageName = "jp.konami.pesam",
                label = "eFootball",
                folder = AppFolder.GAMES
            )
        )
        env.commandsVm.startGameplayGoal(
            goal = "العب معي في لعبة ايفتبول",
            gameQuery = "ايفتبول",
            installedApps = installed,
            launchTimeoutMs = 1500L
        )
        awaitConditionWithClock(timeoutMs = 20000L) {
            env.commandsVm.state.value.lastSpokenReply.isNotBlank()
        }
        assertFalse(
            chatHistoryRepo.messagesFlow.first().any { it.text.contains("المباراة جارية") }
        )
        // Entry pins SLOW_PLAYER and plays instead of declining: the
        // flow reaches the launch attempt (foreground never matches
        // here, so it reports that failure honestly).
        assertEquals(PlaySubMode.SLOW_PLAYER, env.commandsVm.state.value.playSubMode)
        assertTrue(env.commandsVm.state.value.lastSpokenReply.contains("لم تظهر في المقدمة"))
        assertFalse(env.commandsVm.state.value.isGameplayRunning)
    }

    @Test
    fun `v1033 R8a - named Stick War Saga resolves to the installed modded package and launches it`() = runBlocking {
        val env = buildTestEnv()
        registerFakeLauncherApp("com.maxgames.stickwar9", "Stick War: Saga", isGameCategory = true)
        setAccessibilityEnabled(true)
        ScreenStateBridge.attachService(PhoneAgentAccessibilityService())
        val installed = listOf(
            InstalledAppInfo(
                packageName = "com.maxgames.stickwar9",
                label = "Stick War: Saga",
                folder = AppFolder.GAMES
            )
        )
        // (a) Name resolution matches installed packages only.
        val match = AppNameMatcher.match("Stick War: Saga", installed)
        assertTrue(match is AppMatchResult.SingleMatch)
        assertEquals("com.maxgames.stickwar9", (match as AppMatchResult.SingleMatch).app.packageName)
        val shadowApp = Shadows.shadowOf(context as Application)
        shadowApp.clearNextStartedActivities()
        env.commandsVm.startGameplayGoal(
            goal = "العب معي في لعبة Stick War: Saga",
            gameQuery = "Stick War: Saga",
            installedApps = installed,
            launchTimeoutMs = 1500L
        )
        awaitConditionWithClock(timeoutMs = 20000L) {
            env.commandsVm.state.value.lastSpokenReply.contains("لم تظهر في المقدمة")
        }
        assertEquals("com.maxgames.stickwar9", shadowApp.nextStartedActivity?.component?.packageName)
        assertTrue(env.commandsVm.state.value.lastSpokenReply.contains("لم تظهر في المقدمة"))
        assertFalse(env.commandsVm.state.value.isGameplayRunning)
        assertFalse(
            chatHistoryRepo.messagesFlow.first().any { it.text.contains("تولّيت اللعب الآن") }
        )
    }

    @Test
    fun `v1033 R8b - Play Store in the foreground is a failed launch never claimed as running`() = runBlocking {
        val env = buildTestEnv()
        registerFakeLauncherApp("com.maxgames.stickwar9", "Stick War: Saga", isGameCategory = true)
        setAccessibilityEnabled(true)
        ScreenStateBridge.attachService(PhoneAgentAccessibilityService())
        val shadowApp = Shadows.shadowOf(context as Application)
        shadowApp.clearNextStartedActivities()
        val result = env.commandsVm.launchGameVerified(
            packageName = "com.maxgames.stickwar9",
            label = "Stick War: Saga",
            timeoutMs = 1200L,
            foregroundProvider = { GenericTaskConfig.PLAY_STORE_PACKAGE }
        )
        assertTrue(result is VerifiedPlayResult.LaunchFailed)
        val reason = (result as VerifiedPlayResult.LaunchFailed).reasonAr
        assertTrue(reason.contains("متجر"))
        assertTrue(reason.contains("لم تُفتح"))
        assertFalse(env.commandsVm.state.value.isGameplayRunning)
        // The launch intent itself targeted the installed game — the
        // Store only appeared in the foreground afterwards.
        assertEquals("com.maxgames.stickwar9", shadowApp.nextStartedActivity?.component?.packageName)
    }
}
