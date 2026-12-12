package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ScreenSearchDesktop
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AgentTaskEntity
import com.example.data.local.AgentTaskType
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatMessageType
import com.example.data.local.ChatSender
import com.example.organizer.AppOrganizer
import com.example.organizer.InstalledAppInfo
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
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusPendingContainer
import com.example.ui.theme.StatusSuccess
import org.json.JSONArray
import com.ali.theme.aliButtonShape
import com.ali.theme.aliPersonalityShape
import com.ali.theme.aliAccentBorder
import com.ali.theme.aliCardBorderStroke
import com.ali.theme.aliScaledRadius

data class ChatAppCardItem(
    val packageName: String,
    val label: String,
    val folderAr: String
)

object ChatTextTruncator {
    const val DEFAULT_MAX_CHARS = 380

    fun shouldTruncate(text: String, maxChars: Int = DEFAULT_MAX_CHARS): Boolean =
        text.length > maxChars

    fun truncate(text: String, maxChars: Int = DEFAULT_MAX_CHARS): String {
        if (text.length <= maxChars) return text
        val limit = maxChars.coerceAtLeast(100)
        val slice = text.take(limit)
        val lastBreak = slice.lastIndexOfAny(charArrayOf(' ', '\n', '،', '.'))
        val prefix = if (lastBreak >= (limit * 0.65).toInt()) {
            slice.substring(0, lastBreak).trimEnd()
        } else {
            slice.trimEnd()
        }
        return "$prefix…"
    }
}

data class ChatTaskCardItem(
    val id: Long,
    val title: String,
    val taskType: AgentTaskType,
    val dueAtMillis: Long?,
    val isCompleted: Boolean,
    val isPaused: Boolean = false,
    val isMissed: Boolean = false,
    /** 1.1.7: DAILY/WEEKLY:… أو null لمرة واحدة. */
    val recurrencePattern: String? = null
)

/**
 * معالجات أزرار التحكم المدمجة داخل فقاعة التحضير/التنفيذ في المحادثة.
 */
data class ChatLiveExecutionActions(
    val onStop: () -> Unit,
    val onCancel: () -> Unit,
    val onTogglePauseResume: () -> Unit = {},
    val onTakeOver: () -> Unit = {},
    val onResumeAgent: () -> Unit = {}
)

/**
 * فقاعة حالة التحضير والتنفيذ المضغوطة داخل تدفق المحادثة نفسه.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatLiveExecutionBubble(
    statusText: String,
    isPaused: Boolean,
    canPauseOrTakeOver: Boolean,
    actions: ChatLiveExecutionActions,
    modifier: Modifier = Modifier,
    isHandedOver: Boolean = false,
    doingNowAr: String = "",
    nextStepAr: String = "",
    waitingForUserAr: String = "",
    elapsedSeconds: Int = 0,
    timeoutSeconds: Int = 65
) {
    val bubbleShape = RoundedCornerShape(
        topStart = aliScaledRadius(6.dp),
        topEnd = aliScaledRadius(16.dp),
        bottomStart = aliScaledRadius(16.dp),
        bottomEnd = aliScaledRadius(16.dp)
    )
    val borderColor = when {
        isHandedOver -> AppleTeal.copy(alpha = 0.65f)
        isPaused -> StatusPending.copy(alpha = 0.65f)
        else -> AppleSeparator
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .testTag("chat_live_execution_bubble"),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .clip(bubbleShape),
            shape = bubbleShape,
            color = AppleCardSurface,
            border = BorderStroke(0.85.dp, borderColor)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // v1.0.31 (§7.3.2): أثناء الانتظار تُظهر الفقاعة
                // النقاط المتحركة وحدها — بلا عنوان ولا مؤقّت ولا صفوف
                // ولا أزرار. المؤقّت حُذف (كان يظهر أثناء الانتظار
                // فقط؛ وإيقافه مؤقتاً لم يعرضه أصلاً).
                if (isPaused || isHandedOver) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SmartToy,
                            contentDescription = null,
                            tint = if (isPaused) StatusPending else AppleTeal,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isHandedOver) "سلّمتك التحكم" else "متوقف مؤقتاً",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isPaused) StatusPending else AppleTeal,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                } else {
                    AnimatedTypingDots()
                }

                val resolvedDoingNow = doingNowAr.ifBlank { statusText }
                val resolvedNext = nextStepAr.ifBlank {
                    if (isHandedOver) "استئناف الوكيل عند ضغطك على «استئناف»"
                    else if (isPaused) "استئناف التنفيذ عند ضغطك على «استئناف»"
                    else "التحقق من النتيجة وتحديثك بالتقرير النهائي"
                }
                val resolvedWaiting = waitingForUserAr.ifBlank {
                    when {
                        isHandedOver -> "إكمالك للخطوة ثم ضغط «استئناف»"
                        isPaused -> "قرارك: «استئناف» أو «إلغاء»"
                        else -> "لا شيء حالياً — يمكنك الإيقاف أو الإلغاء في أي لحظة"
                    }
                }

                if (isPaused || isHandedOver) {
                Surface(
                    shape = aliPersonalityShape(10.dp),
                    color = AppleCardSecondary.copy(alpha = 0.85f),
                    border = aliCardBorderStroke() ?: (BorderStroke(0.7.dp, AppleSeparator.copy(alpha = 0.45f))),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        LiveStatusRow(label = "ماذا أفعل الآن:", value = resolvedDoingNow, accent = AppleTeal)
                        LiveStatusRow(label = "الخطوة التالية:", value = resolvedNext, accent = AppleTealSoft)
                        LiveStatusRow(label = "ماذا أنتظر منك:", value = resolvedWaiting, accent = if (isPaused) StatusPending else AppleTextSecondary)
                    }
                }
                }

                if (isPaused || isHandedOver) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isHandedOver) {
                        FilledTonalButton(
                            border = aliAccentBorder(),
                            onClick = actions.onResumeAgent,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 1.dp, minHeight = 32.dp)
                                .height(32.dp)
                                .testTag("resume_agent_button"),
                            shape = aliButtonShape(),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = AppleTeal,
                                contentColor = AppleOnTeal
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "استئناف الوكيل",
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "استئناف",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = actions.onStop,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 1.dp, minHeight = 32.dp)
                            .height(32.dp)
                            .testTag("stop_task_button"),
                        shape = aliButtonShape(),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = StatusCancelledContainer,
                            contentColor = StatusCancelled
                        ),
                        border = BorderStroke(0.75.dp, StatusCancelled.copy(alpha = 0.45f)),
                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = "إيقاف المهمة فوراً",
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "إيقاف",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    if (canPauseOrTakeOver && !isHandedOver) {
                        OutlinedButton(
                            onClick = actions.onTogglePauseResume,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 1.dp, minHeight = 32.dp)
                                .height(32.dp)
                                .testTag("pause_resume_task_button"),
                            shape = aliButtonShape(),
                            border = BorderStroke(
                                0.8.dp,
                                if (isPaused) StatusSuccess.copy(alpha = 0.7f) else AppleSeparator
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = if (isPaused) "استئناف" else "إيقاف مؤقت",
                                tint = if (isPaused) StatusSuccess else AppleTeal,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = if (isPaused) "استئناف" else "مؤقت",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isPaused) StatusSuccess else AppleTeal,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        OutlinedButton(
                            onClick = actions.onTakeOver,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 1.dp, minHeight = 32.dp)
                                .height(32.dp)
                                .testTag("user_takeover_button"),
                            shape = aliButtonShape(),
                            border = aliAccentBorder() ?: (BorderStroke(0.8.dp, AppleTeal.copy(alpha = 0.55f))),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PanTool,
                                contentDescription = "أكمل بنفسي",
                                tint = AppleTeal,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "أكمل بنفسي",
                                style = MaterialTheme.typography.labelSmall,
                                color = AppleTeal,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = actions.onCancel,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 1.dp, minHeight = 32.dp)
                            .height(32.dp)
                            .testTag("cancel_current_task_button"),
                        shape = aliButtonShape(),
                        border = BorderStroke(0.8.dp, StatusCancelled.copy(alpha = 0.45f)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Cancel,
                            contentDescription = "إلغاء المهمة الحالية",
                            tint = StatusCancelled,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "إلغاء",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusCancelled,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                }
            }
        }
    }
}

@Composable
internal fun AnimatedTypingDots() {
    val transition = rememberInfiniteTransition(label = "agent_typing_dots")
    val dot1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520, delayMillis = 0),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot1"
    )
    val dot2 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520, delayMillis = 160),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot2"
    )
    val dot3 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520, delayMillis = 320),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot3"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "جارٍ الكتابة",
            style = MaterialTheme.typography.labelSmall,
            color = AppleTealSoft,
            modifier = Modifier.weight(1f, fill = false)
        )
        listOf(dot1, dot2, dot3).forEach { alphaVal ->
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .background(
                        color = AppleTeal.copy(alpha = alphaVal),
                        shape = CircleShape
                    )
            )
        }
    }
}

/**
 * فقاعة محادثة بتصميم RTL:
 * - في اتجاه RTL، Arrangement.Start يضع رسالة المستخدم يميناً،
 *   و Arrangement.End يضع رد الوكيل يساراً.
 */
@Composable
fun ChatMessageBubble(
    message: ChatMessageEntity,
    installedAppsByPackage: Map<String, InstalledAppInfo>,
    liveActiveTasks: List<AgentTaskEntity>,
    onLaunchApp: (packageName: String, label: String) -> Unit,
    onToggleTaskCompleted: (taskId: Long, completed: Boolean) -> Unit,
    onCancelTask: (taskId: Long) -> Unit,
    onToggleTaskPaused: (taskId: Long, paused: Boolean) -> Unit = { _, _ -> },
    /** 1.1.10: حفظ مسودة الجدولة (أيام + ساعة) دفعة واحدة. */
    onTaskScheduleSave: (
        taskId: Long, days: Set<Int>, hour: Int, minute: Int
    ) -> Unit = { _, _, _, _ -> },
    onTakeOverPlayClick: () -> Unit,
    onExplainFeatureClick: () -> Unit,
    // 1.0.61: تثبيت أمر علي كمفضلة من رسالته نفسها.
    isFavoriteCommand: Boolean = false,
    onToggleFavoriteCommand: ((String) -> Unit)? = null,
    // 1.0.70: ترويسة المرسل عند تغيّر المتحدث فقط — لا تكرار
    // «Agent ai» على كل فقاعة متتالية (تنظيف شاشة الأوامر).
    showSenderHeader: Boolean = true
) {
    val isUser = message.sender == ChatSender.USER.name
    val msgType = remember(message.messageType) {
        ChatMessageType.entries.firstOrNull { it.name == message.messageType } ?: ChatMessageType.TEXT
    }

    val bubbleShape = if (isUser) {
        RoundedCornerShape(topStart = aliScaledRadius(20.dp), topEnd = aliScaledRadius(6.dp), bottomStart = aliScaledRadius(20.dp), bottomEnd = aliScaledRadius(20.dp))
    } else {
        RoundedCornerShape(topStart = aliScaledRadius(6.dp), topEnd = aliScaledRadius(20.dp), bottomStart = aliScaledRadius(20.dp), bottomEnd = aliScaledRadius(20.dp))
    }

    val containerColor = when {
        isUser -> AppleTeal
        msgType == ChatMessageType.ERROR -> StatusCancelledContainer
        msgType == ChatMessageType.STOPPED -> StatusPendingContainer
        else -> AppleCardSurface
    }

    val borderColor = when {
        isUser -> Color.Transparent
        msgType == ChatMessageType.ERROR -> StatusCancelled.copy(alpha = 0.6f)
        msgType == ChatMessageType.STOPPED -> StatusPending.copy(alpha = 0.65f)
        msgType == ChatMessageType.SCREEN_READ || msgType == ChatMessageType.PLAN -> AppleTeal.copy(alpha = 0.45f)
        else -> AppleSeparator.copy(alpha = 0.30f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .testTag(if (isUser) "chat_bubble_user_${message.id}" else "chat_bubble_agent_${message.id}"),
        horizontalArrangement = if (isUser) Arrangement.Start else Arrangement.End
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .clip(bubbleShape),
            shape = bubbleShape,
            color = containerColor,
            border = BorderStroke(1.dp, borderColor)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!isUser && showSenderHeader) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = when (msgType) {
                                ChatMessageType.ERROR -> Icons.Rounded.ErrorOutline
                                ChatMessageType.STOPPED -> Icons.Rounded.StopCircle
                                ChatMessageType.SCREEN_READ -> Icons.Rounded.ScreenSearchDesktop
                                ChatMessageType.GAME_STATUS -> Icons.Rounded.SportsEsports
                                else -> Icons.Rounded.SmartToy
                            },
                            contentDescription = null,
                            tint = when (msgType) {
                                ChatMessageType.ERROR -> StatusCancelled
                                ChatMessageType.STOPPED -> StatusPending
                                else -> AppleTeal
                            },
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = when (msgType) {
                                ChatMessageType.STOPPED -> "إيقاف المهمة"
                                ChatMessageType.SCREEN_READ -> "قراءة الشاشة الفعلية"
                                ChatMessageType.GAME_STATUS -> "محرك اللعب العام"
                                else -> "Agent ai"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = when (msgType) {
                                ChatMessageType.ERROR -> StatusCancelled
                                ChatMessageType.STOPPED -> StatusPending
                                else -> AppleTeal
                            },
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }

                val shouldTruncate = remember(message.id, message.text, isUser) {
                    !isUser && ChatTextTruncator.shouldTruncate(message.text)
                }
                var isExpanded by remember(message.id) { mutableStateOf(false) }
                val displayedText = remember(message.text, shouldTruncate, isExpanded) {
                    if (shouldTruncate && !isExpanded) {
                        ChatTextTruncator.truncate(message.text)
                    } else {
                        message.text
                    }
                }

                Text(
                    text = displayedText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isUser) AppleOnTeal else AppleTextPrimary,
                    softWrap = true
                )

                if (shouldTruncate) {
                    TextButton(
                        shape = aliButtonShape(),
                        onClick = { isExpanded = !isExpanded },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("read_more_button_${message.id}"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (isExpanded) "عرض أقل" else "اقرأ المزيد",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = AppleTeal
                        )
                    }
                }

                if (!isUser && msgType == ChatMessageType.APPS_LIST && !message.payloadJson.isNullOrBlank()) {
                    val appCards = remember(message.payloadJson) {
                        parseAppCards(message.payloadJson)
                    }
                    if (appCards.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            appCards.forEach { item ->
                                val liveIcon = installedAppsByPackage[item.packageName]?.icon
                                ChatAppLauncherCard(
                                    item = item,
                                    icon = liveIcon,
                                    onClick = { onLaunchApp(item.packageName, item.label) }
                                )
                            }
                        }
                    }
                }

                if (!isUser && msgType == ChatMessageType.TASKS_LIST && !message.payloadJson.isNullOrBlank()) {
                    val snapshotTasks = remember(message.payloadJson) {
                        parseTaskCards(message.payloadJson)
                    }
                    val liveById = remember(liveActiveTasks) {
                        liveActiveTasks.associateBy { it.id }
                    }
                    val mergedTasks = snapshotTasks.mapNotNull { item ->
                        val live = liveById[item.id]
                        if (live != null) {
                            ChatTaskCardItem(
                                id = live.id,
                                title = live.title,
                                taskType = AgentTaskType.entries.firstOrNull { it.name == live.taskType }
                                    ?: item.taskType,
                                dueAtMillis = live.dueAtMillis,
                                isCompleted = live.isCompleted,
                                isPaused = live.isPaused,
                                isMissed = live.isMissed,
                                recurrencePattern = live.recurrencePattern
                            )
                        } else {
                            // إذا أُلغي من القائمة الحية نُبقيه غير معروض أو نعرضه فقط إذا لا توجد مهام حية مختلفة
                            null
                        }
                    }
                    if (mergedTasks.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            mergedTasks.forEach { task ->
                                ChatTaskCardRow(
                                    task = task,
                                    onToggleComplete = { onToggleTaskCompleted(task.id, !task.isCompleted) },
                                    onCancel = { onCancelTask(task.id) },
                                    onTogglePaused = { onToggleTaskPaused(task.id, !task.isPaused) },
                                    onScheduleSave = { days, hour, minute ->
                                        onTaskScheduleSave(
                                            task.id, days, hour, minute
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                if (!isUser && msgType == ChatMessageType.FEATURE_HIGHLIGHT) {
                    PlayWithAgentPromoCard(
                        onTakeOverPlayClick = onTakeOverPlayClick,
                        onExplainFeatureClick = onExplainFeatureClick,
                        compact = true
                    )
                }

                // 1.0.70: نجمة تثبيت/إزالة المفضلة أيقونة صغيرة
                // بجانب الوقت (هدف لمس 48dp ووصف محتوى صريح) بدل
                // سطر نصي داخل الفقاعة — على رسائل علي فقط، والأمر
                // المثبّت يظهر رقاقة سريعة فوق حقل الإدخال.
                val timeStr = remember(message.createdAt) {
                    com.example.ui.CommandsCleanPolicy
                        .formatChatTime(message.createdAt)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = timeStr,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isUser) {
                            AppleOnTeal.copy(alpha = 0.78f)
                        } else {
                            AppleTextSecondary
                        }
                    )
                    if (isUser && onToggleFavoriteCommand != null) {
                        Spacer(Modifier.weight(1f))
                        IconButton(
                            onClick = { onToggleFavoriteCommand(message.text) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("pin_favorite_${message.id}")
                        ) {
                            Icon(
                                imageVector = if (isFavoriteCommand) {
                                    Icons.Rounded.Star
                                } else {
                                    Icons.Rounded.StarBorder
                                },
                                contentDescription = if (isFavoriteCommand) {
                                    "إزالة من المفضلة"
                                } else {
                                    "تثبيت كمفضلة"
                                },
                                tint = AppleOnTeal,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatAppLauncherCard(
    item: ChatAppCardItem,
    icon: ImageBitmap?,
    onClick: () -> Unit
) {
    val bitmap = icon ?: AppOrganizer.getCachedIcon(item.packageName)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .testTag("chat_app_card_${item.packageName}"),
        shape = aliPersonalityShape(8.dp),
        color = AppleCardSecondary,
        border = aliCardBorderStroke() ?: (BorderStroke(1.dp, AppleTeal.copy(alpha = 0.45f)))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "أيقونة ${item.label}",
                    modifier = Modifier
                        .size(36.dp)
                        .clip(aliPersonalityShape(8.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(aliPersonalityShape(8.dp))
                        .background(AppleBgNavy)
                        .border(aliCardBorderStroke() ?: BorderStroke(1.dp, AppleSeparator), aliPersonalityShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Apps,
                        contentDescription = "أيقونة ${item.label}",
                        tint = AppleTeal,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = AppleTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.folderAr,
                    style = MaterialTheme.typography.labelSmall,
                    color = AppleTealSoft
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = "تشغيل ${item.label}",
                tint = AppleTeal,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
internal fun ChatTaskCardRow(
    task: ChatTaskCardItem,
    onToggleComplete: () -> Unit,
    onCancel: () -> Unit,
    onTogglePaused: () -> Unit = {},
    onScheduleSave: (
        days: Set<Int>, hour: Int, minute: Int
    ) -> Unit = { _, _, _ -> },
    initialRecurrencePickerOpen: Boolean = false,
    initialTimePickerOpen: Boolean = false
) {
    // 1.1.9: لوحة مجدولة واحدة مجمّعة (ساعة + أيام) بزر
    // واحد — زرّان منفصلان كانا يخنقان عنوان البطاقة
    // خصوصًا بخط كبير وداخل فقاعة المحادثة.
    var schedulePickerOpen by remember(task.id) {
        mutableStateOf(
            initialRecurrencePickerOpen || initialTimePickerOpen
        )
    }
    val selectedDays = com.example.executor.ScheduledTaskPolicy
        .daysOf(task.recurrencePattern)
    val isRecurring = com.example.executor.ScheduledTaskPolicy
        .isRecurring(task.recurrencePattern)
    val recurrenceText = com.example.executor.ScheduledTaskPolicy
        .recurrenceLabelAr(task.recurrencePattern)
    // 1.1.5: تشغيل تالٍ واضح (يوم + ساعة + بقي كم) وحالة صريحة
    // بدل ساعة مجردة لا تقول اليوم أم غدًا ولا فائت أم موقوف.
    val dueText = remember(task.dueAtMillis, task.isCompleted, task.isPaused, task.isMissed) {
        com.example.executor.ScheduledTaskPolicy.nextRunLabelAr(
            dueAtMillis = task.dueAtMillis,
            isCompleted = task.isCompleted,
            isPaused = task.isPaused,
            isMissed = task.isMissed,
            nowMillis = System.currentTimeMillis()
        )
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chat_task_card_${task.id}"),
        shape = aliPersonalityShape(8.dp),
        color = AppleCardSecondary,
        border = BorderStroke(
            1.dp,
            if (task.isCompleted) StatusSuccess.copy(alpha = 0.5f) else AppleSeparator
        )
    ) {
        // 1.1.7: سطر الوصف بعرض البطاقة تحت العنوان — أربعة
        // أزرار تحكم كانت تخنق عمود النص فيلتف كل كلمتين.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = onToggleComplete,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = if (task.isCompleted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (task.isCompleted) "مكتمل" else "تحديد كمكتمل",
                    tint = if (task.isCompleted) StatusSuccess else AppleTeal
                )
            }

            Text(
                text = task.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (task.isCompleted) AppleTextSecondary else AppleTextPrimary,
                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (task.dueAtMillis != null && !task.isCompleted) {
                // 1.1.8/1.1.9: زر واحد يفتح لوحة مجمّعة
                // داخل البطاقة: منتقي ساعة/دقيقة ثم منتقي
                // أيام أسبوعية — إغلاق فجوتي الجولتين دون
                // خنق العنوان بزر إضافي.
                IconButton(
                    onClick = { schedulePickerOpen = !schedulePickerOpen },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("chat_task_schedule_${task.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = if (schedulePickerOpen) {
                            "إغلاق منتقي ساعة وأيام تكرار ${task.title}"
                        } else {
                            "تعديل ساعة وأيام تكرار ${task.title}"
                        },
                        tint = if (isRecurring || schedulePickerOpen) {
                            AppleTeal
                        } else {
                            AppleTextSecondary
                        }
                    )
                }
                IconButton(
                    onClick = onTogglePaused,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("chat_task_pause_${task.id}")
                ) {
                    Icon(
                        imageVector = if (task.isPaused) {
                            Icons.Rounded.PlayArrow
                        } else {
                            Icons.Rounded.Pause
                        },
                        contentDescription = if (task.isPaused) {
                            "استئناف ${task.title}"
                        } else {
                            "إيقاف مؤقت ${task.title}"
                        },
                        tint = AppleTeal
                    )
                }
            }

            OutlinedButton(
                shape = aliButtonShape(),
                onClick = onCancel,
                modifier = Modifier.height(48.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
                border = BorderStroke(1.dp, StatusCancelled.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusCancelled)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "إلغاء ${task.title}",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(2.dp))
                Text("إلغاء", style = MaterialTheme.typography.labelSmall)
            }
        }
        Row(
            modifier = Modifier.padding(start = 54.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = when (task.taskType) {
                    AgentTaskType.ALARM -> Icons.Rounded.Alarm
                    AgentTaskType.REMINDER -> Icons.Rounded.NotificationsActive
                    AgentTaskType.TASK -> Icons.Rounded.TaskAlt
                },
                contentDescription = null,
                tint = AppleTealSoft,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = buildString {
                    append(task.taskType.titleAr)
                    if (recurrenceText.isNotBlank()) {
                        append(" • $recurrenceText")
                    }
                    if (!dueText.isNullOrBlank()) {
                        append(" • $dueText")
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = AppleTealSoft
            )
        }
        if (schedulePickerOpen && task.dueAtMillis != null &&
            !task.isCompleted
        ) {
            // 1.1.10: مسودة محلية — ضغطات الساعة والأيام
            // تعدّل المسودة فقط مع معاينة، و«حفظ» واحد
            // يطبق الكل، و«إلغاء» يرميها بلا أي تغيير.
            ScheduleDraftPanel(
                task = task,
                initialDays = selectedDays,
                onSave = { days, hour, minute ->
                    schedulePickerOpen = false
                    onScheduleSave(days, hour, minute)
                },
                onCancel = { schedulePickerOpen = false }
            )
        }
        }
    }
}

/**
 * 1.1.10: لوحة مسودة الجدولة المجمّعة — ساعة وأيام في
 * مسودة محلية واحدة: كل ضغطة تعدّل المسودة فقط، ومعاينة
 * صريحة تقول ما سيصير (التكرار والتشغيل التالي والنقل
 * لغدٍ والموقوف) قبل الحفظ. «حفظ» واحد يطبق الكل مرة
 * واحدة (رسالة ومنبه وسجل واحد)، و«إلغاء» يرمي المسودة
 * بلا أي تغيير، والحفظ بلا تغيير فعلي صامت. «كل الأيام»
 * و«إيقاف التكرار» بقيتا بضغطة واحدة داخل المسودة.
 * تعديل يدوي من علي فقط؛ إنشاء الموعد بالأمر قرار النموذج.
 */
@Composable
internal fun ScheduleDraftPanel(
    task: ChatTaskCardItem,
    initialDays: Set<Int>,
    onSave: (days: Set<Int>, hour: Int, minute: Int) -> Unit,
    onCancel: () -> Unit
) {
    val policy = com.example.executor.ScheduledTaskPolicy
    val initial = remember(task.id, task.dueAtMillis) {
        java.util.Calendar.getInstance().apply {
            timeInMillis = task.dueAtMillis ?: System.currentTimeMillis()
        }.let {
            it.get(java.util.Calendar.HOUR_OF_DAY) to
                it.get(java.util.Calendar.MINUTE)
        }
    }
    var hour by remember(task.id) { mutableStateOf(initial.first) }
    var minute by remember(task.id) { mutableStateOf(initial.second) }
    var days by remember(task.id) { mutableStateOf(initialDays) }
    val changed = days != initialDays ||
        hour != initial.first || minute != initial.second
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chat_task_schedule_panel_${task.id}")
    ) {
        TaskTimePicker(
            task = task,
            hour = hour,
            minute = minute,
            draftRecurring = days.isNotEmpty(),
            onHourChange = { hour = it },
            onMinuteChange = { minute = it }
        )
        RecurrenceDayPicker(
            taskId = task.id,
            selectedDays = days,
            isPaused = task.isPaused,
            onDaysChange = { days = it }
        )
        Text(
            text = if (changed) {
                policy.schedulePreviewLabelAr(
                    oldPattern = task.recurrencePattern,
                    newPattern = policy.patternForDays(days),
                    hour = hour,
                    minute = minute,
                    currentDueMillis = task.dueAtMillis,
                    isPaused = task.isPaused,
                    nowMillis = System.currentTimeMillis()
                )
            } else {
                "لا تغيير بعد — عدّل الساعة أو الأيام ثم احفظ."
            },
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = AppleTealSoft,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .semantics {
                    contentDescription = "معاينة جدولة ${task.title} قبل الحفظ"
                }
                .testTag("chat_task_schedule_preview_${task.id}")
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = 6.dp)
        ) {
            FilledTonalButton(
                shape = aliButtonShape(),
                onClick = {
                    if (changed) onSave(days, hour, minute)
                    else onCancel()
                },
                modifier = Modifier
                    .height(48.dp)
                    .semantics {
                        contentDescription =
                            "حفظ جدولة ${task.title} دفعة واحدة"
                    }
                    .testTag("chat_task_schedule_save_${task.id}")
            ) {
                Text(
                    "حفظ",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            TextButton(
                shape = aliButtonShape(),
                onClick = onCancel,
                modifier = Modifier
                    .height(48.dp)
                    .semantics {
                        contentDescription =
                            "إلغاء تعديل جدولة ${task.title} بلا تغيير"
                    }
                    .testTag("chat_task_schedule_cancel_${task.id}")
            ) {
                Text(
                    "إلغاء",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = AppleTextSecondary
                )
            }
        }
    }
}

/**
 * 1.1.9/1.1.10: قسم ساعة/دقيقة في مسودة الجدولة — خطوات
 * ساعة (±1 مع ص/م) ودقيقة (±1/±5) بأهداف لمس ≥48dp ووصف
 * وصول صريح لكل زر وقيمة، بهوية الثيم. يعدّل المسودة فقط.
 */
@Composable
internal fun TaskTimePicker(
    task: ChatTaskCardItem,
    hour: Int,
    minute: Int,
    draftRecurring: Boolean,
    onHourChange: (Int) -> Unit,
    onMinuteChange: (Int) -> Unit
) {
    val isAm = hour < 12
    val hour12 = (hour + 11) % 12 + 1
    val isRecurring = draftRecurring
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .testTag("chat_task_time_picker_${task.id}"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "ساعة التذكير — عدّل المسودة ثم احفظ",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = AppleTextPrimary
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TimeStepButton(
                label = "−",
                description = "إنقاص ساعة ${task.title}",
                tag = "chat_task_time_hour_minus_${task.id}"
            ) { onHourChange((hour + 23) % 24) }
            TimeValueBox(
                text = String.format(java.util.Locale.US, "%02d", hour12),
                description = "الساعة المختارة: $hour12 " +
                    if (isAm) "صباحًا" else "مساءً"
            )
            TimeStepButton(
                label = "+",
                description = "زيادة ساعة ${task.title}",
                tag = "chat_task_time_hour_plus_${task.id}"
            ) { onHourChange((hour + 1) % 24) }
            listOf(true to "ص", false to "م").forEach { (am, label) ->
                val selected = isAm == am
                Surface(
                    shape = aliButtonShape(),
                    color = if (selected) AppleTeal else AppleCardSurface,
                    border = BorderStroke(
                        1.dp,
                        if (selected) AppleTeal else AppleSeparator
                    ),
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .toggleable(
                            value = selected,
                            role = Role.RadioButton
                        ) {
                            onHourChange(
                                if (am) {
                                    if (hour >= 12) hour - 12 else hour
                                } else {
                                    if (hour < 12) hour + 12 else hour
                                }
                            )
                        }
                        .semantics {
                            contentDescription =
                                (if (am) "صباحًا" else "مساءً") + ": " +
                                if (selected) "مختار" else "غير مختار"
                        }
                        .testTag(
                            "chat_task_time_${if (am) "am" else "pm"}_${task.id}"
                        )
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) {
                            FontWeight.Bold
                        } else {
                            FontWeight.Normal
                        },
                        color = if (selected) AppleOnTeal else AppleTextPrimary,
                        modifier = Modifier.padding(
                            horizontal = 14.dp, vertical = 14.dp
                        )
                    )
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TimeStepButton(
                label = "−5",
                description = "إنقاص خمس دقائق من ساعة ${task.title}",
                tag = "chat_task_time_minute_minus5_${task.id}"
            ) { onMinuteChange((minute + 55) % 60) }
            TimeStepButton(
                label = "−",
                description = "إنقاص دقيقة من ساعة ${task.title}",
                tag = "chat_task_time_minute_minus_${task.id}"
            ) { onMinuteChange((minute + 59) % 60) }
            TimeValueBox(
                text = String.format(java.util.Locale.US, "%02d", minute),
                description = "الدقيقة المختارة: $minute"
            )
            TimeStepButton(
                label = "+",
                description = "زيادة دقيقة على ساعة ${task.title}",
                tag = "chat_task_time_minute_plus_${task.id}"
            ) { onMinuteChange((minute + 1) % 60) }
            TimeStepButton(
                label = "+5",
                description = "زيادة خمس دقائق على ساعة ${task.title}",
                tag = "chat_task_time_minute_plus5_${task.id}"
            ) { onMinuteChange((minute + 5) % 60) }
        }
        Text(
            text = (if (isRecurring) {
                "يُحسب أقرب وقوع بيوم مختار بهذه الساعة بعد الآن."
            } else {
                "يبقى بنفس يومه؛ إن فاتت الساعة اليوم ينتقل " +
                    "لغدٍ بنفس الساعة ويُعلَن لك صراحة."
            }) + if (task.isPaused) {
                " المهمة موقوفة مؤقتًا — تغيير الساعة لا " +
                    "يوقظها ولا يجدول منبهًا حتى تستأنفها."
            } else {
                ""
            },
            style = MaterialTheme.typography.labelSmall,
            color = AppleTextSecondary
        )
    }
}

@Composable
private fun TimeStepButton(
    label: String,
    description: String,
    tag: String,
    onClick: () -> Unit
) {
    OutlinedButton(
        shape = aliButtonShape(),
        onClick = onClick,
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .height(48.dp)
            .semantics { contentDescription = description }
            .testTag(tag),
        contentPadding = PaddingValues(horizontal = 8.dp),
        border = BorderStroke(1.dp, AppleSeparator)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = AppleTeal
        )
    }
}

@Composable
private fun TimeValueBox(text: String, description: String) {
    Surface(
        shape = aliButtonShape(),
        color = AppleCardSurface,
        border = BorderStroke(1.dp, AppleSeparator),
        modifier = Modifier
            .defaultMinSize(minWidth = 56.dp, minHeight = 48.dp)
            .semantics { contentDescription = description }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = AppleTextPrimary,
            modifier = Modifier.padding(
                horizontal = 14.dp, vertical = 12.dp
            )
        )
    }
}

/**
 * 1.1.8: منتقي أيام أسبوعية داخل بطاقة المهمة — السبت..الجمعة،
 * كل يوم هدف لمس ≥48dp بحالة مختار/غير مختار بصرية (تعبئة +
 * علامة صح + خط عريض) وسمعية (دور خانة اختيار ووصف صريح).
 * كل الأيام = يومي، وإلغاء الكل = إيقاف التكرار وبقاء الوقوع
 * التالي مرة واحدة. تعديل يدوي من علي فقط.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecurrenceDayPicker(
    taskId: Long,
    selectedDays: Set<Int>,
    isPaused: Boolean,
    onDaysChange: (Set<Int>) -> Unit
) {
    val policy = com.example.executor.ScheduledTaskPolicy
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .testTag("chat_task_day_picker_$taskId"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "أيام التكرار — المس يومًا لاختياره أو إلغائه في المسودة",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = AppleTextPrimary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            policy.WEEK_ORDER_AR.forEach { day ->
                val selected = day in selectedDays
                val name = policy.dayNameAr(day)
                Surface(
                    shape = aliButtonShape(),
                    color = if (selected) AppleTeal else AppleCardSurface,
                    border = BorderStroke(
                        1.dp,
                        if (selected) AppleTeal else AppleSeparator
                    ),
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .toggleable(
                            value = selected,
                            role = Role.Checkbox
                        ) { checked ->
                            onDaysChange(
                                if (checked) {
                                    selectedDays + day
                                } else {
                                    selectedDays - day
                                }
                            )
                        }
                        .semantics {
                            contentDescription = "$name: " +
                                if (selected) "مختار" else "غير مختار"
                        }
                        .testTag("chat_task_day_${taskId}_$day")
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = 10.dp, vertical = 12.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = AppleOnTeal,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = name,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) {
                                FontWeight.Bold
                            } else {
                                FontWeight.Normal
                            },
                            color = if (selected) {
                                AppleOnTeal
                            } else {
                                AppleTextPrimary
                            }
                        )
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(
                shape = aliButtonShape(),
                onClick = { onDaysChange((1..7).toSet()) },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("chat_task_days_all_$taskId")
            ) {
                Text(
                    "كل الأيام (يومي)",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = AppleTeal
                )
            }
            TextButton(
                shape = aliButtonShape(),
                onClick = { onDaysChange(emptySet()) },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("chat_task_days_none_$taskId")
            ) {
                Text(
                    "إيقاف التكرار",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = AppleTextSecondary
                )
            }
        }
        Text(
            text = when {
                selectedDays.isEmpty() ->
                    "بلا أيام مختارة: تذكير مرة واحدة في وقوعه التالي."
                selectedDays.size == 7 ->
                    "كل الأيام مختارة: يتكرر يوميًا."
                else -> "يتكرر أسبوعيًا في الأيام المختارة فقط."
            } + if (isPaused) {
                " المهمة موقوفة مؤقتًا — تغيير الأيام لا يوقظها " +
                    "ولا يجدول منبهًا حتى تستأنفها."
            } else {
                ""
            },
            style = MaterialTheme.typography.labelSmall,
            color = AppleTextSecondary
        )
    }
}

private fun parseAppCards(payloadJson: String): List<ChatAppCardItem> {
    return runCatching {
        val arr = JSONArray(payloadJson)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val pkg = obj.optString("packageName")
                val label = obj.optString("label")
                val folderAr = obj.optString("folderAr", "تطبيق")
                if (pkg.isNotBlank() && label.isNotBlank()) {
                    add(ChatAppCardItem(pkg, label, folderAr))
                }
            }
        }
    }.getOrDefault(emptyList())
}

private fun parseTaskCards(payloadJson: String): List<ChatTaskCardItem> {
    return runCatching {
        val arr = JSONArray(payloadJson)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optLong("id", -1L)
                val title = obj.optString("title")
                val typeStr = obj.optString("taskType", AgentTaskType.REMINDER.name)
                val due = obj.optLong("dueAtMillis", -1L).takeIf { it > 0L }
                val completed = obj.optBoolean("isCompleted", false)
                if (id > 0L && title.isNotBlank()) {
                    add(
                        ChatTaskCardItem(
                            id = id,
                            title = title,
                            taskType = AgentTaskType.entries.firstOrNull { it.name == typeStr }
                                ?: AgentTaskType.REMINDER,
                            dueAtMillis = due,
                            isCompleted = completed,
                            isPaused = obj.optBoolean("isPaused", false),
                            isMissed = obj.optBoolean("isMissed", false),
                            recurrencePattern = obj.optString("recurrencePattern")
                                .takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        }
    }.getOrDefault(emptyList())
}

@Composable
private fun LiveStatusRow(
    label: String,
    value: String,
    accent: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = accent
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = AppleTextPrimary,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            softWrap = true
        )
    }
}
