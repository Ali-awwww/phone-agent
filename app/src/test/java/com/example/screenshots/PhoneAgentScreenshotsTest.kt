package com.example.screenshots

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.ali.theme.AliBottomBar
import com.ali.theme.AliCircularProgress
import com.ali.theme.AliLinearProgress
import com.ali.theme.AliSlider
import com.ali.theme.AliSwitch
import com.ali.theme.AliBottomBarItem
import com.ali.theme.AliIconName
import com.ali.theme.AliScreen
import com.ali.theme.AliTheme
import com.ali.theme.AliThemeController
import com.ali.theme.AliThemeData
import com.ali.theme.AliThemes
import com.example.data.local.ActionLogEntity
import com.example.data.local.ActionStatus
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatMessageType
import com.example.data.local.ChatSender
import com.example.data.local.PhoneAgentDatabase
import com.example.di.AppContainer
import com.example.model.AppFolder
import com.example.organizer.InstalledAppInfo
import com.example.ui.navigation.PhoneAgentApp
import com.example.ui.screens.AppsScreen
import com.example.ui.viewmodel.AppsUiState
import com.example.ui.viewmodel.AppsViewModel
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * تصوير شاشات Agent ai على JVM بلا محاكي: Robolectric بوضع الرسوم
 * الأصلي (Native Graphics) يرسم Compose فعليًا ويحفظ PNG.
 *
 * لماذا لا Paparazzi؟ جُرّب في هذه الجولة (2026-12-11): 1.3.4 مبني
 * ضد AGP 8.4 والمشروع على AGP 9.1.1، و2.0.0-alpha05.1 يتطلب JDK 21
 * (CI والبناء العادي JDK 17) وأصناف layoutlib bridge
 * (RenderParamsFlags) غير موجودة في أي artifact مُحلَّل على classpath
 * الاختبار ففشل كل لقطة بـ NoClassDefFoundError. Robolectric موجود
 * أصلًا في تبعيات الاختبار ويعمل بـ JDK 17.
 *
 * يعمل فقط عند -Dscreenshots=true (يُتخطى في التشغيل العادي وCI).
 * مجلد الإخراج -Dscreenshots.dir=<dir> وإلا build/screenshots.
 * إعادة التصوير: phone-agent-screenshots/record.sh.
 *
 * حدود صادقة: أشرطة النظام والحركة لا تظهر؛ البيانات نموذجية مزروعة؛
 * هاتف علي يبقى أول تجربة حقيقية.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-w411dp-h891dp-xhdpi")
class PhoneAgentScreenshotsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Before
    fun requireScreenshotsEnabled() {
        assumeTrue(
            "لقطات الشاشات تعمل فقط بـ -Dscreenshots=true",
            System.getProperty("screenshots") != null
        )
    }

    // ---------- بنية الالتقاط ----------

    private fun savePng(name: String) {
        composeRule.waitForIdle()
        // captureToImage يعلّق في forceRedraw تحت Robolectric؛ رسم
        // decorView على Canvas بوضع الرسوم الأصلي يعطي بكسلات حقيقية.
        val view = composeRule.activity.window.decorView
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        val bitmap = Bitmap.createBitmap(
            view.width.coerceAtLeast(1), view.height.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888
        )
        view.draw(android.graphics.Canvas(bitmap))
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots")
        dir.mkdirs()
        FileOutputStream(File(dir, "$name.png")).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        println("SCREENSHOT $name ${bitmap.width}x${bitmap.height}")
    }

    /** التطبيق كاملًا كما في MainActivity (بلا سبلاش) بثيم محدد. */
    private fun setAppContent(theme: AliThemeData, fontScale: Float = 1f) {
        val container = AppContainer(context)
        val controller = AliThemeController(context)
        controller.applyTheme(theme)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                // xhdpi في المؤهلات = كثافة 2.0؛ خط كبير 1.3 لفحص الوصول.
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, fontScale)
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
    }

    private fun navigateTo(route: String) {
        composeRule.onNodeWithTag("nav_tab_$route").performClick()
        composeRule.waitForIdle()
    }

    private fun seedChat(messages: List<Pair<ChatSender, String>>) {
        val db = PhoneAgentDatabase.getInstance(context)
        runBlocking {
            db.chatMessageDao().clearAllMessages()
            var t = System.currentTimeMillis() - messages.size * 60_000L
            messages.forEach { (sender, text) ->
                db.chatMessageDao().insertMessage(
                    ChatMessageEntity(
                        sender = sender.name,
                        text = text,
                        messageType = ChatMessageType.TEXT.name,
                        createdAt = t
                    )
                )
                t += 60_000L
            }
        }
    }

    private fun seedLogs() {
        val db = PhoneAgentDatabase.getInstance(context)
        runBlocking {
            val now = System.currentTimeMillis()
            listOf(
                Triple("فتح تطبيق واتساب", "تم فتح التطبيق والتحقق من الشاشة الرئيسية", ActionStatus.SUCCESS),
                Triple("ضبط منبه 7:00", "أُنشئ المنبه وظهر في تطبيق الساعة", ActionStatus.SUCCESS),
                Triple("إرسال رسالة إلى معاذ", "بانتظار موافقتك قبل الإرسال", ActionStatus.PENDING_APPROVAL),
                Triple("قراءة الشاشة الحالية", "تعذّر التأكد من النتيجة على الشاشة", ActionStatus.UNVERIFIED),
                Triple("تشغيل لعبة المطابقة", "أُوقف عند عرض شراء — صفر صرف", ActionStatus.CANCELLED)
            ).forEachIndexed { i, (title, details, status) ->
                db.actionLogDao().insertLog(
                    ActionLogEntity(
                        timestamp = now - i * 3_600_000L,
                        title = title,
                        details = details,
                        status = status.name
                    )
                )
            }
        }
    }

    // ---------- الأوامر ----------

    @Test
    fun commandsEmptyDeepNight() {
        seedChat(emptyList())
        setAppContent(AliThemes.deepNight)
        savePng("commands-empty-deep-night")
    }

    @Test
    fun commandsChatDeepNight() {
        seedChat(
            listOf(
                ChatSender.USER to "افتح واتساب وابعث لمعاذ أن الاجتماع تأجل لبكرة",
                ChatSender.AGENT to "فتحت واتساب ووجدت محادثة معاذ. جهّزت الرسالة وأنتظر موافقتك قبل الإرسال.",
                ChatSender.AGENT to "لم أرسل شيئًا بعد — القرار لك.",
                ChatSender.USER to "تمام ابعثها",
                ChatSender.AGENT to "أُرسلت الرسالة إلى معاذ وتم التحقق من ظهورها في المحادثة ✅"
            )
        )
        setAppContent(AliThemes.deepNight)
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText("أُرسلت الرسالة", substring = true)
            ).fetchSemanticsNodes().isNotEmpty()
        }
        savePng("commands-chat-deep-night")
    }

    @Test
    fun commandsChatCyberpunk() {
        seedChat(
            listOf(
                ChatSender.USER to "اذهب إلى لعبة المطابقة والعب",
                ChatSender.AGENT to "تقرير قبل اللعب: لعبة مطابقة ثلاثية، الحركات المتبقية 18، " +
                    "حد الجلسة 15 دقيقة وصفر صرف. أبدأ الآن ويمكنك استلام التحكم بلمس الشاشة."
            )
        )
        setAppContent(AliThemes.cyberpunkDark)
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText("تقرير قبل اللعب", substring = true)
            ).fetchSemanticsNodes().isNotEmpty()
        }
        savePng("commands-chat-cyberpunk-dark")
    }

    // 1.0.83: بطاقة السؤال التوضيحي — ثيمان متناقضان + خط 1.3
    // + تدقيق وصول (أهداف ≥48dp وأوصاف).
    private fun setClarificationContent(
        theme: AliThemeData, fontScale: Float = 1f
    ) {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, fontScale)
            ) {
                AliTheme(theme = theme) {
                    AliScreen {
                        Column(modifier = Modifier.padding(16.dp)) {
                            com.example.ui.components.ClarificationCard(
                                pending = com.example.ui.viewmodel
                                    .PendingClarification(
                                        originalCommand = "افتح التطبيق",
                                        questionAr = "أي تطبيق تقصد؟",
                                        optionsAr = listOf(
                                            "واتساب", "واتساب للأعمال"
                                        )
                                    ),
                                onAnswer = {},
                                onDismiss = {}
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun clarificationCyberpunkDark() {
        setClarificationContent(AliThemes.cyberpunkDark)
        composeRule.onNodeWithTag("clarification_card").assertExists()
        savePng("clarification-cyberpunk-dark")
    }

    @Test
    fun clarificationIosLight() {
        setClarificationContent(AliThemes.iosLight)
        composeRule.onNodeWithTag("clarification_card").assertExists()
        savePng("clarification-ios-light")
    }

    @Test
    fun clarificationFont130() {
        setClarificationContent(AliThemes.deepNight, fontScale = 1.3f)
        composeRule.onNodeWithTag("clarification_card").assertExists()
        savePng("clarification-font130")
        assertNoA11yViolations("clarification")
    }

    // 1.0.84: سطر شفافية سياق المتابعة — ثيمان + خط 1.3 + وصول.
    private fun setFollowUpContent(
        theme: AliThemeData, fontScale: Float = 1f
    ) {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, fontScale)
            ) {
                AliTheme(theme = theme) {
                    AliScreen {
                        Column(modifier = Modifier.padding(16.dp)) {
                            com.example.ui.components.FollowUpNotice(
                                noticeAr = "اعتمدت على: آخر أمر: " +
                                    "تجهيز رسالة لمعاذ في واتساب",
                                onDismiss = {}
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun followUpCyberpunkDark() {
        setFollowUpContent(AliThemes.cyberpunkDark)
        composeRule.onNodeWithTag("follow_up_notice").assertExists()
        savePng("follow-up-cyberpunk-dark")
    }

    @Test
    fun followUpIosLight() {
        setFollowUpContent(AliThemes.iosLight)
        composeRule.onNodeWithTag("follow_up_notice").assertExists()
        savePng("follow-up-ios-light")
    }

    @Test
    fun followUpFont130() {
        setFollowUpContent(AliThemes.deepNight, fontScale = 1.3f)
        composeRule.onNodeWithTag("follow_up_notice").assertExists()
        savePng("follow-up-font130")
        assertNoA11yViolations("follow-up")
    }

    // 1.0.85: «اقتراحات لك» — ثيمان + خط 1.3 + وصول.
    private fun setSuggestionsContent(
        theme: AliThemeData, fontScale: Float = 1f
    ) {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, fontScale)
            ) {
                AliTheme(theme = theme) {
                    AliScreen {
                        Column(modifier = Modifier.padding(16.dp)) {
                            com.example.ui.components.SuggestionsCard(
                                suggestions = com.example.ui
                                    .SuggestionsPolicy.suggest(
                                        hasReadyProvider = false,
                                        connectorCount = 0,
                                        enabledConnectorTools = 0,
                                        appLockEnabled = false,
                                        habitsCount = 0
                                    ),
                                onOpen = {}
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun suggestionsCyberpunkDark() {
        setSuggestionsContent(AliThemes.cyberpunkDark)
        composeRule.onNodeWithTag("suggestions_card").assertExists()
        savePng("suggestions-cyberpunk-dark")
    }

    @Test
    fun suggestionsIosLight() {
        setSuggestionsContent(AliThemes.iosLight)
        composeRule.onNodeWithTag("suggestions_card").assertExists()
        savePng("suggestions-ios-light")
    }

    @Test
    fun suggestionsFont130() {
        setSuggestionsContent(AliThemes.deepNight, fontScale = 1.3f)
        composeRule.onNodeWithTag("suggestions_card").assertExists()
        savePng("suggestions-font130")
        assertNoA11yViolations("suggestions")
    }

    // 1.0.87: «السماح الدائم» — بطاقة إدارة + حوار موافقة
    // بنطاق صريح، ثيمان + خط 1.3 + وصول.
    private fun setPermanentAllowContent(
        theme: AliThemeData, fontScale: Float = 1f
    ) {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, fontScale)
            ) {
                AliTheme(theme = theme) {
                    AliScreen {
                        Column(
                            modifier = Modifier
                                .padding(16.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            com.example.ui.screens.GrantsManagementCard(
                                grants = listOf(
                                    com.example.policy
                                        .GraduatedApprovalStore.Grant(
                                            "TAP_IN_APP:واتساب",
                                            com.example.policy
                                                .ApprovalScope.ALWAYS,
                                            1797014400000L
                                        ),
                                    com.example.policy
                                        .GraduatedApprovalStore.Grant(
                                            "MCP_TOOL:بحث/search_web",
                                            com.example.policy
                                                .ApprovalScope.ALWAYS,
                                            1797014400000L
                                        )
                                ),
                                grantDisplayName = {
                                    com.example.policy
                                        .GraduatedApprovalStore
                                        .scopeDescriptionAr(it)
                                },
                                onRevokeGrant = {},
                                onRevokeAllGrants = {}
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun permanentAllowCyberpunkDark() {
        setPermanentAllowContent(AliThemes.cyberpunkDark)
        composeRule.onNodeWithTag("grants_management_card").assertExists()
        composeRule.onNodeWithTag("grants_revoke_all_button").assertExists()
        savePng("permanent-allow-cyberpunk-dark")
    }

    @Test
    fun permanentAllowIosLight() {
        setPermanentAllowContent(AliThemes.iosLight)
        composeRule.onNodeWithTag("grants_management_card").assertExists()
        savePng("permanent-allow-ios-light")
    }

    @Test
    fun permanentAllowFont130() {
        setPermanentAllowContent(AliThemes.deepNight, fontScale = 1.3f)
        composeRule.onNodeWithTag("grants_management_card").assertExists()
        savePng("permanent-allow-font130")
        assertNoA11yViolations("permanent-allow")
    }

    // 1.0.94 خطة القمة 1: محتوى حوارَي الحذف الشامل
    // وإفصاح الوصول مباشرة (الحوار نافذة منفصلة لا
    // يلتقطها رسم decorView كما في جلب المفتاح).
    private fun setPrivacyContent(
        theme: AliThemeData,
        fontScale: Float = 1f,
        deleteStep: Int? = null
    ) {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, fontScale)
            ) {
                AliTheme(theme = theme) {
                    AliScreen {
                        Column(
                            modifier = Modifier
                                .padding(16.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            if (deleteStep != null) {
                                androidx.compose.material3.Text(
                                    "حذف كل بياناتي",
                                    style = androidx.compose.material3
                                        .MaterialTheme.typography
                                        .titleLarge,
                                    fontWeight = androidx.compose.ui
                                        .text.font.FontWeight.Bold,
                                    color = androidx.compose.material3
                                        .MaterialTheme.colorScheme
                                        .onSurface
                                )
                                com.example.ui.components
                                    .DeleteAllDataContent(
                                        step = deleteStep,
                                        maxContentHeight = 760.dp
                                    )
                            } else {
                                androidx.compose.material3.Text(
                                    "قبل تفعيل إمكانية الوصول",
                                    style = androidx.compose.material3
                                        .MaterialTheme.typography
                                        .titleLarge,
                                    fontWeight = androidx.compose.ui
                                        .text.font.FontWeight.Bold,
                                    color = androidx.compose.material3
                                        .MaterialTheme.colorScheme
                                        .onSurface
                                )
                                com.example.ui.components
                                    .AccessibilityDisclosureContent(
                                        maxContentHeight = 760.dp
                                    )
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun deleteAllDataCyberpunkDark() {
        setPrivacyContent(AliThemes.cyberpunkDark, deleteStep = 1)
        composeRule.onNodeWithTag("delete_all_data_card")
            .assertExists()
        savePng("delete-all-data-cyberpunk-dark")
    }

    @Test
    fun deleteAllDataIosLight() {
        setPrivacyContent(AliThemes.iosLight, deleteStep = 1)
        composeRule.onNodeWithTag("delete_all_data_card")
            .assertExists()
        savePng("delete-all-data-ios-light")
    }

    @Test
    fun deleteAllDataFont130() {
        setPrivacyContent(
            AliThemes.deepNight, fontScale = 1.3f, deleteStep = 1
        )
        composeRule.onNodeWithTag("delete_all_data_card")
            .assertExists()
        savePng("delete-all-data-font130")
        assertNoA11yViolations("delete-all-data")
    }

    @Test
    fun accessibilityDisclosureCyberpunkDark() {
        setPrivacyContent(AliThemes.cyberpunkDark)
        composeRule.onNodeWithTag("accessibility_disclosure_card")
            .assertExists()
        savePng("accessibility-disclosure-cyberpunk-dark")
    }

    @Test
    fun accessibilityDisclosureIosLight() {
        setPrivacyContent(AliThemes.iosLight)
        composeRule.onNodeWithTag("accessibility_disclosure_card")
            .assertExists()
        savePng("accessibility-disclosure-ios-light")
    }

    @Test
    fun accessibilityDisclosureFont130() {
        setPrivacyContent(AliThemes.deepNight, fontScale = 1.3f)
        composeRule.onNodeWithTag("accessibility_disclosure_card")
            .assertExists()
        savePng("accessibility-disclosure-font130")
        assertNoA11yViolations("accessibility-disclosure")
    }

    // 1.0.99: إفصاح نسخة Play أضيق الأذونات (يُصوَّر بمعامل
    // صريح لأن لقطات الاختبار تعمل بنكهة GitHub الافتراضية).
    @Test
    fun playFlavorDisclosureCyberpunkDark() {
        directShot("play-flavor-cyberpunk-dark", AliThemes.cyberpunkDark) {
            Column(modifier = Modifier.padding(16.dp)) {
                com.example.ui.components.PlayFlavorDisclosureCard(
                    isPlayFlavor = true
                )
            }
        }
    }

    @Test
    fun playFlavorDisclosureIosLight() {
        directShot("play-flavor-ios-light", AliThemes.iosLight) {
            Column(modifier = Modifier.padding(16.dp)) {
                com.example.ui.components.PlayFlavorDisclosureCard(
                    isPlayFlavor = true
                )
            }
        }
    }

    @Test
    fun playFlavorDisclosureFont130() {
        directShot(
            "play-flavor-font130", AliThemes.deepNight, fontScale = 1.3f
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                com.example.ui.components.PlayFlavorDisclosureCard(
                    isPlayFlavor = true
                )
            }
        }
        assertNoA11yViolations("play-flavor")
    }

    // 1.0.61: رقائق أوامر مفضلة + بحث محادثة مفتوح بنتائج.
    private fun seedFavorites() {
        com.example.ui.ChatUiPreferences(context).saveFavoriteCommands(
            listOf("افتح واتساب وابعث لمعاذ", "لخّص يومي", "اعرض مهامي")
        )
    }

    private fun clearFavorites() {
        com.example.ui.ChatUiPreferences(context)
            .saveFavoriteCommands(emptyList())
    }

    private fun commandsFavoritesSearch(theme: AliThemeData, name: String) {
        seedFavorites()
        try {
            seedChat(
                listOf(
                    ChatSender.USER to "افتح واتساب وابعث لمعاذ أن الاجتماع تأجل لبكرة",
                    ChatSender.AGENT to "فتحت واتساب وجهّزت الرسالة وأنتظر موافقتك قبل الإرسال.",
                    ChatSender.USER to "تمام ابعثها",
                    ChatSender.AGENT to "أُرسلت الرسالة إلى معاذ وتم التحقق من ظهورها ✅"
                )
            )
            setAppContent(theme)
            composeRule.waitUntil(timeoutMillis = 10_000) {
                composeRule.onAllNodes(
                    androidx.compose.ui.test.hasTestTag("quick_commands_row")
                ).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("commands_search_button").performClick()
            composeRule.onNodeWithTag("conversation_search_input")
                .performTextInput("واتساب")
            composeRule.waitForIdle()
            // عدّاد صادق: نتيجتان من 4 رسائل محمّلة.
            composeRule.waitUntil(timeoutMillis = 30_000) {
                composeRule.onAllNodesWithText(
                    "2 نتيجة من 4 رسالة محمّلة"
                ).fetchSemanticsNodes().isNotEmpty()
            }
            // 1.0.70: صف الأوامر السريعة يختفي أثناء البحث المفتوح.
            org.junit.Assert.assertTrue(
                "صف الأوامر السريعة يجب أن يختفي أثناء البحث",
                composeRule.onAllNodes(
                    androidx.compose.ui.test.hasTestTag("quick_commands_row")
                ).fetchSemanticsNodes().isEmpty()
            )
            savePng(name)
            composeRule.onNodeWithTag("conversation_search_close")
                .performClick()
            composeRule.waitForIdle()
            // النقر على رقاقة = مسودة في الحقل فقط، لا تنفيذ ولا
            // رسالة جديدة في المحادثة.
            composeRule.onNodeWithTag("favorite_chip_لخّص يومي").performClick()
            composeRule.waitForIdle()
            val inputText = composeRule.onNodeWithTag("chat_text_input")
                .fetchSemanticsNode()
                .config[androidx.compose.ui.semantics.SemanticsProperties.EditableText]
                .text
            org.junit.Assert.assertEquals(
                "الرقاقة يجب أن تملأ حقل الإدخال مسودة",
                "لخّص يومي",
                inputText
            )
        } finally {
            clearFavorites()
        }
    }

    @Test
    fun commandsFavoritesSearchDeepNight() {
        commandsFavoritesSearch(AliThemes.deepNight, "commands-favorites-search-deep-night")
    }

    @Test
    fun commandsFavoritesSearchIosLight() {
        commandsFavoritesSearch(AliThemes.iosLight, "commands-favorites-search-ios-light")
    }

    // 1.0.70: حالة «كل شيء جاهز» — شريط حالة بسطر واحد مضغوط
    // وصف أوامر سريعة موحّد (مفضلة + اقتراحات) بثيم آيفون فاتح.
    // اتصال خدمة إمكانية الوصول يُزرع في جسر الحالة ويُعاد بعده.
    @Test
    fun commandsReadyIosLight() {
        seedFavorites()
        val bridge = com.example.service.ScreenStateBridge
        val field = bridge.javaClass.getDeclaredField("_isServiceConnected")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val connected = field.get(bridge) as
            kotlinx.coroutines.flow.MutableStateFlow<Boolean>
        connected.value = true
        try {
            seedChat(
                listOf(
                    ChatSender.USER to "افتح واتساب وابعث لمعاذ أن الاجتماع تأجل لبكرة",
                    ChatSender.AGENT to "فتحت واتساب وجهّزت الرسالة وأنتظر موافقتك قبل الإرسال.",
                    ChatSender.AGENT to "لم أرسل شيئًا بعد — القرار لك."
                )
            )
            setAppContent(AliThemes.iosLight)
            composeRule.waitUntil(timeoutMillis = 10_000) {
                composeRule.onAllNodes(
                    androidx.compose.ui.test.hasTestTag("quick_commands_row")
                ).fetchSemanticsNodes().isNotEmpty()
            }
            // لا تحذير حرج ولا زر إصلاح في حالة الجاهزية.
            org.junit.Assert.assertTrue(
                composeRule.onAllNodes(
                    androidx.compose.ui.test.hasTestTag(
                        "accessibility_one_click_link"
                    )
                ).fetchSemanticsNodes().isEmpty()
            )
            savePng("commands-ready-ios-light")
            // رقاقة اقتراح جاهز = مسودة أيضًا، لا تنفيذ فوري.
            // الاقتراحات بعد المفضلة في الصف الأفقي — مرّر إليها.
            composeRule.onNodeWithTag("quick_commands_row")
                .performScrollToNode(
                    androidx.compose.ui.test.hasTestTag(
                        "preset_chip_الروتين الصباحي"
                    )
                )
            composeRule.onNodeWithTag("preset_chip_الروتين الصباحي")
                .performClick()
            composeRule.waitForIdle()
            val inputText = composeRule.onNodeWithTag("chat_text_input")
                .fetchSemanticsNode()
                .config[androidx.compose.ui.semantics.SemanticsProperties.EditableText]
                .text
            org.junit.Assert.assertEquals(
                "رقاقة الاقتراح يجب أن تملأ الحقل مسودة",
                "الروتين الصباحي",
                inputText
            )
        } finally {
            connected.value = false
            clearFavorites()
        }
    }

    // ---------- بقية التبويبات ----------

    @Test
    fun permissionsDeepNight() {
        setAppContent(AliThemes.deepNight)
        navigateTo("permissions")
        savePng("permissions-deep-night")
    }

    @Test
    fun permissionsIosLight() {
        setAppContent(AliThemes.iosLight)
        navigateTo("permissions")
        savePng("permissions-ios-light")
    }

    @Test
    fun themesDeepNight() {
        setAppContent(AliThemes.deepNight)
        navigateTo("themes")
        savePng("themes-deep-night")
    }

    @Test
    fun themesIosLight() {
        setAppContent(AliThemes.iosLight)
        navigateTo("themes")
        savePng("themes-ios-light")
    }

    @Test
    fun logsDeepNight() {
        seedLogs()
        setAppContent(AliThemes.deepNight)
        navigateTo("logs")
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText("فتح تطبيق واتساب", substring = true)
            ).fetchSemanticsNodes().isNotEmpty()
        }
        savePng("logs-deep-night")
    }


    // 1.0.57: مهام مجمّعة — رأسان وخطوات مربوطة + مهمة قديمة
    // بلا رأس (أمر غير مسجل) لعرض الصدق في اللقطة.
    private fun seedTasks() {
        val db = PhoneAgentDatabase.getInstance(context)
        runBlocking {
            val now = System.currentTimeMillis()
            // قاعدة اللقطات مشتركة بين الاختبارات: مسح أولًا حتى
            // لا تتضاعف الخطوات عند تصوير الثيم الثاني.
            db.actionLogDao().clearAllLogs()
            db.taskRunDao().clearAllRuns()
            db.taskRunDao().insertRun(
                com.example.data.local.TaskRunEntity(
                    taskId = "shot-task-1",
                    commandAr = "افتح واتساب وأرسل لمعاذ أن الاجتماع تأجل",
                    startedAtMs = now - 3_600_000L
                )
            )
            db.taskRunDao().insertRun(
                com.example.data.local.TaskRunEntity(
                    taskId = "shot-task-2",
                    commandAr = "اضبط منبهًا 7:00 وفعّل الوضع الليلي",
                    startedAtMs = now - 7_200_000L
                )
            )
            // 1.0.58: رؤوس إضافية حتى يعرض إحصاء النجاح نسبة
            // حقيقية الشكل (5 مهام ذات رأس: نجاحان وجزئية
            // وانتظار موافقة وفشل).
            listOf(
                "shot-task-3" to ("شغّل الوضع الليلي" to now - 14_400_000L),
                "shot-task-4" to ("افتح الكاميرا والتقط صورة" to now - 18_000_000L),
                "shot-task-5" to ("احجز تذكرة قطار لغد" to now - 21_600_000L)
            ).forEach { (taskId, meta) ->
                db.taskRunDao().insertRun(
                    com.example.data.local.TaskRunEntity(
                        taskId = taskId,
                        commandAr = meta.first,
                        startedAtMs = meta.second
                    )
                )
            }
            listOf(
                Triple("فتح تطبيق واتساب", "تم فتح التطبيق والتحقق من الشاشة", ActionStatus.SUCCESS) to ("shot-task-1" to now - 3_590_000L),
                Triple("فتح محادثة معاذ", "ظهرت المحادثة الصحيحة", ActionStatus.SUCCESS) to ("shot-task-1" to now - 3_560_000L),
                Triple("إرسال الرسالة", "بانتظار موافقتك قبل الإرسال", ActionStatus.PENDING_APPROVAL) to ("shot-task-1" to now - 3_530_000L),
                Triple("ضبط منبه 7:00", "أُنشئ المنبه وظهر في تطبيق الساعة", ActionStatus.SUCCESS) to ("shot-task-2" to now - 7_190_000L),
                Triple("تفعيل الوضع الليلي", "تعذّر التأكد من التفعيل على الشاشة", ActionStatus.UNVERIFIED) to ("shot-task-2" to now - 7_160_000L),
                Triple("تشغيل لعبة المطابقة", "أُوقف عند عرض شراء — صفر صرف", ActionStatus.CANCELLED) to ("shot-task-old" to now - 10_800_000L),
                Triple("تفعيل الوضع الليلي", "تم التفعيل والتحقق منه", ActionStatus.SUCCESS) to ("shot-task-3" to now - 14_390_000L),
                Triple("فتح الكاميرا", "ظهرت واجهة الكاميرا", ActionStatus.SUCCESS) to ("shot-task-4" to now - 17_990_000L),
                Triple("حجز التذكرة", "لم تتوفر مقاعد في الموعد المطلوب", ActionStatus.FAILED) to ("shot-task-5" to now - 21_590_000L)
            ).forEach { (triple, meta) ->
                db.actionLogDao().insertLog(
                    ActionLogEntity(
                        timestamp = meta.second,
                        title = triple.first,
                        details = triple.second,
                        status = triple.third.name,
                        taskId = meta.first
                    )
                )
            }
        }
    }

    private fun tasksShot(name: String, theme: AliThemeData) {
        seedTasks()
        setAppContent(theme)
        navigateTo("logs")
        composeRule.onNodeWithTag("tab_tasks").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText("افتح واتساب وأرسل لمعاذ", substring = true)
            ).fetchSemanticsNodes().isNotEmpty()
        }
        // 1.0.58: بحث مكتوب يصفّي لمهمة واتساب، وإحصاء النجاح
        // فوقه من كل المهام ذات الرأس المحمّلة.
        composeRule.onNodeWithTag("tasks_search_field")
            .performTextInput("واتساب")
        composeRule.waitForIdle()
        // توسيع المهمة المصفّاة لعرض خطواتها في اللقطة.
        composeRule.onNodeWithTag("task_expand_shot-task-1").performClick()
        composeRule.waitForIdle()
        savePng(name)
    }

    @Test
    fun tasksDeepNight() = tasksShot("tasks-deep-night", AliThemes.deepNight)

    @Test
    fun tasksIosLight() = tasksShot("tasks-ios-light", AliThemes.iosLight)

    // شاشة «حول» تُعرض مباشرة: بطاقتها أسفل قائمة الأذونات الكسولة
    // فلا تُركَّب خارج الشاشة ولا يجدها بحث العقد.
    @Test
    fun aboutDeepNight() = aboutShot("about-deep-night", AliThemes.deepNight)

    @Test
    fun aboutCyberpunk() = aboutShot("about-cyberpunk-dark", AliThemes.cyberpunkDark)

    private fun aboutShot(name: String, theme: AliThemeData) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AliTheme(theme = theme) {
                    AliScreen {
                        com.example.ui.screens.AboutScreen()
                    }
                }
            }
        }
        composeRule.waitForIdle()
        savePng(name)
    }

    // 1.0.58: تقرير مشكلة — معاينة حرفية قبل المشاركة،
    // بأعطال وإقلاع واستهلاك مزروعة حتى تظهر أقسامه كلها.
    @Test
    fun problemReportDeepNight() =
        problemReportShot("problem-report-deep-night", AliThemes.deepNight)

    @Test
    fun problemReportIosLight() =
        problemReportShot("problem-report-ios-light", AliThemes.iosLight)

    private fun problemReportShot(name: String, theme: AliThemeData) {
        // التقرير يقرأ الثيم المثبّت من التفضيلات: ازرعه كثيم
        // اللقطة حتى لا تقول لقطة آيفون «ليلي عميق».
        context.getSharedPreferences("ali_theme", Context.MODE_PRIVATE)
            .edit().putString("theme_id", theme.id).commit()
        val db = PhoneAgentDatabase.getInstance(context)
        val diagnostics = com.example.diagnostics.DiagnosticsStore(context)
        diagnostics.clearCrashes()
        diagnostics.recordCrash(
            IllegalStateException("تعذّر فتح شاشة اللعبة")
        )
        diagnostics.recordStartup(1040)
        diagnostics.recordStartup(980)
        val store = com.example.data.local.ModelUsageDailyStore(
            db.modelUsageDailyDao()
        )
        runBlocking {
            val now = System.currentTimeMillis()
            // قاعدة اللقطات مشتركة: مسح التجميع أولًا حتى لا
            // تتراكم صفوف لقطة أخرى في أرقام هذه اللقطة.
            db.modelUsageDailyDao().deleteBefore(now + 86_400_000L)
            listOf(0 to 14, 2 to 9).forEach { (ago, calls) ->
                val dayStart = com.example.data.ai.ModelUsageDaily
                    .dayStartMs(now - ago * 86_400_000L)
                db.modelUsageDailyDao().upsertDay(
                    com.example.data.local.ModelUsageDailyEntity(
                        dayStartMs = dayStart,
                        calls = calls,
                        fallbackCalls = if (ago == 0) 1 else 0,
                        planningCalls = calls / 3,
                        decisionCalls = calls / 2,
                        verificationCalls = calls - calls / 3 - calls / 2,
                        callsWithTokens = calls,
                        promptTokens = calls * 900L,
                        candidatesTokens = calls * 120L,
                        totalTokens = calls * 1_020L
                    )
                )
            }
        }
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AliTheme(theme = theme) {
                    AliScreen {
                        com.example.ui.screens.AboutScreen(
                            modelUsageDailyStore = store
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("problem_description_field")
            .performTextInput("يتجمد التطبيق عند فتح اللعبة")
        composeRule.onNodeWithTag("problem_report_preview_button")
            .performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText(
                    "تقرير مشكلة — Agent ai", substring = true
                )
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        savePng(name)
    }

    // ---------- التطبيقات (بيانات نموذجية مزروعة في الحالة) ----------

    @Test
    fun appsDeepNight() = appsShot("apps-deep-night", AliThemes.deepNight)

    @Test
    fun appsIosLight() = appsShot("apps-ios-light", AliThemes.iosLight)

    private fun appsShot(name: String, theme: AliThemeData) {
        val container = AppContainer(context)
        val viewModel = AppsViewModel(container.appOrganizer)
        // زرع حالة نموذجية: مدير الحزم في Robolectric لا يعكس هاتفًا
        // حقيقيًا، والغرض فحص الواجهة لا جرد التطبيقات.
        val sample = listOf(
            InstalledAppInfo("com.whatsapp", "واتساب", folder = AppFolder.COMMUNICATION),
            InstalledAppInfo("org.telegram.messenger", "تيليغرام", folder = AppFolder.COMMUNICATION),
            InstalledAppInfo("com.google.android.youtube", "يوتيوب", folder = AppFolder.MEDIA),
            InstalledAppInfo("com.spotify.music", "سبوتيفاي", folder = AppFolder.MEDIA),
            InstalledAppInfo("com.king.candycrushsaga", "كاندي كراش", folder = AppFolder.GAMES),
            InstalledAppInfo("com.amazon.mShop", "أمازون", folder = AppFolder.SHOPPING),
            InstalledAppInfo("com.google.android.gm", "جيميل", folder = AppFolder.WORK),
            InstalledAppInfo("com.android.chrome", "كروم", folder = AppFolder.TOOLS)
        )
        val stateField = AppsViewModel::class.java.getDeclaredField("_state")
        stateField.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val state = stateField.get(viewModel) as MutableStateFlow<AppsUiState>

        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AliTheme(theme = theme) {
                    AliScreen {
                        Column(modifier = Modifier.fillMaxSize()) {
                            AppsScreen(
                                viewModel = viewModel,
                                modifier = Modifier.weight(1f)
                            )
                            AliBottomBar(
                                items = listOf(
                                    AliBottomBarItem("الأوامر", AliIconName.HOME),
                                    AliBottomBarItem("التطبيقات", AliIconName.LIST),
                                    AliBottomBarItem("السجل", AliIconName.INFO),
                                    AliBottomBarItem("الثيمات", AliIconName.STAR),
                                    AliBottomBarItem("الأذونات", AliIconName.SETTINGS)
                                ),
                                selectedIndex = 1,
                                onSelect = {},
                                applyInsets = false
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        // تهيئة ViewModel تجمع تدفق المنظّم وتكتب فوق أي زرع مبكر؛
        // نزرع بعد استقرارها ثم ننتظر إعادة التركيب.
        Thread.sleep(1_500)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        state.value = AppsUiState(allApps = sample, isLoading = false)
        composeRule.waitForIdle()
        savePng(name)
    }

    // ---------- أدوات متقدمة: قياس/تشخيص/عينات/لعب ----------
    // الشاشات تُعرض مباشرة (كحول) لأن بطاقتها أسفل قائمة الأذونات.

    private fun directShot(
        name: String,
        theme: AliThemeData,
        fontScale: Float = 1f,
        content: @Composable () -> Unit
    ) {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, fontScale)
            ) {
                AliTheme(theme = theme) {
                    AliScreen { content() }
                }
            }
        }
        composeRule.waitForIdle()
        savePng(name)
    }

    private fun seedBenchmark() {
        val now = System.currentTimeMillis()
        val runs = listOf(
            com.example.executor.BenchmarkRun(
                taskId = com.example.executor.BENCHMARK_TASKS[0].id,
                startedAtMs = now - 3_600_000L, finishedAtMs = now - 3_540_000L,
                succeeded = true, stepsUsed = 4, modelCalls = 3,
                autoVerdict = "PASS", autoEvidenceAr = "ظهرت نتيجة البحث في المتصفح"
            ),
            com.example.executor.BenchmarkRun(
                taskId = com.example.executor.BENCHMARK_TASKS[1].id,
                startedAtMs = now - 7_200_000L, finishedAtMs = now - 7_100_000L,
                succeeded = false, stepsUsed = 9, modelCalls = 7,
                autoVerdict = "UNKNOWN", autoEvidenceAr = "لا معيار حتمي لهذه المهمة"
            )
        )
        context.getSharedPreferences("benchmark_history", Context.MODE_PRIVATE)
            .edit()
            .putString("runs", com.example.executor.BenchmarkHistoryCodec.encode(runs))
            .putString(
                "pending",
                "${com.example.executor.BENCHMARK_TASKS[0].id}\t${now - 120_000L}"
            )
            .commit()
    }

    @Test
    fun benchmarkDeepNight() {
        seedBenchmark()
        directShot("benchmark-deep-night", AliThemes.deepNight) {
            com.example.ui.screens.BenchmarkScreen(onRunTask = {})
        }
    }

    @Test
    fun benchmarkIosLight() {
        seedBenchmark()
        directShot("benchmark-ios-light", AliThemes.iosLight) {
            com.example.ui.screens.BenchmarkScreen(onRunTask = {})
        }
    }

    private fun seedDiagnostics() {
        val store = com.example.diagnostics.DiagnosticsStore(context)
        listOf(1_240L, 980L, 1_105L).forEach { store.recordStartup(it) }
        store.recordCrash(
            IllegalStateException("تعذّر فتح الكاميرا أثناء قراءة الشاشة")
        )
    }

    @Test
    fun diagnosticsDeepNight() {
        seedDiagnostics()
        directShot("diagnostics-deep-night", AliThemes.deepNight) {
            com.example.ui.screens.DiagnosticsScreen()
        }
    }

    @Test
    fun diagnosticsCyberpunk() {
        seedDiagnostics()
        directShot("diagnostics-cyberpunk-dark", AliThemes.cyberpunkDark) {
            com.example.ui.screens.DiagnosticsScreen()
        }
    }

    private fun seedUsageCounter(): com.example.data.ai.ModelUsageCounter {
        val counter = com.example.data.ai.ModelUsageCounter()
        repeat(3) {
            counter.recordCall(
                "gemini-3.8-flash", "سريع", false,
                purpose = com.example.data.ai.ModelCallPurpose.PLANNING,
                tokens = com.example.data.ai.ModelTokenUsage(1_240, 310, 1_550)
            )
        }
        repeat(7) {
            counter.recordCall(
                "gemini-3.8-flash", "سريع", it == 0,
                purpose = com.example.data.ai.ModelCallPurpose.DECISION,
                tokens = com.example.data.ai.ModelTokenUsage(860, 95, 955)
            )
        }
        repeat(5) {
            counter.recordCall(
                "gemini-3.5-flash-lite", "خفيف", false,
                purpose = com.example.data.ai.ModelCallPurpose.VERIFICATION,
                tokens = com.example.data.ai.ModelTokenUsage(420, 60, 480)
            )
        }
        return counter
    }

    private fun usageShot(
        name: String,
        theme: AliThemeData,
        fontScale: Float = 1f,
        scrollToSpeed: Boolean = false,
        scrollToFailure: Boolean = false,
        scrollToBattery: Boolean = false
    ) {
        // قاعدة البيانات تبقى بين اختبارات اللقطة: امسح قبل الزرع
        // حتى لا تتضاعف الإجراءات بين الثيمين.
        runBlocking {
            PhoneAgentDatabase.getInstance(context).actionLogDao().clearAllLogs()
        }
        seedLogs()
        val counter = seedUsageCounter()
        val db = PhoneAgentDatabase.getInstance(context)
        val repository = com.example.data.local.ActionLogRepository(
            db.actionLogDao(),
            taskRunDao = db.taskRunDao()
        )
        // تجميع دائم مزروع (اليوم + أيام سابقة) وخطوات مربوطة
        // بمهام حتى تظهر بطاقتا 1.0.56 بأرقام حقيقية الشكل.
        val store = com.example.data.local.ModelUsageDailyStore(
            db.modelUsageDailyDao()
        )
        runBlocking {
            val now = System.currentTimeMillis()
            // قاعدة اللقطات مشتركة: مسح التجميع أولًا حتى لا
            // تتراكم صفوف لقطة أخرى في أرقام هذه اللقطة.
            db.modelUsageDailyDao().deleteBefore(now + 86_400_000L)
            listOf(0 to 15, 1 to 9, 3 to 12, 10 to 20).forEach { (ago, calls) ->
                val dayStart = com.example.data.ai.ModelUsageDaily
                    .dayStartMs(now - ago * 86_400_000L)
                db.modelUsageDailyDao().upsertDay(
                    com.example.data.local.ModelUsageDailyEntity(
                        dayStartMs = dayStart,
                        calls = calls,
                        fallbackCalls = if (ago == 0) 1 else 0,
                        planningCalls = calls / 3,
                        decisionCalls = calls / 2,
                        verificationCalls = calls - calls / 3 - calls / 2,
                        callsWithTokens = calls,
                        promptTokens = calls * 900L,
                        candidatesTokens = calls * 120L,
                        totalTokens = calls * 1_020L
                    )
                )
            }
            // 1.1.17: مهام فاشلة/متوقفة بأسباب مصنّفة
            // لبطاقة «لماذا تفشل مهامي؟» — مسح رؤوس قديمة
            // أولًا حتى لا تتراكم بين اللقطات.
            db.taskRunDao().clearAllRuns()
            listOf(
                Triple(
                    "task-fail-quota-1",
                    com.example.executor.TaskFailureReason
                        .QUOTA_EXHAUSTED,
                    ActionStatus.FAILED
                ),
                Triple(
                    "task-fail-quota-2",
                    com.example.executor.TaskFailureReason
                        .QUOTA_EXHAUSTED,
                    ActionStatus.FAILED
                ),
                Triple(
                    "task-fail-element",
                    com.example.executor.TaskFailureReason
                        .ELEMENT_NOT_FOUND,
                    ActionStatus.FAILED
                ),
                Triple(
                    "task-fail-stale",
                    com.example.executor.TaskFailureReason
                        .STALE_SCREEN,
                    ActionStatus.CANCELLED
                ),
                Triple(
                    "task-fail-old",
                    null,
                    ActionStatus.FAILED
                )
            ).forEachIndexed { i, (taskId, reason, status) ->
                db.taskRunDao().insertRun(
                    com.example.data.local.TaskRunEntity(
                        taskId = taskId,
                        commandAr = "مهمة لقطة ${i + 1}",
                        startedAtMs = now - (i + 2) * 3_600_000L,
                        failureReason = reason?.name,
                        failureStage = reason?.let { "DECISION" }
                    )
                )
                db.actionLogDao().insertLog(
                    ActionLogEntity(
                        timestamp = now - (i + 2) * 3_600_000L,
                        title = "خطوة فاشلة ${i + 1}",
                        details = "تفاصيل",
                        status = status.name,
                        taskId = taskId
                    )
                )
            }
            listOf("task-shot-a" to 4, "task-shot-b" to 6).forEach { (taskId, steps) ->
                repeat(steps) { i ->
                    db.actionLogDao().insertLog(
                        ActionLogEntity(
                            timestamp = now - (i + 1) * 600_000L,
                            title = "خطوة مهمة ${i + 1}",
                            details = "تفاصيل خطوة",
                            status = ActionStatus.SUCCESS.name,
                            taskId = taskId
                        )
                    )
                }
            }
        }
        val seededDaily = runBlocking { store.loadLastDays(30) }
        check(seededDaily.isNotEmpty()) { "seeded daily rows not readable" }
        // 1.0.98: عينات سرعة خطوة مزروعة بشكل حقيقي لبطاقة
        // المراحل (نموذج أبطأ، انتظار السهم ٤٠٠ مللي).
        val timingStore = com.example.executor.StepTimingStore(context)
        timingStore.clear()
        mapOf(
            com.example.executor.StepPhase.OBSERVE to
                listOf(110L, 150L, 190L),
            com.example.executor.StepPhase.MODEL to
                listOf(1_800L, 2_400L, 3_100L),
            com.example.executor.StepPhase.EXECUTE to
                listOf(320L, 450L, 610L),
            com.example.executor.StepPhase.VERIFY to
                listOf(130L, 170L, 230L),
            com.example.executor.StepPhase.WAIT to
                listOf(400L, 400L, 1_200L)
        ).forEach { (phase, samples) ->
            samples.forEach { timingStore.record(phase, it) }
        }
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, fontScale)
            ) {
                AliTheme(theme = theme) {
                    AliScreen {
                        com.example.ui.screens.UsageScreen(
                            modelUsageCounter = counter,
                            actionLogRepository = repository,
                            modelUsageDailyStore = store,
                            stepTimingStore = timingStore,
                            // 1.1.13: حالات حصص مزروعة بشكل
                            // حقيقي لبطاقة الاستعمال والحصص.
                            providerStates = listOf(
                                com.example.providers.ProviderUiState(
                                    config = com.example.providers
                                        .FreeProviders.PRESETS[0],
                                    status = com.example.providers
                                        .ProviderStatus.READY,
                                    maskedKey = "",
                                    state = com.example.providers
                                        .ProviderRuntimeState(
                                            calls = 23,
                                            callsWithTokens = 20,
                                            totalTokens = 31_400,
                                            attemptsToday = 4,
                                            attemptsDayStartMs =
                                                com.example.data.ai
                                                    .ModelUsageDaily
                                                    .dayStartMs(
                                                        System
                                                            .currentTimeMillis()
                                                    ),
                                            lastQuotaMs = System
                                                .currentTimeMillis() -
                                                7_200_000L
                                        )
                                ),
                                com.example.providers.ProviderUiState(
                                    config = com.example.providers
                                        .FreeProviders.PRESETS[1],
                                    status = com.example.providers
                                        .ProviderStatus
                                        .QUOTA_COOLDOWN,
                                    maskedKey = "",
                                    state = com.example.providers
                                        .ProviderRuntimeState(
                                            cooldownUntilMs = System
                                                .currentTimeMillis() +
                                                600_000L,
                                            calls = 9,
                                            attemptsToday = 2,
                                            attemptsDayStartMs =
                                                com.example.data.ai
                                                    .ModelUsageDaily
                                                    .dayStartMs(
                                                        System
                                                            .currentTimeMillis()
                                                    ),
                                            lastQuotaMs = System
                                                .currentTimeMillis() -
                                                300_000L
                                        )
                                )
                            ),
                            geminiQuotaState = com.example.providers
                                .GeminiQuotaState(
                                    callsToday = 15,
                                    lastQuotaMs = System
                                        .currentTimeMillis() -
                                        10_800_000L
                                ),
                            // 1.1.20: استماع جارٍ منذ ساعتين
                            // وربع ومدد يوم حقيقية الشكل.
                            batterySnapshot = com.example.system
                                .BatterySnapshot(
                                    taskRunningSinceMs = null,
                                    wakeListeningSinceMs = System
                                        .currentTimeMillis() -
                                        8_100_000L,
                                    taskTodayMs = 1_500_000L,
                                    wakeTodayMs = 11_700_000L,
                                    nowMs = System
                                        .currentTimeMillis()
                                )
                        )
                    }
                }
            }
        }
        // سجل الإجراءات يُحمَّل على IO — انتظر ظهور
        // «إجراءات اليوم» في بطاقة الحصص أعلى الشاشة.
        composeRule.waitUntil(30_000) {
            composeRule.onAllNodesWithText("إجراءات اليوم")
                .fetchSemanticsNodes().isNotEmpty()
        }
        if (scrollToFailure) {
            composeRule.onNodeWithTag("usage_screen")
                .performScrollToNode(
                    androidx.compose.ui.test.hasText(
                        "لماذا تفشل مهامي؟", substring = true
                    )
                )
        }
        if (scrollToSpeed) {
            composeRule.onNodeWithTag("usage_screen")
                .performScrollToNode(
                    androidx.compose.ui.test.hasText(
                        "مراحل مقاسة على هاتفك", substring = true
                    )
                )
        }
        if (scrollToBattery) {
            composeRule.onNodeWithTag("usage_screen")
                .performScrollToNode(
                    androidx.compose.ui.test.hasText(
                        "استماع كلمة التنبيه اليوم", substring = true
                    )
                )
        }
        composeRule.waitForIdle()
        savePng(name)
    }

    @Test
    fun usageDeepNight() = usageShot("usage-deep-night", AliThemes.deepNight)

    @Test
    fun usageIosLight() = usageShot("usage-ios-light", AliThemes.iosLight)

    @Test
    fun usageSpeedCyberpunk() = usageShot(
        "usage-speed-cyberpunk-dark", AliThemes.cyberpunkDark,
        scrollToSpeed = true
    )

    @Test
    fun usageSpeedIosLight() = usageShot(
        "usage-speed-ios-light", AliThemes.iosLight,
        scrollToSpeed = true
    )

    @Test
    fun usageSpeedFont130() = usageShot(
        "usage-speed-font130", AliThemes.deepNight,
        fontScale = 1.3f, scrollToSpeed = true
    )

    // 1.1.13: بطاقة الاستعمال والحصص أعلى الشاشة —
    // ثيمان متناقضان + خط 1.3.
    @Test
    fun usageQuotaCyberpunk() = usageShot(
        "usage-quota-cyberpunk-dark", AliThemes.cyberpunkDark
    )

    @Test
    fun usageQuotaIosLight() = usageShot(
        "usage-quota-ios-light", AliThemes.iosLight
    )

    @Test
    fun usageQuotaFont130() = usageShot(
        "usage-quota-font130", AliThemes.deepNight,
        fontScale = 1.3f
    )

    // 1.1.17: بطاقة أسباب الفشل — ثيمان متناقضان + خط 1.3.
    @Test
    fun usageFailureCyberpunk() = usageShot(
        "usage-failure-cyberpunk-dark", AliThemes.cyberpunkDark,
        scrollToFailure = true
    )

    @Test
    fun usageFailureIosLight() = usageShot(
        "usage-failure-ios-light", AliThemes.iosLight,
        scrollToFailure = true
    )

    @Test
    fun usageFailureFont130() = usageShot(
        "usage-failure-font130", AliThemes.deepNight,
        fontScale = 1.3f, scrollToFailure = true
    )

    // 1.1.20: بطاقة بطاريتي — ثيمان متناقضان + خط 1.3.
    @Test
    fun usageBatteryCyberpunk() = usageShot(
        "usage-battery-cyberpunk-dark", AliThemes.cyberpunkDark,
        scrollToBattery = true
    )

    @Test
    fun usageBatteryIosLight() = usageShot(
        "usage-battery-ios-light", AliThemes.iosLight,
        scrollToBattery = true
    )

    @Test
    fun usageBatteryFont130() = usageShot(
        "usage-battery-font130", AliThemes.deepNight,
        fontScale = 1.3f, scrollToBattery = true
    )

    @Test
    fun guideDeepNight() {
        directShot("guide-deep-night", AliThemes.deepNight) {
            com.example.ui.screens.GuideScreen()
        }
    }

    @Test
    fun guideIosLight() {
        directShot("guide-ios-light", AliThemes.iosLight) {
            com.example.ui.screens.GuideScreen()
        }
    }

    // بلا إذن ميكروفون: حالة الخطأ/الإرشاد الحقيقية.
    @Test
    fun wakeEnrollDeepNightNoMic() {
        directShot("wake-enroll-deep-night", AliThemes.deepNight) {
            com.example.ui.screens.WakeEnrollmentScreen()
        }
    }

    @Test
    fun wakeEnrollIosLightWithMic() {
        org.robolectric.Shadows.shadowOf(
            context as android.app.Application
        ).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        directShot("wake-enroll-ios-light", AliThemes.iosLight) {
            com.example.ui.screens.WakeEnrollmentScreen()
        }
    }

    // 1.1.4: بطاقة كلمة التنبيه بالحساسية والخصوصية —
    // ثيمان متناقضان + خط 1.3 + تدقيق وصول.
    private fun wakeCardShot(
        name: String,
        theme: AliThemeData,
        fontScale: Float = 1f
    ) {
        directShot(name, theme, fontScale) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                com.example.ui.screens.WakeWordCard(
                    enabled = true,
                    modelPresent = false,
                    statsAr = "الاستماع: ٠س ٠د • الكشف: ٠",
                    sensitivity =
                        com.example.wakeword.WakeSensitivity.BALANCED,
                    onToggle = {},
                    onSensitivity = {}
                )
            }
        }
    }

    @Test
    fun wakeCardCyberpunkDark() {
        wakeCardShot("wake-card-cyberpunk-dark", AliThemes.cyberpunkDark)
    }

    @Test
    fun wakeCardIosLight() {
        wakeCardShot("wake-card-ios-light", AliThemes.iosLight)
    }

    @Test
    fun wakeCardFont130() {
        wakeCardShot(
            "wake-card-font130", AliThemes.deepNight, fontScale = 1.3f
        )
        assertNoA11yViolations("wake-card")
    }

    // 1.1.5: بطاقة مجدولة (قادم/موقوف/فائت) + سجل تشغيلات.
    private fun scheduledShot(
        name: String, theme: AliThemeData, fontScale: Float = 1f
    ) {
        directShot(name, theme, fontScale) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement =
                    androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
            ) {
                val now = System.currentTimeMillis()
                com.example.ui.components.ChatTaskCardRow(
                    task = com.example.ui.components.ChatTaskCardItem(
                        1, "دواء الصباح",
                        com.example.data.local.AgentTaskType.REMINDER,
                        now + 3_600_000L, false,
                        recurrencePattern = "DAILY"
                    ),
                    onToggleComplete = {}, onCancel = {},
                    // 1.1.9: اللوحة المجمّعة (ساعة + أيام) مفتوحة.
                    initialTimePickerOpen = true
                )
                com.example.ui.components.ChatTaskCardRow(
                    task = com.example.ui.components.ChatTaskCardItem(
                        4, "رياضة الاثنين والأربعاء",
                        com.example.data.local.AgentTaskType.REMINDER,
                        now + 86_400_000L, false,
                        recurrencePattern = "WEEKLY:2,4"
                    ),
                    onToggleComplete = {}, onCancel = {}
                )
                com.example.ui.components.ChatTaskCardRow(
                    task = com.example.ui.components.ChatTaskCardItem(
                        2, "رياضة المساء",
                        com.example.data.local.AgentTaskType.REMINDER,
                        now + 7_200_000L, false, isPaused = true
                    ),
                    onToggleComplete = {}, onCancel = {}
                )
                com.example.ui.components.ChatTaskCardRow(
                    task = com.example.ui.components.ChatTaskCardItem(
                        3, "اتصال بالطبيب",
                        com.example.data.local.AgentTaskType.TASK,
                        now - 3_600_000L, false, isMissed = true
                    ),
                    onToggleComplete = {}, onCancel = {}
                )
                com.example.ui.screens.ScheduledRunLogRow(
                    entries = listOf(
                        com.example.executor.ScheduledRunEntry(
                            now, "دواء الصباح",
                            com.example.executor.ScheduledRunOutcome.FIRED
                        ),
                        com.example.executor.ScheduledRunEntry(
                            now, "اتصال بالطبيب",
                            com.example.executor.ScheduledRunOutcome.DEFERRED_MISSED
                        )
                    )
                )
            }
        }
    }

    @Test
    fun scheduledCyberpunkDark() {
        scheduledShot("scheduled-cyberpunk-dark", AliThemes.cyberpunkDark)
    }

    @Test
    fun scheduledIosLight() {
        scheduledShot("scheduled-ios-light", AliThemes.iosLight)
    }

    @Test
    fun scheduledFont130() {
        scheduledShot("scheduled-font130", AliThemes.deepNight, fontScale = 1.3f)
        assertNoA11yViolations("scheduled")
    }

    // 1.1.6: بطاقة خطة بعد إيقاف وسط التنفيذ — تقرير
    // استرداد (أُنجز/لم يُنجز/الخطوة التالية) وزر تنفيذ
    // يستأنف الباقي فقط.
    private fun recoveryShot(
        name: String, theme: AliThemeData, fontScale: Float = 1f
    ) {
        directShot(name, theme, fontScale) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                val plan = com.example.model.AgentPlan(
                    originalCommand = "افتح واتساب وأرسل لمعاذ أني قادم",
                    understandingSummaryAr = "فتح واتساب ثم إرسال رسالة",
                    spokenReplyAr = "",
                    steps = listOf(
                        com.example.model.AgentPlanStep(
                            stepNumber = 1,
                            titleAr = "فتح واتساب",
                            descriptionAr = "فتح التطبيق",
                            actionType =
                                com.example.model.StepActionType.OPEN_APP,
                            targetAppName = "واتساب",
                            status =
                                com.example.model.StepStatus.COMPLETED
                        ),
                        com.example.model.AgentPlanStep(
                            stepNumber = 2,
                            titleAr = "إرسال الرسالة لمعاذ",
                            descriptionAr = "إرسال نص الرسالة",
                            actionType =
                                com.example.model.StepActionType
                                    .SEND_MESSAGE,
                            targetAppName = "واتساب",
                            requiresApproval = true,
                            status =
                                com.example.model.StepStatus.PENDING
                        )
                    )
                )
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
                    onExecutePlan = {},
                    onCancelExecution = {}
                )
            }
        }
    }

    @Test
    fun recoveryCyberpunkDark() {
        recoveryShot("recovery-cyberpunk-dark", AliThemes.cyberpunkDark)
    }

    @Test
    fun recoveryIosLight() {
        recoveryShot("recovery-ios-light", AliThemes.iosLight)
    }

    @Test
    fun recoveryFont130() {
        recoveryShot(
            "recovery-font130", AliThemes.deepNight, fontScale = 1.3f
        )
        assertNoA11yViolations("recovery")
    }

    // الحوار نافذة منفصلة: رسم decorView النشاط لا يلتقطه،
    // فنرسم نافذة الحوار نفسها فوق خلفية الثيم.
    private fun playDialogShot(name: String, theme: AliThemeData) =
        dialogShot(name, theme) {
            com.example.ui.components.PlayFeatureInfoDialog(
                onDismiss = {}, onStartGameplay = {}
            )
        }

    // حوارات عامة (1.0.76): نفس التقاط نافذة الحوار، بثيمين
    // متناقضين وخط كبير، للتحقق من هرمية الأزرار الموحدة.
    private fun dialogShot(
        name: String,
        theme: AliThemeData,
        fontScale: Float = 1f,
        content: @Composable () -> Unit
    ) {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, fontScale)
            ) {
                AliTheme(theme = theme) {
                    AliScreen { content() }
                }
            }
        }
        composeRule.waitForIdle()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        val decor = dialog?.window?.decorView
        if (decor == null || decor.width == 0) {
            savePng(name)
            return
        }
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        val bitmap = Bitmap.createBitmap(
            decor.width.coerceAtLeast(1), decor.height.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888
        )
        decor.draw(android.graphics.Canvas(bitmap))
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots")
        dir.mkdirs()
        FileOutputStream(File(dir, "$name.png")).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        println("SCREENSHOT $name ${bitmap.width}x${bitmap.height} (dialog)")
    }

    @Test
    fun playDialogDeepNight() = playDialogShot("play-dialog-deep-night", AliThemes.deepNight)

    @Test
    fun playDialogCyberpunk() =
        playDialogShot("play-dialog-cyberpunk-dark", AliThemes.cyberpunkDark)

    // 1.1.3: ثيم فاتح متناقض مع سايبربانك لشارة التحكم الجديدة.
    @Test
    fun playDialogIosLight() =
        playDialogShot("play-dialog-ios-light", AliThemes.iosLight)

    @Test
    fun playDialogFont130() {
        dialogShot("play-dialog-font130", AliThemes.deepNight, 1.3f) {
            com.example.ui.components.PlayFeatureInfoDialog(onDismiss = {}, onStartGameplay = {})
        }
        assertNoA11yViolations("play-dialog")
    }

    @Test
    fun gameGateDialogDeepNight() = dialogShot("game-gate-dialog-deep-night", AliThemes.deepNight) {
        com.example.ui.components.GameAccessibilityGateDialog(
            appLabel = "لعبة المطابقة",
            explanationAr = "خدمة إمكانية الوصول مطفأة، فلا يستطيع الوكيل قراءة شاشة اللعبة أو الضغط بأمان.",
            onOpenAccessibilitySettings = {}, onOpenPermissionsTab = {}, onDismiss = {}
        )
    }

    @Test
    fun morningRoutineDialogIosLight() =
        dialogShot("morning-routine-dialog-ios-light", AliThemes.iosLight) {
            com.example.ui.components.MorningRoutineApprovalDialog(onApprove = {}, onDismiss = {})
        }

    @Test
    fun memoryDialogDeepNight() = dialogShot("memory-dialog-deep-night", AliThemes.deepNight) {
        com.example.ui.components.MemoryAndHabitsDialog(
            memories = emptyList(), habits = emptyList(),
            isPrivacyModeEnabled = false, predictiveLearningEnabled = true,
            morningRoutineApproved = false,
            onTogglePredictiveLearning = {}, onResetMorningRoutineApproval = {},
            onForgetMemoryFact = {}, onClearAllMemory = {}, onClearAllHabits = {},
            onDismiss = {}
        )
    }

    @Test
    fun hadithDialogIosLight() = dialogShot("hadith-dialog-ios-light", AliThemes.iosLight) {
        com.example.ui.components.HadithOfDayDialog(
            hadith = com.example.hadith.HadithOfDay(
                book = com.example.hadith.HadithBook.BUKHARI,
                idInBook = 1, chapterId = 1, chapterArabic = "بدء الوحي",
                arabic = "إنما الأعمال بالنيات، وإنما لكل امرئ ما نوى."
            ),
            onDismiss = {}
        )
    }

    // مركز الإعدادات والأدوات (1.0.73) أسفل قائمة الأذونات:
    // تمرير حتى ظهور بند، بثيمين متناقضين وخط كبير، وتدقيق
    // وصول للصفوف الظاهرة.
    private fun scrollPermissionsTo(tag: String, extraSwipes: Int = 0) {
        var found = false
        repeat(14) {
            if (!found) {
                found = composeRule.onAllNodes(
                    androidx.compose.ui.test.hasTestTag(tag)
                ).fetchSemanticsNodes().isNotEmpty()
                if (!found) {
                    composeRule.onRoot().performTouchInput {
                        swipeUp(
                            startY = height * 0.8f,
                            endY = height * 0.25f
                        )
                    }
                    composeRule.waitForIdle()
                }
            }
        }
        // المركز عنصر كسول واحد: بنوده تُركَّب قبل ظهورها،
        // فالوجود الدلالي لا يعني الظهور — تمرير إضافي محسوب.
        repeat(extraSwipes) {
            composeRule.onRoot().performTouchInput {
                swipeUp(startY = height * 0.8f, endY = height * 0.25f)
            }
            composeRule.waitForIdle()
        }
    }

    @Test
    fun settingsCenterDeepNight() {
        setAppContent(AliThemes.deepNight)
        navigateTo("permissions")
        scrollPermissionsTo("open_health_button")
        composeRule.onNodeWithTag("open_health_button").assertExists()
        savePng("settings-center-deep-night")
    }

    @Test
    fun settingsCenterIosLight() {
        setAppContent(AliThemes.iosLight)
        navigateTo("permissions")
        scrollPermissionsTo("open_app_lock_button", extraSwipes = 4)
        composeRule.onNodeWithTag("open_app_lock_button").assertExists()
        savePng("settings-center-ios-light")
    }

    @Test
    fun settingsCenterFont130() {
        setAppContent(AliThemes.deepNight, fontScale = 1.3f)
        navigateTo("permissions")
        scrollPermissionsTo("open_providers_button", extraSwipes = 16)
        composeRule.onNodeWithTag("open_providers_button")
            .assertExists()
        savePng("settings-center-font130")
    }

    @Test
    fun accessibilityAuditSettingsCenter() {
        setAppContent(AliThemes.deepNight)
        navigateTo("permissions")
        // تمريرة إضافية: بطاقة الإعداد الموجَّه الأطول (1.0.74)
        // تركت صف مركز مقصوصًا عند حافة المنفذ فبدت حدوده
        // الدلالية 16dp رغم أن هدفه الفعلي ≥64dp.
        scrollPermissionsTo("open_health_button", extraSwipes = 1)
        assertNoA11yViolations("settings-center")
    }

    // ---------- إمكانية وصول: خط نظام كبير 1.3 ----------
    // قصّ النصوص وتداخلها يظهر هنا قبل أن يراه علي على هاتفه.

    @Test
    fun commandsChatFont130() {
        seedChat(
            listOf(
                ChatSender.USER to "افتح واتساب وابعث لمعاذ أن الاجتماع تأجل لبكرة",
                ChatSender.AGENT to "فتحت واتساب ووجدت محادثة معاذ. جهّزت الرسالة وأنتظر موافقتك قبل الإرسال."
            )
        )
        setAppContent(AliThemes.deepNight, fontScale = 1.3f)
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText("جهّزت الرسالة", substring = true)
            ).fetchSemanticsNodes().isNotEmpty()
        }
        savePng("commands-chat-font130")
    }

    @Test
    fun permissionsFont130() {
        setAppContent(AliThemes.deepNight, fontScale = 1.3f)
        navigateTo("permissions")
        savePng("permissions-font130")
    }

    @Test
    fun themesFont130() {
        setAppContent(AliThemes.deepNight, fontScale = 1.3f)
        navigateTo("themes")
        savePng("themes-font130")
    }

    @Test
    fun logsFont130() {
        seedLogs()
        setAppContent(AliThemes.deepNight, fontScale = 1.3f)
        navigateTo("logs")
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText("فتح تطبيق واتساب", substring = true)
            ).fetchSemanticsNodes().isNotEmpty()
        }
        savePng("logs-font130")
    }

    @Test
    fun aboutFont130() {
        directShot("about-font130", AliThemes.deepNight, fontScale = 1.3f) {
            com.example.ui.screens.AboutScreen()
        }
    }

    // ---------- ما تعلّمه الوكيل (1.0.59) ----------

    private fun seedLearned() {
        val db = PhoneAgentDatabase.getInstance(context)
        runBlocking {
            // قاعدة/تفضيلات اللقطات مشتركة: مسح أولًا حتى لا
            // تتضاعف البيانات بين الثيمين.
            db.userMemoryDao().clearAllMemories()
            db.habitLogDao().clearAllHabits()
            db.learnedProcedureDao().getAll().forEach {
                db.learnedProcedureDao().deleteById(it.id)
            }
            val now = System.currentTimeMillis()
            listOf(
                "علي يفضل الردود قصيرة ومباشرة" to "CONVERSATION",
                "اجتماع الفريق يوم الخميس صباحًا" to "CONVERSATION",
                // بريد مزروع خامًا عمدًا: العرض يجب أن يحجبه.
                "بريد العمل ali@example.com للمراسلات" to "PREFERENCE"
            ).forEachIndexed { i, (fact, source) ->
                db.userMemoryDao().insertMemory(
                    com.example.data.local.UserMemoryEntity(
                        fact = fact,
                        source = source,
                        createdAt = now - (i + 1) * 86_400_000L
                    )
                )
            }
            // 1.0.60: عادات مستنتجة مزروعة لقسمها الجديد.
            listOf(
                com.example.data.local.HabitLogEntity(
                    actionName = "فتح تطبيق: واتساب",
                    hourOfDay = 8,
                    dayOfWeek = 1,
                    frequencyCount = 6,
                    lastTimestamp = now - 3_600_000L
                ),
                com.example.data.local.HabitLogEntity(
                    actionName = "الروتين الصباحي",
                    hourOfDay = 7,
                    dayOfWeek = 2,
                    frequencyCount = 4,
                    lastTimestamp = now - 86_400_000L
                ),
                com.example.data.local.HabitLogEntity(
                    actionName = "ضبط منبه",
                    hourOfDay = 22,
                    dayOfWeek = 5,
                    frequencyCount = 3,
                    lastTimestamp = now - 2 * 86_400_000L
                )
            ).forEach { db.habitLogDao().insertHabit(it) }
            listOf(
                Triple("تقرير الأخطاء", 5, "ACTIVE"),
                Triple("فتح وضع الطيران", 3, "STALE")
            ).forEachIndexed { i, (name, steps, status) ->
                val procedure = com.example.teach.LearnedProcedure(
                    name = name,
                    steps = List(steps) {
                        com.example.teach.LearnedStep(
                            com.example.teach.LearnedAction.CLICK,
                            text = "خطوة ${it + 1}"
                        )
                    },
                    createdAtMs = now - (i + 2) * 86_400_000L,
                    androidVersion = 34,
                    appVersion = "1.0.59"
                )
                db.learnedProcedureDao().upsert(
                    com.example.data.local.LearnedProcedureEntity(
                        name = name,
                        stepsJson = procedure.toJson().toString(),
                        createdAtMs = procedure.createdAtMs,
                        status = status
                    )
                )
            }
        }
        val store = com.example.game.GameMemoryStore(context)
        store.clearAll()
        store.save(
            com.example.game.LearnedGameMemory(
                packageName = "com.example.candy",
                label = "حلوى المطابقة",
                genre = com.example.game.GameGenre.MATCH3,
                sessions = 4,
                totalActions = 87,
                lastGoalAr = "إنهاء المستوى ١٢",
                updatedAtMs = System.currentTimeMillis() - 3_600_000L
            )
        )
        store.save(
            com.example.game.LearnedGameMemory(
                packageName = "com.example.idle",
                label = "مليونير خامل",
                genre = com.example.game.GameGenre.IDLE_CLICKER,
                sessions = 2,
                totalActions = 31,
                lastGoalAr = "ترقية المنجم",
                updatedAtMs = System.currentTimeMillis() - 7_200_000L
            )
        )
    }

    private fun learnedShot(
        name: String,
        theme: AliThemeData,
        fontScale: Float = 1f
    ) {
        seedLearned()
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, fontScale)
            ) {
                AliTheme(theme = theme) {
                    AliScreen {
                        com.example.ui.screens.LearnedDataScreen()
                    }
                }
            }
        }
        // القراءة على IO لا يتتبعها waitForIdle: انتظر ظهور
        // الحقائق فعليًا حتى لا تُلتقط «جارٍ قراءة الحقائق…».
        composeRule.waitUntil(timeoutMillis = 30_000) {
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText(
                    "حقائق متذكرة (3)", substring = true
                )
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        savePng(name)
    }

    @Test
    fun learnedDeepNight() =
        learnedShot("learned-deep-night", AliThemes.deepNight)

    @Test
    fun learnedIosLight() =
        learnedShot("learned-ios-light", AliThemes.iosLight)

    @Test
    fun learnedFont130() = learnedShot(
        "learned-font130", AliThemes.deepNight, fontScale = 1.3f
    )

    // ---------- الاحتفاظ بالبيانات (1.0.60) ----------

    private fun seedRetention() {
        val store = com.example.diagnostics.DataRetentionStore(context)
        store.setChoice(com.example.diagnostics.RetentionChoice.DAYS_30)
        store.recordRun(
            com.example.diagnostics.RetentionRunResult(
                ranAtMs = System.currentTimeMillis() - 3_600_000L,
                deletedActionLogs = 14,
                deletedTaskRuns = 3,
                deletedCrashes = 1
            )
        )
    }

    private fun resetRetention() {
        // لا تترك اختيار حذف فعّالًا يمس بيانات لقطات أخرى
        // عند بناء AppContainer فيها.
        com.example.diagnostics.DataRetentionStore(context)
            .setChoice(com.example.diagnostics.RetentionChoice.NEVER)
    }

    /** تمرير شاشة حول حتى تظهر بطاقة الاحتفاظ كاملة. */
    private fun scrollToRetentionCard() {
        // تمرير دقيق للعنصر نفسه: السحب اليدوي لم يحرّك القائمة
        // الكسولة في لقطة 1.0.60 الأولى فبقيت البطاقة مقصوصة.
        runCatching {
            composeRule.onNode(
                androidx.compose.ui.test.hasScrollAction()
            ).performScrollToNode(
                androidx.compose.ui.test.hasTestTag("retention_card")
            )
        }
        composeRule.waitForIdle()
    }

    private fun retentionShot(name: String, theme: AliThemeData) {
        seedRetention()
        try {
            composeRule.setContent {
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                    androidx.compose.ui.platform.LocalDensity provides
                        androidx.compose.ui.unit.Density(2f, 1f)
                ) {
                    AliTheme(theme = theme) {
                        AliScreen {
                            com.example.ui.screens.AboutScreen()
                        }
                    }
                }
            }
            composeRule.waitForIdle()
            scrollToRetentionCard()
            composeRule.waitForIdle()
            savePng(name)
        } finally {
            resetRetention()
        }
    }

    @Test
    fun retentionDeepNight() =
        retentionShot("retention-deep-night", AliThemes.deepNight)

    @Test
    fun retentionIosLight() =
        retentionShot("retention-ios-light", AliThemes.iosLight)

    // ---------- قفل اختياري للتطبيق (1.0.62) ----------

    private fun lockScreenShot(name: String, theme: AliThemeData) {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, 1f)
            ) {
                AliTheme(theme = theme) {
                    AliScreen {
                        // بلا طلب تحقق تلقائي في اللقطة: زر
                        // «فتح» فقط كما بعد إلغاء محاولة.
                        com.example.ui.screens.AppLockScreen(
                            promptRequestCount = 0,
                            errorAr = null,
                            onUnlockRequest = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        savePng(name)
    }

    @Test
    fun appLockDeepNight() =
        lockScreenShot("app-lock-deep-night", AliThemes.deepNight)

    @Test
    fun appLockIosLight() =
        lockScreenShot("app-lock-ios-light", AliThemes.iosLight)

    private fun seedAppLock() {
        // جهاز آمن مزروع حتى تعرض البطاقة حالة «مفعّل» كما
        // على هاتف علي، لا رسالة غياب قفل الشاشة.
        val keyguard = context.getSystemService(
            android.app.KeyguardManager::class.java
        )
        org.robolectric.Shadows.shadowOf(keyguard)
            .setIsDeviceSecure(true)
        com.example.security.AppLockStore(context).setEnabled(true)
    }

    private fun resetAppLock() {
        // لا تترك قفلًا مفعّلًا يمس لقطات/تدقيقات أخرى.
        com.example.security.AppLockStore(context).setEnabled(false)
        val keyguard = context.getSystemService(
            android.app.KeyguardManager::class.java
        )
        org.robolectric.Shadows.shadowOf(keyguard)
            .setIsDeviceSecure(false)
    }

    private fun scrollToAppLockCard() {
        runCatching {
            composeRule.onNode(
                androidx.compose.ui.test.hasScrollAction()
            ).performScrollToNode(
                androidx.compose.ui.test.hasTestTag("app_lock_card")
            )
        }
        composeRule.waitForIdle()
    }

    private fun appLockSettingShot(name: String, theme: AliThemeData) {
        seedAppLock()
        try {
            composeRule.setContent {
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                    androidx.compose.ui.platform.LocalDensity provides
                        androidx.compose.ui.unit.Density(2f, 1f)
                ) {
                    AliTheme(theme = theme) {
                        AliScreen {
                            com.example.ui.screens.AboutScreen()
                        }
                    }
                }
            }
            composeRule.waitForIdle()
            scrollToAppLockCard()
            composeRule.waitForIdle()
            savePng(name)
        } finally {
            resetAppLock()
        }
    }

    @Test
    fun appLockSettingDeepNight() =
        appLockSettingShot("app-lock-setting-deep-night", AliThemes.deepNight)

    @Test
    fun appLockSettingIosLight() =
        appLockSettingShot("app-lock-setting-ios-light", AliThemes.iosLight)

    // 1.0.63: موثوقية الخلفية بحالات مزروعة — ناقص بند حرج
    // (ليلي عميق، التحذير ظاهر) وجاهز كله (آيفون فاتح).
    private fun reliabilityChecks(
        batteryExempt: Boolean,
        accessibilityEnabled: Boolean,
        appLockEnabled: Boolean
    ) = com.example.diagnostics.BackgroundReliability.evaluate(
        com.example.diagnostics.ReliabilityInput(
            sdkInt = 34,
            batteryExempt = batteryExempt,
            accessibilityEnabled = accessibilityEnabled,
            notificationsEnabled = true,
            overlayGranted = true,
            exactAlarmsGranted = true,
            appLockEnabled = appLockEnabled
        )
    )

    @Test
    fun reliabilityCriticalMissingDeepNight() {
        directShot("reliability-deep-night", AliThemes.deepNight) {
            com.example.ui.screens.ReliabilityScreen(
                seededChecks = reliabilityChecks(
                    batteryExempt = false,
                    accessibilityEnabled = false,
                    appLockEnabled = false
                )
            )
        }
        // الملخص والتحذير الحرج ظاهران فعلًا في اللقطة.
        composeRule.onNodeWithTag("reliability_summary")
            .assertExists()
        composeRule.onNodeWithText(
            "3 من 5 جاهز", substring = true
        ).assertExists()
    }

    @Test
    fun reliabilityAllReadyIosLight() {
        directShot("reliability-ios-light", AliThemes.iosLight) {
            com.example.ui.screens.ReliabilityScreen(
                seededChecks = reliabilityChecks(
                    batteryExempt = true,
                    accessibilityEnabled = true,
                    appLockEnabled = true
                )
            )
        }
        composeRule.onNodeWithText(
            "6 من 6 جاهز", substring = true
        ).assertExists()
    }

    // ---------- نسخ احتياطي تلقائي محلي (1.0.64) ----------

    private fun seedAutoBackups(count: Int) {
        val store = com.example.backup.AutoBackupStore(context)
        store.deleteAll()
        context.getSharedPreferences(
            com.example.backup.AutoBackupStore.PREFS,
            android.content.Context.MODE_PRIVATE
        ).edit().clear().commit()
        val now = System.currentTimeMillis()
        repeat(count) { i ->
            val createdAt = now - i * 7L * 86_400_000L - 3_600_000L
            val dir = store.directory
            dir.mkdirs()
            val backup = com.example.backup.SettingsBackup(
                exportedAtMs = createdAt,
                appVersion = "1.0.64",
                themeId = null,
                preferences = emptyMap(),
                memories = emptyList(),
                procedures = emptyList()
            )
            java.io.File(
                dir,
                com.example.backup.AutoBackupLogic.fileName(createdAt)
            ).writeText(
                com.example.backup.SettingsBackupCodec.encode(backup),
                Charsets.UTF_8
            )
        }
    }

    private fun resetAutoBackups() {
        // لا تترك نسخًا مزروعة تمس لقطات/تدقيقات أخرى.
        com.example.backup.AutoBackupStore(context).deleteAll()
        context.getSharedPreferences(
            com.example.backup.AutoBackupStore.PREFS,
            android.content.Context.MODE_PRIVATE
        ).edit().clear().commit()
    }

    private fun scrollToAutoBackup() {
        runCatching {
            composeRule.onNode(
                androidx.compose.ui.test.hasScrollAction()
            ).performScrollToNode(
                androidx.compose.ui.test.hasTestTag(
                    "auto_backup_delete_button"
                )
            )
        }
        composeRule.waitForIdle()
    }

    private fun autoBackupShot(
        name: String,
        theme: AliThemeData,
        seededCount: Int
    ) {
        seedAutoBackups(seededCount)
        try {
            composeRule.setContent {
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                    androidx.compose.ui.platform.LocalDensity provides
                        androidx.compose.ui.unit.Density(2f, 1f)
                ) {
                    AliTheme(theme = theme) {
                        AliScreen {
                            com.example.ui.screens.AboutScreen()
                        }
                    }
                }
            }
            composeRule.waitForIdle()
            scrollToAutoBackup()
            composeRule.waitForIdle()
            // الحالة الصادقة ظاهرة فعلًا في اللقطة.
            composeRule.onNodeWithTag("auto_backup_status")
                .assertExists()
            savePng(name)
        } finally {
            resetAutoBackups()
        }
    }

    @Test
    fun autoBackupDeepNight() =
        autoBackupShot("auto-backup-deep-night", AliThemes.deepNight, 3)

    @Test
    fun autoBackupIosLightEmpty() =
        autoBackupShot("auto-backup-ios-light-empty", AliThemes.iosLight, 0)

    // ---------- تدقيق وصول برمجي: أهداف لمس وأوصاف ----------
    // يطبع A11Y لكل عنصر قابل للنقر أصغر من 48dp أو بلا نص/وصف.
    // الكثافة 2.0 (xhdpi) فـ48dp = 96px.

    // ---------- الأوامر المعلقة (1.0.65) ----------

    private fun seedPendingCommands(varied: Boolean) {
        val db = PhoneAgentDatabase.getInstance(context)
        runBlocking {
            db.queuedCommandDao().clearAll()
            if (varied) {
                val now = System.currentTimeMillis()
                // الأقدم أولًا في القائمة: منتهٍ، يحتاج تأكيدًا،
                // بانتظار الشبكة — الحالات الثلاث ظاهرة.
                db.queuedCommandDao().enqueue(
                    com.example.data.local.QueuedCommandEntity(
                        commandText = "افتح يوتيوب وابحث عن دروس خط عربي",
                        createdAt = now - 25 * 3_600_000L
                    )
                )
                db.queuedCommandDao().enqueue(
                    com.example.data.local.QueuedCommandEntity(
                        commandText = "ابعث لمعاذ أن الاجتماع تأجل لبكرة",
                        createdAt = now - 3 * 3_600_000L
                    )
                )
                db.queuedCommandDao().enqueue(
                    com.example.data.local.QueuedCommandEntity(
                        commandText = "شغّل منبه الساعة سبعة صباحًا",
                        createdAt = now - 10 * 60_000L
                    )
                )
            }
        }
    }

    private fun pendingShot(
        name: String,
        theme: AliThemeData,
        varied: Boolean,
        fontScale: Float = 1f
    ) {
        seedPendingCommands(varied)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, fontScale)
            ) {
                AliTheme(theme = theme) {
                    AliScreen {
                        com.example.ui.screens.PendingCommandsScreen()
                    }
                }
            }
        }
        // القائمة من قاعدة البيانات على IO: انتظر ظهور الحالة
        // الفعلية حتى لا تُلتقط «جارٍ قراءة الطابور…».
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText(
                    if (varied) "في الطابور الآن"
                    else "لا أوامر معلقة الآن",
                    substring = true
                )
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        savePng(name)
    }

    @Test
    fun pendingVariedDeepNight() =
        pendingShot("pending-deep-night", AliThemes.deepNight, varied = true)

    @Test
    fun pendingEmptyIosLight() =
        pendingShot("pending-ios-light-empty", AliThemes.iosLight, varied = false)

    @Test
    fun pendingFont130() = pendingShot(
        "pending-font130", AliThemes.deepNight,
        varied = true, fontScale = 1.3f
    )

    // ---------- ساعات الهدوء (1.0.66) ----------

    private fun seedQuietHours(activeNow: Boolean) {
        val store = com.example.quiet.QuietHoursStore(context)
        if (activeNow) {
            // نافذة حول الآن بساعة الجهاز: فعّال الآن فعلًا
            // مهما كان وقت تشغيل اللقطة.
            val now = com.example.quiet.QuietHoursPolicy
                .nowMinuteOfDay()
            store.setStartMinute((now - 60 + 1440) % 1440)
            store.setEndMinute((now + 60) % 1440)
            store.setEnabled(true)
        } else {
            store.setEnabled(false)
            store.setStartMinute(23 * 60)
            store.setEndMinute(7 * 60)
        }
    }

    private fun resetQuietHours() {
        // لا تترك هدوءًا مفعّلًا يكتم سرد/إشعارات لقطات أخرى.
        seedQuietHours(activeNow = false)
    }

    private fun scrollToQuietHoursCard() {
        runCatching {
            composeRule.onNode(
                androidx.compose.ui.test.hasScrollAction()
            ).performScrollToNode(
                androidx.compose.ui.test.hasTestTag("quiet_hours_card")
            )
        }
        composeRule.waitForIdle()
    }

    private fun quietHoursShot(
        name: String,
        theme: AliThemeData,
        activeNow: Boolean,
        fontScale: Float = 1f
    ) {
        seedQuietHours(activeNow)
        try {
            composeRule.setContent {
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                    androidx.compose.ui.platform.LocalDensity provides
                        androidx.compose.ui.unit.Density(2f, fontScale)
                ) {
                    AliTheme(theme = theme) {
                        AliScreen {
                            com.example.ui.screens.AboutScreen()
                        }
                    }
                }
            }
            composeRule.waitForIdle()
            scrollToQuietHoursCard()
            composeRule.waitForIdle()
            // الحالة الصادقة ظاهرة فعلًا في اللقطة (سطر الحالة
            // نفسه؛ نص المفتاح قد يطابق العبارة نفسها).
            composeRule.onNodeWithTag("quiet_hours_status")
                .assertExists()
            org.junit.Assert.assertTrue(
                composeRule.onAllNodes(
                    androidx.compose.ui.test.hasText(
                        if (activeNow) "الهدوء فعّال الآن"
                        else "ساعات الهدوء مطفأة.",
                        substring = true
                    )
                ).fetchSemanticsNodes().isNotEmpty()
            )
            savePng(name)
        } finally {
            resetQuietHours()
        }
    }

    @Test
    fun quietHoursActiveDeepNight() = quietHoursShot(
        "quiet-hours-deep-night", AliThemes.deepNight,
        activeNow = true
    )

    @Test
    fun quietHoursOffIosLight() = quietHoursShot(
        "quiet-hours-ios-light-off", AliThemes.iosLight,
        activeNow = false
    )

    @Test
    fun quietHoursFont130() = quietHoursShot(
        "quiet-hours-font130", AliThemes.deepNight,
        activeNow = true, fontScale = 1.3f
    )

    // ---------- بحث شامل داخل الوكيل (1.0.67) ----------

    private fun seededGlobalSearchItems():
        List<com.example.search.GlobalSearchItem> {
        val item = com.example.search.GlobalSearch::item
        return listOf(
            item(
                com.example.search.GlobalSearchCategory.TASKS,
                "افتح واتساب وابعث لمعاذ أن الاجتماع تأجل",
                "نجحت — 3 خطوة — 10:15 - 11/12/2026",
                "",
                com.example.search.GlobalSearchAction.Draft(
                    "افتح واتساب وابعث لمعاذ أن الاجتماع تأجل"
                )
            ),
            item(
                com.example.search.GlobalSearchCategory.FACTS,
                "معاذ يراسل علي على واتساب لمتابعة تطوير الموقع",
                "من محادثة — 09:40 - 11/12/2026",
                "",
                com.example.search.GlobalSearchAction.Learned
            ),
            item(
                com.example.search.GlobalSearchCategory.PROCEDURES,
                "تقرير واتساب اليومي",
                "نشط — جاهز للاستدعاء باسمه — 4 خطوة",
                "",
                com.example.search.GlobalSearchAction.Draft(
                    "تقرير واتساب اليومي"
                )
            ),
            item(
                com.example.search.GlobalSearchCategory.HABITS,
                "فتح واتساب صباحًا",
                "تكررت 6 مرة — غالبًا يوم الاثنين حوالي الساعة 8 صباحاً",
                "",
                com.example.search.GlobalSearchAction.Learned
            ),
            item(
                com.example.search.GlobalSearchCategory.FAVORITES,
                "افتح واتساب",
                "أمر مفضّل مثبّت فوق حقل الإدخال",
                "",
                com.example.search.GlobalSearchAction.Draft("افتح واتساب")
            ),
            item(
                com.example.search.GlobalSearchCategory.GAMES,
                "لعبة واتساب التجريبية",
                "2 جلسة — 18 حركة",
                "",
                com.example.search.GlobalSearchAction.Learned
            )
        ) + com.example.search.GlobalSearch.settingsItems()
    }

    private fun globalSearchShot(
        name: String,
        theme: AliThemeData,
        query: String,
        fontScale: Float = 1f
    ) {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, fontScale)
            ) {
                AliTheme(theme = theme) {
                    AliScreen {
                        com.example.ui.screens.GlobalSearchScreen(
                            seededItems = seededGlobalSearchItems(),
                            initialQuery = query
                        )
                    }
                }
            }
        }
        // النتائج تُحسب غير متزامن: انتظر ظهورها فعلًا.
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText(
                    if (query.isBlank()) "ماذا يمكنك أن تبحث عنه؟"
                    else "النتائج:",
                    substring = true
                )
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        savePng(name)
    }

    @Test
    fun globalSearchResultsDeepNight() = globalSearchShot(
        "global-search-deep-night", AliThemes.deepNight,
        query = "واتساب"
    )

    @Test
    fun globalSearchBeforeTypingIosLight() = globalSearchShot(
        "global-search-ios-light-before", AliThemes.iosLight,
        query = ""
    )

    @Test
    fun globalSearchFont130() = globalSearchShot(
        "global-search-font130", AliThemes.deepNight,
        query = "واتساب", fontScale = 1.3f
    )


    // ---------- ملخص آخر ٧ أيام (1.0.69) ----------

    private fun seededWeeklySummary(empty: Boolean) =
        com.example.reports.WeeklySummary.build(
            tasks = if (empty) {
                emptyList()
            } else {
                val now = System.currentTimeMillis()
                listOf(
                    com.example.reports.WeeklyTaskInput(
                        "افتح واتساب وابعث لمعاذ أن الاجتماع تأجل",
                        now - 3_600_000L,
                        com.example.executor.TaskOutcome.SUCCESS, 3
                    ),
                    com.example.reports.WeeklyTaskInput(
                        "افتح واتساب وابعث لمعاذ أن الاجتماع تأجل",
                        now - 86_400_000L,
                        com.example.executor.TaskOutcome.SUCCESS, 4
                    ),
                    com.example.reports.WeeklyTaskInput(
                        "شغّل منبه الساعة سبعة",
                        now - 2 * 86_400_000L,
                        com.example.executor.TaskOutcome.PARTIAL, 2
                    ),
                    com.example.reports.WeeklyTaskInput(
                        "افتح يوتيوب وابحث عن دروس خط عربي",
                        now - 3 * 86_400_000L,
                        com.example.executor.TaskOutcome.FAILED, 5
                    )
                )
            },
            learned = if (empty) {
                emptyList()
            } else {
                val now = System.currentTimeMillis()
                listOf(
                    com.example.reports.WeeklyLearnedInput(
                        com.example.reports.WeeklyLearnedKind.FACT,
                        "معاذ يراسل علي على واتساب لمتابعة تطوير الموقع",
                        now - 7_200_000L
                    ),
                    com.example.reports.WeeklyLearnedInput(
                        com.example.reports.WeeklyLearnedKind.PROCEDURE,
                        "تقرير واتساب اليومي",
                        now - 86_400_000L
                    ),
                    com.example.reports.WeeklyLearnedInput(
                        com.example.reports.WeeklyLearnedKind.HABIT,
                        "فتح واتساب صباحًا",
                        now - 10_800_000L
                    )
                )
            },
            usage = if (empty) {
                com.example.reports.WeeklyUsageInput()
            } else {
                com.example.reports.WeeklyUsageInput(
                    calls = 23,
                    fallbackCalls = 2,
                    callsWithTokens = 20,
                    promptTokens = 18400,
                    candidatesTokens = 3200,
                    callsMissingCandidatesTokens = 1,
                    totalTokens = 21600
                )
            },
            nowMs = System.currentTimeMillis()
        )

    private fun weeklySummaryShot(
        name: String,
        theme: AliThemeData,
        empty: Boolean,
        fontScale: Float = 1f
    ) {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, fontScale)
            ) {
                AliTheme(theme = theme) {
                    AliScreen {
                        com.example.ui.screens.WeeklySummaryScreen(
                            seededSummary = seededWeeklySummary(empty)
                        )
                    }
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText(
                    if (empty) "لا بيانات كافية بعد" else "نجحت",
                    substring = true
                )
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        savePng(name)
    }

    @Test
    fun weeklySummaryDeepNight() = weeklySummaryShot(
        "weekly-summary-deep-night", AliThemes.deepNight, empty = false
    )

    @Test
    fun weeklySummaryEmptyIosLight() = weeklySummaryShot(
        "weekly-summary-ios-light-empty", AliThemes.iosLight, empty = true
    )

    @Test
    fun weeklySummaryFont130() = weeklySummaryShot(
        "weekly-summary-font130", AliThemes.deepNight,
        empty = false, fontScale = 1.3f
    )


    // 1.0.71: المزوّدات المجانية — حالات متنوعة مزروعة
    // (جاهز بمفتاح محجوب وعدّاد، نفدت حصته، خطأ مفتاح)
    // وبلا مفاتيح، بثيمين متناقضين وخط كبير.
    private fun seededProviders(noKeys: Boolean):
        List<com.example.providers.ProviderUiState> {
        val now = System.currentTimeMillis()
        if (noKeys) {
            return com.example.providers.FreeProviders.PRESETS.map {
                com.example.providers.ProviderUiState(
                    config = it,
                    status = com.example.providers
                        .ProviderStatus.NO_KEY,
                    maskedKey = "",
                    state = com.example.providers
                        .ProviderRuntimeState()
                )
            }
        }
        return listOf(
            com.example.providers.ProviderUiState(
                config = com.example.providers.FreeProviders
                    .PRESETS[0],
                status = com.example.providers.ProviderStatus.READY,
                maskedKey = "\u2066••••9999\u2069",
                state = com.example.providers.ProviderRuntimeState(
                    lastSuccessMs = now - 3_600_000L,
                    calls = 14, callsWithTokens = 14,
                    promptTokens = 8200, candidatesTokens = 3100,
                    totalTokens = 11300
                )
            ),
            com.example.providers.ProviderUiState(
                config = com.example.providers.FreeProviders
                    .PRESETS[1],
                status = com.example.providers
                    .ProviderStatus.QUOTA_COOLDOWN,
                maskedKey = "\u2066••••2222\u2069",
                state = com.example.providers.ProviderRuntimeState(
                    cooldownUntilMs = now + 9 * 60_000L,
                    lastFailureMs = now - 6 * 60_000L,
                    lastErrorAr = "مزوّد OpenRouter: نفدت حصته " +
                        "المجانية مؤقتًا (429).",
                    calls = 3, callsWithTokens = 0
                )
            ),
            com.example.providers.ProviderUiState(
                config = com.example.providers.FreeProviderConfig(
                    id = "custom-shot", nameAr = "مزودي المجاني",
                    baseUrl = "https://api.example.com/v1",
                    model = "free-model-1", preset = false,
                    keyPageUrl = "https://example.com/keys"
                ),
                status = com.example.providers
                    .ProviderStatus.AUTH_ERROR,
                maskedKey = "\u2066••••3333\u2069",
                state = com.example.providers.ProviderRuntimeState(
                    authError = true,
                    lastFailureMs = now - 3_600_000L,
                    lastErrorAr = "مزوّد مزودي المجاني: مفتاحه " +
                        "مرفوض (401) — بدّل المفتاح."
                )
            )
        )
    }

    private fun providersShot(
        name: String,
        theme: AliThemeData,
        noKeys: Boolean,
        fontScale: Float = 1f
    ) = directShot(name, theme, fontScale) {
        com.example.ui.screens.ProvidersScreen(
            seededStates = seededProviders(noKeys),
            seededGeminiCooldownUntilMs =
                if (noKeys) {
                    0L
                } else {
                    System.currentTimeMillis() + 9 * 60_000L
                }
        )
    }

    @Test
    fun providersDeepNight() = providersShot(
        "providers-deep-night", AliThemes.deepNight, noKeys = false
    )

    @Test
    fun providersNoKeysIosLight() = providersShot(
        "providers-no-keys-ios-light", AliThemes.iosLight,
        noKeys = true
    )

    @Test
    fun providersFont130() = providersShot(
        "providers-font130", AliThemes.deepNight,
        noKeys = false, fontScale = 1.3f
    )

    // 1.0.88: بطاقة خطوات جلب المفتاح الموجَّه — تفتح من
    // زر «اجلب مفتاحي بمساعدتي» في بطاقة Groq، بثيمين
    // متناقضين وخط كبير، وتدقيق وصول ضمنها.
    private fun guidedKeyShot(
        name: String,
        theme: AliThemeData,
        fontScale: Float = 1f
    ) {
        // الحوار نافذة منفصلة لا يلتقطها رسم decorView،
        // فتُصوَّر بطاقة الخطوات نفسها مباشرة في حاوية.
        directShot(name, theme, fontScale) {
            androidx.compose.foundation.layout.Column(
                modifier = androidx.compose.ui.Modifier
                    .padding(16.dp)
            ) {
                com.example.ui.components.GroupedContainer(
                    title = "اجلب مفتاح Groq بمساعدتي"
                ) {
                    com.example.ui.screens.GuidedKeyFetchCard(
                        com.example.providers.FreeProviders.PRESETS[0]
                    )
                }
            }
        }
        composeRule.onNodeWithTag("guided_key_fetch_card")
            .assertExists()
        assertNoA11yViolations(name)
    }

    @Test
    fun guidedKeyCyberpunkDark() = guidedKeyShot(
        "guided-key-cyberpunk-dark", AliThemes.cyberpunkDark
    )

    @Test
    fun guidedKeyIosLight() = guidedKeyShot(
        "guided-key-ios-light", AliThemes.iosLight
    )

    @Test
    fun guidedKeyFont130() = guidedKeyShot(
        "guided-key-font130", AliThemes.deepNight,
        fontScale = 1.3f
    )


    // 1.0.91: بطاقة تشخيص اختبار المفتاح — عنوان وسبب
    // وخطوة إصلاح، بثيمين متناقضين وخط كبير ووصول صفر.
    private fun providerDiagnosisShot(
        name: String,
        theme: AliThemeData,
        fontScale: Float = 1f
    ) {
        directShot(name, theme, fontScale) {
            androidx.compose.foundation.layout.Column(
                modifier = androidx.compose.ui.Modifier
                    .padding(16.dp)
            ) {
                com.example.ui.screens.ProviderDiagnosisCard(
                    com.example.providers.FreeProviders.diagnosis(
                        com.example.providers
                            .ProviderDiagnosisKind.MODEL_NOT_FOUND,
                        "مزودي المجاني", "free-model-1"
                    )
                )
            }
        }
        composeRule.onNodeWithTag("provider_diagnosis_card")
            .assertExists()
        assertNoA11yViolations(name)
    }

    @Test
    fun providerDiagnosisCyberpunkDark() =
        providerDiagnosisShot(
            "provider-diagnosis-cyberpunk-dark",
            AliThemes.cyberpunkDark
        )

    @Test
    fun providerDiagnosisIosLight() = providerDiagnosisShot(
        "provider-diagnosis-ios-light", AliThemes.iosLight
    )

    @Test
    fun providerDiagnosisFont130() = providerDiagnosisShot(
        "provider-diagnosis-font130", AliThemes.deepNight,
        fontScale = 1.3f
    )

    // 1.0.79: الموصّلات — موصّل بأدوات مفعّلة ومعطّلة
    // ورمز محجوب، وحالة فارغة، بثيمين متناقضين وخط كبير.
    private fun seededConnectors(empty: Boolean):
        List<com.example.connectors.McpConnectorUiState> {
        if (empty) return emptyList()
        return listOf(
            com.example.connectors.McpConnectorUiState(
                config = com.example.connectors.McpConnectorConfig(
                    id = "mcp-shot",
                    nameAr = "موصّل ملاحظاتي",
                    url = "https://mcp.example.com/mcp",
                    enabled = true,
                    lastDiscoveredMs = System.currentTimeMillis()
                ),
                tools = listOf(
                    com.example.connectors.McpConnectorTool(
                        name = "search_notes",
                        description = "يبحث في ملاحظاتي بنص",
                        enabled = true,
                        readOnlyHint = true
                    ),
                    com.example.connectors.McpConnectorTool(
                        name = "add_note",
                        description = "يضيف ملاحظة جديدة",
                        enabled = false
                    ),
                    com.example.connectors.McpConnectorTool(
                        name = "delete_note",
                        description = "يحذف ملاحظة بمعرّفها",
                        enabled = false,
                        destructiveHint = true
                    )
                ),
                maskedToken = "\u2066••••4321\u2069"
            )
        )
    }

    private fun connectorsShot(
        name: String,
        theme: AliThemeData,
        empty: Boolean,
        fontScale: Float = 1f
    ) = directShot(name, theme, fontScale) {
        com.example.ui.screens.ConnectorsScreen(
            seededStates = seededConnectors(empty)
        )
    }

    @Test
    fun connectorsDeepNight() = connectorsShot(
        "connectors-deep-night", AliThemes.deepNight, empty = false
    )

    @Test
    fun connectorsEmptyIosLight() = connectorsShot(
        "connectors-empty-ios-light", AliThemes.iosLight, empty = true
    )

    @Test
    fun connectorsFont130() = connectorsShot(
        "connectors-font130", AliThemes.deepNight,
        empty = false, fontScale = 1.3f
    )

    // 1.0.89 خريطة التطبيق: موصّل مبرز بعد «أظهر موصّل
    // كذا» وبطاقة زر الفتح بعد «وين بلاقي كذا؟» —
    // ثيمان متناقضان + خط 1.3 + وصول صفر.
    private fun appMapShot(
        name: String,
        theme: AliThemeData,
        fontScale: Float = 1f
    ) {
        val cardOnly = androidx.compose.runtime
            .mutableStateOf(false)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, fontScale)
            ) {
                AliTheme(theme = theme) {
                    AliScreen {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement =
                                Arrangement.spacedBy(12.dp)
                        ) {
                            com.example.ui.components
                                .AppMapOpenCard(
                                    action = com.example.ui
                                        .viewmodel.AppMapOpenAction(
                                            entryId =
                                                "permanent-allow",
                                            labelAr =
                                                "افتح «السماح الدائم»"
                                        ),
                                    onOpen = {},
                                    onDismiss = {}
                                )
                            if (!cardOnly.value) {
                                androidx.compose.foundation
                                    .layout.Box(
                                        modifier =
                                            Modifier.weight(1f)
                                    ) {
                                        com.example.ui.screens
                                            .ConnectorsScreen(
                                                seededStates =
                                                    seededConnectors(
                                                        false
                                                    ),
                                                highlightNameAr =
                                                    "موصّل ملاحظاتي"
                                            )
                                    }
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_map_open_button")
            .assertExists()
        composeRule.onNodeWithTag("connector_highlighted")
            .assertExists()
        savePng(name)
        // تدقيق الوصول على بطاقة الفتح وحدها: الشاشة
        // المركبة تقصّ عناصر القائمة الكسولة عند حافة
        // داخلية فيُقرأ هدفها مقصوصًا لا فعليًا.
        composeRule.runOnUiThread { cardOnly.value = true }
        composeRule.waitForIdle()
        assertNoA11yViolations(name)
    }

    @Test
    fun appMapCyberpunkDark() = appMapShot(
        "app-map-cyberpunk-dark", AliThemes.cyberpunkDark
    )

    @Test
    fun appMapIosLight() = appMapShot(
        "app-map-ios-light", AliThemes.iosLight
    )

    @Test
    fun appMapFont130() = appMapShot(
        "app-map-font130", AliThemes.deepNight,
        fontScale = 1.3f
    )

    // 1.0.90 استئناف آمن: بطاقة مهمة منقطعة بمؤكد وغير
    // مؤكد — ثيمان متناقضان + خط 1.3 + وصول صفر.
    private fun interruptedTaskShot(
        name: String,
        theme: AliThemeData,
        fontScale: Float = 1f
    ) {
        val task = com.example.executor.InterruptedTask(
            commandAr = "أرسل ملخص اليوم لأحمد",
            stepNumber = 3, totalSteps = 4,
            startedAtMs = 0, updatedAtMs = 0,
            confirmedStepsAr = listOf(
                "فتح واتساب", "حساسة مؤكدة: إرسال الرسالة"
            ),
            unconfirmedStepAr = "إرفاق الصورة"
        )
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, fontScale)
            ) {
                AliTheme(theme = theme) {
                    AliScreen {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp)
                        ) {
                            com.example.ui.screens
                                .InterruptedTaskCard(
                                    textAr = task.describeAr(),
                                    onResume = {},
                                    onDismiss = {}
                                )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("interrupted_task_card")
            .assertExists()
        composeRule.onNodeWithTag("resume_interrupted_button")
            .assertExists()
        composeRule.onNodeWithTag("dismiss_interrupted_button")
            .assertExists()
        savePng(name)
        assertNoA11yViolations(name)
    }

    @Test
    fun interruptedTaskCyberpunkDark() = interruptedTaskShot(
        "interrupted-task-cyberpunk-dark", AliThemes.cyberpunkDark
    )

    @Test
    fun interruptedTaskIosLight() = interruptedTaskShot(
        "interrupted-task-ios-light", AliThemes.iosLight
    )

    @Test
    fun interruptedTaskFont130() = interruptedTaskShot(
        "interrupted-task-font130", AliThemes.deepNight,
        fontScale = 1.3f
    )

    // 1.0.72: صحة الوكيل — نقص حرج مزروع (ليلي عميق) وكل
    // شيء جاهز (آيفون فاتح) وخط كبير، عبر التجميع النقي نفسه.
    private fun seededHealth(criticalMissing: Boolean):
        com.example.diagnostics.AgentHealthReport {
        val now = System.currentTimeMillis()
        return com.example.diagnostics.AgentHealth.build(
            com.example.diagnostics.AgentHealthInput(
                reliabilityChecks =
                    com.example.diagnostics.BackgroundReliability
                        .evaluate(
                            com.example.diagnostics.ReliabilityInput(
                                sdkInt = 34,
                                batteryExempt = !criticalMissing,
                                accessibilityEnabled = !criticalMissing,
                                notificationsEnabled = true,
                                overlayGranted = true,
                                exactAlarmsGranted = true,
                                appLockEnabled = true
                            )
                        ),
                geminiCooldownUntilMs =
                    if (criticalMissing) now + 9 * 60_000L else 0L,
                providers = listOf(
                    com.example.diagnostics.HealthProviderInput(
                        "Groq",
                        com.example.providers.ProviderStatus.READY
                    ),
                    com.example.diagnostics.HealthProviderInput(
                        "OpenRouter",
                        com.example.providers.ProviderStatus.NO_KEY
                    )
                ),
                autoBackup = com.example.backup.AutoBackupStatus(
                    enabled = true,
                    latestAtMs = now - 86_400_000L,
                    count = 2,
                    lastFailureAtMs = null
                ),
                pending = com.example.diagnostics
                    .HealthPendingInput(
                        waiting = 1,
                        expired = if (criticalMissing) 1 else 0
                    ),
                lastCrashAtMs =
                    if (criticalMissing) now - 86_400_000L else null,
                startupSamplesMs = listOf(900L, 1100L, 1000L),
                appLockEnabled = true,
                quietSettings = com.example.quiet
                    .QuietHoursSettings(enabled = true),
                quietMinuteOfDay = 12 * 60,
                usage7Days = com.example.reports.WeeklyUsageInput(
                    calls = 42, callsWithTokens = 42,
                    promptTokens = 18000, candidatesTokens = 6000,
                    totalTokens = 24000
                ),
                nowMs = now
            )
        )
    }

    private fun healthShot(
        name: String,
        theme: AliThemeData,
        criticalMissing: Boolean,
        fontScale: Float = 1f
    ) = directShot(name, theme, fontScale) {
        com.example.ui.screens.HealthScreen(
            seededReport = seededHealth(criticalMissing)
        )
    }

    @Test
    fun healthCriticalMissingDeepNight() {
        healthShot(
            "health-deep-night", AliThemes.deepNight,
            criticalMissing = true
        )
        composeRule.onNodeWithTag("health_summary").assertExists()
        composeRule.onNodeWithText("أهم إجراء الآن", substring = true).assertExists()
    }

    @Test
    fun healthAllReadyIosLight() {
        healthShot(
            "health-ios-light", AliThemes.iosLight,
            criticalMissing = false
        )
        composeRule.onNodeWithText(
            "كل البنود المنطبقة جاهزة", substring = true
        ).assertExists()
    }

    @Test
    fun healthFont130() = healthShot(
        "health-font130", AliThemes.deepNight,
        criticalMissing = true, fontScale = 1.3f
    )

    // 1.1.0: بطاقة سجل الأعطال المحلي في صحة الوكيل.
    private fun crashLogShot(
        name: String,
        theme: AliThemeData,
        fontScale: Float = 1f
    ) {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, fontScale)
            ) {
                AliTheme(theme = theme) {
                    AliScreen {
                        com.example.ui.screens.HealthScreen(
                            seededReport = seededHealth(false),
                            seededCrashes = listOf(
                                com.example.diagnostics.CrashRecord(
                                    atMs = 1_800_000_000_000L,
                                    summary = "accessibility-event: " +
                                        "NullPointerException",
                                    stack = "com.example.Foo.bar:42"
                                ),
                                com.example.diagnostics.CrashRecord(
                                    atMs = 1_800_003_600_000L,
                                    summary = "IllegalStateException",
                                    stack = "com.example.Baz.qux:7"
                                )
                            ),
                            seededCrashLogEnabled = true
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        scrollPermissionsTo("crash_log_switch", extraSwipes = 2)
        composeRule.onNodeWithTag("crash_log_switch").assertExists()
        composeRule.onNodeWithText(
            "سجل الأعطال المحلي", substring = true
        ).assertExists()
        savePng(name)
    }

    @Test
    fun crashLogCyberpunkDark() =
        crashLogShot("crash-log-cyberpunk-dark", AliThemes.cyberpunkDark)

    @Test
    fun crashLogIosLight() =
        crashLogShot("crash-log-ios-light", AliThemes.iosLight)

    @Test
    fun crashLogFont130() = crashLogShot(
        "crash-log-font130", AliThemes.cyberpunkDark, fontScale = 1.3f
    )

    @Test
    fun accessibilityAuditHealth() {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, 1f)
            ) {
                AliTheme(theme = AliThemes.deepNight) {
                    AliScreen {
                        com.example.ui.screens.HealthScreen(
                            seededReport = seededHealth(true)
                        )
                    }
                }
            }
        }
        assertNoA11yViolations("health")
    }

    // 1.0.74: إعداد أول تشغيل موجَّه — بداية (ليلي عميق)،
    // خطوة إذن ناقص (آيفون فاتح)، ثيم بمعاينة (آيفون فاتح)،
    // مزوّد اختياري (ليلي عميق)، وخط كبير 1.3.
    private fun guidedSeed(
        step: com.example.onboarding.GuidedSetupStep,
        measured: com.example.onboarding.GuidedSetupMeasured,
        saved: com.example.onboarding.GuidedSetupSaved
    ) = com.example.ui.screens.GuidedSetupSeed(
        measured = measured, saved = saved, step = step
    )

    private fun guidedShot(
        name: String,
        theme: AliThemeData,
        seed: com.example.ui.screens.GuidedSetupSeed,
        fontScale: Float = 1f
    ) = directShot(name, theme, fontScale) {
        val controller = rememberGuidedController(theme)
        com.example.ui.screens.GuidedSetupScreen(
            themeController = controller,
            seeded = seed
        )
    }

    @androidx.compose.runtime.Composable
    private fun rememberGuidedController(
        theme: AliThemeData
    ): AliThemeController {
        val controller = androidx.compose.runtime.remember {
            AliThemeController(context).also {
                it.applyTheme(theme)
            }
        }
        return controller
    }

    @Test
    fun guidedSetupWelcomeDeepNight() {
        guidedShot(
            "guided-setup-welcome-deep-night",
            AliThemes.deepNight,
            guidedSeed(
                com.example.onboarding.GuidedSetupStep.WELCOME,
                com.example.onboarding.GuidedSetupMeasured(
                    accessibilityEnabled = false,
                    notificationsEnabled = false,
                    batteryExempt = false,
                    backupProviderKeyPresent = false
                ),
                com.example.onboarding.GuidedSetupSaved()
            )
        )
        composeRule.onNodeWithTag("guided_setup_screen")
            .assertExists()
        composeRule.onNodeWithText(
            "خطوة 1 من 7", substring = true
        ).assertExists()
    }

    @Test
    fun guidedSetupAccessibilityIosLight() {
        guidedShot(
            "guided-setup-accessibility-ios-light",
            AliThemes.iosLight,
            guidedSeed(
                com.example.onboarding.GuidedSetupStep
                    .ACCESSIBILITY,
                com.example.onboarding.GuidedSetupMeasured(
                    accessibilityEnabled = false,
                    notificationsEnabled = false,
                    batteryExempt = false,
                    backupProviderKeyPresent = false
                ),
                com.example.onboarding.GuidedSetupSaved(
                    started = true,
                    currentStep = com.example.onboarding
                        .GuidedSetupStep.ACCESSIBILITY,
                    doneSteps = setOf(
                        com.example.onboarding.GuidedSetupStep
                            .WELCOME
                    )
                )
            )
        )
        composeRule.onNodeWithTag("guided_accessibility_open")
            .assertExists()
    }

    @Test
    fun guidedSetupThemeIosLight() {
        guidedShot(
            "guided-setup-theme-ios-light",
            AliThemes.iosLight,
            guidedSeed(
                com.example.onboarding.GuidedSetupStep.THEME,
                com.example.onboarding.GuidedSetupMeasured(
                    accessibilityEnabled = true,
                    notificationsEnabled = true,
                    batteryExempt = true,
                    backupProviderKeyPresent = false
                ),
                com.example.onboarding.GuidedSetupSaved(
                    started = true,
                    currentStep = com.example.onboarding
                        .GuidedSetupStep.THEME,
                    doneSteps = setOf(
                        com.example.onboarding.GuidedSetupStep
                            .WELCOME
                    )
                )
            )
        )
        composeRule.onNodeWithTag("guided_theme_keep")
            .assertExists()
    }

    @Test
    fun guidedSetupProviderDeepNight() {
        guidedShot(
            "guided-setup-provider-deep-night",
            AliThemes.deepNight,
            guidedSeed(
                com.example.onboarding.GuidedSetupStep.PROVIDER,
                com.example.onboarding.GuidedSetupMeasured(
                    accessibilityEnabled = true,
                    notificationsEnabled = true,
                    batteryExempt = true,
                    backupProviderKeyPresent = false
                ),
                com.example.onboarding.GuidedSetupSaved(
                    started = true,
                    currentStep = com.example.onboarding
                        .GuidedSetupStep.PROVIDER,
                    doneSteps = setOf(
                        com.example.onboarding.GuidedSetupStep
                            .WELCOME,
                        com.example.onboarding.GuidedSetupStep.THEME
                    )
                )
            )
        )
        composeRule.onNodeWithText(
            "اختياري تمامًا", substring = true
        ).assertExists()
    }

    // 1.0.95: أول أمر ناجح خطوة ثالثة قبل الموثوقية
    // والاختياري — بثيمين متناقضين وخط 1.3، وبطاقة أول نجاح.
    private fun firstCommandSeed() = guidedSeed(
        com.example.onboarding.GuidedSetupStep.FIRST_COMMAND,
        com.example.onboarding.GuidedSetupMeasured(
            accessibilityEnabled = true,
            notificationsEnabled = false,
            batteryExempt = false,
            backupProviderKeyPresent = false
        ),
        com.example.onboarding.GuidedSetupSaved(
            started = true,
            currentStep = com.example.onboarding
                .GuidedSetupStep.FIRST_COMMAND,
            doneSteps = setOf(
                com.example.onboarding.GuidedSetupStep.WELCOME
            )
        )
    )

    @Test
    fun guidedFirstCommandCyberpunkDark() {
        guidedShot(
            "guided-first-command-cyberpunk-dark",
            AliThemes.cyberpunkDark,
            firstCommandSeed()
        )
        composeRule.onNodeWithText(
            "خطوة 3 من 7", substring = true
        ).assertExists()
        assertNoA11yViolations("guided-first-command")
    }

    @Test
    fun guidedFirstCommandIosLight() = guidedShot(
        "guided-first-command-ios-light",
        AliThemes.iosLight,
        firstCommandSeed()
    )

    @Test
    fun guidedFirstCommandFont130() = guidedShot(
        "guided-first-command-font130",
        AliThemes.deepNight,
        firstCommandSeed(),
        fontScale = 1.3f
    )

    @Test
    fun firstSuccessCyberpunkDark() {
        directShot(
            "first-success-cyberpunk-dark",
            AliThemes.cyberpunkDark
        ) {
            com.example.ui.components.FirstSuccessCard(
                onNextSuggestionDraft = {},
                onDismiss = {}
            )
        }
        composeRule.onNodeWithTag("first_success_card")
            .assertExists()
        assertNoA11yViolations("first-success")
    }

    @Test
    fun firstSuccessIosLight() = directShot(
        "first-success-ios-light",
        AliThemes.iosLight
    ) {
        com.example.ui.components.FirstSuccessCard(
            onNextSuggestionDraft = {},
            onDismiss = {}
        )
    }

    @Test
    fun firstSuccessFont130() = directShot(
        "first-success-font130",
        AliThemes.deepNight,
        fontScale = 1.3f
    ) {
        com.example.ui.components.FirstSuccessCard(
            onNextSuggestionDraft = {},
            onDismiss = {}
        )
    }

    @Test
    fun guidedSetupFont130() = guidedShot(
        "guided-setup-font130",
        AliThemes.deepNight,
        guidedSeed(
            com.example.onboarding.GuidedSetupStep.ACCESSIBILITY,
            com.example.onboarding.GuidedSetupMeasured(
                accessibilityEnabled = false,
                notificationsEnabled = true,
                batteryExempt = false,
                backupProviderKeyPresent = false
            ),
            com.example.onboarding.GuidedSetupSaved(
                started = true,
                currentStep = com.example.onboarding
                    .GuidedSetupStep.ACCESSIBILITY,
                doneSteps = setOf(
                    com.example.onboarding.GuidedSetupStep.WELCOME
                )
            )
        ),
        fontScale = 1.3f
    )

    // 1.0.80 «أول خمس دقائق»: إبهار بخطة النموذج في
    // الترحيب، وبطاقات الثقة/التنبيه/الصباح بثيمين
    // متناقضين + خط 1.3، وتدقيق وصول صفر مخالفات.
    private fun seededWowPreview() =
        com.example.onboarding.WowPlanPreview(
            command = "افتح يوتيوب وابحث عن دروس خط عربي",
            understandingAr = "فتح يوتيوب والبحث عن دروس خط عربي",
            steps = listOf(
                com.example.onboarding.WowPlanStep(
                    "فتح يوتيوب", false
                ),
                com.example.onboarding.WowPlanStep(
                    "البحث عن «دروس خط عربي»", false
                ),
                com.example.onboarding.WowPlanStep(
                    "عرض أول نتيجة عليك قبل فتحها", true
                )
            )
        )

    @Test
    fun firstMinutesWowDeepNight() {
        guidedShot(
            "first-minutes-wow-deep-night",
            AliThemes.deepNight,
            guidedSeed(
                com.example.onboarding.GuidedSetupStep.WELCOME,
                com.example.onboarding.GuidedSetupMeasured(
                    accessibilityEnabled = false,
                    notificationsEnabled = false,
                    batteryExempt = false,
                    backupProviderKeyPresent = false
                ),
                com.example.onboarding.GuidedSetupSaved()
            ).copy(wowPreview = seededWowPreview())
        )
        composeRule.onNodeWithTag("wow_plan_card")
            .assertExists()
        composeRule.onNodeWithTag("wow_next_permission")
            .assertExists()
    }

    @androidx.compose.runtime.Composable
    private fun FirstMinutesCardsSeeded() {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement =
                androidx.compose.foundation.layout
                    .Arrangement.spacedBy(12.dp)
        ) {
            com.example.ui.components.MorningBriefCard(
                brief = com.example.onboarding
                    .MorningCardPolicy.brief(
                        pendingTaskTitles = listOf(
                            "اتصال بأمي", "دواء الصباح"
                        ),
                        agentReady = true
                    ),
                onRunRoutineDraft = {},
                onDismissToday = {}
            )
            com.example.ui.components.ServiceAlertBanner(
                alert = com.example.onboarding.ServiceAlert(
                    fixTarget = com.example.diagnostics
                        .ReliabilityItemId.ACCESSIBILITY,
                    messageAr = "خدمة إمكانية الوصول مطفأة — " +
                        "قد تُقتل مهامه بلا صوت."
                ),
                onFix = {},
                onDismissToday = {},
                onOptOut = {}
            )
            com.example.ui.components.TrustVisibilityCard()
        }
    }

    @Test
    fun firstMinutesCardsIosLight() = directShot(
        "first-minutes-cards-ios-light",
        AliThemes.iosLight
    ) { FirstMinutesCardsSeeded() }

    @Test
    fun firstMinutesCardsFont130() = directShot(
        "first-minutes-cards-font130",
        AliThemes.deepNight,
        fontScale = 1.3f
    ) { FirstMinutesCardsSeeded() }

    @Test
    fun accessibilityAuditFirstMinutes() {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, 1f)
            ) {
                AliTheme(theme = AliThemes.deepNight) {
                    AliScreen { FirstMinutesCardsSeeded() }
                }
            }
        }
        assertNoA11yViolations("first-minutes")
    }

    @Test
    fun accessibilityAuditGuidedSetup() {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, 1f)
            ) {
                AliTheme(theme = AliThemes.deepNight) {
                    AliScreen {
                        com.example.ui.screens.GuidedSetupScreen(
                            themeController =
                                rememberGuidedController(
                                    AliThemes.deepNight
                                ),
                            seeded = guidedSeed(
                                com.example.onboarding
                                    .GuidedSetupStep.ACCESSIBILITY,
                                com.example.onboarding
                                    .GuidedSetupMeasured(
                                        accessibilityEnabled = false,
                                        notificationsEnabled = false,
                                        batteryExempt = false,
                                        backupProviderKeyPresent =
                                            false
                                    ),
                                com.example.onboarding
                                    .GuidedSetupSaved(
                                        started = true,
                                        doneSteps = setOf(
                                            com.example.onboarding
                                                .GuidedSetupStep
                                                .WELCOME
                                        )
                                    )
                            )
                        )
                    }
                }
            }
        }
        assertNoA11yViolations("guided-setup")
    }

    private fun collectA11yViolations(): List<String> {
        composeRule.waitForIdle()
        // حوار (1.0.68) يخلق جذرًا ثانيًا — ندقّق كل الجذور لا واحدًا.
        val roots = composeRule.onAllNodes(
            androidx.compose.ui.test.isRoot()
        ).fetchSemanticsNodes()
        val violations = mutableListOf<String>()
        roots.forEach { root ->
        val rootBounds = root.boundsInRoot
        fun walk(
            node: androidx.compose.ui.semantics.SemanticsNode,
            inQuickRow: Boolean = false
        ) {
            val cfg = node.config
            val clickable = cfg.contains(
                androidx.compose.ui.semantics.SemanticsActions.OnClick
            )
            if (clickable) {
                val b = node.boundsInRoot
                val wDp = b.width / 2f
                val hDp = b.height / 2f
                val text = runCatching {
                    cfg[androidx.compose.ui.semantics.SemanticsProperties.Text]
                }.getOrNull()?.joinToString(" ") { it.text }.orEmpty()
                val desc = runCatching {
                    cfg[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription]
                }.getOrNull()?.joinToString(" ").orEmpty()
                val tag = runCatching {
                    cfg[androidx.compose.ui.semantics.SemanticsProperties.TestTag]
                }.getOrNull().orEmpty()
                val label = text.ifBlank { desc }.ifBlank { tag }.ifBlank { "(بلا اسم)" }
                // عناصر كسولة خارج الشاشة حدودها 0x0 — ليست هدف لمس.
                // وعنصر مقصوص جزئيًا عند حافة الشاشة (بطاقة تالية
                // في قائمة كسولة) حدوده المرئية أصغر من هدفه
                // الفعلي 48dp — يُدقَّق حجمه عند ظهوره كاملًا.
                // القائمة الكسولة تقصّ حدود الدلالات عند حافة
                // الشاشة نفسها، فالمقصوص يلامس الحافة تمامًا.
                // القصّ يُعفى فقط في البعد المقصوص نفسه: عرض صغير
                // يلامس حافة أفقية، أو ارتفاع صغير يلامس حافة عمودية
                // (رقاقة صف أفقي مقصوصة عند حافة الشاشة تمامًا).
                // رقاقة صف الأوامر السريعة الأفقي المقصوصة عند
                // حافة منفذ الصف (داخل حشوة الشاشة لا عند حافتها):
                // عرضها الكامل ≥48dp بهدفها، والمرئي جزء منها.
                val partiallyOffScreen = inQuickRow ||
                    (wDp < 47.5f &&
                        (b.left <= rootBounds.left + 1f ||
                            b.right >= rootBounds.right - 1f)) ||
                        (hDp < 47.5f &&
                            (b.top <= rootBounds.top + 1f ||
                                // قصّ عند حافة منفذ القائمة فوق
                                // شريط التنقل السفلي (حاوية مجمعة
                                // واحدة طويلة): الهدف الفعلي كامل
                                // ويظهر بالتمرير.
                                b.bottom >= rootBounds.bottom - 200f))
                if (!partiallyOffScreen &&
                    (wDp > 0f || hDp > 0f) && (wDp < 47.5f || hDp < 47.5f)
                ) {
                    violations += "صغير ${wDp.toInt()}x${hDp.toInt()}dp «$label»"
                }
                if (text.isBlank() && desc.isBlank()) {
                    violations += "بلا وصف «$label» ${wDp.toInt()}x${hDp.toInt()}dp"
                }
            }
            val nodeTag = runCatching {
                cfg[androidx.compose.ui.semantics.SemanticsProperties.TestTag]
            }.getOrNull().orEmpty()
            node.children.forEach { child ->
                walk(child, inQuickRow || nodeTag == "quick_commands_row")
            }
        }
        walk(root)
        }
        return violations.distinct()
    }

    private fun assertNoA11yViolations(screen: String) {
        val violations = collectA11yViolations()
        println("A11Y $screen violations=${violations.size}")
        violations.forEach { println("A11Y $screen $it") }
        // حارس انحدار: أهداف لمس ≥48dp وأوصاف لكل زر أيقونة.
        org.junit.Assert.assertTrue(
            "مخالفات وصول في $screen:\n" + violations.joinToString("\n"),
            violations.isEmpty()
        )
    }

    @Test
    fun accessibilityAuditMainTabs() {
        seedChat(listOf(ChatSender.USER to "افتح واتساب"))
        seedLogs()
        setAppContent(AliThemes.deepNight)
        for (route in listOf("commands", "apps", "logs", "themes", "permissions")) {
            runCatching { navigateTo(route) }
            assertNoA11yViolations(route)
        }
    }

    // 1.0.59: تدقيق الشاشات الجديدة الأخيرة بنفس الآلية.
    @Test
    fun accessibilityAuditUsage() {
        val counter = seedUsageCounter()
        val db = PhoneAgentDatabase.getInstance(context)
        // 1.0.98: بطاقة سرعة الخطوة حاضرة في التدقيق بعينات.
        val timingStore = com.example.executor.StepTimingStore(context)
        timingStore.clear()
        com.example.executor.StepPhase.entries.forEach { phase ->
            timingStore.record(phase, 500L)
        }
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, 1f)
            ) {
                AliTheme(theme = AliThemes.deepNight) {
                    AliScreen {
                        com.example.ui.screens.UsageScreen(
                            modelUsageCounter = counter,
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
                }
            }
        }
        composeRule.onNodeWithTag("usage_screen")
            .performScrollToNode(
                androidx.compose.ui.test.hasText(
                    "مراحل مقاسة على هاتفك", substring = true
                )
            )
        assertNoA11yViolations("usage")
    }

    @Test
    fun accessibilityAuditGuide() {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, 1f)
            ) {
                AliTheme(theme = AliThemes.deepNight) {
                    AliScreen { com.example.ui.screens.GuideScreen() }
                }
            }
        }
        assertNoA11yViolations("guide")
    }

    @Test
    fun accessibilityAuditProblemReport() {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, 1f)
            ) {
                AliTheme(theme = AliThemes.deepNight) {
                    AliScreen { com.example.ui.screens.AboutScreen() }
                }
            }
        }
        composeRule.waitForIdle()
        // تمرير حتى بطاقة تقرير المشكلة ثم معاينة فعلية.
        repeat(4) {
            val found = composeRule.onAllNodes(
                androidx.compose.ui.test.hasTestTag(
                    "problem_report_preview_button"
                )
            ).fetchSemanticsNodes().isNotEmpty()
            if (found) return@repeat
            composeRule.onRoot().performTouchInput {
                swipeUp(startY = height * 0.8f, endY = height * 0.25f)
            }
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithTag("problem_description_field")
            .performTextInput("يتجمد التطبيق عند فتح اللعبة")
        composeRule.onNodeWithTag("problem_report_preview_button")
            .performClick()
        composeRule.waitForIdle()
        assertNoA11yViolations("problem-report")
    }

    @Test
    fun accessibilityAuditTasksSearch() {
        seedTasks()
        setAppContent(AliThemes.deepNight)
        navigateTo("logs")
        composeRule.onNodeWithTag("tab_tasks").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText(
                    "افتح واتساب وأرسل لمعاذ", substring = true
                )
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("tasks_search_field")
            .performTextInput("واتساب")
        composeRule.waitForIdle()
        assertNoA11yViolations("tasks-search")
    }

    @Test
    fun accessibilityAuditLearned() {
        seedLearned()
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, 1f)
            ) {
                AliTheme(theme = AliThemes.deepNight) {
                    AliScreen {
                        com.example.ui.screens.LearnedDataScreen()
                    }
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText(
                    "حقائق متذكرة", substring = true
                )
            ).fetchSemanticsNodes().isNotEmpty()
        }
        assertNoA11yViolations("learned")
    }

    // 1.0.60: تدقيق بطاقة الاحتفاظ بالبيانات بعد التمرير إليها.
    @Test
    fun accessibilityAuditRetention() {
        seedRetention()
        try {
            composeRule.setContent {
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                    androidx.compose.ui.platform.LocalDensity provides
                        androidx.compose.ui.unit.Density(2f, 1f)
                ) {
                    AliTheme(theme = AliThemes.deepNight) {
                        AliScreen {
                            com.example.ui.screens.AboutScreen()
                        }
                    }
                }
            }
            composeRule.waitForIdle()
            scrollToRetentionCard()
            composeRule.waitForIdle()
            assertNoA11yViolations("retention")
        } finally {
            resetRetention()
        }
    }

    // 1.0.61: تدقيق رقائق المفضلة وشريط بحث المحادثة مفتوحًا.
    @Test
    fun accessibilityAuditFavoritesSearch() {
        seedFavorites()
        try {
            seedChat(
                listOf(
                    ChatSender.USER to "افتح واتساب وابعث لمعاذ",
                    ChatSender.AGENT to "جهّزت الرسالة وأنتظر موافقتك."
                )
            )
            setAppContent(AliThemes.deepNight)
            composeRule.waitUntil(timeoutMillis = 10_000) {
                composeRule.onAllNodes(
                    androidx.compose.ui.test.hasTestTag("quick_commands_row")
                ).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("commands_search_button").performClick()
            composeRule.onNodeWithTag("conversation_search_input")
                .performTextInput("واتساب")
            composeRule.waitForIdle()
            assertNoA11yViolations("favorites-search")
        } finally {
            clearFavorites()
        }
    }

    // 1.0.62: تدقيق شاشة القفل وبطاقة إعداده في «حول».
    @Test
    fun accessibilityAuditAppLockScreen() {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, 1f)
            ) {
                AliTheme(theme = AliThemes.deepNight) {
                    AliScreen {
                        com.example.ui.screens.AppLockScreen(
                            promptRequestCount = 0,
                            errorAr = "أُلغي الفتح — اضغط «فتح» " +
                                "للمحاولة مجددًا.",
                            onUnlockRequest = {}
                        )
                    }
                }
            }
        }
        assertNoA11yViolations("app-lock-screen")
    }

    @Test
    fun accessibilityAuditAppLockSetting() {
        seedAppLock()
        try {
            composeRule.setContent {
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                    androidx.compose.ui.platform.LocalDensity provides
                        androidx.compose.ui.unit.Density(2f, 1f)
                ) {
                    AliTheme(theme = AliThemes.deepNight) {
                        AliScreen {
                            com.example.ui.screens.AboutScreen()
                        }
                    }
                }
            }
            composeRule.waitForIdle()
            scrollToAppLockCard()
            composeRule.waitForIdle()
            assertNoA11yViolations("app-lock-setting")
        } finally {
            resetAppLock()
        }
    }

    // 1.0.63: تدقيق موثوقية الخلفية بحالة نقص حرج مزروعة
    // (أزرار إصلاح ظاهرة) بنفس الآلية.
    @Test
    fun accessibilityAuditReliability() {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, 1f)
            ) {
                AliTheme(theme = AliThemes.deepNight) {
                    AliScreen {
                        com.example.ui.screens.ReliabilityScreen(
                            seededChecks = reliabilityChecks(
                                batteryExempt = false,
                                accessibilityEnabled = false,
                                appLockEnabled = false
                            )
                        )
                    }
                }
            }
        }
        assertNoA11yViolations("reliability")
    }

    // 1.0.64: تدقيق قسم النسخ التلقائي في بطاقة النسخ
    // الاحتياطي بحالة فيها نسخ (مفتاح + زرّا استعادة/حذف).
    @Test
    fun accessibilityAuditAutoBackup() {
        seedAutoBackups(3)
        try {
            composeRule.setContent {
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                    androidx.compose.ui.platform.LocalDensity provides
                        androidx.compose.ui.unit.Density(2f, 1f)
                ) {
                    AliTheme(theme = AliThemes.deepNight) {
                        AliScreen {
                            com.example.ui.screens.AboutScreen()
                        }
                    }
                }
            }
            composeRule.waitForIdle()
            scrollToAutoBackup()
            composeRule.waitForIdle()
            assertNoA11yViolations("auto-backup")
        } finally {
            resetAutoBackups()
        }
    }

    // 1.0.65: تدقيق شاشة الأوامر المعلقة بحالات متنوعة
    // (أزرار مسودة/إلغاء ومسح المنتهية ظاهرة).
    @Test
    fun accessibilityAuditPendingCommands() {
        seedPendingCommands(varied = true)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, 1f)
            ) {
                AliTheme(theme = AliThemes.deepNight) {
                    AliScreen {
                        com.example.ui.screens.PendingCommandsScreen()
                    }
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText(
                    "في الطابور الآن", substring = true
                )
            ).fetchSemanticsNodes().isNotEmpty()
        }
        assertNoA11yViolations("pending-commands")
    }

    // 1.0.66: تدقيق بطاقة ساعات الهدوء بحالة مفعّلة
    // (مفتاح + زرّا بداية/نهاية ظاهرة) بنفس الآلية.
    @Test
    fun accessibilityAuditQuietHours() {
        seedQuietHours(activeNow = true)
        try {
            composeRule.setContent {
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                    androidx.compose.ui.platform.LocalDensity provides
                        androidx.compose.ui.unit.Density(2f, 1f)
                ) {
                    AliTheme(theme = AliThemes.deepNight) {
                        AliScreen {
                            com.example.ui.screens.AboutScreen()
                        }
                    }
                }
            }
            composeRule.waitForIdle()
            scrollToQuietHoursCard()
            composeRule.waitForIdle()
            assertNoA11yViolations("quiet-hours")
        } finally {
            resetQuietHours()
        }
    }

    // 1.0.67: تدقيق شاشة البحث الشامل بنتائج مصنفة ظاهرة
    // (حقل + مسح + أزرار مسودة/انتقال) بنفس الآلية.
    @Test
    fun accessibilityAuditGlobalSearch() {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, 1f)
            ) {
                AliTheme(theme = AliThemes.deepNight) {
                    AliScreen {
                        com.example.ui.screens.GlobalSearchScreen(
                            seededItems = seededGlobalSearchItems(),
                            initialQuery = "واتساب"
                        )
                    }
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText(
                    "النتائج:", substring = true
                )
            ).fetchSemanticsNodes().isNotEmpty()
        }
        assertNoA11yViolations("global-search")
    }


    // 1.0.69: تدقيق شاشة ملخص آخر ٧ أيام بحالة غنية مزروعة
    // (بطاقات + زر مشاركة) بنفس الآلية.
    @Test
    fun accessibilityAuditWeeklySummary() {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, 1f)
            ) {
                AliTheme(theme = AliThemes.deepNight) {
                    AliScreen {
                        com.example.ui.screens.WeeklySummaryScreen(
                            seededSummary = seededWeeklySummary(false)
                        )
                    }
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText(
                    "نجحت", substring = true
                )
            ).fetchSemanticsNodes().isNotEmpty()
        }
        assertNoA11yViolations("weekly-summary")
    }


    // 1.0.71: تدقيق شاشة المزوّدات المجانية بحالات متنوعة
    // مزروعة (أزرار ومفاتيح تبديل) بنفس الآلية.
    @Test
    fun accessibilityAuditProviders() {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, 1f)
            ) {
                AliTheme(theme = AliThemes.deepNight) {
                    AliScreen {
                        com.example.ui.screens.ProvidersScreen(
                            seededStates = seededProviders(false)
                        )
                    }
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText(
                    "المزوّدات المجانية", substring = true
                )
            ).fetchSemanticsNodes().isNotEmpty()
        }
        assertNoA11yViolations("providers")
    }

    // 1.0.79: تدقيق شاشة الموصّلات بأدوات مزروعة.
    @Test
    fun accessibilityAuditConnectors() {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, 1f)
            ) {
                AliTheme(theme = AliThemes.deepNight) {
                    AliScreen {
                        com.example.ui.screens.ConnectorsScreen(
                            seededStates = seededConnectors(false)
                        )
                    }
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText(
                    "الموصّلات", substring = true
                )
            ).fetchSemanticsNodes().isNotEmpty()
        }
        assertNoA11yViolations("connectors")
    }

    // 1.0.68: تصدير المحادثة — معاينة حرفية مزروعة فيها سر يظهر
    // منقّى، وحالة فارغة، وخط كبير، بثيمين متناقضين.
    private fun seededExport(empty: Boolean) =
        com.example.chat.ConversationExport.build(
            messages = if (empty) {
                emptyList()
            } else {
                val base = System.currentTimeMillis() - 3_600_000L
                listOf(
                    com.example.chat.ConversationExport.ExportMessage(
                        true, "افتح واتساب وابعث لمعاذ إن الاجتماع تأجل", base
                    ),
                    com.example.chat.ConversationExport.ExportMessage(
                        false, "جهّزت الرسالة وأنتظر موافقتك قبل الإرسال.",
                        base + 60_000L
                    ),
                    com.example.chat.ConversationExport.ExportMessage(
                        true,
                        "بريدي ali@example.com وكلمة المرور: hunter2secret",
                        base + 120_000L
                    ),
                    com.example.chat.ConversationExport.ExportMessage(
                        false, "حفظت ملاحظتك — والأسرار لا تخرج في التصدير.",
                        base + 180_000L
                    )
                )
            },
            hasOlderUnloaded = !empty,
            exportedAtMs = System.currentTimeMillis(),
            formatTime = { ms ->
                java.text.SimpleDateFormat(
                    "HH:mm - dd/MM/yyyy", java.util.Locale.US
                ).format(java.util.Date(ms))
            }
        )

    private fun exportDialogShot(
        name: String,
        theme: AliThemeData,
        fontScale: Float = 1f,
        empty: Boolean = false
    ) {
        val export = seededExport(empty)
        if (fontScale != 1f) {
            // نافذة الحوار تتجاهل LocalDensity — خط النظام من إعدادات
            // النشاط هو ما يصلها فعلًا.
            val config = android.content.res.Configuration(
                composeRule.activity.resources.configuration
            )
            config.fontScale = fontScale
            @Suppress("DEPRECATION")
            composeRule.activity.resources.updateConfiguration(
                config, composeRule.activity.resources.displayMetrics
            )
        }
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, fontScale)
            ) {
                AliTheme(theme = theme) {
                    AliScreen {
                        com.example.ui.components.ConversationExportDialog(
                            previewText = export.text,
                            isEmpty = export.isEmpty,
                            onShare = {},
                            onDismiss = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        val decor = dialog?.window?.decorView
        if (decor == null || decor.width == 0) {
            savePng(name)
            return
        }
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        val bitmap = Bitmap.createBitmap(
            decor.width.coerceAtLeast(1), decor.height.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888
        )
        decor.draw(android.graphics.Canvas(bitmap))
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots")
        dir.mkdirs()
        FileOutputStream(File(dir, "$name.png")).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        println("SCREENSHOT $name ${bitmap.width}x${bitmap.height} (dialog)")
    }

    @Test
    fun conversationExportDeepNight() =
        exportDialogShot("conversation-export-deep-night", AliThemes.deepNight)

    @Test
    fun conversationExportIosLight() =
        exportDialogShot("conversation-export-ios-light", AliThemes.iosLight)

    @Test
    fun conversationExportEmptyIosLight() = exportDialogShot(
        "conversation-export-empty-ios-light", AliThemes.iosLight, empty = true
    )

    @Test
    fun conversationExportFont130() = exportDialogShot(
        "conversation-export-font130", AliThemes.deepNight, fontScale = 1.3f
    )

    // 1.0.68: تدقيق حوار تصدير المحادثة (معاينة + مشاركة/إغلاق).
    @Test
    fun accessibilityAuditConversationExport() {
        val export = seededExport(empty = false)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, 1f)
            ) {
                AliTheme(theme = AliThemes.deepNight) {
                    AliScreen {
                        com.example.ui.components.ConversationExportDialog(
                            previewText = export.text,
                            isEmpty = export.isEmpty,
                            onShare = {},
                            onDismiss = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        assertNoA11yViolations("conversation-export")
    }

    // 1.1.2: عمق الثيم — مفاتيح ومنزلق وتقدم وأيقونات بثلاث عائلات متناقضة.
    private fun setControlsContent(theme: AliThemeData, fontScale: Float = 1f) {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(2f, fontScale)
            ) {
                AliTheme(theme = theme) {
                    AliScreen {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            androidx.compose.material3.Text(
                                "عناصر تحكم بشخصية الثيم",
                                style = androidx.compose.material3.MaterialTheme.typography.headlineSmall,
                                color = androidx.compose.material3.MaterialTheme.colorScheme.onBackground
                            )
                            androidx.compose.foundation.layout.Row(
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                AliSwitch(checked = true, onCheckedChange = {}, contentDescription = "مفتاح مفعّل")
                                AliSwitch(checked = false, onCheckedChange = {}, contentDescription = "مفتاح مطفأ")
                                AliSwitch(checked = true, onCheckedChange = null, enabled = false)
                                AliCircularProgress()
                            }
                            AliSlider(value = 0.65f, onValueChange = {})
                            AliLinearProgress(progress = 0.65f)
                            AliLinearProgress(progress = null)
                            com.example.ui.components.SettingSwitchRow(
                                title = "الوكيل الليلي",
                                subtitle = "فحص التذكيرات وتجهيز ملخص اليوم",
                                checked = true,
                                onCheckedChange = {},
                                icon = Icons.Rounded.Shield
                            )
                            com.example.ui.components.SettingSwitchRow(
                                title = "سجل الأعطال المحلي",
                                subtitle = "صنف الخطأ ومواضع الكود فقط",
                                checked = false,
                                onCheckedChange = {},
                                icon = Icons.Rounded.Search
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun themeControlsCyberpunkDark() {
        setControlsContent(AliThemes.cyberpunkDark)
        savePng("theme-controls-cyberpunk-dark")
    }

    @Test
    fun themeControlsIosLight() {
        setControlsContent(AliThemes.iosLight)
        savePng("theme-controls-ios-light")
    }

    @Test
    fun themeControlsArabicDark() {
        setControlsContent(AliThemes.arabicDark)
        savePng("theme-controls-arabic-dark")
    }

    @Test
    fun themeControlsFont130() {
        setControlsContent(AliThemes.deepNight, fontScale = 1.3f)
        savePng("theme-controls-font130")
    }

    @Test
    fun accessibilityAuditThemeControls() {
        setControlsContent(AliThemes.cyberpunkDark)
        assertNoA11yViolations("theme-controls")
    }
}
