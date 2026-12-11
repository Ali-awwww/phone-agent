// شاشة «الأوامر المعلقة» (1.0.65): شفافية طابور الأوامر —
// يرى علي كل أمر ينتظر التنفيذ وحالته الصادقة وعمره، ويديره
// بإلغاء مؤكد أو تشغيل كمسودة. لا تنفيذ مباشر من هنا أبدًا:
// التنفيذ يبقى عبر مسار الطابور القائم وموافقاته عند عودة
// الشبكة. النص منقّى من الأسرار عند العرض دائمًا.
package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ali.theme.aliAccentBorder
import com.ali.theme.aliButtonShape
import com.example.data.local.PhoneAgentDatabase
import com.example.data.local.QueuedCommandDao
import com.example.data.local.QueuedCommandEntity
import com.example.data.local.QueuedCommandStatus
import com.example.executor.QueuePolicy
import com.example.security.SensitiveDataScrubber
import com.example.ui.components.ApplePanelCard
import com.example.ui.components.DangerAction
import com.example.ui.components.GroupButtons
import com.example.ui.components.GroupDivider
import com.example.ui.components.GroupedContainer
import com.example.ui.components.ScreenIntro
import com.example.ui.components.SecondaryAction
import com.example.ui.components.SettingRow
import com.example.ui.components.StatusKind
import com.example.ui.components.WhyExpander
import com.example.ui.components.uiNumber
import com.example.ui.components.EmptyState
import com.example.ui.components.LoadingState
import com.example.ui.theme.AppleOrange
import com.example.ui.theme.AppleRed
import com.example.ui.theme.AppleSeparator
import com.example.ui.theme.AppleTeal
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.ui.components.DialogSecondaryAction
import com.example.ui.components.DialogDangerAction

/** حالة أمر معلّق كما تُعرض — مشتقة من التخزين والعمر فقط. */
internal enum class PendingCommandState {
    WAITING, NEEDS_CONFIRM, EXPIRED, RUNNING
}

/**
 * تصنيف صادق: RUNNING من التخزين، والباقي من قاعدة الطابور
 * القائمة نفسها (أقدم من ساعتين يحتاج تأكيدًا، أقدم من يوم
 * منتهٍ) — لا حالة مخترعة لا يدعمها التخزين.
 */
internal fun pendingCommandState(
    status: String,
    createdAtMs: Long,
    nowMs: Long
): PendingCommandState =
    if (status == QueuedCommandStatus.RUNNING.name) {
        PendingCommandState.RUNNING
    } else {
        when (QueuePolicy.decide(createdAtMs, nowMs)) {
            QueuePolicy.Decision.EXECUTE -> PendingCommandState.WAITING
            QueuePolicy.Decision.NEEDS_RECONFIRM ->
                PendingCommandState.NEEDS_CONFIRM
            QueuePolicy.Decision.EXPIRED -> PendingCommandState.EXPIRED
        }
    }

internal fun pendingStateTitleAr(state: PendingCommandState): String =
    when (state) {
        PendingCommandState.WAITING -> "بانتظار الشبكة"
        PendingCommandState.NEEDS_CONFIRM -> "بانتظار تأكيدك لأنه قديم"
        PendingCommandState.EXPIRED -> "منتهٍ — لن يُنفّذ"
        PendingCommandState.RUNNING -> "يُنفّذ الآن"
    }

/** متى سيُنفّذ أو لماذا لن يُنفّذ تلقائيًا — بلغة بسيطة. */
internal fun pendingStateExplanationAr(state: PendingCommandState): String =
    when (state) {
        PendingCommandState.WAITING ->
            "سيُنفّذ تلقائيًا عند عودة الشبكة، بموافقاته المعتادة."
        PendingCommandState.NEEDS_CONFIRM ->
            "مضى عليه أكثر من ساعتين، فلن يُنفّذ تلقائيًا عند " +
                "عودة الشبكة. شغّله كمسودة وأعد إرساله لتأكيده، " +
                "أو ألغِه."
        PendingCommandState.EXPIRED ->
            "مضى عليه أكثر من يوم، فانتهت صلاحيته ولن يُنفّذ " +
                "أبدًا. أعد إرساله كمسودة إن ما زلت تريده."
        PendingCommandState.RUNNING ->
            "بدأ تنفيذه فعلًا. إلغاؤه من هنا لا يوقفه — الإيقاف " +
                "من إشعار التنفيذ أو زر الإيقاف في المحادثة."
    }

/** نص الأمر كما يُعرض: منقّى دائمًا، والفارغ بعد التنقية محجوب. */
internal fun pendingCommandDisplayText(commandText: String): String {
    val clean = SensitiveDataScrubber.scrub(commandText).trim()
    return clean.ifBlank { "أمر محجوب — محتواه يشبه سرًا فلا يُعرض" }
}

/** عمر الأمر بلغة بسيطة، وصادق إن رجعت ساعة الجهاز. */
internal fun pendingAgeAr(createdAtMs: Long, nowMs: Long): String {
    val ageMs = nowMs - createdAtMs
    if (ageMs < 0) return "وقت إضافته في المستقبل — تغيّرت ساعة الجهاز؟"
    val minutes = ageMs / 60_000L
    if (minutes < 1) return "أُضيف الآن"
    if (minutes < 60) {
        return "منذ " + when (minutes) {
            1L -> "دقيقة واحدة"
            2L -> "دقيقتين"
            in 3L..10L -> "$minutes دقائق"
            else -> "$minutes دقيقة"
        }
    }
    val hours = minutes / 60
    if (hours < 24) {
        return "منذ " + when (hours) {
            1L -> "ساعة واحدة"
            2L -> "ساعتين"
            in 3L..10L -> "$hours ساعات"
            else -> "$hours ساعة"
        }
    }
    val days = hours / 24
    return "منذ " + when (days) {
        1L -> "يوم واحد"
        2L -> "يومين"
        in 3L..10L -> "$days أيام"
        else -> "$days يومًا"
    }
}

/** معرّفات المنتهية فعلًا (لزر «مسح المنتهية») — لا غيرها. */
internal fun expiredPendingIds(
    commands: List<QueuedCommandEntity>,
    nowMs: Long
): List<Long> = commands
    .filter {
        pendingCommandState(it.status, it.createdAt, nowMs) ==
            PendingCommandState.EXPIRED
    }
    .map { it.id }

private sealed interface PendingAction {
    data class Cancel(val command: QueuedCommandEntity) : PendingAction
    data class ClearExpired(val ids: List<Long>) : PendingAction
}

@Composable
fun PendingCommandsScreen(
    // اختيارية كشاشة «ما تعلّمه الوكيل»: التنقّل يمرّر الحقيقية
    // من الحاوية، واللقطات تنشئها من السياق مباشرة.
    queuedCommandDao: QueuedCommandDao? = null,
    onRunAsDraft: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember(queuedCommandDao) {
        queuedCommandDao
            ?: PhoneAgentDatabase.getInstance(context).queuedCommandDao()
    }
    // القائمة حية من قاعدة البيانات: تتحدث عند الدخول والعودة
    // وعند أي تغيير في الطابور، بلا عمل على الخيط الرئيسي.
    val commands by dao.observeActiveCommands()
        .collectAsStateWithLifecycle(initialValue = null)
    // العمر والحالة يتحدثان كل دقيقة أثناء بقاء الشاشة مفتوحة
    // حتى لا تعرض «بانتظار» لأمر صار قديمًا وهي مفتوحة.
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            nowMs = System.currentTimeMillis()
        }
    }
    var statusAr by remember { mutableStateOf<String?>(null) }
    var pendingAction by remember { mutableStateOf<PendingAction?>(null) }

    pendingAction?.let { action ->
        val (title, body, confirmLabel) = when (action) {
            is PendingAction.Cancel -> Triple(
                "إلغاء هذا الأمر المعلّق؟",
                "سيُحذف «${pendingCommandDisplayText(action.command.commandText)}» " +
                    "من الطابور نهائيًا ولن يُنفّذ. لا يمكن التراجع.",
                "إلغاء الأمر"
            )
            is PendingAction.ClearExpired -> Triple(
                "مسح الأوامر المنتهية؟",
                "ستُحذف ${action.ids.size} أوامر منتهية الصلاحية " +
                    "نهائيًا. هي لن تُنفّذ أصلًا، والمسح ينظّف " +
                    "القائمة فقط. لا يمكن التراجع.",
                "مسح المنتهية"
            )
        }
        AlertDialog(
            onDismissRequest = { pendingAction = null },
            title = { Text(title) },
            text = { Text(body) },
            confirmButton = {
                DialogDangerAction(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("pending_confirm"),
                    onClick = {
                        pendingAction = null
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                runCatching {
                                    when (action) {
                                        is PendingAction.Cancel ->
                                            dao.deleteById(action.command.id)
                                        is PendingAction.ClearExpired ->
                                            action.ids.forEach { dao.deleteById(it) }
                                    }
                                }.isSuccess
                            }
                            statusAr = if (ok) {
                                when (action) {
                                    is PendingAction.Cancel ->
                                        "أُلغي الأمر وحُذف من الطابور — لن يُنفّذ."
                                    is PendingAction.ClearExpired ->
                                        "مُسحت الأوامر المنتهية من القائمة."
                                }
                            } else {
                                "تعذّر الحذف — أعد المحاولة."
                            }
                        }
                    }
                ) { Text(confirmLabel, color = AppleRed) }
            },
            dismissButton = {
                DialogSecondaryAction(
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = { pendingAction = null }
                ) { Text("تراجع") }
            }
        )
    }

    val dateFormat = remember {
        SimpleDateFormat("HH:mm - dd/MM/yyyy", Locale.forLanguageTag("ar-u-nu-latn"))
    }
    val current = commands
    val expiredIds = current?.let { expiredPendingIds(it, nowMs) }.orEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("pending_commands_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ScreenIntro(
                    title = "الأوامر المعلقة",
                    shortLine = "كل أمر ينتظر التنفيذ بحالته وعمره — " +
                        "إلغاء أو مسودة فقط، لا تنفيذ مباشر من هنا",
                    why = "الأمر يُضاف للطابور حين تطلب شيئًا وأنت " +
                        "غير متصل، ويُنفّذ تلقائيًا عند عودة الشبكة " +
                        "— إلا إن مضى عليه أكثر من ساعتين فيحتاج " +
                        "تأكيدك بإعادة إرساله، وأكثر من يوم فينتهي " +
                        "ولا يُنفّذ أبدًا. فلا يفاجئك تنفيذ لم تتوقعه."
                )
                statusAr?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = AppleTeal,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }

        when {
            current == null -> item {
                LoadingState("جارٍ قراءة الطابور…")
            }
            current.isEmpty() -> item {
                GroupedContainer {
                    EmptyState(
                        icon = Icons.Rounded.HourglassEmpty,
                        message = "لا أوامر معلقة الآن.\n" +
                            "تمتلئ هذه القائمة حين تطلب أمرًا وأنت " +
                            "غير متصل بالإنترنت فينتظر عودة الشبكة، " +
                            "وتفرغ حين يُنفّذ أو تلغيه أو تنتهي " +
                            "صلاحيته."
                    )
                }
            }
            else -> {
                item {
                    GroupedContainer(
                        title = "في الطابور الآن",
                        count = uiNumber(current.size) + " أمر"
                    ) {
                        if (expiredIds.isNotEmpty()) {
                            GroupButtons {
                                DangerAction(
                                    text = "مسح المنتهية (" +
                                        uiNumber(expiredIds.size) + ")",
                                    onClick = {
                                        pendingAction =
                                            PendingAction.ClearExpired(
                                                expiredIds
                                            )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("pending_clear_expired")
                                )
                            }
                            GroupDivider()
                        }
                        current.forEachIndexed { index, command ->
                            if (index > 0) GroupDivider()
                            val state = pendingCommandState(
                                command.status, command.createdAt, nowMs
                            )
                            SettingRow(
                                title = pendingCommandDisplayText(
                                    command.commandText
                                ),
                                subtitle = "أُضيف " + uiNumber(
                                    dateFormat.format(
                                        Date(command.createdAt)
                                    )
                                ) + " — " + uiNumber(
                                    pendingAgeAr(command.createdAt, nowMs)
                                ),
                                statusText = pendingStateTitleAr(state),
                                statusKind = when (state) {
                                    PendingCommandState.WAITING ->
                                        StatusKind.INFO
                                    PendingCommandState.RUNNING ->
                                        StatusKind.OK
                                    PendingCommandState.NEEDS_CONFIRM ->
                                        StatusKind.WARN
                                    PendingCommandState.EXPIRED ->
                                        StatusKind.ERROR
                                }
                            )
                            WhyExpander(
                                text = pendingStateExplanationAr(state)
                            )
                            if (state != PendingCommandState.RUNNING) {
                                GroupButtons {
                                    Row(
                                        horizontalArrangement =
                                            Arrangement.spacedBy(8.dp)
                                    ) {
                                        SecondaryAction(
                                            text = "تشغيل كمسودة",
                                            onClick = {
                                                // مسودة فقط: حقل الإدخال
                                                // بلا تنفيذ حتى إرسال علي.
                                                onRunAsDraft(
                                                    command.commandText
                                                )
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag(
                                                    "pending_draft_" +
                                                        command.id
                                                )
                                        )
                                        DangerAction(
                                            text = "إلغاء",
                                            onClick = {
                                                pendingAction =
                                                    PendingAction.Cancel(
                                                        command
                                                    )
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag(
                                                    "pending_cancel_" +
                                                        command.id
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                item {
                    WhyExpander(
                        label = "حدّ صريح",
                        horizontalPadding = 0.dp,
                        text = "الطابور لا يحفظ سبب الانتظار لكل أمر، " +
                            "فالمعروض هو النص ووقت الإضافة والحالة " +
                            "المشتقة من عمره فقط. الأوامر المنفّذة أو " +
                            "الفاشلة سابقًا تجدها في تبويب «السجل»."
                    )
                }
            }
        }
    }
}
