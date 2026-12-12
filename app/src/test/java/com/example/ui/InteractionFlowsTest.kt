package com.example.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.ali.theme.AliScreen
import com.ali.theme.AliTheme
import com.ali.theme.AliThemeController
import com.ali.theme.AliThemes
import com.example.appmap.AppMap
import com.example.di.AppContainer
import com.example.executor.InterruptedTask
import com.example.executor.TaskSurvivalStore
import com.example.model.AgentPlanStep
import com.example.model.StepActionType
import com.example.policy.ApprovalScope
import com.example.policy.GraduatedApprovalStore
import com.example.providers.FreeProviderConfig
import com.example.providers.FreeProviders
import com.example.providers.ProviderRuntimeState
import com.example.providers.ProviderStatus
import com.example.providers.ProviderUiState
import com.example.ui.components.AppMapOpenCard
import com.example.ui.components.SensitiveStepApprovalDialog
import com.example.ui.navigation.PhoneAgentApp
import com.example.ui.screens.GrantsManagementCard
import com.example.ui.screens.InterruptedTaskCard
import com.example.ui.screens.ProvidersScreen
import com.example.ui.viewmodel.AppMapOpenAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 1.0.92: اختبارات تفاعل آلية بأمر علي («مالي اراك لا تجرب
 * التطبيق؟») — ضغط وتنقّل فعلي داخل الشاشات بـ Compose UI
 * test تحت Robolectric، لا رسم فقط: بحث الإعدادات والتنقّل،
 * منح السماح الدائم وإلغاؤه، بطاقة جلب المفتاح وإلغاؤها بلا
 * متصفح، زر فتح خريطة التطبيق، بطاقة المهمة المنقطعة،
 * وأزرار مفاتيح المزوّدات. كل تدفق مربوط بمخزن/حالة حقيقية
 * حيث أمكن حتى يكسر الاختبارُ عند كسر التدفق فعلًا.
 *
 * حدود مصرّحة: خدمة وصول حقيقية ومتصفح حي ونموذج حي وموت
 * عملية حقيقي لا تُحاكى هنا — هاتف علي يبقى الاختبار الحقيقي.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-w411dp-h891dp-xhdpi")
class InteractionFlowsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun setThemedContent(content: @Composable () -> Unit) {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                AliTheme(theme = AliThemes.deepNight) {
                    AliScreen { content() }
                }
            }
        }
        composeRule.waitForIdle()
    }

    // 1) تبويب «الإعدادات» في التطبيق الكامل: بحث يجد «سماح
    // دائم» و«الموصّلات»، والضغط على بند الموصّلات ينقّل
    // فعليًا لشاشتها عبر NavHost الحقيقي.
    @Test
    fun settingsTabSearchFindsSectionsAndNavigatesToConnectors() {
        val container = AppContainer(context)
        val controller = AliThemeController(context)
        controller.applyTheme(AliThemes.deepNight)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                AliTheme(theme = controller.effectiveTheme) {
                    AliScreen {
                        PhoneAgentApp(
                            appContainer = container,
                            applicationContext = context,
                            themeController = controller
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_tab_permissions")
            .assertExists().performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(hasTestTag("settings_search_field"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        // بحث «سماح دائم» يصفّي لبطاقة إدارة السماح.
        composeRule.onNodeWithTag("settings_search_field")
            .performClick().performTextInput("سماح دائم")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen_list")
            .performScrollToNode(hasTestTag("grants_management_card"))
        composeRule.onNodeWithTag("grants_management_card")
            .assertIsDisplayed()
        // مسح البحث ثم «الموصّلات»: البند يظهر والضغط ينقّل.
        composeRule.onNodeWithTag("settings_screen_list")
            .performScrollToNode(hasTestTag("settings_search_field"))
        composeRule.onNodeWithTag("settings_search_field")
            .performTextClearance()
        composeRule.onNodeWithTag("settings_search_field")
            .performTextInput("الموصّلات")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen_list")
            .performScrollToNode(hasTestTag("open_connectors_button"))
        composeRule.onNodeWithTag("open_connectors_button")
            .assertIsDisplayed().performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(hasTestTag("connectors_screen"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("connectors_screen").assertIsDisplayed()
    }

    // 2) السماح الدائم: منح من حوار الموافقة إلى المخزن
    // الحقيقي، ظهوره في بطاقة الإدارة، إلغاء فردي، ثم منحان
    // وإلغاء الكل بتأكيد — والمخزن فارغ في النهاية.
    @Test
    fun permanentAllowGrantFromDialogThenRevoke() {
        val store = GraduatedApprovalStore()
        val fingerprint = "TAP_IN_APP:واتساب"
        setThemedContent {
            var grants by remember {
                mutableStateOf(store.snapshot())
            }
            var showDialog by remember { mutableStateOf(true) }
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                GrantsManagementCard(
                    grants = grants,
                    grantDisplayName = {
                        GraduatedApprovalStore.scopeDescriptionAr(it)
                    },
                    onRevokeGrant = {
                        store.revoke(it)
                        grants = store.snapshot()
                    },
                    onRevokeAllGrants = {
                        store.revokeAll()
                        grants = store.snapshot()
                    }
                )
            }
            if (showDialog) {
                SensitiveStepApprovalDialog(
                    step = AgentPlanStep(
                        stepNumber = 1,
                        titleAr = "الضغط على المحادثة",
                        descriptionAr = "ضغط داخل واتساب",
                        actionType = StepActionType.TAP_ELEMENT,
                        targetAppName = "واتساب",
                        requiresApproval = true
                    ),
                    fullPlan = null,
                    onApprove = { showDialog = false },
                    onReject = { showDialog = false },
                    showGraduatedOptions = true,
                    graduatedScopeAr =
                        GraduatedApprovalStore
                            .scopeDescriptionAr(fingerprint),
                    onApproveAlways = {
                        store.grant(
                            fingerprint, ApprovalScope.ALWAYS
                        )
                        grants = store.snapshot()
                        showDialog = false
                    }
                )
            }
        }
        // النطاق مكتوب قبل المنح، والمنح بضغطة صريحة.
        composeRule.onNodeWithTag("graduated_scope_text")
            .assertExists()
        composeRule.onNodeWithTag("approve_always_button")
            .performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(store.isCovered(fingerprint))
        composeRule.onNodeWithText(
            "الضغط داخل تطبيق «واتساب» فقط", substring = true
        ).assertIsDisplayed()
        // إلغاء فردي يعيد السؤال (المخزن لم يعد يغطي).
        composeRule.onNodeWithTag("grant_revoke_$fingerprint")
            .performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(store.snapshot().isEmpty())
    }

    @Test
    fun permanentAllowRevokeAllNeedsConfirmation() {
        val store = GraduatedApprovalStore()
        store.grant("TAP_IN_APP:واتساب", ApprovalScope.ALWAYS)
        store.grant("OPEN_APP:الكاميرا", ApprovalScope.ALWAYS)
        setThemedContent {
            var grants by remember {
                mutableStateOf(store.snapshot())
            }
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                GrantsManagementCard(
                    grants = grants,
                    grantDisplayName = {
                        GraduatedApprovalStore.scopeDescriptionAr(it)
                    },
                    onRevokeGrant = {
                        store.revoke(it)
                        grants = store.snapshot()
                    },
                    onRevokeAllGrants = {
                        store.revokeAll()
                        grants = store.snapshot()
                    }
                )
            }
        }
        composeRule.onNodeWithTag("grants_revoke_all_button")
            .performScrollTo().performClick()
        composeRule.waitForIdle()
        // التأكيد يظهر أولًا ولا يُلغى شيء قبله.
        composeRule.onNodeWithTag("grants_revoke_all_confirm")
            .assertExists()
        assertEquals(2, store.snapshot().size)
        composeRule.onNodeWithTag("grants_revoke_all_confirm")
            .performClick()
        composeRule.waitForIdle()
        assertTrue(store.snapshot().isEmpty())
    }

    private fun providerState(
        config: FreeProviderConfig
    ) = ProviderUiState(
        config = config,
        status = ProviderStatus.NO_KEY,
        maskedKey = "",
        state = ProviderRuntimeState()
    )

    private fun seededProviders() = listOf(
        providerState(FreeProviders.PRESETS[0]),
        providerState(
            FreeProviderConfig(
                id = "custom-with-page",
                nameAr = "مزودي بصفحة",
                baseUrl = "https://api.example.com/v1",
                model = "free-model-1",
                preset = false,
                keyPageUrl = "https://example.com/keys"
            )
        ),
        providerState(
            FreeProviderConfig(
                id = "custom-no-page",
                nameAr = "مزودي بلا صفحة",
                baseUrl = "https://api.example.org/v1",
                model = "free-model-2",
                preset = false
            )
        )
    )

    // 3) جلب المفتاح: الزر يفتح بطاقة الخطوات، والإلغاء
    // يغلقها بلا فتح متصفح (لا نية بدء نشاط).
    @Test
    fun guidedKeyFetchOpensStepsAndCancelOpensNoBrowser() {
        setThemedContent {
            ProvidersScreen(seededStates = seededProviders())
        }
        val groqId = FreeProviders.PRESETS[0].id
        composeRule.onNodeWithTag("providers_screen")
            .performScrollToNode(
                hasTestTag("provider_guided_key_$groqId")
            )
        composeRule.onNodeWithTag("provider_guided_key_$groqId")
            .assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("guided_key_fetch_card")
            .assertExists()
        composeRule.onNodeWithTag("guided_key_fetch_cancel")
            .assertExists().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("guided_key_fetch_card")
            .assertDoesNotExist()
        assertNull(
            "الإلغاء لا يفتح متصفحًا",
            Shadows.shadowOf(
                context as? android.app.Application
                    ?: composeRule.activity.application
            ).nextStartedActivity
        )
    }

    // 6) أزرار المفتاح: موجودة للجاهز وللمخصص بصفحة،
    // وغائبة للمخصص بلا صفحة؛ وضغط زر الجاهز يبدأ نية
    // متصفح لصفحته الرسمية فقط.
    @Test
    fun providerKeyButtonsExistOnlyWithKeyPage() {
        setThemedContent {
            ProvidersScreen(seededStates = seededProviders())
        }
        val groqId = FreeProviders.PRESETS[0].id
        composeRule.onNodeWithTag("providers_screen")
            .performScrollToNode(
                hasTestTag("provider_get_key_$groqId")
            )
        composeRule.onNodeWithTag("provider_get_key_$groqId")
            .assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        val started = Shadows.shadowOf(
            composeRule.activity.application
        ).nextStartedActivity
        assertEquals(
            "https://console.groq.com/keys",
            started?.data?.toString()
        )
        composeRule.onNodeWithTag("providers_screen")
            .performScrollToNode(
                hasTestTag("provider_get_key_custom-with-page")
            )
        composeRule.onNodeWithTag("provider_get_key_custom-with-page")
            .assertIsDisplayed()
        composeRule.onNodeWithTag(
            "provider_guided_key_custom-with-page"
        ).assertExists()
        // بلا صفحة: لا زر حصول ولا زر مساعدة.
        composeRule.onNodeWithTag("providers_screen")
            .performScrollToNode(
                hasTestTag("provider_key_custom-no-page")
            )
        composeRule.onNodeWithTag("provider_get_key_custom-no-page")
            .assertDoesNotExist()
        composeRule.onNodeWithTag("provider_guided_key_custom-no-page")
            .assertDoesNotExist()
    }

    // 4) خريطة التطبيق: زر الفتح ينقّل لوجهة المدخل
    // المحلولة من الخريطة الحقيقية، و«لاحقًا» لا ينقّل.
    @Test
    fun appMapOpenCardNavigatesToResolvedRoute() {
        val entry = AppMap.byId("permanent-allow")
        assertTrue("مدخل السماح الدائم في الخريطة", entry != null)
        setThemedContent {
            var destination by remember {
                mutableStateOf<String?>(null)
            }
            var showCard by remember { mutableStateOf(true) }
            Column(modifier = Modifier.padding(16.dp)) {
                if (showCard) {
                    AppMapOpenCard(
                        action = AppMapOpenAction(
                            entryId = "permanent-allow",
                            labelAr = "افتح السماح الدائم"
                        ),
                        onOpen = {
                            destination = AppMap
                                .byId("permanent-allow")?.route
                            showCard = false
                        },
                        onDismiss = { showCard = false }
                    )
                }
                destination?.let { route ->
                    Text(
                        "الوجهة: $route",
                        modifier = Modifier.testTag("app_map_destination")
                    )
                }
            }
        }
        composeRule.onNodeWithTag("app_map_open_button")
            .assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_map_destination")
            .assertIsDisplayed()
        composeRule.onNodeWithText(
            "الوجهة: ${entry!!.route}", substring = true
        ).assertExists()
    }

    @Test
    fun appMapDismissDoesNotNavigate() {
        setThemedContent {
            var destination by remember {
                mutableStateOf<String?>(null)
            }
            var showCard by remember { mutableStateOf(true) }
            Column(modifier = Modifier.padding(16.dp)) {
                if (showCard) {
                    AppMapOpenCard(
                        action = AppMapOpenAction(
                            entryId = "permanent-allow",
                            labelAr = "افتح السماح الدائم"
                        ),
                        onOpen = {
                            destination = "opened"
                            showCard = false
                        },
                        onDismiss = { showCard = false }
                    )
                }
                destination?.let {
                    Text(
                        it,
                        modifier = Modifier.testTag("app_map_destination")
                    )
                }
            }
        }
        composeRule.onNodeWithTag("app_map_open_dismiss")
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_map_open_card")
            .assertDoesNotExist()
        composeRule.onNodeWithTag("app_map_destination")
            .assertDoesNotExist()
    }

    // 5) مهمة منقطعة: «إلغاء المهمة» يمسح لقطة المخزن
    // الحقيقي ويسجّل، و«استئناف آمن» يبدأ مسار الاستئناف
    // المتوقع (أمر إعادة ملاحظة بلا تكرار مؤكد) ولا يمسح
    // اللقطة قبل بدء التنفيذ.
    @Test
    fun interruptedTaskDismissClearsAndLogs() {
        val store = TaskSurvivalStore(context)
        val task = InterruptedTask(
            commandAr = "افتح واتساب وابعث لمعاذ",
            stepNumber = 2,
            totalSteps = 3,
            startedAtMs = 1_000L,
            updatedAtMs = 2_000L,
            confirmedStepsAr = listOf("فتح واتساب"),
            unconfirmedStepAr = "إرسال الرسالة"
        )
        store.saveRunning(task)
        val log = mutableListOf<String>()
        var resumeCommand: String? = null
        setThemedContent {
            var interrupted by remember {
                mutableStateOf(store.loadInterrupted())
            }
            Column(modifier = Modifier.padding(16.dp)) {
                interrupted?.let { current ->
                    InterruptedTaskCard(
                        textAr = current.describeAr(),
                        onResume = {
                            log.add("TASK_RESUME_REQUESTED")
                            resumeCommand = current.resumeCommandAr()
                            interrupted = null
                        },
                        onDismiss = {
                            store.clear()
                            log.add("TASK_INTERRUPTED_DISMISSED")
                            interrupted = null
                        }
                    )
                }
            }
        }
        composeRule.onNodeWithTag("interrupted_task_card")
            .assertIsDisplayed()
        composeRule.onNodeWithTag("dismiss_interrupted_button")
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("interrupted_task_card")
            .assertDoesNotExist()
        assertNull("الإلغاء يمسح اللقطة", store.loadInterrupted())
        assertEquals(listOf("TASK_INTERRUPTED_DISMISSED"), log)
    }

    @Test
    fun interruptedTaskResumeStartsSafePath() {
        val store = TaskSurvivalStore(context)
        val task = InterruptedTask(
            commandAr = "افتح واتساب وابعث لمعاذ",
            stepNumber = 2,
            totalSteps = 3,
            startedAtMs = 1_000L,
            updatedAtMs = 2_000L,
            confirmedStepsAr = listOf("فتح واتساب"),
            unconfirmedStepAr = "إرسال الرسالة"
        )
        store.saveRunning(task)
        val log = mutableListOf<String>()
        var resumeCommand: String? = null
        setThemedContent {
            var interrupted by remember {
                mutableStateOf(store.loadInterrupted())
            }
            Column(modifier = Modifier.padding(16.dp)) {
                interrupted?.let { current ->
                    InterruptedTaskCard(
                        textAr = current.describeAr(),
                        onResume = {
                            log.add("TASK_RESUME_REQUESTED")
                            resumeCommand = current.resumeCommandAr()
                            interrupted = null
                        },
                        onDismiss = {
                            store.clear()
                            interrupted = null
                        }
                    )
                }
            }
        }
        composeRule.onNodeWithTag("resume_interrupted_button")
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("interrupted_task_card")
            .assertDoesNotExist()
        assertTrue(
            "طلب الاستئناف سُجّل",
            log.contains("TASK_RESUME_REQUESTED")
        )
        assertTrue(
            "أمر الاستئناف يعيد الملاحظة",
            resumeCommand!!.contains("إعادة ملاحظة الشاشة الحالية")
        )
        assertTrue(
            "أمر الاستئناف لا يكرر المؤكد",
            resumeCommand!!.contains("لا تكررها أبدًا")
        )
        store.clear()
    }

    // 7) حذف كل بياناتي (1.0.94): لا حذف قبل تأكيدين —
    // الخطوة الأولى جرد بلا زر حذف نهائي، والرجوع منها،
    // والحذف الفعلي مرة واحدة عند التأكيد الأخير فقط.
    @Test
    fun deleteAllDataNeedsDoubleConfirmation() {
        var deleteCalls = 0
        var dismissed = false
        setThemedContent {
            com.example.ui.components.DeleteAllDataDialog(
                busy = false,
                onDismiss = { dismissed = true },
                onFinalConfirm = { deleteCalls++ }
            )
        }
        composeRule.onNodeWithTag("delete_all_data_card")
            .assertExists()
        composeRule.onNodeWithText(
            "سيُحذف كل ما يملكه التطبيق", substring = true
        ).assertExists()
        // لا زر حذف نهائي في الخطوة الأولى.
        composeRule.onNodeWithTag("delete_all_data_final_confirm")
            .assertDoesNotExist()
        composeRule.onNodeWithTag("delete_all_data_continue")
            .performClick()
        composeRule.waitForIdle()
        assertEquals("لا حذف بعد التأكيد الأول", 0, deleteCalls)
        composeRule.onNodeWithText(
            "تأكيد أخير", substring = true
        ).assertExists()
        // رجوع للخطوة الأولى ثم إكمال من جديد.
        composeRule.onNodeWithTag("delete_all_data_cancel")
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("delete_all_data_continue")
            .assertExists()
        assertFalse(dismissed)
        composeRule.onNodeWithTag("delete_all_data_continue")
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("delete_all_data_final_confirm")
            .performClick()
        composeRule.waitForIdle()
        assertEquals("حذف واحد عند التأكيد الأخير", 1, deleteCalls)
    }

    @Test
    fun deleteAllDataDismissNeverDeletes() {
        var deleteCalls = 0
        var dismissed = false
        setThemedContent {
            com.example.ui.components.DeleteAllDataDialog(
                busy = false,
                onDismiss = { dismissed = true },
                onFinalConfirm = { deleteCalls++ }
            )
        }
        composeRule.onNodeWithTag("delete_all_data_cancel")
            .performClick()
        composeRule.waitForIdle()
        assertTrue(dismissed)
        assertEquals(0, deleteCalls)
        // بحث الإعدادات يجد البند في الكتالوج الحقيقي.
        val found = SettingsCenterCatalog.filter("حذف كل بياناتي")
            .flatMap { it.items }
            .map { it.action }
        assertTrue(
            SettingsCenterAction.DELETE_ALL_DATA in found
        )
    }

    // 8) إفصاح الوصول (1.0.94): الأقسام الأربعة ظاهرة،
    // والموافقة الصريحة وحدها تكمل، والإلغاء لا يكمل.
    @Test
    fun accessibilityDisclosureConsentAndCancel() {
        var consents = 0
        var dismissals = 0
        setThemedContent {
            var show by remember { mutableStateOf(true) }
            if (show) {
                com.example.ui.components
                    .AccessibilityDisclosureDialog(
                        onConsent = {
                            consents++
                            show = false
                        },
                        onDismiss = {
                            dismissals++
                            show = false
                        }
                    )
            }
        }
        composeRule.onNodeWithText(
            "ماذا يرى الوكيل؟", substring = true
        ).assertExists()
        composeRule.onNodeWithText(
            "أين يذهب نص الشاشة؟", substring = true
        ).assertExists()
        composeRule.onNodeWithText(
            "لا خوادم", substring = true
        ).assertExists()
        // إلغاء أولًا: لا موافقة.
        composeRule.onNodeWithTag(
            "accessibility_disclosure_cancel"
        ).performClick()
        composeRule.waitForIdle()
        assertEquals(1, dismissals)
        assertEquals(0, consents)
    }

    @Test
    fun accessibilityDisclosureExplicitConsent() {
        var consents = 0
        setThemedContent {
            com.example.ui.components
                .AccessibilityDisclosureDialog(
                    onConsent = { consents++ },
                    onDismiss = {}
                )
        }
        composeRule.onNodeWithTag(
            "accessibility_disclosure_consent"
        ).performClick()
        composeRule.waitForIdle()
        assertEquals(1, consents)
    }

    // 9) أول خمس دقائق أنجح (1.0.95): مثال الترحيب يملأ
    // الحقل فقط بلا طلب خطة، ومسودة أول أمر تصل رد النداء
    // بلا تنفيذ، والتخطي يتقدم للإشعارات.
    @Test
    fun guidedExampleFillsFieldWithoutPlanning() {
        var planCalls = 0
        val controller = AliThemeController(context)
        controller.applyTheme(AliThemes.deepNight)
        setThemedContent {
            com.example.ui.screens.GuidedSetupScreen(
                themeController = controller,
                onWowPlan = {
                    planCalls++
                    com.example.onboarding.WowPlanPreview(
                        it, "فهم", emptyList()
                    )
                },
                seeded = com.example.ui.screens.GuidedSetupSeed(
                    measured = com.example.onboarding
                        .GuidedSetupMeasured(
                            accessibilityEnabled = false,
                            notificationsEnabled = false,
                            batteryExempt = false,
                            backupProviderKeyPresent = false
                        ),
                    saved = com.example.onboarding
                        .GuidedSetupSaved(),
                    step = com.example.onboarding
                        .GuidedSetupStep.WELCOME
                )
            )
        }
        // 1.1.16: مثال مملوء سلفًا قبل أي نقرة.
        composeRule.onNodeWithTag("wow_command_input")
            .assertTextContains("افتح تطبيق الساعة")
        composeRule.onNodeWithTag("wow_example_1")
            .performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("wow_command_input")
            .assertTextContains("افتح تطبيق الساعة")
        assertEquals(0, planCalls)
    }

    @Test
    fun guidedFirstCommandDraftAndSafeSkip() {
        var drafted: String? = null
        val controller = AliThemeController(context)
        controller.applyTheme(AliThemes.deepNight)
        setThemedContent {
            com.example.ui.screens.GuidedSetupScreen(
                themeController = controller,
                onDraftCommand = { drafted = it },
                seeded = com.example.ui.screens.GuidedSetupSeed(
                    measured = com.example.onboarding
                        .GuidedSetupMeasured(
                            accessibilityEnabled = true,
                            notificationsEnabled = false,
                            batteryExempt = false,
                            backupProviderKeyPresent = false
                        ),
                    saved = com.example.onboarding
                        .GuidedSetupSaved(
                            started = true,
                            doneSteps = setOf(
                                com.example.onboarding
                                    .GuidedSetupStep.WELCOME
                            )
                        ),
                    step = com.example.onboarding
                        .GuidedSetupStep.FIRST_COMMAND
                )
            )
        }
        composeRule.onNodeWithText(
            "خطوة 3 من 7", substring = true
        ).assertExists()
        composeRule.onNodeWithTag("guided_draft_0")
            .performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("شو فيك تعمل؟", drafted)
    }

    // 1.1.16: الأساسي مكتمل والاختياري معلّق — زر
    // إنهاء مبكر واحد بدل قراري مزوّد وثيم.
    @Test
    fun guidedFinishEarlyWhenCoreDone() {
        var finished = false
        val controller = AliThemeController(context)
        controller.applyTheme(AliThemes.deepNight)
        setThemedContent {
            com.example.ui.screens.GuidedSetupScreen(
                themeController = controller,
                onFinish = { finished = true },
                seeded = com.example.ui.screens.GuidedSetupSeed(
                    measured = com.example.onboarding
                        .GuidedSetupMeasured(
                            accessibilityEnabled = true,
                            notificationsEnabled = true,
                            batteryExempt = true,
                            backupProviderKeyPresent = false
                        ),
                    saved = com.example.onboarding
                        .GuidedSetupSaved(
                            started = true,
                            doneSteps = setOf(
                                com.example.onboarding
                                    .GuidedSetupStep.WELCOME,
                                com.example.onboarding
                                    .GuidedSetupStep.FIRST_COMMAND
                            )
                        ),
                    step = com.example.onboarding
                        .GuidedSetupStep.PROVIDER
                )
            )
        }
        composeRule.onNodeWithTag("guided_setup_screen")
            .performScrollToIndex(4)
        composeRule
            .onNodeWithTag("guided_finish_early_button")
            .performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(finished)
    }

    @Test
    fun firstSuccessCardNextFillsDraftAndDismiss() {
        var drafted: String? = null
        var dismissed = false
        setThemedContent {
            com.example.ui.components.FirstSuccessCard(
                onNextSuggestionDraft = { drafted = it },
                onDismiss = { dismissed = true }
            )
        }
        composeRule.onNodeWithText(
            "أول مهمة نجحت", substring = true
        ).assertExists()
        composeRule.onNodeWithTag("first_success_next")
            .performClick()
        composeRule.waitForIdle()
        assertEquals(
            com.example.onboarding.FirstSuccessPolicy
                .NEXT_SUGGESTION_AR,
            drafted
        )
        composeRule.onNodeWithTag("first_success_dismiss")
            .performClick()
        composeRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun usageShowsMeasuredStepSpeedPhases() {
        val context = ApplicationProvider
            .getApplicationContext<Context>()
        val timingStore = com.example.executor.StepTimingStore(context)
        timingStore.clear()
        // عينات مزروعة بشكل حقيقي: نموذج أبطأ مرحلة عادة.
        listOf(1_800L, 2_400L, 3_000L).forEach {
            timingStore.record(
                com.example.executor.StepPhase.MODEL, it
            )
        }
        listOf(120L, 180L).forEach {
            timingStore.record(
                com.example.executor.StepPhase.OBSERVE, it
            )
        }
        timingStore.record(com.example.executor.StepPhase.WAIT, 400L)
        val db = com.example.data.local.PhoneAgentDatabase
            .getInstance(context)
        setThemedContent {
            com.example.ui.screens.UsageScreen(
                modelUsageCounter =
                    com.example.data.ai.ModelUsageCounter(),
                actionLogRepository =
                    com.example.data.local.ActionLogRepository(
                        db.actionLogDao()
                    ),
                modelUsageDailyStore =
                    com.example.data.local.ModelUsageDailyStore(
                        db.modelUsageDailyDao()
                    ),
                stepTimingStore = timingStore
            )
        }
        composeRule.onNodeWithTag("usage_screen")
            .performScrollToNode(
                hasText("مراحل مقاسة على هاتفك", substring = true)
            )
        composeRule.onNodeWithText(
            "مراحل مقاسة على هاتفك", substring = true
        ).assertExists()
        // وسيط النموذج 2.4 ث من العينات المزروعة، لا رقم مخترع.
        composeRule.onAllNodesWithText(
            "نداء النموذج", substring = true
        )[0].assertExists()
        // 1.1.14: أبطأ مرحلة تُسمّى بخطوتها العملية.
        composeRule.onNodeWithText(
            "أبطأ مرحلة مقاسة على هاتفك: نداء النموذج",
            substring = true
        ).assertExists()
        composeRule.onAllNodesWithText(
            "2.4", substring = true
        )[0].assertExists()
        composeRule.onNodeWithText(
            "ملاحظة الشاشة", substring = true
        ).assertExists()
        timingStore.clear()
    }

    // 1.1.3: حوار وضع اللعب يشرح شارة مين ماسك وإيقاف فقاعة
    // التسليم وملخص الإيقاف الفوري، وزرا البدء/الإغلاق يعملان.
    @Test
    fun playDialogExplainsControlChipAndButtonsWork() {
        var started = false
        var dismissed = false
        setThemedContent {
            com.example.ui.components.PlayFeatureInfoDialog(
                onDismiss = { dismissed = true },
                onStartGameplay = { started = true }
            )
        }
        composeRule.onNodeWithText("مين ماسك", substring = true)
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("أنت تتحكم", substring = true)
            .assertExists()
        composeRule.onNodeWithText("ملخص جلسة صادق", substring = true)
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("start_gameplay_loop_button")
            .performClick()
        assertTrue(started)
        composeRule.onNodeWithText("إغلاق").performClick()
        assertTrue(dismissed)
    }

    // 1.1.4: بطاقة كلمة التنبيه — اختيار الحساسية يغيّر الحالة
    // فعلًا، والخصوصية مصرّحة في البطاقة نفسها.
    @Test
    fun wakeWordSensitivitySelectionWorks() {
        var sensitivity =
            com.example.wakeword.WakeSensitivity.BALANCED
        setThemedContent {
            var current by remember {
                mutableStateOf(sensitivity)
            }
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                com.example.ui.screens.WakeWordCard(
                    enabled = true,
                    modelPresent = false,
                    statsAr = "",
                    sensitivity = current,
                    onToggle = {},
                    onSensitivity = {
                        sensitivity = it
                        current = it
                    }
                )
            }
        }
        composeRule.onNodeWithText(
            "حساسية التنبيه: متوازنة", substring = true
        ).assertExists()
        composeRule.onNodeWithTag("wake_sensitivity_high")
            .performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(
            com.example.wakeword.WakeSensitivity.HIGH, sensitivity
        )
        composeRule.onNodeWithText(
            "حساسية التنبيه: عالية", substring = true
        ).assertExists()
        composeRule.onNodeWithText(
            "تُطبَّق عند توفر النموذج", substring = true
        ).assertExists()
    }

    // 1.1.4: اختبار الميكروفون الموجّه في شاشة العينات —
    // زر حاضر بإذن ممنوح، والضغط يعطي حكمًا ولا يحفظ عينة.
    @Test
    fun wakeMicTestGivesVerdictAndSavesNothing() {
        Shadows.shadowOf(context as android.app.Application)
            .grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        setThemedContent {
            com.example.ui.screens.WakeEnrollmentScreen()
        }
        composeRule.onNodeWithTag("wake_mic_test")
            .performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(
                hasText("لم يُحفظ شيء", substring = true)
            ).fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodes(
                    hasText("فشل اختبار الميكروفون", substring = true)
                ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(
            "لا عينات بعد", substring = true
        ).performScrollTo().assertExists()
        composeRule.onNodeWithText(
            "عيناتك على هاتفك فقط", substring = true
        ).performScrollTo().assertExists()
    }

    // 1.1.5: بطاقة مهمة مجدولة — تشغيل تالٍ واضح، وإيقاف
    // مؤقت بضغطة يبدّل الحالة والزر إلى استئناف فعلًا.
    @Test
    fun scheduledTaskCardPauseResumeByTap() {
        var paused by androidx.compose.runtime.mutableStateOf(false)
        setThemedContent {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                com.example.ui.components.ChatTaskCardRow(
                    task = com.example.ui.components.ChatTaskCardItem(
                        id = 42,
                        title = "دواء الصباح",
                        taskType = com.example.data.local.AgentTaskType.REMINDER,
                        dueAtMillis = System.currentTimeMillis() + 3_600_000L,
                        isCompleted = false,
                        isPaused = paused
                    ),
                    onToggleComplete = {},
                    onCancel = {},
                    onTogglePaused = { paused = !paused }
                )
                com.example.ui.screens.ScheduledRunLogRow(
                    entries = listOf(
                        com.example.executor.ScheduledRunEntry(
                            System.currentTimeMillis(), "رياضة",
                            com.example.executor.ScheduledRunOutcome.DEFERRED_MISSED
                        )
                    )
                )
            }
        }
        composeRule.onNodeWithText(
            "التشغيل التالي:", substring = true
        ).assertExists()
        composeRule.onNodeWithTag("chat_task_pause_42")
            .assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(true, paused)
        composeRule.onNodeWithText(
            "موقوف مؤقتًا", substring = true
        ).assertExists()
        composeRule.onNodeWithText(
            "تأجل — فات وقته", substring = true
        ).assertExists()
        composeRule.onNodeWithTag("chat_task_pause_42").performClick()
        composeRule.waitForIdle()
        assertEquals(false, paused)
    }

    // 1.1.10: مسودة أيام+ساعة — ضغطات عدة تعدّل المسودة
    // فقط بلا أي حفظ، ومعاينة تعلن النتيجة، و«حفظ» واحد
    // يطبق الكل بنداء واحد. كل الأيام/إيقاف داخل المسودة.
    @Test
    fun recurringTaskCardDayPickerByTap() {
        var recurrence by androidx.compose.runtime.mutableStateOf<String?>(null)
        val saves = mutableListOf<Triple<Set<Int>, Int, Int>>()
        setThemedContent {
            Column(modifier = Modifier.padding(16.dp)) {
                com.example.ui.components.ChatTaskCardRow(
                    task = com.example.ui.components.ChatTaskCardItem(
                        id = 43,
                        title = "رياضة",
                        taskType = com.example.data.local.AgentTaskType.REMINDER,
                        dueAtMillis = System.currentTimeMillis() + 3_600_000L,
                        isCompleted = false,
                        recurrencePattern = recurrence
                    ),
                    onToggleComplete = {},
                    onCancel = {},
                    onScheduleSave = { days, hour, minute ->
                        saves += Triple(days, hour, minute)
                        recurrence = com.example.executor.ScheduledTaskPolicy
                            .patternForDays(days)
                    }
                )
            }
        }
        // فتح لوحة المسودة بزر الجدولة.
        composeRule.onNodeWithTag("chat_task_schedule_43")
            .assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_task_day_picker_43").assertExists()
        composeRule.onNodeWithText(
            "بلا أيام مختارة", substring = true
        ).assertExists()
        // أيام عدة + ساعة في المسودة: لا حفظ بعد، والمعاينة تعلن.
        composeRule.onNodeWithTag("chat_task_day_43_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_task_day_43_4").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_task_time_hour_plus_43")
            .performClick()
        composeRule.waitForIdle()
        assertEquals(0, saves.size)
        assertEquals(null, recurrence)
        composeRule.onNodeWithText(
            "معاينة قبل الحفظ: سيصير يتكرر أسبوعيًا: الاثنين، الأربعاء",
            substring = true
        ).assertExists()
        // تعديل المسودة: إلغاء الأربعاء وإضافة الجمعة، بلا حفظ.
        composeRule.onNodeWithTag("chat_task_day_43_4").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_task_day_43_6").performClick()
        composeRule.waitForIdle()
        assertEquals(0, saves.size)
        // كل الأيام في المسودة = معاينة يومي، ثم إيقاف التكرار.
        composeRule.onNodeWithTag("chat_task_days_all_43").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(
            "كل الأيام مختارة", substring = true
        ).assertExists()
        assertEquals(0, saves.size)
        composeRule.onNodeWithTag("chat_task_days_none_43").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_task_day_43_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_task_day_43_6").performClick()
        composeRule.waitForIdle()
        assertEquals(0, saves.size)
        // حفظ واحد يطبق الكل بنداء واحد ويغلق اللوحة.
        composeRule.onNodeWithTag("chat_task_schedule_save_43")
            .performClick()
        composeRule.waitForIdle()
        assertEquals(1, saves.size)
        assertEquals(setOf(2, 6), saves[0].first)
        assertEquals("WEEKLY:2,6", recurrence)
        composeRule.onNodeWithTag("chat_task_schedule_panel_43")
            .assertDoesNotExist()
    }

    // 1.1.8: تعديل أيام موقوف لا يوقظه — المنتقي يصرّح بذلك.
    @Test
    fun pausedTaskDayPickerDeclaresNoWake() {
        var recurrence by androidx.compose.runtime.mutableStateOf<String?>("WEEKLY:2")
        setThemedContent {
            Column(modifier = Modifier.padding(16.dp)) {
                com.example.ui.components.ChatTaskCardRow(
                    task = com.example.ui.components.ChatTaskCardItem(
                        id = 44,
                        title = "دواء",
                        taskType = com.example.data.local.AgentTaskType.REMINDER,
                        dueAtMillis = System.currentTimeMillis() + 3_600_000L,
                        isCompleted = false,
                        isPaused = true,
                        recurrencePattern = recurrence
                    ),
                    onToggleComplete = {},
                    onCancel = {},
                    onScheduleSave = { days, _, _ ->
                        recurrence = com.example.executor.ScheduledTaskPolicy
                            .patternForDays(days)
                    },
                    initialRecurrencePickerOpen = true
                )
            }
        }
        composeRule.onNodeWithText(
            "تغيير الأيام لا يوقظها", substring = true
        ).assertExists()
        composeRule.onNodeWithTag("chat_task_day_44_4").performClick()
        composeRule.waitForIdle()
        // المسودة لم تُحفظ بعد، والمعاينة تعلن لا جدولة للموقوف.
        assertEquals("WEEKLY:2", recurrence)
        composeRule.onNodeWithText(
            "لن يُجدول", substring = true
        ).assertExists()
        composeRule.onNodeWithTag("chat_task_schedule_save_44")
            .performClick()
        composeRule.waitForIdle()
        assertEquals("WEEKLY:2,4", recurrence)
        composeRule.onNodeWithText(
            "موقوف مؤقتًا", substring = true
        ).assertExists()
    }

    // 1.1.9: منتقي ساعة بضغط فعلي — مرة واحدة: فتح، زيادة
    // ساعة وخمس دقائق، تأكيد يصل بالساعة الجديدة ويُغلق.
    @Test
    fun oneTimeTaskTimePickerByTap() {
        val dueTomorrow9 = java.util.Calendar.getInstance().apply {
            add(java.util.Calendar.DAY_OF_YEAR, 1)
            set(java.util.Calendar.HOUR_OF_DAY, 9)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        var due by mutableStateOf(dueTomorrow9)
        var confirmed: Pair<Int, Int>? = null
        setThemedContent {
            Column(modifier = Modifier.padding(16.dp)) {
                com.example.ui.components.ChatTaskCardRow(
                    task = com.example.ui.components.ChatTaskCardItem(
                        id = 45,
                        title = "دواء",
                        taskType = com.example.data.local.AgentTaskType.REMINDER,
                        dueAtMillis = due,
                        isCompleted = false
                    ),
                    onToggleComplete = {},
                    onCancel = {},
                    onScheduleSave = { _, hour, minute ->
                        confirmed = hour to minute
                        due = com.example.executor.ScheduledTaskPolicy
                            .timeEditDueMillis(
                                null, hour, minute, due,
                                System.currentTimeMillis()
                            )!!.dueMillis
                    }
                )
            }
        }
        composeRule.onNodeWithTag("chat_task_schedule_45")
            .assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_task_time_picker_45")
            .assertExists()
        composeRule.onNodeWithText(
            "إن فاتت الساعة اليوم ينتقل لغدٍ", substring = true
        ).assertExists()
        composeRule.onNodeWithTag("chat_task_time_hour_plus_45")
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_task_time_minute_plus5_45")
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_task_schedule_save_45")
            .performClick()
        composeRule.waitForIdle()
        assertEquals(10 to 5, confirmed)
        // نفس اليوم (غدًا) بالساعة الجديدة، والمنتقي أُغلق.
        assertEquals(dueTomorrow9 + 65 * 60_000L, due)
        composeRule.onNodeWithTag("chat_task_time_picker_45")
            .assertDoesNotExist()
        composeRule.onNodeWithText("10:05", substring = true)
            .assertExists()
    }

    // 1.1.9: متكررة — تحويل ص/م بضغط فعلي يحرّك الوقوع
    // لأقرب يوم مختار بالساعة الجديدة، ومنتقي الأيام باقٍ.
    @Test
    fun recurringTaskTimePickerByTapKeepsDayPicker() {
        val cal = java.util.Calendar.getInstance().apply {
            add(java.util.Calendar.DAY_OF_YEAR, 1)
            set(java.util.Calendar.HOUR_OF_DAY, 9)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val dueTomorrow9 = cal.timeInMillis
        val tomorrowDow = cal.get(java.util.Calendar.DAY_OF_WEEK)
        var due by mutableStateOf(dueTomorrow9)
        setThemedContent {
            Column(modifier = Modifier.padding(16.dp)) {
                com.example.ui.components.ChatTaskCardRow(
                    task = com.example.ui.components.ChatTaskCardItem(
                        id = 46,
                        title = "رياضة",
                        taskType = com.example.data.local.AgentTaskType.REMINDER,
                        dueAtMillis = due,
                        isCompleted = false,
                        recurrencePattern = "WEEKLY:$tomorrowDow"
                    ),
                    onToggleComplete = {},
                    onCancel = {},
                    onScheduleSave = { _, hour, minute ->
                        due = com.example.executor.ScheduledTaskPolicy
                            .timeEditDueMillis(
                                "WEEKLY:$tomorrowDow", hour, minute,
                                due, System.currentTimeMillis()
                            )!!.dueMillis
                    }
                )
            }
        }
        composeRule.onNodeWithTag("chat_task_schedule_46").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(
            "أقرب وقوع بيوم مختار", substring = true
        ).assertExists()
        // 9 صباحًا -> مساءً بضغط «م» ثم تأكيد.
        composeRule.onNodeWithTag("chat_task_time_pm_46").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_task_schedule_save_46")
            .performClick()
        composeRule.waitForIdle()
        assertEquals(dueTomorrow9 + 12 * 3_600_000L, due)
        // منتقي الأيام لم ينكسر: اللوحة المجمّعة نفسها
        // تحمله تحت منتقي الساعة عند إعادة فتحها.
        composeRule.onNodeWithTag("chat_task_schedule_46")
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_task_day_picker_46")
            .assertExists()
        composeRule.onNodeWithTag("chat_task_time_picker_46")
            .assertExists()
    }

    // 1.1.9: ساعة فاتت بعد التعديل — تنتقل لغدٍ بعلم صريح،
    // وإلغاء/تأكيد بلا تغيير لا يرسل شيئًا.
    @Test
    fun timeEditPastTodayMovesTomorrowAndCancelIsSilent() {
        val cal = java.util.Calendar.getInstance().apply {
            add(java.util.Calendar.DAY_OF_YEAR, 1)
            set(java.util.Calendar.HOUR_OF_DAY, 9)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val dueDay9 = cal.timeInMillis
        // «الآن» ثابت قبل الاستحقاق بساعة لنفس اليوم.
        val fixedNow = dueDay9 - 3_600_000L
        var result: com.example.executor.ScheduledTaskPolicy
            .TimeEditResult? = null
        var calls = 0
        setThemedContent {
            Column(modifier = Modifier.padding(16.dp)) {
                com.example.ui.components.ChatTaskCardRow(
                    task = com.example.ui.components.ChatTaskCardItem(
                        id = 47,
                        title = "اتصال",
                        taskType = com.example.data.local.AgentTaskType.TASK,
                        dueAtMillis = dueDay9,
                        isCompleted = false
                    ),
                    onToggleComplete = {},
                    onCancel = {},
                    onScheduleSave = { _, hour, minute ->
                        calls++
                        result = com.example.executor.ScheduledTaskPolicy
                            .timeEditDueMillis(
                                null, hour, minute, dueDay9, fixedNow
                            )
                    }
                )
            }
        }
        // حفظ بلا تغيير: صامت، لا نداء.
        composeRule.onNodeWithTag("chat_task_schedule_47").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_task_schedule_save_47")
            .performClick()
        composeRule.waitForIdle()
        assertEquals(0, calls)
        // إنقاص ساعتين (9 -> 7، فاتت على «الآن» 8) ثم إلغاء: لا نداء.
        composeRule.onNodeWithTag("chat_task_schedule_47").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_task_time_hour_minus_47")
            .performClick()
        composeRule.onNodeWithTag("chat_task_time_hour_minus_47")
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_task_schedule_cancel_47")
            .performClick()
        composeRule.waitForIdle()
        assertEquals(0, calls)
        // نفس الإنقاص مع حفظ: غدًا 7 بعلم النقل الصريح.
        composeRule.onNodeWithTag("chat_task_schedule_47").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_task_time_hour_minus_47")
            .performClick()
        composeRule.onNodeWithTag("chat_task_time_hour_minus_47")
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_task_schedule_save_47")
            .performClick()
        composeRule.waitForIdle()
        assertEquals(1, calls)
        assertEquals(true, result!!.movedToTomorrow)
        assertEquals(dueDay9 + 22 * 3_600_000L, result!!.dueMillis)
    }

    // 1.1.9: تعديل ساعة موقوف لا يوقظه — المنتقي يصرّح
    // بذلك والبطاقة تبقى موقوفة بعد التأكيد.
    @Test
    fun pausedTaskTimePickerDeclaresNoWake() {
        var confirmed: Pair<Int, Int>? = null
        setThemedContent {
            Column(modifier = Modifier.padding(16.dp)) {
                com.example.ui.components.ChatTaskCardRow(
                    task = com.example.ui.components.ChatTaskCardItem(
                        id = 48,
                        title = "دواء",
                        taskType = com.example.data.local.AgentTaskType.REMINDER,
                        dueAtMillis = System.currentTimeMillis() + 3_600_000L,
                        isCompleted = false,
                        isPaused = true,
                        recurrencePattern = "DAILY"
                    ),
                    onToggleComplete = {},
                    onCancel = {},
                    onScheduleSave = { _, hour, minute ->
                        confirmed = hour to minute
                    },
                    initialTimePickerOpen = true
                )
            }
        }
        composeRule.onNodeWithText(
            "تغيير الساعة لا يوقظها", substring = true
        ).assertExists()
        composeRule.onNodeWithTag("chat_task_time_hour_plus_48")
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_task_schedule_save_48")
            .performClick()
        composeRule.waitForIdle()
        assertEquals(true, confirmed != null)
        composeRule.onNodeWithText(
            "موقوف مؤقتًا", substring = true
        ).assertExists()
    }

    // 1.1.10: معاينة النقل لغدٍ ظاهرة قبل الحفظ، والإلغاء
    // يرمي المسودة بلا أي نداء.
    @Test
    fun scheduleDraftPreviewDeclaresMoveToTomorrow() {
        val nowCal = java.util.Calendar.getInstance()
        org.junit.Assume.assumeTrue(
            nowCal.get(java.util.Calendar.HOUR_OF_DAY) in 1..22
        )
        val dueToday = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 23)
            set(java.util.Calendar.MINUTE, 59)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        var calls = 0
        setThemedContent {
            Column(modifier = Modifier.padding(16.dp)) {
                com.example.ui.components.ChatTaskCardRow(
                    task = com.example.ui.components.ChatTaskCardItem(
                        id = 49,
                        title = "اتصال",
                        taskType = com.example.data.local.AgentTaskType.TASK,
                        dueAtMillis = dueToday,
                        isCompleted = false
                    ),
                    onToggleComplete = {},
                    onCancel = {},
                    onScheduleSave = { _, _, _ -> calls++ },
                    initialTimePickerOpen = true
                )
            }
        }
        // إنقاص الساعة لما قبل الآن اليوم: المعاينة تعلن النقل.
        val taps = 23 - nowCal.get(java.util.Calendar.HOUR_OF_DAY) + 1
        repeat(taps) {
            composeRule.onNodeWithTag("chat_task_time_hour_minus_49")
                .performClick()
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithText(
            "معاينة قبل الحفظ", substring = true
        ).assertExists()
        composeRule.onNodeWithText(
            "الساعة فاتت اليوم فينتقل لغدٍ", substring = true
        ).assertExists()
        assertEquals(0, calls)
        composeRule.onNodeWithTag("chat_task_schedule_cancel_49")
            .performClick()
        composeRule.waitForIdle()
        assertEquals(0, calls)
        composeRule.onNodeWithTag("chat_task_schedule_panel_49")
            .assertDoesNotExist()
    }

    // 1.1.6: بطاقة خطة بعد إيقاف وسط التنفيذ — تقرير
    // الاسترداد ظاهر (أُنجز/لم يُنجز/التالي)، وزر التنفيذ
    // يستأنف بضغطة علي وحدها لا تلقائيًا.
    @Test
    fun recoveryPlanCardShowsReportAndResumesByTap() {
        var resumeTaps = 0
        val plan = com.example.model.AgentPlan(
            originalCommand = "افتح واتساب وأرسل لمعاذ أني قادم",
            understandingSummaryAr = "فتح واتساب ثم إرسال رسالة",
            spokenReplyAr = "",
            steps = listOf(
                AgentPlanStep(
                    stepNumber = 1,
                    titleAr = "فتح واتساب",
                    descriptionAr = "فتح التطبيق",
                    actionType = StepActionType.OPEN_APP,
                    targetAppName = "واتساب",
                    status = com.example.model.StepStatus.COMPLETED
                ),
                AgentPlanStep(
                    stepNumber = 2,
                    titleAr = "إرسال الرسالة لمعاذ",
                    descriptionAr = "إرسال نص الرسالة",
                    actionType = StepActionType.SEND_MESSAGE,
                    targetAppName = "واتساب",
                    requiresApproval = true
                )
            )
        )
        setThemedContent {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                com.example.ui.components.ApplePlanCard(
                    plan = plan,
                    isExecuting = false,
                    isPlanComplete = false,
                    executionMessage = com.example.executor
                        .ExecutionRecoveryPolicy.buildRecoveryReportAr(
                            kind = com.example.executor
                                .ExecutionStopKind.USER_STOPPED,
                            reasonAr = "",
                            succeededAr = listOf(
                                "الخطوة 1 (فتح واتساب): نجح"
                            ),
                            unverifiedAr = emptyList(),
                            failedAr = emptyList(),
                            notDoneTitlesAr = listOf(
                                "الخطوة 2: إرسال الرسالة لمعاذ"
                            ),
                            sensitiveConfirmedTitlesAr = emptyList()
                        ),
                    onNewPlan = {},
                    onExecutePlan = { resumeTaps++ },
                    onCancelExecution = {}
                )
            }
        }
        // 1.1.11: سقف الخطوات معلن في بطاقة الخطة.
        composeRule.onNodeWithText(
            "سقف التنفيذ: 1/20", substring = true
        ).performScrollTo().assertExists()
        composeRule.onNodeWithText(
            "ما لم يُنجز", substring = true
        ).performScrollTo().assertExists()
        composeRule.onNodeWithText(
            "إكمال الباقي فقط", substring = true
        ).performScrollTo().assertExists()
        assertEquals(0, resumeTaps)
        composeRule.onNodeWithTag("execute_plan_button")
            .performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1, resumeTaps)
    }
}
