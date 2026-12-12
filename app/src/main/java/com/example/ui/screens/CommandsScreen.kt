package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatMessageType
import com.example.network.NetworkTier
import com.example.permissions.AgentPermissionType
import com.example.permissions.PermissionHelper
import com.example.policy.AgentPromptRules
import com.example.policy.ApprovalScope
import com.example.ui.components.ChatLiveExecutionActions
import com.example.ui.components.ChatLiveExecutionBubble
import com.example.ui.components.ChatMessageBubble
import com.example.ui.components.ApplePanelCard
import com.example.ui.components.ApplePlanCard
import com.example.ui.components.FileCleanupBatchApprovalDialog
import com.example.ui.components.FilePermissionExplanationDialog
import com.example.ui.components.FileTrashDialog
import com.example.ui.components.GameAccessibilityGateDialog
import com.example.ui.components.HadithOfDayDialog
import com.example.ui.components.MemoryAndHabitsDialog
import com.example.ui.components.MorningRoutineApprovalDialog
import com.example.ui.components.PlayFeatureInfoDialog
import com.example.ui.components.PlayWithAgentPromoCard
import com.example.ui.components.PredictiveSuggestionCard
import com.example.ui.components.SensitiveStepApprovalDialog
import com.example.organizer.InstalledAppInfo
import com.example.ui.theme.AppleCard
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
import com.example.ui.theme.StatusCancelledContainer
import com.example.ui.theme.StatusCyanInfoContainer
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusPendingContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.ui.viewmodel.CommandsUiState
import com.example.ui.viewmodel.CommandsViewModel
import com.example.ui.viewmodel.CompactErrorState
import com.example.night.NightDates
import com.example.night.NightRunLog
import com.example.ui.viewmodel.ModelConnectionStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.ali.theme.AliCircularProgress
import com.ali.theme.AliSwitch
import com.ali.theme.aliButtonShape
import com.ali.theme.aliCardBorderStroke
import com.ali.theme.aliPersonalityShape
import com.ali.theme.aliAccentBorder
import com.ali.theme.aliChipShape
import com.example.ui.components.DialogPrimaryAction
import com.example.ui.components.DialogSecondaryAction

// v1.0.36 (A-08): الأوامر الجاهزة الأربعة فقط، بالترتيب المقرر —
// الأوامر الستة المحذوفة تبقى متاحة بالكتابة/الصوت. القائمة هنا
// (لا داخل remember) ليُفحص محتواها وترتيبها مباشرة في الاختبار.
internal val QUICK_PRESET_COMMANDS = listOf(
    "الروتين الصباحي",
    "لخّص يومي",
    "ذكّرني",
    "اعرض مهامي"
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun CommandsScreen(
    viewModel: CommandsViewModel,
    onOpenPermissionsTab: () -> Unit,
    modifier: Modifier = Modifier,
    // v1.0.29 (146): طلب وكيل وارد يستهلكه تبويب المحادثة مرة واحدة.
    appContainer: com.example.di.AppContainer? = null,
    // 1.0.80: مدخل «أول خمس دقائق» من بطاقة الترحيب.
    onOpenGuidedSetup: () -> Unit = {},
    // 1.0.89: تنقّل خريطة التطبيق الداخلي بمسارات قائمة.
    onNavigateAppMap: (
        com.example.ui.viewmodel.AppMapOpenAction
    ) -> Unit = {}
) {
    // v1.0.29 (146): طلب وارد (رابط عميق / مشاركة نص) — يُستهلك مرة
    // واحدة عند أول تركيب، ثم تُمسح الخانة فلا يُعاد تنفيذه.
    LaunchedEffect(Unit) {
        val request = appContainer?.pendingInboundRequest
        if (request != null && request !is com.example.intents.InboundAgentRequest.None) {
            appContainer.pendingInboundRequest = null
            val target = appContainer.pendingInboundResultTarget
            appContainer.pendingInboundResultTarget = null
            if (request is com.example.intents.InboundAgentRequest.SharedDraft) {
                // نص مُشارَك من تطبيق آخر: مسودة في حقل الإدخال مع
                // تركيز ولوحة مفاتيح — لا تنفيذ قبل ضغطة إرسال علي.
                viewModel.updateInputText(request.text)
                appContainer.focusCommandInputRequests.value++
            } else {
                viewModel.handleInboundRequest(request, target)
            }
        }
        // v1.0.29 (33): فتح من إشعار كلمة التنبيه — يبدأ التقاط الصوت
        // مرة واحدة (علي قال «يا وكيل» ثم يتحدث بالأمر).
        if (appContainer?.pendingWakeRequest == true) {
            appContainer.pendingWakeRequest = false
            viewModel.startVoiceCapture()
        }
        // v1.0.29 (36): فتح من إشعار حديث اليوم — يعرض حوار حديث
        // اليوم مرة واحدة.
        if (appContainer?.pendingShowHadith == true) {
            appContainer.pendingShowHadith = false
            viewModel.showTodayHadith()
        }
    }
    val context = LocalContext.current
    // أمر سريع من الودجت: تركيز حقل الإدخال + لوحة مفاتيح فورًا.
    val commandInputFocus = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(appContainer) {
        appContainer?.focusCommandInputRequests?.collect { requests ->
            if (requests > appContainer.focusCommandInputConsumed) {
                appContainer.focusCommandInputConsumed = requests
                runCatching { commandInputFocus.requestFocus() }
                keyboardController?.show()
            }
        }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()

    // 1.0.89: طلب تنقّل خريطة التطبيق يُستهلك مرة واحدة.
    LaunchedEffect(state.appMapNavigationRequest) {
        val request = state.appMapNavigationRequest
        if (request != null) {
            onNavigateAppMap(request)
            viewModel.clearAppMapNavigationRequest()
        }
    }
    // أداء (لاغ علي 2026-12-11): نص الإدخال محلي — كل حرف كان ينسخ
    // حالة الشاشة كاملة فيعيد تركيب المحادثة والخلفية. يُزامَن للـViewModel
    // عند الإرسال/الشرح فقط، والتغيير الخارجي (اقتراح/مسح) يعيد ضبطه.
    var inputText by remember(state.inputText) { mutableStateOf(state.inputText) }
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val hasOlderMessages by viewModel.hasOlderMessages.collectAsStateWithLifecycle()
    val activeTasks by viewModel.activeTasks.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val habits by viewModel.habits.collectAsStateWithLifecycle()
    val installedAppsByPackage by viewModel.installedAppsByPackage.collectAsStateWithLifecycle()
    val isAccessibilityConnected by viewModel.isAccessibilityConnected.collectAsStateWithLifecycle()
    // v1.0.21 (N1): سجل آخر تشغيل لإعادة الجدولة بعد الإقلاع.
    val nightRunLog by viewModel.nightRunLog.collectAsStateWithLifecycle()
    val scheduledRunLog by viewModel.scheduledRunLog.collectAsStateWithLifecycle()
    // v1.0.22 (N2/N3): مفتاح الوكيل الليلي (متوقف افتراضياً).
    val nightAgentEnabled by viewModel.nightAgentEnabled.collectAsStateWithLifecycle()
    // v1.0.29 (36): حوار حديث اليوم — من إشعار الصباح.
    val hadithDialog by viewModel.hadithDialog.collectAsStateWithLifecycle()
    var showClearChatConfirmDialog by remember { mutableStateOf(false) }
    // إفصاح بارز قبل تفعيل الوصول (1.0.94).
    var showAccessibilityDisclosure by remember {
        mutableStateOf(false)
    }
    // 1.0.68: تصدير المحادثة — لقطة نص تُبنى مرة لحظة الضغط وتُعايَن
    // حرفيًا قبل المشاركة؛ رسالة تصل بعدها لا تدخل المصدَّر.
    var conversationExport by remember {
        mutableStateOf<com.example.chat.ConversationExport.Result?>(null)
    }

    // v1.0.36 (A-09): إغلاق بطاقة «العب مع الوكيل» نهائياً — يُقرأ العلم
    // المحفوظ مرة واحدة عند التركيب، ويُحفظ عند الإغلاق فلا تعود البطاقة.
    val chatUiPreferences = remember(context) { com.example.ui.ChatUiPreferences(context) }
    var playPromoDismissed by remember { mutableStateOf(chatUiPreferences.isPlayPromoDismissed()) }

    // 1.0.80 «أول خمس دقائق»: تنبيه موت خدمة مهذب مرة
    // باليوم وبطاقة صباح مرة باليوم — قرارهما في منطق
    // FirstMinutes النقي، والفحص من موثوقية الخلفية
    // القائمة عند التركيب والعودة من إعدادات النظام.
    val firstMinutesStore = remember(context) {
        com.example.onboarding.FirstMinutesStore(context)
    }
    var reliabilityInput by remember {
        mutableStateOf(
            com.example.diagnostics
                .BackgroundReliabilityProbe.probe(context)
        )
    }
    var firstMinutesTick by remember { mutableStateOf(0) }
    val lifecycleOwner =
        androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver {
                _, event ->
            if (event ==
                androidx.lifecycle.Lifecycle.Event.ON_RESUME
            ) {
                reliabilityInput = com.example.diagnostics
                    .BackgroundReliabilityProbe.probe(context)
                firstMinutesTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // 1.0.61: أوامر مفضلة مثبّتة + بحث في المحادثة.
    // المفضلة تُقرأ مرة عند التركيب وتُحفظ عند كل تغيير؛ النقر على
    // رقاقة يملأ حقل الإدخال مسودة فقط — لا تنفيذ تلقائي أبدًا.
    var favoriteCommands by remember {
        mutableStateOf(chatUiPreferences.favoriteCommands())
    }
    var favoriteToDelete by remember { mutableStateOf<String?>(null) }
    var isConversationSearchOpen by remember { mutableStateOf(false) }
    var conversationSearchQuery by remember { mutableStateOf("") }

    fun toggleFavoriteCommand(rawCommand: String) {
        if (com.example.ui.FavoriteCommands.isFavorite(favoriteCommands, rawCommand)) {
            favoriteCommands =
                com.example.ui.FavoriteCommands.remove(favoriteCommands, rawCommand)
            chatUiPreferences.saveFavoriteCommands(favoriteCommands)
            Toast.makeText(context, "أُزيل من المفضلة", Toast.LENGTH_SHORT).show()
        } else {
            val result = com.example.ui.FavoriteCommands.add(favoriteCommands, rawCommand)
            if (result is com.example.ui.FavoriteCommands.AddResult.Added) {
                favoriteCommands = result.favorites
                chatUiPreferences.saveFavoriteCommands(favoriteCommands)
            }
            Toast.makeText(
                context,
                com.example.ui.FavoriteCommands.addMessageAr(result),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // حاوية «الحالة» (v1.0.31، حكم ب): حاوية واحدة مطوية افتراضياً
    // (remember عادي — لا حاجة لحفظ الطي بين الجلسات)؛ لا حاوية أوضاع
    // في الدردشة بعد حذف الأوضاع (الأوضاع الفرعية تعيش في شريط
    // الدردشة المصغّر ومنتقي ما قبل اللعب فقط).
    var isStatusSectionExpanded by remember { mutableStateOf(false) }

    // منع تكدّس فقاعات الأخطاء المتكررة المتطابقة من السجلات القديمة
    val displayMessages = remember(messages) {
        buildList<ChatMessageEntity> {
            messages.forEach { msg ->
                val prev = lastOrNull()
                val isDuplicateError = prev != null &&
                    msg.messageType == ChatMessageType.ERROR.name &&
                    prev.messageType == ChatMessageType.ERROR.name &&
                    msg.text.trim() == prev.text.trim()
                if (!isDuplicateError) {
                    add(msg)
                }
            }
        }
    }

    val plan = (state.uiState as? CommandsUiState.PlanActive)?.plan
    val isRecording = state.isListening
    val isPaused = state.isPaused
    val isHandedOver = state.isHandedOver
    val isAnyTaskRunning = state.isAnyTaskRunning
    val canPauseOrTakeOver = state.isExecuting || state.isGameplayRunning || isHandedOver
    val showInChatExecutionBubble = isAnyTaskRunning ||
        isPaused ||
        isHandedOver ||
        (state.statusNoticeAr.isNotBlank() && state.modelConnectionStatus !is ModelConnectionStatus.Checking)
    val listState = rememberLazyListState()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceCapture()
        } else {
            viewModel.reportMicPermissionDenied()
        }
    }

    val allFilesPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.onFilePermissionSettingsReturned()
    }

    // نسخة Play (1.0.99): اختيار مجلد بـ SAF لفحصه قراءةً فقط.
    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.scanSafFolder(uri)
        } else {
            viewModel.dismissFilePermissionDialog()
        }
    }

    val recordPermissionGranted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED

    var hasInitialScrolledToBottom by remember { mutableStateOf(false) }

    // 1.0.61: بحث المحادثة يصفّي العرض فقط بمطابقة عربية متسامحة —
    // لا يمس تنفيذ الأوامر ولا الحالة الجارية، وإغلاقه يعيد الكل.
    val isSearchingConversation =
        isConversationSearchOpen && conversationSearchQuery.isNotBlank()
    val visibleMessages = remember(displayMessages, isSearchingConversation, conversationSearchQuery) {
        if (isSearchingConversation) {
            com.example.text.filterByArabicQuery(
                displayMessages, conversationSearchQuery
            ) { it.text }
        } else {
            displayMessages
        }
    }

    fun calculateTotalChatItems(): Int {
        val headerCount = if (displayMessages.isEmpty()) 2 else 1
        return headerCount +
            visibleMessages.size +
            (if (plan != null) 1 else 0) +
            (if (showInChatExecutionBubble) 1 else 0)
    }

    // الانتقال فوراً إلى آخر رسالة عند فتح المحادثة وظهور الرسائل
    LaunchedEffect(displayMessages.size) {
        if (displayMessages.isNotEmpty() && !hasInitialScrolledToBottom) {
            val total = calculateTotalChatItems()
            if (total > 0) {
                listState.scrollToItem(total - 1)
                hasInitialScrolledToBottom = true
            }
        }
    }

    // ضمان الانتقال لأسفل عند فتح أو إعادة دخول شاشة المحادثة
    LaunchedEffect(Unit) {
        if (displayMessages.isNotEmpty()) {
            val total = calculateTotalChatItems()
            if (total > 0) {
                listState.scrollToItem(total - 1)
                hasInitialScrolledToBottom = true
            }
        }
    }

    // 1.0.61: عند فتح البحث أو تغييره ترجع القائمة لأعلى حتى تظهر
    // أول نتيجة كاملة (كانت مقصوصة بموضع تمرير ما قبل التصفية).
    LaunchedEffect(isConversationSearchOpen, conversationSearchQuery) {
        if (isConversationSearchOpen) {
            runCatching { listState.scrollToItem(0) }
        }
    }

    LaunchedEffect(displayMessages.size, plan != null, showInChatExecutionBubble) {
        // أثناء البحث لا تمرير تلقائي: النتائج تبقى حيث هي.
        if (isSearchingConversation) return@LaunchedEffect
        val totalItems = calculateTotalChatItems()
        if (totalItems > 0) {
            if (!hasInitialScrolledToBottom && displayMessages.isNotEmpty()) {
                listState.scrollToItem(totalItems - 1)
                hasInitialScrolledToBottom = true
            } else {
                val layoutInfo = listState.layoutInfo
                val currentTotal = layoutInfo.totalItemsCount
                val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                val isNearBottom = currentTotal == 0 || lastVisibleIndex >= currentTotal - 4
                if (isNearBottom) {
                    listState.animateScrollToItem(totalItems - 1)
                }
            }
        }
    }

    val quickSuggestions = remember { QUICK_PRESET_COMMANDS }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1) شريط علوي: العنوان + الأساسي الظاهر (اللعب/النطق/القائمة) —
            // نُقلت من حاوية «الحالة» المطوية بعد لقطات 2026-12-11: كانت مخفية
            // خلف طيّ، والشريط العلوي فارغًا بلا وظيفة.
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                shape = aliPersonalityShape(20.dp),
                color = AppleCardSurface,
                border = aliCardBorderStroke() ?: (BorderStroke(0.75.dp, AppleSeparator.copy(alpha = 0.7f)))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "دردشة الوكيل",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = AppleTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    // 1.0.70: أزرار الشريط العلوي مباشرة بلا كبسولة
                    // داخلية — إطار واحد نظيف (تنظيف شاشة الأوامر).
                    Row(verticalAlignment = Alignment.CenterVertically) {
                            // تنظيف الواجهة (علي 2026-12-11): الأساسي فقط ظاهر
                            // (اللعب + النطق)، والثانوي (ذاكرة/سلة/مسح) في قائمة واحدة.
                            IconButton(
                                onClick = { viewModel.playLastGameOrAsk() },
                                modifier = Modifier.size(48.dp).testTag("header_take_over_play_button")
                            ) {
                                Icon(Icons.Rounded.SportsEsports, contentDescription = "تولّي اللعب", tint = AppleTeal)
                            }
                            IconButton(
                                onClick = { viewModel.toggleVoiceConversationMode() },
                                modifier = Modifier.size(48.dp).testTag("toggle_tts_button")
                            ) {
                                Icon(
                                    imageVector = if (state.voiceConversationMode) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                                    contentDescription = if (state.voiceConversationMode) "إيقاف النطق التلقائي" else "تفعيل النطق التلقائي",
                                    tint = if (state.voiceConversationMode) AppleTeal else AppleTextSecondary
                                )
                            }
                            // 1.0.61: بحث في المحادثة — قابل للطي حتى لا يزحم.
                            IconButton(
                                onClick = {
                                    isConversationSearchOpen = !isConversationSearchOpen
                                    if (!isConversationSearchOpen) {
                                        conversationSearchQuery = ""
                                    }
                                },
                                modifier = Modifier.size(48.dp).testTag("commands_search_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Search,
                                    contentDescription = if (isConversationSearchOpen) {
                                        "إغلاق بحث المحادثة"
                                    } else {
                                        "بحث في المحادثة"
                                    },
                                    tint = if (isConversationSearchOpen) {
                                        AppleTeal
                                    } else {
                                        AppleTextSecondary
                                    }
                                )
                            }
                            Box {
                                var menuOpen by remember { mutableStateOf(false) }
                                IconButton(
                                    onClick = { menuOpen = true },
                                    modifier = Modifier.size(48.dp).testTag("commands_overflow_button")
                                ) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "خيارات إضافية", tint = AppleTextSecondary)
                                }
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    DropdownMenuItem(
                                        text = { Text(if (state.narrationEnabled) "إيقاف سرد الخطوات صوتياً" else "سرد الخطوات صوتياً") },
                                        onClick = { menuOpen = false; viewModel.toggleNarration() },
                                        modifier = Modifier.testTag("toggle_narration_button")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("الذاكرة والعادات") },
                                        onClick = { menuOpen = false; viewModel.openMemoryHabitsDialog() },
                                        modifier = Modifier.testTag("open_memory_habits_button")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("سلة المهملات") },
                                        onClick = { menuOpen = false; viewModel.openTrashDialog() },
                                        modifier = Modifier.testTag("open_trash_button")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("تصدير المحادثة") },
                                        onClick = {
                                            menuOpen = false
                                            val format = java.text.SimpleDateFormat(
                                                "HH:mm - dd/MM/yyyy", java.util.Locale.US
                                            )
                                            conversationExport =
                                                com.example.chat.ConversationExport.build(
                                                    messages = messages.map { message ->
                                                        com.example.chat.ConversationExport.ExportMessage(
                                                            isUser = message.sender ==
                                                                com.example.data.local.ChatSender.USER.name,
                                                            text = message.text,
                                                            createdAtMs = message.createdAt
                                                        )
                                                    },
                                                    hasOlderUnloaded = hasOlderMessages,
                                                    exportedAtMs = System.currentTimeMillis(),
                                                    formatTime = { ms ->
                                                        format.format(java.util.Date(ms))
                                                    }
                                                )
                                        },
                                        modifier = Modifier.testTag("export_conversation_button")
                                    )
                                    if (messages.isNotEmpty()) {
                                        DropdownMenuItem(
                                            text = { Text("مسح سجل الدردشة") },
                                            onClick = { menuOpen = false; showClearChatConfirmDialog = true },
                                            modifier = Modifier.testTag("clear_chat_button")
                                        )
                                    }
                                }
                            }
                    }
                }
            }

            // 1.0.61: شريط بحث المحادثة — يظهر عند فتحه فقط، بعدّاد
            // نتائج صادق وزر مسح وزر إغلاق يعيد المحادثة كاملة.
            if (isConversationSearchOpen) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = aliPersonalityShape(20.dp),
                    color = AppleCardSurface,
                    border = aliCardBorderStroke()
                        ?: (BorderStroke(0.75.dp, AppleSeparator.copy(alpha = 0.7f)))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            OutlinedTextField(
                                value = conversationSearchQuery,
                                onValueChange = { conversationSearchQuery = it },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("conversation_search_input")
                                    .semantics {
                                        contentDescription = "بحث في المحادثة"
                                    },
                                placeholder = {
                                    Text(
                                        text = "ابحث في المحادثة...",
                                        color = AppleTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                singleLine = true,
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = AppleTextSecondary
                                    )
                                },
                                trailingIcon = if (conversationSearchQuery.isNotEmpty()) {
                                    {
                                        IconButton(
                                            onClick = { conversationSearchQuery = "" },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("conversation_search_clear")
                                        ) {
                                            Icon(
                                                Icons.Rounded.Close,
                                                contentDescription = "مسح البحث",
                                                tint = AppleTextSecondary
                                            )
                                        }
                                    }
                                } else {
                                    null
                                },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AppleTeal,
                                    unfocusedBorderColor = AppleSeparator.copy(alpha = 0.5f),
                                    focusedContainerColor = AppleCardSecondary,
                                    unfocusedContainerColor = AppleCardSecondary,
                                    focusedTextColor = AppleTextPrimary,
                                    unfocusedTextColor = AppleTextPrimary
                                ),
                                shape = aliButtonShape()
                            )
                            TextButton(
                                shape = aliButtonShape(),
                                onClick = {
                                    isConversationSearchOpen = false
                                    conversationSearchQuery = ""
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("conversation_search_close"),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Text(
                                    text = "إغلاق",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = AppleTeal
                                )
                            }
                        }
                        Text(
                            text = if (conversationSearchQuery.isBlank()) {
                                "اكتب كلمة للبحث في ${displayMessages.size} رسالة محمّلة"
                            } else {
                                "${visibleMessages.size} نتيجة من ${displayMessages.size} رسالة محمّلة"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = AppleTextSecondary,
                            modifier = Modifier
                                .padding(horizontal = 6.dp)
                                .testTag("conversation_search_count")
                        )
                    }
                }
            }

            // بطاقة التحديث الجديد عند وجود إصدار أحدث
            val updateInfo = state.updateInfo
            if (updateInfo != null && updateInfo.isUpdateAvailable && !state.isUpdateCardDismissed) {
                InAppUpdateCard(
                    info = updateInfo,
                    onUpdateClick = {
                        PermissionHelper.openExternalBrowser(context, updateInfo.apkUrl)
                    },
                    onMuteTodayClick = {
                        viewModel.muteUpdateForToday()
                    },
                    onDismissClick = {
                        viewModel.dismissUpdateCard()
                    }
                )
            }

            // 2) شريط حالة واحد مضغوط (1.0.70، تنظيف شاشة الأوامر):
            // دُمجت بطاقة تحذير إمكانية الوصول وحاوية «الحالة» هنا —
            // التحذير الحرج واضح بسطر واحد وزر إصلاح، وكل شيء جاهز
            // يعني سطرًا واحدًا؛ التفاصيل (شبكة/نموذج/ليلي/شرح
            // التحذير وإغلاقه) بالتوسيع. لا إخفاء لتحذير قائم.
            val statusStripMode = com.example.ui.CommandsCleanPolicy
                .statusStripMode(
                    isAccessibilityConnected = isAccessibilityConnected,
                    isAccessibilityAlertDismissed =
                        state.isAccessibilityAlertDismissed
                )
            val statusCritical = statusStripMode ==
                com.example.ui.CommandsCleanPolicy.StatusStripMode.CRITICAL
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("status_section"),
                shape = aliPersonalityShape(16.dp),
                color = if (statusCritical) {
                    StatusPendingContainer
                } else {
                    AppleCardSurface
                },
                border = if (statusCritical) {
                    BorderStroke(1.dp, StatusPending.copy(alpha = 0.8f))
                } else {
                    aliCardBorderStroke()
                        ?: BorderStroke(
                            0.8.dp, AppleSeparator.copy(alpha = 0.6f)
                        )
                }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccessibilityNew,
                            contentDescription = null,
                            tint = if (isAccessibilityConnected) {
                                StatusSuccess
                            } else {
                                StatusPending
                            },
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (statusCritical) {
                                // عنوان قصير يظهر كاملًا بجانب زر
                                // الإصلاح؛ الشرح الكامل بالتوسيع.
                                "إمكانية الوصول متوقفة"
                            } else {
                                "الحالة"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (statusCritical) {
                                StatusPending
                            } else {
                                AppleTextPrimary
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (!statusCritical) {
                            Text(
                                text = if (isAccessibilityConnected) {
                                    "متصل"
                                } else {
                                    "تفعيل الأذونات"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = AppleTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (statusCritical) {
                            Button(
                                border = aliAccentBorder(),
                                onClick = {
                                    // مفعّلة أصلًا في النظام
                                    // وخدمتها متوقفة: بلا حجب.
                                    // غير مفعّلة: إفصاح
                                    // وموافقة صريحة أولًا.
                                    if (PermissionHelper
                                            .isAccessibilityEnabled(
                                                context
                                            )
                                    ) {
                                        PermissionHelper
                                            .openAccessibilityServiceSettings(
                                                context
                                            )
                                    } else {
                                        showAccessibilityDisclosure =
                                            true
                                    }
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("accessibility_one_click_link"),
                                shape = aliButtonShape(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AppleTeal,
                                    contentColor = AppleOnTeal
                                ),
                                contentPadding = PaddingValues(
                                    horizontal = 14.dp
                                )
                            ) {
                                Text(
                                    text = "تفعيل",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                isStatusSectionExpanded =
                                    !isStatusSectionExpanded
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("status_section_header")
                        ) {
                            Icon(
                                imageVector = if (isStatusSectionExpanded) {
                                    Icons.Rounded.ExpandLess
                                } else {
                                    Icons.Rounded.ExpandMore
                                },
                                contentDescription = if (
                                    isStatusSectionExpanded
                                ) {
                                    "طي الحالة"
                                } else {
                                    "توسيع الحالة"
                                },
                                tint = AppleTeal,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    AnimatedVisibility(visible = isStatusSectionExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!isAccessibilityConnected) {
                                Text(
                                    text = "يُسقط النظام إذن الخدمة " +
                                        "تلقائياً بعد تثبيت التحديث. " +
                                        "فعّل خدمة «Agent ai - " +
                                        "المساعد الذكي» لتشغيل الوكيل " +
                                        "وقراءة الشاشة وتنفيذ الأوامر.",
                                    style = MaterialTheme.typography
                                        .labelSmall,
                                    color = AppleTextPrimary,
                                    softWrap = true
                                )
                                if (!state.isAccessibilityAlertDismissed) {
                                    TextButton(
                                        shape = aliButtonShape(),
                                        onClick = {
                                            viewModel
                                                .dismissAccessibilityAlert()
                                        },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag(
                                                "dismiss_accessibility_alert_button"
                                            )
                                    ) {
                                        Text(
                                            text = "إغلاق التنبيه",
                                            color = AppleTextSecondary
                                        )
                                    }
                                }
                            }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier
                            .heightIn(min = 34.dp)
                            .clickable(onClick = {
                                if (!isAccessibilityConnected) {
                                    PermissionHelper.openAccessibilityServiceSettings(context)
                                } else {
                                    onOpenPermissionsTab()
                                }
                            }),
                        shape = CircleShape,
                        color = if (isAccessibilityConnected) StatusSuccessContainer else StatusPendingContainer,
                        border = BorderStroke(
                            0.8.dp,
                            if (isAccessibilityConnected) StatusSuccess.copy(alpha = 0.75f) else StatusPending.copy(alpha = 0.75f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccessibilityNew,
                                contentDescription = "حالة إمكانية الوصول",
                                tint = if (isAccessibilityConnected) StatusSuccess else StatusPending,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (isAccessibilityConnected) "متصل" else "تفعيل الأذونات",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isAccessibilityConnected) StatusSuccess else StatusPending,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    }
                }

                NetworkConnectivityIndicator(
                    networkTier = state.networkTier,
                    queuedCommandsCount = state.queuedCommandsCount
                )

                // 1.0.90: بطاقة استئناف آمن بعد انقطاع —
                // لا استئناف تلقائي، والقرار لعلي.
                state.interruptedTaskAr?.let { interruptedAr ->
                    InterruptedTaskCard(
                        textAr = interruptedAr,
                        onResume = { viewModel.resumeInterruptedTask() },
                        onDismiss = { viewModel.dismissInterruptedTask() }
                    )
                }

                val activeError = state.activeError
                if (activeError != null) {
                    CompactErrorCard(
                        error = activeError,
                        isDetailsExpanded = state.isErrorDetailsExpanded,
                        appCheckDebugToken = state.appCheckDebugToken,
                        activeProjectId = state.activeProjectId,
                        isRetrying = state.modelConnectionStatus is ModelConnectionStatus.Checking || state.isBusyWorking,
                        onRetry = { viewModel.retryActiveError() },
                        onToggleDetails = { viewModel.toggleErrorDetailsExpanded() },
                        onDismiss = { viewModel.dismissActiveError() }
                    )
                } else {
                    ModelConnectionCard(
                        status = state.modelConnectionStatus,
                        networkTier = state.networkTier,
                        queuedCommandsCount = state.queuedCommandsCount,
                        statusNoticeAr = state.statusNoticeAr,
                        lastModelTraceAr = state.lastModelTraceAr,
                        // v1.0.27 (115/item 69, finding 125): one-line
                        // session usage summary, next to the trace.
                        modelUsageSummaryAr = state.modelUsageSummaryAr,
                        // v1.0.29 (142): per-model / per-tier breakdown
                        // (from the counter's existing data — no new
                        // counting), shown in the expanded details.
                        modelUsageBreakdownAr = state.modelUsageBreakdownAr,
                        appCheckDebugToken = state.appCheckDebugToken,
                        activeProjectId = state.activeProjectId,
                        isExpanded = state.isModelStatusExpanded,
                        onToggleExpand = { viewModel.toggleModelStatusExpanded() },
                        onCheckConnection = { viewModel.checkModelConnection() }
                    )
                }

                // v1.0.22 (N2/N3): مفتاح الوكيل الليلي + سجل آخر تشغيل ليلي.
                NightAgentToggleRow(
                    enabled = nightAgentEnabled,
                    onToggle = { viewModel.setNightAgentEnabled(it) }
                )
                NightRunLogRow(log = nightRunLog, nightEnabled = nightAgentEnabled)
                ScheduledRunLogRow(entries = scheduledRunLog)
                        }
                    }
                }
            }



            // 1.0.80: تنبيه موت الخدمة وبطاقة الصباح —
            // فوق المحادثة حتى لا يضيعا بالتمرير، وكلاهما
            // مرة باليوم كحد أقصى بقرار المنطق النقي.
            run {
                val tick = firstMinutesTick
                check(tick >= 0)
                val reliabilitySummary = com.example.diagnostics
                    .BackgroundReliability.summarize(
                        com.example.diagnostics
                            .BackgroundReliability
                            .evaluate(reliabilityInput)
                    )
                val agentWasWorking = messages.isNotEmpty() ||
                    activeTasks.isNotEmpty() ||
                    state.morningRoutineApproved
                val serviceAlert = com.example.onboarding
                    .ServiceAlertPolicy.decide(
                        criticalMissing =
                            reliabilitySummary.criticalMissing,
                        agentWasWorking = agentWasWorking,
                        optedOut =
                            firstMinutesStore.alertOptedOut(),
                        lastAlertDayKey =
                            firstMinutesStore.lastAlertDayKey(),
                        todayKey = com.example.onboarding
                            .DayKey.today()
                    )
                if (serviceAlert != null) {
                    com.example.ui.components.ServiceAlertBanner(
                        alert = serviceAlert,
                        onFix = {
                            firstMinutesStore
                                .markAlertShownToday()
                            com.example.diagnostics
                                .BackgroundReliabilityProbe
                                .openSettings(
                                    context,
                                    serviceAlert.fixTarget
                                )
                            firstMinutesTick++
                        },
                        onDismissToday = {
                            firstMinutesStore
                                .markAlertShownToday()
                            firstMinutesTick++
                        },
                        onOptOut = {
                            firstMinutesStore.setAlertOptedOut()
                            firstMinutesTick++
                        },
                        // زر أساسي واحد في المنطقة: شريط
                        // الحالة يعرض «تفعيل» أصلًا.
                        showFixButton = !statusCritical
                    )
                }
                val showMorning = com.example.onboarding
                    .MorningCardPolicy.shouldShow(
                        routineEnabledByUser =
                            state.morningRoutineApproved,
                        hourOfDay = com.example.onboarding
                            .DayKey.hourNow(),
                        dismissedDayKey = firstMinutesStore
                            .morningDismissedDayKey(),
                        todayKey = com.example.onboarding
                            .DayKey.today()
                    )
                if (showMorning) {
                    com.example.ui.components.MorningBriefCard(
                        brief = com.example.onboarding
                            .MorningCardPolicy.brief(
                                pendingTaskTitles = activeTasks
                                    .filter {
                                        !it.isCompleted &&
                                            !it.isCancelled
                                    }
                                    .map { it.title },
                                agentReady = reliabilitySummary
                                    .criticalMissing.isEmpty()
                            ),
                        onRunRoutineDraft = {
                            viewModel.updateInputText(
                                "الروتين الصباحي"
                            )
                        },
                        onDismissToday = {
                            firstMinutesStore
                                .dismissMorningToday()
                            firstMinutesTick++
                        }
                    )
                }
                // 1.0.95: احتفال أول نجاح فعلي مرة واحدة
                // مع اقتراح تالٍ يملأ الحقل فقط — لمستخدم
                // لم يُكمل الإعداد بعد، لا احتفال متأخر.
                val guidedSaved = remember(firstMinutesTick) {
                    com.example.onboarding
                        .GuidedSetupStore(context).saved()
                }
                if (com.example.onboarding.FirstSuccessPolicy
                        .shouldCelebrate(
                            outcome =
                                state.lastExecutionOutcome,
                            guidedSetupCompleted =
                                guidedSaved.completed,
                            celebrationDismissed =
                                firstMinutesStore
                                    .firstSuccessCelebrationDismissed()
                        )
                ) {
                    com.example.ui.components.FirstSuccessCard(
                        onNextSuggestionDraft = { suggestion ->
                            firstMinutesStore
                                .dismissFirstSuccessCelebration()
                            viewModel.updateInputText(suggestion)
                            firstMinutesTick++
                        },
                        onDismiss = {
                            firstMinutesStore
                                .dismissFirstSuccessCelebration()
                            firstMinutesTick++
                        }
                    )
                }
            }

            // 4) منطقة فقاعات الدردشة + الخطة النشطة + فقاعة التنفيذ الحي ضمن التدفق الطبيعي
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds(),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isSearchingConversation && visibleMessages.isEmpty()) {
                    item(key = "conversation_search_empty") {
                        ApplePanelCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "لا نتائج مطابقة",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = AppleTextPrimary
                                )
                                Text(
                                    text = "لا رسالة محمّلة تطابق «$conversationSearchQuery». " +
                                        "جرّب كلمة أخرى، أو حمّل رسائل أقدم، أو أغلق البحث " +
                                        "لرؤية المحادثة كاملة.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AppleTextSecondary,
                                    softWrap = true
                                )
                            }
                        }
                    }
                }

                if (displayMessages.isEmpty() && !isSearchingConversation) {
                    item(key = "welcome_card") {
                        ApplePanelCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "أهلاً بك في دردشة Agent ai",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = AppleTextPrimary
                                )
                                Text(
                                    text = "اكتب أمرك أو تحدّث بالصوت، وسأنفّذه خطوة بخطوة.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AppleTextSecondary,
                                    softWrap = true
                                )
                                // 1.0.80: أول خمس دقائق —
                                // جرّب فهمه وخطته قبل أي إذن.
                                com.example.ui.components
                                    .PrimaryAction(
                                        text = "جرّب أول خمس دقائق",
                                        onClick = onOpenGuidedSetup,
                                        testTag =
                                            "welcome_first_minutes"
                                    )
                            }
                        }
                    }
                }



                if (hasOlderMessages) {
                    item(key = "load_older_messages_button") {
                        OutlinedButton(
                            onClick = { viewModel.loadOlderMessages() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("load_older_messages_button"),
                            shape = aliButtonShape(),
                            border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleSeparator))
                        ) {
                            Text(
                                text = "تحميل رسائل أقدم",
                                color = AppleTeal,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                itemsIndexed(
                    visibleMessages,
                    key = { _, msg -> msg.id }
                ) { index, msg ->
                    ChatMessageBubble(
                        message = msg,
                        installedAppsByPackage = installedAppsByPackage,
                        liveActiveTasks = activeTasks,
                        onLaunchApp = remember(viewModel) { { pkg: String, label: String -> viewModel.launchAppFromChat(pkg, label) } },
                        onToggleTaskCompleted = remember(viewModel) { { id: Long, done: Boolean -> viewModel.toggleTaskCompleted(id, done) } },
                        onCancelTask = remember(viewModel) { { id: Long -> viewModel.cancelTaskById(id) } },
                        onToggleTaskPaused = remember(viewModel) { { id: Long, paused: Boolean -> viewModel.toggleTaskPaused(id, paused) } },
                        onTaskRecurrenceDays = remember(viewModel) { { id: Long, days: Set<Int> -> viewModel.setTaskRecurrenceDays(id, days) } },
                        onTaskTimeChange = remember(viewModel) { { id: Long, hour: Int, minute: Int -> viewModel.setTaskTime(id, hour, minute) } },
                        onTakeOverPlayClick = remember(viewModel) { { viewModel.playLastGameOrAsk() } },
                        onExplainFeatureClick = remember(viewModel) { { viewModel.openPlayFeatureDialog() } },
                        isFavoriteCommand = com.example.ui.FavoriteCommands
                            .isFavorite(favoriteCommands, msg.text),
                        onToggleFavoriteCommand = { toggleFavoriteCommand(it) },
                        // 1.0.70: اسم الوكيل عند تغيّر المتحدث فقط؛
                        // الأنواع الخاصة عنوانها معلومة فيظهر دائمًا.
                        showSenderHeader = com.example.ui.CommandsCleanPolicy
                            .showSenderHeader(
                                previousSender = visibleMessages
                                    .getOrNull(index - 1)?.sender,
                                sender = msg.sender,
                                isSpecialLabel = msg.messageType in setOf(
                                    ChatMessageType.STOPPED.name,
                                    ChatMessageType.SCREEN_READ.name,
                                    ChatMessageType.GAME_STATUS.name
                                )
                            )
                    )
                }

                if (plan != null) {
                    item(key = "active_plan_section") {
                        ApplePlanCard(
                            plan = plan,
                            isExecuting = state.isExecuting,
                            isPlanComplete = plan.isComplete,
                            executionMessage = state.executionTruthReportAr.orEmpty(),
                            onNewPlan = { viewModel.resetToIdle() },
                            onExecutePlan = { viewModel.executePlanStepByStep(singleStepOnly = false) },
                            onExecuteNextStep = { viewModel.executePlanStepByStep(singleStepOnly = true) },
                            onCancelExecution = { viewModel.cancelCurrentTask() }
                        )
                    }
                }

                if (showInChatExecutionBubble) {
                    item(key = "live_execution_bubble") {
                        val liveActions = remember(viewModel) {
                            ChatLiveExecutionActions(
                                onStop = { viewModel.stopCurrentTask() },
                                onCancel = { viewModel.cancelCurrentTask() },
                                onTogglePauseResume = { viewModel.togglePauseResume() },
                                onTakeOver = { viewModel.handOverControlToUser() },
                                onResumeAgent = { viewModel.resumeFromHandOver() }
                            )
                        }
                        ChatLiveExecutionBubble(
                            statusText = state.statusNoticeAr.ifBlank {
                                if (isHandedOver) "سلّمتك التحكم — اضغط «استئناف الوكيل» متى أردت المتابعة."
                                else if (isPaused) "المهمة متوقفة مؤقتاً — بانتظارك"
                                else ""
                            },
                            isPaused = isPaused,
                            isHandedOver = isHandedOver,
                            canPauseOrTakeOver = canPauseOrTakeOver,
                            doingNowAr = state.liveDoingNowAr.ifBlank { state.statusNoticeAr },
                            nextStepAr = state.liveNextStepAr,
                            waitingForUserAr = state.liveWaitingForUserAr,
                            elapsedSeconds = state.geminiElapsedSeconds,
                            timeoutSeconds = state.geminiTimeoutSeconds,
                            actions = liveActions
                        )
                    }
                }
            }

            state.activePredictiveSuggestion?.let { suggestion ->
                PredictiveSuggestionCard(
                    suggestion = suggestion,
                    onPrepareCommand = { viewModel.applyPredictiveSuggestion() },
                    onDismiss = { viewModel.dismissPredictiveSuggestion() }
                )
            }

            if (state.lastUndoableTrashRecords.isNotEmpty()) {
                UndoLastTrashBanner(
                    count = state.lastUndoableTrashRecords.size,
                    onUndo = { viewModel.undoLastTrashedBatch() },
                    onOpenTrash = { viewModel.openTrashDialog() }
                )
            }

            // 1.0.84: شفافية ربط سياق المتابعة فوق صف الأوامر.
            state.followUpNoticeAr?.let { notice ->
                com.example.ui.components.FollowUpNotice(
                    noticeAr = notice,
                    onDismiss = { viewModel.dismissFollowUpNotice() }
                )
            }

            // 1.0.85: تنبيه مراجعة العين الجديدة فوق الأوامر.
            state.planReviewNoticeAr?.let { notice ->
                com.example.ui.components.FollowUpNotice(
                    noticeAr = notice,
                    onDismiss = {
                        viewModel.dismissPlanReviewNotice()
                    },
                    dismissTextAr = "فهمت",
                    dismissDescriptionAr =
                        "إغلاق تنبيه مراجعة الخطة",
                    noticeTag = "plan_review_notice",
                    dismissTag = "plan_review_dismiss"
                )
            }

            // 1.0.89: زر فتح وجهة الخريطة بعد جواب «وين».
            state.appMapOpenAction?.let { action ->
                com.example.ui.components.AppMapOpenCard(
                    action = action,
                    onOpen = { viewModel.openAppMapAction() },
                    onDismiss = { viewModel.dismissAppMapAction() }
                )
            }

            // 1.0.83: سؤال توضيحي معلّق فوق صف الأوامر السريعة.
            state.pendingClarification?.let { pending ->
                com.example.ui.components.ClarificationCard(
                    pending = pending,
                    onAnswer = { viewModel.answerClarification(it) },
                    onDismiss = { viewModel.dismissClarification() }
                )
            }

            // 5) صف أوامر سريعة واحد (1.0.70، تنظيف شاشة الأوامر):
            // المفضلة (نجمة) والاقتراحات الجاهزة مدمجة بلا ازدواج —
            // كانت حاوية اقتراحات دائمة + رقائق مفضلة في مكانين.
            // يختفي عند الكتابة أو فتح البحث. كل رقاقة مسودة في
            // حقل الإدخال بلا تنفيذ (الاقتراحات كانت تُنفَّذ فورًا؛
            // صارت مسودة كالمفضلة — إرسال علي هو التنفيذ). ضغط
            // مطوّل على مفضلة يحذفها بتأكيد كما كان.
            val quickCommands = com.example.ui.CommandsCleanPolicy
                .mergedQuickCommands(favoriteCommands, quickSuggestions)
            if (com.example.ui.CommandsCleanPolicy.quickRowVisible(
                    inputText = inputText,
                    isSearchOpen = isConversationSearchOpen
                ) && quickCommands.isNotEmpty()
            ) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_commands_row"),
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(quickCommands, key = { it.text }) { quick ->
                        Surface(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .widthIn(max = 260.dp)
                                .combinedClickable(
                                    onClick = {
                                        inputText = quick.text
                                        viewModel.updateInputText(quick.text)
                                        runCatching {
                                            commandInputFocus.requestFocus()
                                        }
                                        keyboardController?.show()
                                    },
                                    onLongClick = {
                                        if (quick.isFavorite) {
                                            favoriteToDelete = quick.text
                                        }
                                    }
                                )
                                .semantics {
                                    contentDescription = if (quick.isFavorite) {
                                        "أمر مفضل: ${quick.text} — انقر " +
                                            "لوضعه مسودة، وضغط مطوّل لحذفه"
                                    } else {
                                        "اقتراح جاهز: ${quick.text} — " +
                                            "انقر لوضعه مسودة"
                                    }
                                }
                                .testTag(
                                    if (quick.isFavorite) {
                                        "favorite_chip_${quick.text}"
                                    } else {
                                        "preset_chip_${quick.text}"
                                    }
                                ),
                            shape = aliChipShape(),
                            color = AppleCardSecondary,
                            border = aliCardBorderStroke()
                                ?: (BorderStroke(
                                    0.75.dp,
                                    AppleSeparator.copy(alpha = 0.65f)
                                ))
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    horizontal = 12.dp, vertical = 12.dp
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (quick.isFavorite) {
                                        Icons.Rounded.Star
                                    } else {
                                        Icons.Rounded.AutoAwesome
                                    },
                                    contentDescription = null,
                                    tint = AppleTeal,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = quick.text,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AppleTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 6) شريط إدخال الصوت والكتابة السفلي بأسلوب iMessage
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                shape = aliPersonalityShape(24.dp),
                color = AppleCardSurface,
                border = BorderStroke(
                    0.9.dp,
                    if (isRecording) StatusCancelled else AppleSeparator.copy(alpha = 0.75f)
                )
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                    if (isRecording) {
                        Text(
                            text = if (state.partialTranscript.isNotBlank()) {
                                "أسمعك: ${state.partialTranscript}"
                            } else if (state.voicePhaseAr.isNotBlank()) {
                                state.voicePhaseAr +
                                    " — اضغط زر الإيقاف لإنهاء التسجيل"
                            } else {
                                "جارٍ الاستماع... اضغط زر الإيقاف لإنهاء التسجيل"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusCancelled,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }

                    // v1.0.35 (U-15, Ali 2026-12-08: «التحسين يكون ايضا ينقل
                    // الازرار لمكان افضل وارتب وشكل افضل»): زر «شرح ذكي»
                    // انتقل من داخل صف الإدخال — حيث كان يضيّق حقل الكتابة
                    // إلى ~116dp عند 360dp — إلى صفّ خاص به فوق الحقل، بمحاذاة
                    // البداية. ما زال زراً واحداً يستخدم الإدخال الرئيسي نفسه
                    // (onClick وenabled بلا أي تغيير)، وصار حقل الكتابة
                    // يمتد على كامل عرض الصف مع الميكروفون والإرسال فقط.
                    // v1.0.31 (§7.1.5): زر «شرح ذكي» واحد يستخدم الإدخال
                    // الرئيسي (لا حقل خاص به).
                    // تنظيف الواجهة: «شرح ذكي» يظهر فقط عند وجود نص، لا صف فارغ دائم.
                    if (inputText.isNotBlank()) Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.Start
                    ) {
                        Button(
                            border = aliAccentBorder(),
                            onClick = { viewModel.explainSmart(inputText) },
                            enabled = inputText.isNotBlank() && !isAnyTaskRunning,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("smart_explain_button"),
                            shape = aliButtonShape(),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppleCardSecondary,
                                contentColor = AppleTeal,
                                disabledContainerColor = AppleCardSecondary,
                                disabledContentColor = AppleTextSecondary
                            )
                        ) {
                            Text(
                                text = stringResource(R.string.smart_explain_title),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (isRecording) {
                                    viewModel.stopVoiceCapture()
                                } else if (recordPermissionGranted) {
                                    viewModel.startVoiceCapture()
                                } else {
                                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            enabled = !isAnyTaskRunning || isRecording,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("voice_capture_button"),
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = if (isRecording) StatusCancelledContainer else AppleCardSecondary,
                                contentColor = if (isRecording) StatusCancelled else AppleTextPrimary
                            )
                        ) {
                            Icon(
                                imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = if (isRecording) "إيقاف التسجيل" else "التحدث بالصوت"
                            )
                        }

                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(commandInputFocus)
                                .testTag("chat_text_input"),
                            placeholder = {
                                Text(
                                    text = "اكتب رسالتك أو أمرك...",
                                    color = AppleTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            singleLine = false,
                            maxLines = 3,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (inputText.isNotBlank() && !isAnyTaskRunning) {
                                        viewModel.updateInputText(inputText)
                                        viewModel.analyzeAndPlanCommand()
                                    }
                                }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AppleTeal,
                                unfocusedBorderColor = AppleSeparator.copy(alpha = 0.5f),
                                focusedContainerColor = AppleCardSecondary,
                                unfocusedContainerColor = AppleCardSecondary,
                                focusedTextColor = AppleTextPrimary,
                                unfocusedTextColor = AppleTextPrimary
                            ),
                            shape = aliButtonShape()
                        )

                        // v1.0.31 (§7.3.1): أثناء تنفيذ أي مهمة يتحول زر
                        // الإرسال إلى زر إيقاف — هو الإيقاف الوحيد الظاهر.
                        if (isAnyTaskRunning) {
                            Surface(
                                border = aliCardBorderStroke(),
                                shape = CircleShape,
                                color = StatusCancelledContainer
                            ) {
                                IconButton(
                                    onClick = { viewModel.stopCurrentTask() },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("stop_active_task_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Stop,
                                        contentDescription = "إيقاف المهمة",
                                        tint = StatusCancelled
                                    )
                                }
                            }
                        } else {
                            Surface(
                                border = aliCardBorderStroke(),
                                shape = CircleShape,
                                color = if (inputText.isNotBlank()) {
                                    AppleTeal
                                } else {
                                    AppleCardSecondary
                                }
                            ) {
                                IconButton(
                                    onClick = {
                                        viewModel.updateInputText(inputText)
                                        viewModel.analyzeAndPlanCommand()
                                    },
                                    enabled = inputText.isNotBlank(),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("chat_send_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "إرسال",
                                        tint = if (inputText.isNotBlank()) {
                                            AppleOnTeal
                                        } else {
                                            AppleTextSecondary
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 1.0.61: تأكيد حذف أمر مفضل (ضغط مطوّل على رقاقته).
    favoriteToDelete?.let { favorite ->
        AlertDialog(
            shape = aliPersonalityShape(28.dp),
            onDismissRequest = { favoriteToDelete = null },
            containerColor = AppleCardSurface,
            titleContentColor = AppleTextPrimary,
            textContentColor = AppleTextPrimary,
            title = {
                Text(
                    text = "حذف من المفضلة؟",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "«${com.example.ui.FavoriteCommands.clean(favorite)}» " +
                        "سيُحذف من رقائق الأوامر السريعة. الأمر نفسه في " +
                        "المحادثة لا يتأثر.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    border = aliAccentBorder(),
                    shape = aliButtonShape(),
                    onClick = {
                        favoriteCommands = com.example.ui.FavoriteCommands
                            .remove(favoriteCommands, favorite)
                        chatUiPreferences.saveFavoriteCommands(favoriteCommands)
                        favoriteToDelete = null
                        Toast.makeText(context, "حُذف من المفضلة", Toast.LENGTH_SHORT)
                            .show()
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("confirm_delete_favorite"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StatusCancelled,
                        contentColor = Color.White
                    )
                ) {
                    Text("حذف", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    shape = aliButtonShape(),
                    onClick = { favoriteToDelete = null },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("cancel_delete_favorite"),
                    border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleSeparator))
                ) {
                    Text("إلغاء", color = AppleTextPrimary)
                }
            }
        )
    }

    state.pendingApprovalStep?.let { step ->
        SensitiveStepApprovalDialog(
            step = step,
            fullPlan = state.pendingApprovalPlan,
            nextStep = state.pendingApprovalNextStep,
            // v1.0.27 (117): graduated consent — «مرة» is the default
            // confirm button; the session/always buttons appear only
            // when the gate offered them for this step.
            showGraduatedOptions = state.pendingApprovalGraduatedOptions,
            graduatedScopeAr = state.pendingApprovalGraduatedScopeAr,
            onApproveForSession = { viewModel.resolveApproval(true, ApprovalScope.SESSION) },
            onApproveAlways = { viewModel.resolveApproval(true, ApprovalScope.ALWAYS) },
            onApprove = { viewModel.resolveApproval(true) },
            onReject = { viewModel.resolveApproval(false) }
        )
    }

    // v1.0.29 (36): حوار حديث اليوم — من إشعار الصباح.
    hadithDialog?.let { hadith ->
        HadithOfDayDialog(
            hadith = hadith,
            onDismiss = { viewModel.dismissHadithDialog() }
        )
    }

    // حوار موافقة التثبيت الصريح (v1.0.23 — المنفّذ العام): الاسم + الحزمة +
    // «من Play Store» قبل أي خطوة تثبيت. الرفض أو الإغلاق = إلغاء، بلا تنفيذ.
    state.pendingInstallConsent?.let { consent ->
        AlertDialog(
            shape = aliPersonalityShape(28.dp),
            onDismissRequest = { viewModel.declineInstallConsent() },
            containerColor = AppleCardSurface,
            titleContentColor = AppleTextPrimary,
            textContentColor = AppleTextPrimary,
            title = {
                Text(
                    text = "تأكيد تثبيت تطبيق",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = consent.consentTextAr,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    border = aliAccentBorder(),
                    shape = aliButtonShape(),
                    onClick = { viewModel.confirmInstallConsent() },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("confirm_install_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StatusCancelled,
                        contentColor = Color.White
                    )
                ) {
                    Text("نعم، ثبّته", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    shape = aliButtonShape(),
                    onClick = { viewModel.declineInstallConsent() },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("cancel_install_button"),
                    border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleSeparator))
                ) {
                    Text("إلغاء", color = AppleTextPrimary)
                }
            }
        )
    }

    conversationExport?.let { export ->
        com.example.ui.components.ConversationExportDialog(
            previewText = export.text,
            isEmpty = export.isEmpty,
            onShare = {
                val send = android.content.Intent(
                    android.content.Intent.ACTION_SEND
                ).apply {
                    type = "text/plain"
                    putExtra(
                        android.content.Intent.EXTRA_SUBJECT,
                        "محادثة Agent ai"
                    )
                    putExtra(android.content.Intent.EXTRA_TEXT, export.text)
                }
                runCatching {
                    context.startActivity(
                        android.content.Intent.createChooser(
                            send, "مشاركة المحادثة"
                        )
                    )
                }
            },
            onDismiss = { conversationExport = null }
        )
    }

    if (showAccessibilityDisclosure) {
        com.example.ui.components.AccessibilityDisclosureDialog(
            onConsent = {
                showAccessibilityDisclosure = false
                PermissionHelper.openAccessibilityServiceSettings(
                    context
                )
            },
            onDismiss = {
                showAccessibilityDisclosure = false
            }
        )
    }

    if (showClearChatConfirmDialog) {
        AlertDialog(
            shape = aliPersonalityShape(28.dp),
            onDismissRequest = { showClearChatConfirmDialog = false },
            containerColor = AppleCardSurface,
            titleContentColor = StatusCancelled,
            textContentColor = AppleTextPrimary,
            title = {
                Text(
                    text = "تأكيد مسح سجل الدردشة",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "سيتم حذف جميع رسائل المحادثة الحالية نهائياً ولا يمكن استعادتها. هل تريد المتابعة؟",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    border = aliAccentBorder(),
                    shape = aliButtonShape(),
                    onClick = {
                        showClearChatConfirmDialog = false
                        viewModel.clearChatHistory()
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("confirm_clear_chat_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StatusCancelled,
                        contentColor = Color.White
                    )
                ) {
                    Text("نعم، امسح الدردشة", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    shape = aliButtonShape(),
                    onClick = { showClearChatConfirmDialog = false },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("cancel_clear_chat_button"),
                    border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleSeparator))
                ) {
                    Text("إلغاء", color = AppleTextPrimary)
                }
            }
        )
    }

    state.pendingTaskCancelConfirmation?.let { taskToCancel ->
        AlertDialog(
            shape = aliPersonalityShape(28.dp),
            onDismissRequest = { viewModel.dismissTaskCancellationConfirmation() },
            containerColor = AppleCardSurface,
            titleContentColor = StatusPending,
            textContentColor = AppleTextPrimary,
            title = {
                Text(
                    text = "تأكيد إلغاء التذكير أو المهمة",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "هل تريد بالتأكيد إلغاء «${taskToCancel.title}»؟",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    border = aliAccentBorder(),
                    shape = aliButtonShape(),
                    onClick = { viewModel.confirmTaskCancellation() },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("confirm_cancel_task_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StatusCancelled,
                        contentColor = Color.White
                    )
                ) {
                    Text("تأكيد الإلغاء", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    shape = aliButtonShape(),
                    onClick = { viewModel.dismissTaskCancellationConfirmation() },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("dismiss_cancel_task_button"),
                    border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleSeparator))
                ) {
                    Text("إبقاء العنصر", color = AppleTextPrimary)
                }
            }
        )
    }

    if (state.showPlayFeatureDialog) {
        PlayFeatureInfoDialog(
            onDismiss = { viewModel.dismissPlayFeatureDialog() },
            onStartGameplay = {
                viewModel.dismissPlayFeatureDialog()
                viewModel.playLastGameOrAsk()
            },
            onOpenPermissions = {
                viewModel.dismissPlayFeatureDialog()
                onOpenPermissionsTab()
            }
        )
    }

    if (state.showFilePermissionDialog) {
        FilePermissionExplanationDialog(
            onRequestAllFilesPermission = {
                allFilesPermissionLauncher.launch(PermissionHelper.buildAllFilesAccessIntent(context))
            },
            onContinueScopedStorage = {
                viewModel.continueFileScanWithScopedFallback()
            },
            onDismiss = {
                viewModel.dismissFilePermissionDialog()
            },
            onPickSafFolder = {
                safFolderLauncher.launch(null)
            }
        )
    }

    state.currentPendingFileBatch?.let { batch ->
        FileCleanupBatchApprovalDialog(
            batch = batch,
            onConfirmBatch = { viewModel.approveCurrentFileBatch() },
            onCancelBatch = { viewModel.skipOrCancelCurrentFileBatch() }
        )
    }

    if (state.showTrashDialog) {
        FileTrashDialog(
            items = state.trashItems,
            onRestoreItem = { id -> viewModel.restoreTrashItem(id) },
            onPermanentDeleteItem = { id -> viewModel.permanentlyDeleteTrashItem(id) },
            onRestoreAll = { viewModel.restoreAllTrashItems() },
            onEmptyTrash = { viewModel.emptyTrashPermanently() },
            onDismiss = { viewModel.dismissTrashDialog() }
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

    if (state.pendingMorningRoutineApproval) {
        MorningRoutineApprovalDialog(
            onApprove = { viewModel.approveMorningRoutine() },
            onDismiss = { viewModel.dismissMorningRoutineApproval() }
        )
    }

    if (state.showMemoryHabitsDialog) {
        MemoryAndHabitsDialog(
            memories = memories,
            habits = habits,
            isPrivacyModeEnabled = state.isPrivacyModeEnabled,
            predictiveLearningEnabled = state.predictiveLearningEnabled,
            morningRoutineApproved = state.morningRoutineApproved,
            onTogglePredictiveLearning = { viewModel.setPredictiveLearningEnabled(it) },
            onResetMorningRoutineApproval = { viewModel.resetMorningRoutineApproval() },
            onForgetMemoryFact = { id -> viewModel.forgetMemoryFact(id) },
            onClearAllMemory = { viewModel.clearAllUserMemory() },
            onClearAllHabits = { viewModel.clearAllHabits() },
            onDismiss = { viewModel.dismissMemoryHabitsDialog() }
        )
    }
}

@Composable
private fun CompactErrorCard(
    error: CompactErrorState,
    isDetailsExpanded: Boolean,
    appCheckDebugToken: String,
    activeProjectId: String,
    isRetrying: Boolean,
    onRetry: () -> Unit,
    onToggleDetails: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("compact_error_card"),
        shape = aliPersonalityShape(14.dp),
        color = StatusCancelledContainer,
        border = BorderStroke(1.5.dp, StatusCancelled)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = StatusCancelled,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = error.titleAr,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = StatusCancelled,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("error_dismiss_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "إغلاق التنبيه",
                        tint = AppleTextSecondary
                    )
                }
            }

            Text(
                text = error.summaryAr,
                style = MaterialTheme.typography.labelSmall,
                color = AppleTextPrimary,
                softWrap = true
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = aliPersonalityShape(12.dp),
                color = AppleBgNavy.copy(alpha = 0.6f),
                border = aliCardBorderStroke() ?: (BorderStroke(1.dp, AppleSeparator.copy(alpha = 0.55f)))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        border = aliAccentBorder(),
                        onClick = onRetry,
                        enabled = !isRetrying,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("error_retry_button"),
                        shape = aliButtonShape(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppleTeal,
                            contentColor = AppleOnTeal
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "إعادة المحاولة",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    if (error.technicalDetails.isNotBlank() || (BuildConfig.DEBUG && error.isAppCheckDebugError)) {
                        OutlinedButton(
                            onClick = onToggleDetails,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("error_details_toggle_button"),
                            shape = aliButtonShape(),
                            border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleSeparator)),
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) {
                            Icon(
                                imageVector = if (isDetailsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = AppleTealSoft,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (isDetailsExpanded) "إخفاء" else "التفاصيل",
                                color = AppleTealSoft,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = isDetailsExpanded) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (error.technicalDetails.isNotBlank()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = aliPersonalityShape(8.dp),
                            color = AppleBgNavy,
                            border = aliCardBorderStroke() ?: (BorderStroke(1.dp, AppleSeparator))
                        ) {
                            Text(
                                text = error.technicalDetails,
                                style = MaterialTheme.typography.labelSmall,
                                color = AppleTealSoft,
                                softWrap = true,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (BuildConfig.DEBUG && error.isAppCheckDebugError && appCheckDebugToken.isNotBlank()) {
                        DebugAppCheckTokenBox(
                            appCheckDebugToken = appCheckDebugToken,
                            activeProjectId = activeProjectId
                        )
                    }
                }
            }
        }
    }
}

private data class NetworkIndicatorStyle(
    val bgColor: Color,
    val borderColor: Color,
    val contentColor: Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val labelText: String
)

@Composable
fun NetworkConnectivityIndicator(
    networkTier: NetworkTier,
    queuedCommandsCount: Int,
    modifier: Modifier = Modifier
) {
    val style = when (networkTier) {
        NetworkTier.OFFLINE -> NetworkIndicatorStyle(
            bgColor = StatusCancelledContainer,
            borderColor = StatusCancelled.copy(alpha = 0.7f),
            contentColor = StatusCancelled,
            icon = Icons.Rounded.WifiOff,
            labelText = "غير متصل بالشبكة — الأوامر المحلية تعمل فوراً"
        )
        NetworkTier.WEAK_E_2G -> NetworkIndicatorStyle(
            bgColor = StatusPendingContainer,
            borderColor = StatusPending.copy(alpha = 0.75f),
            contentColor = StatusPending,
            icon = Icons.Rounded.SignalCellularAlt,
            labelText = "اتصال ضعيف (E/2G) — الوضع الخفيف Lite أولاً ومهلة 15ث"
        )
        NetworkTier.NORMAL -> NetworkIndicatorStyle(
            bgColor = AppleCardSurface,
            borderColor = AppleSeparator.copy(alpha = 0.55f),
            contentColor = StatusSuccess,
            icon = Icons.Rounded.Wifi,
            labelText = "الشبكة متصلة"
        )
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("network_connectivity_indicator"),
        shape = aliPersonalityShape(12.dp),
        color = style.bgColor,
        border = BorderStroke(0.8.dp, style.borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = style.icon,
                    contentDescription = style.labelText,
                    tint = style.contentColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = style.labelText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = style.contentColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (queuedCommandsCount > 0) {
                Spacer(Modifier.width(8.dp))
                Surface(
                    modifier = Modifier.testTag("queued_commands_badge"),
                    shape = CircleShape,
                    color = AppleCardSecondary,
                    border = BorderStroke(0.8.dp, StatusPending.copy(alpha = 0.75f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = "في الطابور",
                            tint = StatusPending,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "في الطابور: $queuedCommandsCount",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusPending,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ModelConnectionCard(
    status: ModelConnectionStatus,
    networkTier: NetworkTier = NetworkTier.NORMAL,
    queuedCommandsCount: Int = 0,
    statusNoticeAr: String,
    lastModelTraceAr: String,
    // v1.0.27 (115/item 69, finding 125): one-line session usage
    // summary; trailing defaulted so existing call sites keep
    // compiling. Blank until the first model call.
    modelUsageSummaryAr: String = "",
    // v1.0.29 (142): per-model / per-tier breakdown lines (from the
    // counter's existing data — no new counting). Shown in the expanded
    // details under the summary; blank until the first model call.
    modelUsageBreakdownAr: String = "",
    appCheckDebugToken: String,
    activeProjectId: String,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onCheckConnection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = when (status) {
        is ModelConnectionStatus.Connected -> StatusSuccess
        is ModelConnectionStatus.Checking -> AppleTeal
        is ModelConnectionStatus.Disconnected -> StatusCancelled
        ModelConnectionStatus.NotChecked -> AppleSeparator
    }

    val containerColor = when (status) {
        is ModelConnectionStatus.Connected -> StatusSuccessContainer
        is ModelConnectionStatus.Checking -> AppleCardSurface
        is ModelConnectionStatus.Disconnected -> StatusCancelledContainer
        ModelConnectionStatus.NotChecked -> AppleCardSurface
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("model_connection_card"),
        shape = aliPersonalityShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (status) {
                        is ModelConnectionStatus.Connected -> {
                            Icon(
                                imageVector = Icons.Rounded.CloudDone,
                                contentDescription = "متصل",
                                tint = StatusSuccess,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = if (networkTier == NetworkTier.WEAK_E_2G) {
                                        "متصل — وضع E/2G الخفيف (Lite أولاً)"
                                    } else {
                                        "النموذج متصل (Gemini 3.8 Flash)"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = StatusSuccess,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (lastModelTraceAr.isNotBlank()) {
                                        lastModelTraceAr
                                    } else {
                                        "زمن الاستجابة: ${status.latencyMs}ms"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AppleTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                // v1.0.27 (115/item 69, finding 125):
                                // session usage, next to the trace;
                                // hidden until the first model call.
                                if (modelUsageSummaryAr.isNotBlank()) {
                                    Text(
                                        text = modelUsageSummaryAr,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AppleTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        is ModelConnectionStatus.Checking -> {
                            AliCircularProgress(
                                size = 18.dp,
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = statusNoticeAr.ifBlank { "جارٍ فحص اتصال النموذج بـ Gemini..." },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = AppleTeal,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        is ModelConnectionStatus.Disconnected -> {
                            Icon(
                                imageVector = Icons.Rounded.CloudOff,
                                contentDescription = "غير متصل",
                                tint = StatusCancelled,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = status.category.titleAr,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = StatusCancelled,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (queuedCommandsCount > 0) {
                                        "أوامر محفوظة في الطابور: $queuedCommandsCount"
                                    } else {
                                        "اضغط «التفاصيل» أو أعد الفحص"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AppleTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        ModelConnectionStatus.NotChecked -> {
                            Icon(
                                imageVector = Icons.Rounded.CloudQueue,
                                contentDescription = "لم يفحص",
                                tint = AppleTextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = if (networkTier == NetworkTier.WEAK_E_2G) {
                                    "وضع E/2G الخفيف جاهز (Lite أولاً)"
                                } else {
                                    "اتصال النموذج لم يُفحص بعد"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = AppleTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(Modifier.width(6.dp))

                Surface(
                    shape = aliPersonalityShape(10.dp),
                    color = AppleBgNavy.copy(alpha = 0.65f),
                    border = aliCardBorderStroke() ?: (BorderStroke(1.dp, AppleSeparator.copy(alpha = 0.6f)))
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onCheckConnection,
                            enabled = status !is ModelConnectionStatus.Checking,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("check_model_connection_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "فحص اتصال النموذج",
                                tint = AppleTeal,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        IconButton(
                            onClick = onToggleExpand,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("toggle_model_connection_details_button")
                        ) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (isExpanded) "إخفاء التفاصيل" else "عرض التفاصيل",
                                tint = AppleTextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (status is ModelConnectionStatus.Disconnected) {
                        Text(
                            text = status.explanationAr,
                            style = MaterialTheme.typography.labelSmall,
                            color = AppleTextPrimary,
                            softWrap = true
                        )
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = aliPersonalityShape(8.dp),
                            color = AppleBgNavy,
                            border = aliCardBorderStroke() ?: (BorderStroke(1.dp, AppleSeparator))
                        ) {
                            Text(
                                text = status.exactError,
                                style = MaterialTheme.typography.labelSmall,
                                color = AppleTealSoft,
                                softWrap = true,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    } else if (status is ModelConnectionStatus.Connected) {
                        Text(
                            text = status.detailsAr,
                            style = MaterialTheme.typography.labelSmall,
                            color = AppleTextPrimary,
                            softWrap = true
                        )
                    }

                    if (lastModelTraceAr.isNotBlank()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = aliPersonalityShape(8.dp),
                            color = AppleBgNavy,
                            border = aliCardBorderStroke() ?: (BorderStroke(1.dp, AppleSeparator))
                        ) {
                            Text(
                                text = lastModelTraceAr,
                                style = MaterialTheme.typography.labelSmall,
                                color = AppleTealSoft,
                                softWrap = true,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }

                    // v1.0.27 (115/item 69, finding 125): session usage,
                    // next to the trace in the expanded details too.
                    if (modelUsageSummaryAr.isNotBlank()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = aliPersonalityShape(8.dp),
                            color = AppleBgNavy,
                            border = aliCardBorderStroke() ?: (BorderStroke(1.dp, AppleSeparator))
                        ) {
                            Text(
                                text = modelUsageSummaryAr,
                                style = MaterialTheme.typography.labelSmall,
                                color = AppleTealSoft,
                                softWrap = true,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }

                    // v1.0.29 (142): per-model / per-tier breakdown — one
                    // line per model then per tier, most-used first. Same
                    // Surface as the summary; softWrap (no maxLines) so a
                    // long model name wraps at word boundaries, never
                    // mid-word (text-wrap-guard).
                    if (modelUsageBreakdownAr.isNotBlank()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = aliPersonalityShape(8.dp),
                            color = AppleBgNavy,
                            border = aliCardBorderStroke() ?: (BorderStroke(1.dp, AppleSeparator))
                        ) {
                            Text(
                                text = modelUsageBreakdownAr,
                                style = MaterialTheme.typography.labelSmall,
                                color = AppleTealSoft,
                                softWrap = true,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }

                    if (BuildConfig.DEBUG && appCheckDebugToken.isNotBlank()) {
                        DebugAppCheckTokenBox(
                            appCheckDebugToken = appCheckDebugToken,
                            activeProjectId = activeProjectId
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DebugAppCheckTokenBox(
    appCheckDebugToken: String,
    activeProjectId: String
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    Surface(
        shape = aliPersonalityShape(8.dp),
        color = AppleBgNavy,
        border = aliCardBorderStroke() ?: (BorderStroke(1.dp, AppleSeparator))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        tint = AppleTeal,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "رمز تصحيح App Check (المعاينة):",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = AppleTeal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    border = aliAccentBorder(),
                    onClick = {
                        clipboardManager.setText(AnnotatedString(appCheckDebugToken))
                        Toast.makeText(context, "تم نسخ رمز التصحيح إلى الحافظة", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("copy_debug_token_button"),
                    shape = aliButtonShape(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppleTeal,
                        contentColor = AppleOnTeal
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "نسخ",
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "نسخ الرمز",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Surface(
                border = aliCardBorderStroke(),
                shape = aliPersonalityShape(8.dp),
                color = AppleCardSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = appCheckDebugToken,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = AppleTealSoft,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }

            val displayProject = if (activeProjectId.isNotBlank() && activeProjectId != "gen-lang-client-0140553990") {
                "gen-lang-client-0140553990 (المشروع الحالي: $activeProjectId)"
            } else {
                "gen-lang-client-0140553990"
            }

            Text(
                text = "لتفعيل ردود Gemini في المعاينة:\n1. افتح Firebase Console للمشروع: $displayProject\n2. اذهب إلى App Check ثم Apps ثم com.aistudio.phoneagent.wakeel\n3. اضغط «Manage debug tokens» وألصق هذا الرمز ثم احفظ.",
                style = MaterialTheme.typography.labelSmall,
                color = AppleTextSecondary,
                softWrap = true
            )
        }
    }
}

@Composable
private fun UndoLastTrashBanner(
    count: Int,
    onUndo: () -> Unit,
    onOpenTrash: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("undo_last_trash_banner"),
        shape = aliPersonalityShape(14.dp),
        color = StatusPendingContainer,
        border = BorderStroke(1.dp, StatusPending.copy(alpha = 0.7f))
    ) {
        // v1.0.35 (U-16, Ali 2026-12-08: «التحسين يكون ايضا ينقل الازرار
        // لمكان افضل وارتب وشكل افضل»): الزرّان انتقلا من صفّ واحد مع الرسالة
        // — حيث كانا يضيّقانها — إلى صفّ خاص بهما تحت الرسالة، بمحاذاة النهاية.
        // الرسالة صارت بعرض كامل؛ الزرّان نفسيهما (تراجع / السلة) بلا تغيير.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "نُقل $count عنصر إلى سلة 7 أيام",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = AppleTextPrimary,
                modifier = Modifier.fillMaxWidth(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
            Button(
                border = aliAccentBorder(),
                onClick = onUndo,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("undo_last_trash_button"),
                shape = aliButtonShape(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppleTeal,
                    contentColor = AppleOnTeal
                ),
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("تراجع", fontWeight = FontWeight.Bold, maxLines = 1)
            }
            OutlinedButton(
                onClick = onOpenTrash,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("banner_open_trash_button"),
                shape = aliButtonShape(),
                border = aliAccentBorder() ?: (BorderStroke(0.8.dp, AppleSeparator)),
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) {
                Text("السلة", color = AppleTeal, maxLines = 1)
            }
            }
        }
    }
}

@Composable
fun InAppUpdateCard(
    info: com.example.update.AppUpdateInfo,
    onUpdateClick: () -> Unit,
    onMuteTodayClick: () -> Unit,
    onDismissClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("in_app_update_card"),
        shape = aliPersonalityShape(16.dp),
        color = StatusSuccessContainer,
        border = BorderStroke(1.2.dp, StatusSuccess.copy(alpha = 0.85f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "تحديث جديد",
                        tint = StatusSuccess,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "يوجد تحديث جديد ${info.latestVersion}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = StatusSuccess,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onDismissClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("dismiss_update_card_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "إغلاق التنبيه",
                        tint = AppleTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Text(
                text = info.changelogLine,
                style = MaterialTheme.typography.labelSmall,
                color = AppleTextPrimary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    border = aliAccentBorder(),
                    onClick = onUpdateClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("update_action_button"),
                    shape = aliButtonShape(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppleTeal,
                        contentColor = AppleOnTeal
                    )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "تحديث",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onMuteTodayClick,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("mute_update_today_button"),
                    shape = aliButtonShape(),
                    border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleSeparator))
                ) {
                    Text(
                        text = "لا تذكرني اليوم",
                        color = AppleTeal,
                        maxLines = 1
                    )
                }
            }
        }
    }
}



/**
 * v1.0.22 (N2/N3): مفتاح «الوكيل الليلي» داخل حاوية «الحالة» — متوقف
 * افتراضياً حتى يفعّله علي بنفسه؛ التفعيل يجدول فحص 03:00 والعمل الليلي،
 * والإيقاف يلغيهما.
 */
@Composable
private fun NightAgentToggleRow(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("night_agent_toggle_row"),
        shape = aliPersonalityShape(12.dp),
        color = AppleCardSecondary,
        border = aliCardBorderStroke() ?: (BorderStroke(0.8.dp, AppleSeparator.copy(alpha = 0.6f)))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "الوكيل الليلي",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = AppleTextPrimary
                )
                Text(
                    text = if (enabled) {
                        "مفعّل — فحص التذكيرات 03:00، وتجهيز ملخص اليوم وفحص " +
                            "التحديث ~04:00. بلا إشعارات ليلية."
                    } else {
                        "متوقف — لا عمل ليلي حتى تفعّله. التذكيرات بعد الإقلاع " +
                            "تعمل دائماً دون هذا المفتاح."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = AppleTextSecondary
                )
            }
            AliSwitch(
                checked = enabled,
                onCheckedChange = onToggle,
                contentDescription = "الوكيل الليلي"
            )
        }
    }
}

/**
 * v1.0.22 (N2/N3): صف صغير داخل حاوية «الحالة» يعرض سجل آخر تشغيل ليلي
 * — بصدق: إن كان الوكيل متوقفاً يظهر ذلك، وإن كان مفعّلاً ولم يعمل
 * الليلة يظهر «لم يعمل الليلة» بدل رقم كاذب، وإن عمل يعرض نتيجة كل
 * مهمة (N1 إعادة الجدولة، N2 الملخص، N3 التحديث)، وإن سُحب إذن المنبه
 * الدقيق يظهر تنبيه بذلك.
 */
@Composable
private fun NightRunLogRow(
    log: NightRunLog,
    nightEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val ranTonight = log.hasRun &&
        NightDates.isSameLocalDay(log.lastRunAtMillis, System.currentTimeMillis())
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("night_run_log_row"),
        shape = aliPersonalityShape(12.dp),
        color = AppleCardSecondary,
        border = aliCardBorderStroke() ?: (BorderStroke(0.8.dp, AppleSeparator.copy(alpha = 0.6f)))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = "سجل الوكيل الليلي",
                tint = AppleTeal,
                modifier = Modifier.size(16.dp)
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "الوكيل الليلي — آخر تشغيل",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = AppleTextPrimary
                )
                Text(
                    text = when {
                        !nightEnabled -> "متوقف — فعّل «الوكيل الليلي» من المفتاح أعلاه " +
                            "ليعمل فحص 03:00 وتجهيز ملخص اليوم وفحص التحديث ليلاً."
                        !ranTonight -> "لم يعمل الليلة بعد — سيعمل عند 03:00 إن كان " +
                            "الهاتف يعمل. إن لم يعمل، تحقق من التشغيل التلقائي " +
                            "وإعفاء البطارية."
                        else -> {
                            val time = SimpleDateFormat("dd/MM HH:mm", Locale("ar"))
                                .format(Date(log.lastRunAtMillis))
                            "آخر تشغيل $time — أُعيدت جدولة ${log.rescheduledCount} · " +
                                "فائت ${log.missedCount} · تم تخطيه ${log.skippedCount}"
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = AppleTextSecondary
                )
                if (ranTonight && log.hasSummary) {
                    val preparedTime = SimpleDateFormat("HH:mm", Locale("ar"))
                        .format(Date(log.summaryPreparedAtMillis))
                    Text(
                        text = "ملخص اليوم مُجهز $preparedTime — ${log.summaryTaskCount} مهام · " +
                            "${log.summaryReminderCount} تذكيرات · ${log.summaryMessageCount} رسائل",
                        style = MaterialTheme.typography.labelSmall,
                        color = AppleTextSecondary
                    )
                }
                if (ranTonight) {
                    Text(
                        text = when {
                            !log.updateChecked && log.updateCheckFailed -> "التحديث: تعذّر فحصه الليلة — سيُعاد الفحص غداً."
                            !log.updateChecked -> "التحديث: لم يُفحص الليلة (بلا شبكة)."
                            log.updateAvailable -> "التحديث: يوجد تحديث " +
                                "${log.updateLatestVersion ?: ""} — ستظهر بطاقته في المحادثة."
                            else -> "التحديث: لا يوجد تحديث جديد."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = AppleTextSecondary
                    )
                }
                if (ranTonight && log.duplicateCodeCount > 0) {
                    Text(
                        text = "تنبيه: ${log.duplicateCodeCount} مهمة أُسقطت لرمز طلب مكرر — " +
                            "مهام مختلفة تشترك في رمز المنبه نفسه، بالوقت نفسه أو بأوقات مختلفة.",
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusPending
                    )
                }
                if (ranTonight && !log.exactAlarmAvailable) {
                    Text(
                        text = "تنبيه: إذن المنبه الدقيق غير ممنوح — تُجدول التذكيرات بلا دقة.",
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusPending
                    )
                }
                if (log.hasError) {
                    Text(
                        text = "خطأ في آخر تشغيل: ${log.errorMessage}",
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusPending
                    )
                }
            }
        }
    }
}


/** 1.1.5: آخر تشغيلات مجدولة — انطلق/حُجب/تأجل بسببها، أو فراغ صادق. */
@Composable
internal fun ScheduledRunLogRow(
    entries: List<com.example.executor.ScheduledRunEntry>,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("scheduled_run_log_row"),
        shape = aliPersonalityShape(12.dp),
        color = AppleCardSecondary,
        border = aliCardBorderStroke() ?: (BorderStroke(0.8.dp, AppleSeparator.copy(alpha = 0.6f)))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "آخر تشغيلات مجدولة",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = AppleTextPrimary
            )
            if (entries.isEmpty()) {
                Text(
                    text = "لا تشغيلات مسجلة بعد — أول تذكير ينطلق أو يتأجل سيظهر هنا بسببه. " +
                        "التذكير محلي بمنبه النظام: الشبكة والحصة لا تؤجلانه، " +
                        "وإن أُغلق الهاتف فات وقته يُعرض متأخرًا عند الفتح.",
                    style = MaterialTheme.typography.labelSmall,
                    color = AppleTextSecondary
                )
            } else {
                entries.take(5).forEach { entry ->
                    Text(
                        text = entry.lineAr(),
                        style = MaterialTheme.typography.labelSmall,
                        color = AppleTextSecondary
                    )
                }
            }
        }
    }
}

/** 1.0.90 بطاقة مهمة منقطعة: مؤكد/غير مؤكد وخيارا علي. */
@Composable
internal fun InterruptedTaskCard(
    textAr: String,
    onResume: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        shape = aliPersonalityShape(16.dp),
        color = AppleCardSecondary,
        border = aliCardBorderStroke(),
        modifier = Modifier.fillMaxWidth().testTag("interrupted_task_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "مهمة انقطعت — قرارك",
                style = MaterialTheme.typography.titleMedium,
                color = AppleTextPrimary
            )
            Text(textAr, color = AppleTextPrimary)
            Text(
                "لن أستأنف تلقائيًا. الاستئناف الآمن يعيد ملاحظة " +
                    "الشاشة الحالية ويكمل المتبقي فقط، وأي خطوة " +
                    "حساسة باقية بموافقتك المعتادة.",
                style = MaterialTheme.typography.bodySmall,
                color = AppleTextSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DialogPrimaryAction(
                    onClick = onResume,
                    modifier = Modifier.weight(1f)
                        .testTag("resume_interrupted_button")
                ) { Text("استئناف آمن") }
                DialogSecondaryAction(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                        .testTag("dismiss_interrupted_button")
                ) { Text("إلغاء المهمة") }
            }
        }
    }
}
