// شاشة «ملخص آخر ٧ أيام» (1.0.69): حصاد الوكيل بأرقام حقيقية
// فقط من مصادرها القائمة — مهام ذات ترويسة، استهلاك نموذج كما
// أبلغ الخادم، وما تعلّمه بتواريخه الحقيقية. مشاركة بمعاينة حرفية
// قبل الخروج، بلا إشعار دوري ولا إرسال تلقائي.
package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ali.theme.aliAccentBorder
import com.ali.theme.aliButtonShape
import com.ali.theme.aliPersonalityShape
import com.example.data.ai.ModelUsageDaily
import com.example.data.local.ActionLogRepository
import com.example.data.local.ModelUsageDailyStore
import com.example.data.local.PhoneAgentDatabase
import com.example.data.local.UserMemoryRepository
import com.example.executor.TaskHistory
import com.example.game.GameMemoryStore
import com.example.reports.WeeklyLearnedInput
import com.example.reports.WeeklyLearnedKind
import com.example.reports.WeeklySummary
import com.example.reports.WeeklySummaryData
import com.example.reports.WeeklyTaskInput
import com.example.reports.WeeklyUsageInput
import com.example.ui.components.ApplePanelCard
import com.example.ui.components.GroupDivider
import com.example.ui.components.GroupedContainer
import com.example.ui.components.ScreenIntro
import com.example.ui.components.SettingRow
import com.example.ui.components.StatRow
import com.example.ui.components.WhyExpander
import com.example.ui.components.uiNumber
import com.example.ui.components.EmptyState
import com.example.ui.components.LoadingState
import com.example.ui.theme.AppleCardSurface
import com.example.ui.theme.AppleOnTeal
import com.example.ui.theme.AppleSeparator
import com.example.ui.theme.AppleTeal
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** تاريخ قصير — نفس صيغة شاشة السجل حتى لا تنعكس المقاطع في RTL. */
private fun weeklyDateAr(ms: Long): String =
    SimpleDateFormat("HH:mm - dd/MM/yyyy", Locale.US).format(Date(ms))

/** تاريخ الفترة بلا وقت — سطر الفترة لا يلتف بنقطة يتيمة. */
private fun weeklyDayAr(ms: Long): String =
    SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(ms))

/**
 * تحميل الملخص من التخزين المحلي على IO: كل مصدر runCatching
 * مستقل فتعذّر مصدر لا يسقط الشاشة، وغيابه يظهر «لا بيانات»
 * بصدق لا رقمًا مخترعًا. المهام من أحدث
 * [WeeklySummary.TASK_LOG_LIMIT] سجل خطوة محمّل (مصرّح به).
 */
internal suspend fun loadWeeklySummary(
    context: android.content.Context
): WeeklySummaryData = withContext(Dispatchers.IO) {
    val db = PhoneAgentDatabase.getInstance(context)
    val now = System.currentTimeMillis()

    val tasks = runCatching {
        val repository = ActionLogRepository(
            dao = db.actionLogDao(),
            taskRunDao = db.taskRunDao()
        )
        val logs = repository
            .observePagedLogs(WeeklySummary.TASK_LOG_LIMIT).first()
        val runs = repository.observeTaskRuns().first()
        TaskHistory.group(logs, runs).map { task ->
            WeeklyTaskInput(
                commandAr = task.commandAr,
                startedAtMs = task.startedAtMs,
                outcome = task.outcome,
                steps = task.steps.size
            )
        }
    }.getOrDefault(emptyList())

    val learned = mutableListOf<WeeklyLearnedInput>()
    val memoryRepository = UserMemoryRepository(
        memoryDao = db.userMemoryDao(),
        habitDao = db.habitLogDao(),
        summaryDao = db.conversationSummaryDao()
    )
    runCatching {
        memoryRepository.getAllMemories().forEach { fact ->
            learned += WeeklyLearnedInput(
                WeeklyLearnedKind.FACT, fact.fact, fact.createdAt
            )
        }
    }
    runCatching {
        memoryRepository.getAllHabits().forEach { habit ->
            learned += WeeklyLearnedInput(
                WeeklyLearnedKind.HABIT,
                habitTitleAr(habit),
                habit.lastTimestamp
            )
        }
    }
    runCatching {
        db.learnedProcedureDao().getAll().forEach { procedure ->
            learned += WeeklyLearnedInput(
                WeeklyLearnedKind.PROCEDURE,
                procedure.name,
                procedure.createdAtMs
            )
        }
    }
    runCatching {
        GameMemoryStore(context).listAll().forEach { game ->
            learned += WeeklyLearnedInput(
                WeeklyLearnedKind.GAME,
                gameTitleAr(game),
                game.updatedAtMs
            )
        }
    }

    val usage = runCatching {
        val store = ModelUsageDailyStore(db.modelUsageDailyDao())
        val period = ModelUsageDaily.summarizePeriod(
            records = store.loadLastDays(WeeklySummary.WINDOW_DAYS),
            nowMs = now,
            days = WeeklySummary.WINDOW_DAYS
        )
        WeeklyUsageInput(
            calls = period.calls,
            fallbackCalls = period.fallbackCalls,
            callsWithTokens = period.callsWithTokens,
            promptTokens = period.promptTokens,
            candidatesTokens = period.candidatesTokens,
            callsMissingCandidatesTokens =
                period.callsMissingCandidatesTokens,
            totalTokens = period.totalTokens
        )
    }.getOrDefault(WeeklyUsageInput())

    WeeklySummary.build(tasks, learned, usage, now)
}

@Composable
fun WeeklySummaryScreen(
    // للقطات/التدقيق فقط: ملخص مزروع؛ في التطبيق null فيُحمَّل
    // الحقيقي من التخزين المحلي.
    seededSummary: WeeklySummaryData? = null
) {
    val context = LocalContext.current
    var summary by remember { mutableStateOf(seededSummary) }
    // نص المعاينة يُبنى لحظة الضغط من الملخص المعروض — لقطة
    // مصرّح بها، فلا يشارك علي نصًا لم يره.
    var previewText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(seededSummary) {
        if (seededSummary == null) {
            summary = runCatching { loadWeeklySummary(context) }
                .getOrNull()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("weekly_summary_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenIntro(
                title = "ملخص آخر 7 أيام",
                shortLine = "حصاد وكيلك بأرقام حقيقية فقط، بلا تقدير " +
                    "ولا إشعار دوري"
            )
        }

        val data = summary
        when {
            data == null -> item {
                LoadingState("جارٍ جمع حصاد الأسبوع…")
            }
            data.isEmpty -> item {
                GroupedContainer {
                    SettingRow(
                        title = "لا بيانات كافية بعد",
                        subtitle = "الفترة من " +
                            uiNumber(weeklyDayAr(data.windowStartMs)) +
                            " إلى " +
                            uiNumber(weeklyDayAr(data.generatedAtMs)) +
                            " بلا مهام ولا جديد متعلَّم ولا نداءات مقاسة"
                    )
                    WhyExpander(
                        text = "يمتلئ الملخص مع استعمالك الوكيل: " +
                            "اطلب مهمة، أو قل «تذكّر أن…» ليحفظ حقيقة."
                    )
                }
            }
            else -> {
                item {
                    GroupedContainer(title = "الفترة") {
                        StatRow(
                            "من",
                            uiNumber(weeklyDayAr(data.windowStartMs))
                        )
                        GroupDivider()
                        StatRow(
                            "إلى",
                            uiNumber(weeklyDayAr(data.generatedAtMs))
                        )
                    }
                }
                item {
                    GroupedContainer(
                        title = "المهام",
                        count = uiNumber(data.totalTasks) + " مهمة"
                    ) {
                        StatRow("نجحت", uiNumber(data.succeeded), bold = true)
                        GroupDivider()
                        StatRow("جزئية", uiNumber(data.partial))
                        GroupDivider()
                        StatRow("فشلت", uiNumber(data.failed))
                        GroupDivider()
                        StatRow("أُلغيت", uiNumber(data.cancelled))
                        GroupDivider()
                        StatRow("غير محسومة", uiNumber(data.otherTasks))
                        GroupDivider()
                        val average = data.averageSteps
                        StatRow(
                            "متوسط خطوات المهمة",
                            if (average != null) {
                                uiNumber(
                                    String.format(Locale.US, "%.1f", average)
                                ) + " (" + uiNumber(data.totalSteps) +
                                    " خطوة)"
                            } else {
                                "غير مقاس بعد"
                            }
                        )
                        if (data.repeatedCommands.isNotEmpty()) {
                            GroupDivider()
                            SettingRow(
                                title = "أكثر الأوامر تكرارًا",
                                subtitle = data.repeatedCommands.joinToString(
                                    " • "
                                ) { repeated ->
                                    "«" + repeated.commandAr + "» — " +
                                        uiNumber(repeated.count) + " مرة"
                                }
                            )
                        }
                    }
                }
                item {
                    GroupedContainer(title = "استهلاك النموذج") {
                        SettingRow(
                            title = uiNumber(
                                WeeklySummary.usageLineAr(data.usage)
                            )
                        )
                    }
                }
                if (data.learnedGroups.isNotEmpty()) {
                    item {
                        GroupedContainer(
                            title = "ما تعلّمه الوكيل في الفترة"
                        ) {
                            data.learnedGroups.forEachIndexed { index, group ->
                                if (index > 0) GroupDivider()
                                SettingRow(
                                    title = group.kind.labelAr,
                                    subtitle = group.titles.joinToString(
                                        " • "
                                    ) { title -> "«$title»" } +
                                        if (group.count > group.titles.size) {
                                            " … و" + uiNumber(
                                                group.count - group.titles.size
                                            ) + " أخرى في «ما تعلّمه الوكيل»"
                                        } else {
                                            ""
                                        },
                                    value = uiNumber(group.count),
                                    statusText = group.kind.dateMeaningAr
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            WhyExpander(
                label = "نطاق القياس بصراحة",
                horizontalPadding = 0.dp,
                text = "المهام ذات الترويسة المسجلة فقط (مهام قبل " +
                    "1.0.57 بلا ترويسة لا تُحسب) من أحدث " +
                    uiNumber(WeeklySummary.TASK_LOG_LIMIT) +
                    " سجل خطوة محمّل، والاستهلاك من التجميع اليومي " +
                    "كما أبلغ الخادم بلا تكلفة ولا تقدير، والعادة " +
                    "بتاريخ آخر ظهور وذاكرة اللعبة بآخر تحديث لأنهما " +
                    "لا يحفظان تاريخ إنشاء. السجل لا يحفظ تطبيق كل " +
                    "مهمة فلا قسم «أكثر التطبيقات» هنا."
            )
        }
        item {
            Button(
                onClick = {
                    summary?.let { data ->
                        previewText = WeeklySummary.shareTextAr(
                            data, ::weeklyDateAr
                        )
                    }
                },
                enabled = summary != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("weekly_summary_share_button"),
                shape = aliButtonShape(),
                border = aliAccentBorder(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppleTeal,
                    contentColor = AppleOnTeal
                )
            ) {
                Text(
                    "مشاركة الملخص — معاينة أولًا",
                    fontWeight = FontWeight.Bold
                )
            }
        }
        if (summary?.isEmpty == true) {
            item {
                EmptyState(
                    icon = Icons.Rounded.BarChart,
                    message = "حصاد الأسبوع يظهر هنا حين تتراكم بيانات حقيقية."
                )
            }
        }
    }

    previewText?.let { text ->
        AlertDialog(
            shape = aliPersonalityShape(28.dp),
            onDismissRequest = { previewText = null },
            containerColor = AppleCardSurface,
            titleContentColor = AppleTextPrimary,
            textContentColor = AppleTextPrimary,
            title = {
                Text(
                    text = "مشاركة الملخص",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = "هذا هو النص الكامل الذي سيخرج حرفيًا — " +
                            "لقطة لحظة فتح هذه المعاينة، منقّى من " +
                            "الأسرار. راجعه ثم شاركه كما هو.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppleTextSecondary
                    )
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall,
                        color = AppleTextPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState())
                            .semantics {
                                contentDescription =
                                    "معاينة نص ملخص آخر ٧ أيام كاملًا"
                            }
                            .testTag("weekly_summary_preview")
                    )
                }
            },
            confirmButton = {
                Button(
                    border = aliAccentBorder(),
                    shape = aliButtonShape(),
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        runCatching {
                            context.startActivity(
                                Intent.createChooser(send, "مشاركة الملخص")
                            )
                        }
                        previewText = null
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("weekly_summary_share_confirm_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppleTeal,
                        contentColor = AppleOnTeal
                    )
                ) {
                    Text("مشاركة هذا النص كما هو", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    shape = aliButtonShape(),
                    onClick = { previewText = null },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("weekly_summary_share_close_button"),
                    border = aliAccentBorder()
                        ?: BorderStroke(1.dp, AppleSeparator)
                ) {
                    Text("إغلاق", color = AppleTextPrimary)
                }
            }
        )
    }
}
