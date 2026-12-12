package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.example.data.ai.ActionLogStat
import com.example.data.ai.ActionLogStats
import com.example.data.ai.DailyUsageRecord
import com.example.data.ai.ModelCallPurpose
import com.example.data.ai.ModelUsageCounter
import com.example.data.ai.ModelUsageDaily
import com.example.data.ai.TaskStepStats
import com.example.data.ai.UsageStats
import com.example.data.local.ActionLogRepository
import com.example.data.local.ModelUsageDailyStore
import com.example.data.local.ActionStatus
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
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * شاشة «الاستهلاك» (أدوات متقدمة): شفافية بلا اختراع.
 * - تجميع دائم آخر 30 يومًا (ModelUsageDailyStore في Room):
 *   اليوم/٧ أيام/٣٠ يومًا نداءات وتوكنات مقسمة بالغرض، يبقى
 *   بعد موت العملية. يبدأ من إصدار 1.0.56 — لا أثر رجعي.
 * - نداءات الجلسة الحالية من ModelUsageCounter مقسمة بالغرض
 *   والنموذج والمستوى؛ التوكنات فقط مما أبلغه الخادم في
 *   usageMetadata، وما لم يُقاس يُعلن «غير مُقاس بعد».
 * - إجراءات آخر 7 أيام من سجل الإجراءات المؤرخ (نجح/فشل/…)
 *   مع تفصيل يومي.
 * - متوسط خطوات المهمة من الخطوات المربوطة بمعرّف مهمة
 *   (1.0.56 فصاعدًا)؛ الأقدم بلا معرّف ويُستثنى بصدق.
 */
@Composable
fun UsageScreen(
    modelUsageCounter: ModelUsageCounter,
    actionLogRepository: ActionLogRepository,
    modelUsageDailyStore: ModelUsageDailyStore,
    stepTimingStore: com.example.executor.StepTimingStore? = null,
    providerStates: List<com.example.providers.ProviderUiState>? = null,
    geminiQuotaState: com.example.providers.GeminiQuotaState? = null,
    // 1.1.20: لقطة بطاقة «بطاريتي» — null يعني قراءة حقيقية
    // من المخزن وحالة الخدمتين، واللقطات تزرعها بشكل حقيقي.
    batterySnapshot: com.example.system.BatterySnapshot? = null
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val battery = remember(batterySnapshot) {
        batterySnapshot ?: run {
            val now = System.currentTimeMillis()
            val store = com.example.system.BatteryRuntimeStore(context)
            val taskSince = com.example.service
                .TaskExecutionService.runningSinceMs
            val wakeSince = com.example.wakeword
                .WakeWordService.listeningSinceMs
            com.example.system.BatterySnapshot(
                taskRunningSinceMs = taskSince,
                wakeListeningSinceMs = wakeSince,
                taskTodayMs = store.todayCompletedMs(
                    com.example.system.BatterySource.TASK_SERVICE, now
                ) + (taskSince?.let {
                    com.example.system.BatteryRuntimePolicy
                        .todayPortionMs(it, now, now)
                } ?: 0L),
                wakeTodayMs = store.todayCompletedMs(
                    com.example.system.BatterySource.WAKE_LISTENING, now
                ) + (wakeSince?.let {
                    com.example.system.BatteryRuntimePolicy
                        .todayPortionMs(it, now, now)
                } ?: 0L),
                nowMs = now
            )
        }
    }
    val snapshot = remember { modelUsageCounter.snapshot() }
    var logStats by remember { mutableStateOf<ActionLogStats?>(null) }
    var taskStepStats by remember { mutableStateOf<TaskStepStats?>(null) }
    var dailyRecords by remember { mutableStateOf<List<DailyUsageRecord>?>(null) }
    // 1.1.17: أسباب فشل/توقف المهام آخر 30 يومًا.
    var failureStats by remember {
        mutableStateOf<com.example.executor.TaskFailureStats?>(null)
    }
    // 1.0.98: ملخص سرعة الخطوة من عينات مراحل محلية (أرقام فقط).
    val stepPhaseStats = remember(stepTimingStore) {
        stepTimingStore?.let {
            com.example.executor.StepTiming.summarize(it.load())
        }.orEmpty()
    }
    LaunchedEffect(Unit) {
        val now = System.currentTimeMillis()
        val logs = withContext(Dispatchers.IO) {
            actionLogRepository.getLogsSince(
                UsageStats.windowStartMs(now, ModelUsageDaily.RETENTION_DAYS)
            )
        }
        val stats = logs.map {
            ActionLogStat(
                it.timestamp, ActionStatus.fromName(it.status), it.taskId
            )
        }
        val runs = withContext(Dispatchers.IO) {
            actionLogRepository.getTaskRunsSince(
                UsageStats.windowStartMs(now, ModelUsageDaily.RETENTION_DAYS)
            )
        }
        failureStats = com.example.executor.TaskFailureStatsPolicy
            .summarize(logs = logs, runs = runs, nowMs = now)
        logStats = UsageStats.summarizeActionLogs(logs = stats, nowMs = now)
        taskStepStats = UsageStats.summarizeTaskSteps(logs = stats, nowMs = now)
        dailyRecords = withContext(Dispatchers.IO) {
            modelUsageDailyStore.loadLastDays(ModelUsageDaily.RETENTION_DAYS)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("usage_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenIntro(
                title = "الاستهلاك",
                shortLine = "أرقام حقيقية مقاسة — ما لا يُقاس مكتوب " +
                    "صراحة، ولا تكلفة ولا فوترة هنا"
            )
        }

        // 1.1.13: بطاقة الحصص أولًا — إجراءات اليوم/الأسبوع
        // من سجل الإجراءات نفسه، وكل مزوّد مفعّل بنداءات
        // اليوم وآخر نفاد حصة وحالة التبديل التلقائي.
        item {
            GroupedContainer(title = "الاستعمال والحصص") {
                Text(
                    com.example.providers.FreeProviders
                        .NO_PAID_LIMIT_AR,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppleTextSecondary,
                    modifier = Modifier.padding(
                        horizontal = 16.dp, vertical = 8.dp
                    )
                )
                GroupDivider()
                val stats = logStats
                if (stats == null) {
                    LoadingState("جارٍ قراءة سجل الإجراءات…")
                } else {
                    UsageRow(
                        "إجراءات اليوم",
                        (stats.days.lastOrNull()?.total ?: 0)
                            .toString(),
                        bold = true
                    )
                    UsageRow(
                        "إجراءات آخر 7 أيام",
                        stats.total.toString()
                    )
                }
                val now = System.currentTimeMillis()
                geminiQuotaState?.let { gemini ->
                    QuotaProviderRow(
                        title = "Gemini (الأساسي) — " +
                            if (gemini.inCooldown(now)) {
                                "نفدت حصته — في تهدئة حتى " +
                                    com.example.providers
                                        .FreeProviders.quotaTimeAr(
                                            gemini.cooldownUntilMs,
                                            now
                                        )
                            } else {
                                "جاهز"
                            },
                        detail = "أكمل اليوم: " +
                            "${gemini.callsToday} نداءً • " +
                            lastQuotaAr(gemini.lastQuotaMs, now) +
                            " • عند نفاد حصته أبدّل للاحتياطي " +
                            "النصي تلقائيًا وأعلن ذلك"
                    )
                }
                val enabledProviders = providerStates
                    ?.filter { it.config.enabled }
                when {
                    enabledProviders == null -> Text(
                        "المزوّدات الاحتياطية غير مقاسة في " +
                            "هذا العرض.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppleTextSecondary,
                        modifier = Modifier.padding(
                            horizontal = 16.dp, vertical = 8.dp
                        )
                    )
                    enabledProviders.isEmpty() -> Text(
                        "لا مزوّد احتياطي مفعّل — فعّل واحدًا " +
                            "مجانيًا من «المزوّدات المجانية» " +
                            "ليتولى عند نفاد حصة Gemini.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppleTextSecondary,
                        modifier = Modifier.padding(
                            horizontal = 16.dp, vertical = 8.dp
                        )
                    )
                    else -> enabledProviders.forEach { uiState ->
                        QuotaProviderRow(
                            title = uiState.config.nameAr +
                                " — " + uiState.status.labelAr +
                                if (uiState.status ==
                                    com.example.providers
                                        .ProviderStatus
                                        .QUOTA_COOLDOWN
                                ) {
                                    " حتى " + com.example.providers
                                        .FreeProviders.quotaTimeAr(
                                            uiState.state
                                                .cooldownUntilMs,
                                            now
                                        )
                                } else {
                                    ""
                                },
                            detail = "محاولات اليوم: " +
                                uiState.state.attemptsOn(now) +
                                " (منها اختبار المفتاح) • " +
                                "ناجحة إجمالًا: " +
                                uiState.state.calls + " • " +
                                lastQuotaAr(
                                    uiState.state.lastQuotaMs, now
                                ) +
                                " • توكنات مُبلَّغة: " +
                                if (uiState.state
                                        .callsWithTokens == 0
                                ) {
                                    "غير مقاسة"
                                } else {
                                    formatCount(
                                        uiState.state.totalTokens
                                    )
                                } +
                                " • في سلسلة التبديل التلقائي " +
                                "بترتيبها"
                        )
                    }
                }
                Text(
                    "العدّادات أعداد وطوابع زمنية فقط على " +
                        "هاتفك — بلا مفاتيح ولا محتوى مهام، " +
                        "خارج النسخ الاحتياطي، وتشملها " +
                        "«حذف كل بياناتي». عدّ اليوم يبدأ من " +
                        "هذا الإصدار فلا أثر رجعي، وحصة " +
                        "المزوّد نفسه عنده لا عندي: لا أعرف " +
                        "المتبقي منها فلا أعرض رقمًا مخترعًا.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppleTextSecondary,
                    modifier = Modifier.padding(
                        horizontal = 16.dp, vertical = 8.dp
                    )
                )
            }
        }

        // 1.1.17: لماذا تفشل مهامي؟ سبب رئيسي واحد لكل
        // مهمة فاشلة/متوقفة آخر 30 يومًا مع شريط نسبة،
        // وأكثر سبب مصنّف وخطوة علاجه. فئات فقط على
        // الهاتف، خارج النسخ الاحتياطي، وتشملها
        // «حذف كل بياناتي» مع سجل المهام نفسه.
        item {
            GroupedContainer(title = "لماذا تفشل مهامي؟ — آخر 30 يومًا") {
                val failures = failureStats
                when {
                    failures == null ->
                        LoadingState("جارٍ قراءة سجل المهام…")
                    failures.totalFailedOrStopped == 0 ->
                        EmptyState(
                            icon = Icons.Rounded.BarChart,
                            message = "لا مهام فاشلة أو متوقفة " +
                                "مسجلة في آخر 30 يومًا — " +
                                "إما نجحت مهامك أو لم تُنفَّذ " +
                                "مهمة بعد. يبدأ تصنيف السبب " +
                                "من هذا الإصدار."
                        )
                    else -> {
                        UsageRow(
                            "مهام فاشلة أو متوقفة",
                            failures.totalFailedOrStopped
                                .toString(),
                            bold = true
                        )
                        failures.counts.forEach { row ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        horizontal = 16.dp,
                                        vertical = 10.dp
                                    )
                            ) {
                                Text(
                                    row.labelAr + " — " +
                                        row.count + " (" +
                                        row.percent + "٪)",
                                    style = MaterialTheme
                                        .typography.bodyLarge,
                                    fontWeight = if (
                                        row.reason != null &&
                                        row.reason ==
                                        failures.topReason
                                    ) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Normal
                                    },
                                    color = AppleTextPrimary
                                )
                                com.ali.theme.AliLinearProgress(
                                    progress = row.percent / 100f,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp)
                                )
                            }
                            GroupDivider()
                        }
                        failures.topReason?.let { top ->
                            Text(
                                "أكثر سبب: " + top.labelAr +
                                    ". خطوة عملية: " +
                                    top.adviceAr,
                                style = MaterialTheme
                                    .typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color = AppleTextPrimary,
                                modifier = Modifier.padding(
                                    horizontal = 16.dp,
                                    vertical = 8.dp
                                )
                            )
                            GroupDivider()
                        }
                        Text(
                            "سبب رئيسي واحد لكل مهمة بدأ " +
                                "تنفيذها، فئات فقط بلا نص " +
                                "شاشة ولا محتوى مهمة، على " +
                                "هاتفك وحده. مهام قبل هذا " +
                                "الإصدار بلا سبب مسجل فتظهر " +
                                "غير مصنّفة بصدق، وفشل " +
                                "التخطيط قبل بدء تنفيذ خطة " +
                                "لا يدخل هذا العدّ بعد.",
                            style = MaterialTheme
                                .typography.bodyMedium,
                            color = AppleTextSecondary,
                            modifier = Modifier.padding(
                                horizontal = 16.dp,
                                vertical = 8.dp
                            )
                        )
                    }
                }
            }
        }

        // 1.1.20: بطاريتي — ما يعمل الآن ومدة عمل كل مصدر
        // اليوم، مدد مقاسة فقط بلا نسبة مخترعة.
        item {
            GroupedContainer(title = "بطاريتي — ما يعمل وكم عمل اليوم") {
                if (battery.nothingRunning) {
                    UsageRow(
                        "يعمل الآن",
                        "لا شيء — لا خدمة تنفيذ ولا استماع",
                        bold = true
                    )
                } else {
                    battery.taskRunningSinceMs?.let { since ->
                        UsageRow(
                            "يعمل الآن — خدمة تنفيذ مهمة",
                            "منذ " + com.example.system
                                .BatteryRuntimePolicy
                                .formatDurationAr(battery.nowMs - since),
                            bold = true
                        )
                    }
                    battery.wakeListeningSinceMs?.let { since ->
                        UsageRow(
                            "يعمل الآن — استماع كلمة التنبيه",
                            "منذ " + com.example.system
                                .BatteryRuntimePolicy
                                .formatDurationAr(battery.nowMs - since),
                            bold = true
                        )
                    }
                }
                GroupDivider()
                UsageRow(
                    "خدمة تنفيذ مهام اليوم",
                    com.example.system.BatteryRuntimePolicy
                        .formatDurationAr(battery.taskTodayMs)
                )
                UsageRow(
                    "استماع كلمة التنبيه اليوم",
                    com.example.system.BatteryRuntimePolicy
                        .formatDurationAr(battery.wakeTodayMs)
                )
                battery.adviceAr?.let { advice ->
                    GroupDivider()
                    Text(
                        advice,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = AppleTextPrimary,
                        modifier = Modifier.padding(
                            horizontal = 16.dp, vertical = 8.dp
                        )
                    )
                }
                GroupDivider()
                Text(
                    "هذه مدد عمل مقاسة على هاتفك، لا نسبة " +
                        "بطارية: النسبة الحقيقية يحسبها نظام " +
                        "الهاتف وحده وتظهر في صفحة التطبيق " +
                        "بإعدادات النظام. لا قفل استيقاظ في " +
                        "التطبيق، وخدمة التنفيذ تعمل أثناء " +
                        "مهمة فقط وتُوقَف بإعلان إن صمتت " +
                        "نصف ساعة بلا تقدم. مدة جارية يقطعها " +
                        "موت العملية لا تُحسب، فلا رقم وهمي. " +
                        "المدد خارج النسخ الاحتياطي وتشملها " +
                        "«حذف كل بياناتي».",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppleTextSecondary,
                    modifier = Modifier.padding(
                        horizontal = 16.dp, vertical = 8.dp
                    )
                )
                androidx.compose.material3.OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                android.content.Intent(
                                    android.provider.Settings
                                        .ACTION_APPLICATION_DETAILS_SETTINGS,
                                    ("package:" +
                                        context.packageName).toUri()
                                )
                            )
                        }
                    },
                    shape = com.ali.theme.aliButtonShape(),
                    border = com.ali.theme.aliAccentBorder(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .testTag("battery_system_settings_button")
                ) {
                    Text("نسبة البطارية الحقيقية من إعدادات النظام")
                }
            }
        }

        item {
            GroupedContainer(title = "نداءات النموذج والتوكنات — تجميع دائم") {
                    val records = dailyRecords
                    when {
                        records == null ->
                            LoadingState("جارٍ قراءة التجميع اليومي…")
                        records.all { it.calls == 0 } -> EmptyState(
                            icon = Icons.Rounded.BarChart,
                            message = "لا نداءات مسجلة في التجميع الدائم بعد — " +
                                "يبدأ التجميع من هذا الإصدار ويبقى بعد " +
                                "إغلاق التطبيق."
                        )
                        else -> {
                            val now = System.currentTimeMillis()
                            listOf(1 to "اليوم", 7 to "آخر 7 أيام", 30 to "آخر 30 يومًا")
                                .forEach { (days, label) ->
                                    val period = ModelUsageDaily.summarizePeriod(
                                        records, now, days
                                    )
                                    UsageRow(
                                        "$label — نداءات",
                                        period.calls.toString(),
                                        bold = days == 1
                                    )
                                    UsageRow(
                                        "$label — توكنات",
                                        if (period.callsWithTokens == 0) {
                                            "غير مُقاسة بعد"
                                        } else {
                                            formatCount(period.totalTokens)
                                        }
                                    )
                                }
                            val month = ModelUsageDaily.summarizePeriod(
                                records, now, ModelUsageDaily.RETENTION_DAYS
                            )
                            ModelCallPurpose.entries.forEach { purpose ->
                                UsageRow(
                                    "آخر 30 يومًا — ${purpose.labelAr}",
                                    (month.callsByPurpose[purpose] ?: 0)
                                        .toString()
                                )
                            }
                            if (month.fallbackCalls > 0) {
                                UsageRow(
                                    "آخر 30 يومًا — تحويل احتياطي",
                                    month.fallbackCalls.toString()
                                )
                            }
                            Text(
                                "التوكنات من ${month.callsWithTokens} نداءً " +
                                    "أبلغ الخادم توكناته من أصل " +
                                    "${month.calls} في آخر 30 يومًا.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppleTextSecondary,
                                modifier = Modifier.padding(
                                    horizontal = 16.dp, vertical = 8.dp
                                )
                            )
                        }
                    }
            }
        }

        item {
            GroupedContainer(title = "نداءات النموذج هذه الجلسة") {
                    if (snapshot.totalCalls == 0) {
                        EmptyState(
                            icon = Icons.Rounded.BarChart,
                            message = "لا نداءات نموذج في هذه الجلسة بعد — " +
                                "أرسل أمرًا وستظهر هنا مقسمة بالغرض."
                        )
                    } else {
                        UsageRow("المجموع", snapshot.totalCalls.toString(), bold = true)
                        ModelCallPurpose.entries.forEach { purpose ->
                            UsageRow(
                                purpose.labelAr,
                                (snapshot.callsByPurpose[purpose] ?: 0).toString()
                            )
                        }
                        if (snapshot.fallbackCalls > 0) {
                            UsageRow("تحويل احتياطي", snapshot.fallbackCalls.toString())
                        }
                        snapshot.lastModelUsed?.let {
                            UsageRow("آخر نموذج", it)
                        }
                        snapshot.callsByModel.forEach { (model, count) ->
                            UsageRow("نموذج $model", count.toString())
                        }
                        snapshot.callsByTier.forEach { (tier, count) ->
                            UsageRow("المستوى $tier", count.toString())
                        }
                    }
            }
        }

        item {
            GroupedContainer(title = "التوكنات هذه الجلسة") {
                    if (snapshot.callsWithTokens == 0) {
                        Text(
                            "غير مُقاسة بعد في هذه الجلسة: لم يصل رد نموذج " +
                                "يحمل عدّاد توكنات حتى الآن، فلا رقم يُعرض.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppleTextSecondary
                        )
                    } else {
                        UsageRow(
                            "توكنات الإدخال",
                            formatCount(snapshot.promptTokens)
                        )
                        UsageRow(
                            "توكنات الرد",
                            formatCount(snapshot.candidatesTokens)
                        )
                        UsageRow(
                            "المجموع",
                            formatCount(snapshot.totalTokens),
                            bold = true
                        )
                        Text(
                            buildString {
                                append(
                                    "من ${snapshot.callsWithTokens} نداءً أبلغ " +
                                        "الخادم توكناته من أصل ${snapshot.totalCalls}."
                                )
                                if (snapshot.callsMissingCandidatesTokens > 0) {
                                    append(
                                        " ${snapshot.callsMissingCandidatesTokens} " +
                                            "منها بلا عدّاد توكنات رد."
                                    )
                                }
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppleTextSecondary
                        )
                    }
            }
        }

        item {
            GroupedContainer(title = "إجراءات آخر 7 أيام (سجل الإجراءات)") {
                    val stats = logStats
                    when {
                        stats == null -> LoadingState("جارٍ قراءة سجل الإجراءات…")
                        stats.total == 0 -> EmptyState(
                            icon = Icons.Rounded.BarChart,
                            message = "لا إجراءات مسجلة في آخر 7 أيام."
                        )
                        else -> {
                            UsageRow("نجح", stats.succeeded.toString(), bold = true)
                            UsageRow("فشل", stats.failed.toString())
                            if (stats.cancelled > 0) {
                                UsageRow("أُلغي", stats.cancelled.toString())
                            }
                            if (stats.unverified > 0) {
                                UsageRow("تعذّر التحقق", stats.unverified.toString())
                            }
                            if (stats.pendingApproval > 0) {
                                UsageRow(
                                    "بانتظار الموافقة",
                                    stats.pendingApproval.toString()
                                )
                            }
                            if (stats.undone > 0) {
                                UsageRow("تم التراجع", stats.undone.toString())
                            }
                            // اسم اليوم عربي والتاريخ بأرقام لاتينية
                            // معزولة الاتجاه حتى لا ينعكس 11/12 بصريًا.
                            val weekdayFormat = remember {
                                SimpleDateFormat("EEE", Locale("ar"))
                            }
                            val dateFormat = remember {
                                SimpleDateFormat("dd/MM", Locale.US)
                            }
                            stats.days.asReversed().forEach { day ->
                                UsageRow(
                                    weekdayFormat.format(Date(day.dayStartMs)) +
                                        " \u2066" +
                                        dateFormat.format(Date(day.dayStartMs)) +
                                        "\u2069",
                                    "نجح ${day.succeeded} • فشل ${day.failed}" +
                                        if (day.other > 0) " • أخرى ${day.other}" else ""
                                )
                            }
                        }
                    }
            }
        }

        item {
            GroupedContainer(title = "خطوات المهمة (آخر 30 يومًا)") {
                    val steps = taskStepStats
                    when {
                        steps == null ->
                            LoadingState("جارٍ قراءة سجل الإجراءات…")
                        steps.averageSteps == null -> Text(
                            "غير مُقاس بعد: لم تُنفَّذ مهمة بخطوات " +
                                "مربوطة بمعرّف مهمة حتى الآن (الربط بدأ " +
                                "في هذا الإصدار).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppleTextSecondary
                        )
                        else -> {
                            UsageRow(
                                "متوسط الخطوات للمهمة",
                                String.format(
                                    Locale.US, "%.1f", steps.averageSteps
                                ),
                                bold = true
                            )
                            UsageRow(
                                "مهام مقاسة",
                                steps.measuredTasks.toString()
                            )
                            UsageRow(
                                "خطوات مربوطة",
                                steps.totalSteps.toString()
                            )
                        }
                    }
            }
        }

        item {
            GroupedContainer(title = "سرعة الخطوة — مراحل مقاسة على هاتفك") {
                    if (stepPhaseStats.isEmpty()) {
                        EmptyState(
                            icon = Icons.Rounded.BarChart,
                            message = "لا عينات سرعة بعد — نفّذ مهمة " +
                                "بخطوات وستظهر هنا مدة كل مرحلة: " +
                                "ملاحظة، نموذج، تنفيذ، تحقق، انتظار. " +
                                "أرقام محلية فقط بلا أي محتوى."
                        )
                    } else {
                        stepPhaseStats.forEach { stat ->
                            // صف بسطرين: القيمة الطويلة في StatRow
                            // تسحق عمود التسمية (رُصد في لقطة).
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        horizontal = 16.dp,
                                        vertical = 10.dp
                                    )
                            ) {
                                Text(
                                    stat.phase.labelAr,
                                    style = MaterialTheme
                                        .typography.bodyLarge,
                                    fontWeight = if (
                                        stat.phase ==
                                        com.example.executor.StepTiming
                                            .slowestPhase(
                                                stepPhaseStats
                                            )?.phase
                                    ) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Normal
                                    },
                                    color = AppleTextPrimary
                                )
                                Text(
                                    "وسيط " + com.example.executor
                                        .StepTiming
                                        .formatDurationAr(stat.medianMs) +
                                        " • متوسط " +
                                        com.example.executor
                                            .StepTiming
                                            .formatDurationAr(
                                                stat.meanMs
                                            ) +
                                        " • عينات ${stat.samples}",
                                    style = MaterialTheme
                                        .typography.bodyMedium,
                                    color = AppleTextSecondary
                                )
                            }
                            GroupDivider()
                        }
                        // 1.1.14: أبطأ مرحلة مقاسة وخطوتها.
                        Text(
                            com.example.executor.StepTiming
                                .slowestAdviceAr(
                                    com.example.executor.StepTiming
                                        .slowestPhase(stepPhaseStats)
                                ),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            color = AppleTextPrimary,
                            modifier = Modifier.padding(
                                horizontal = 16.dp, vertical = 8.dp
                            )
                        )
                        GroupDivider()
                        Text(
                            "آخر ${com.example.executor.StepTiming.MAX_SAMPLES_PER_PHASE} " +
                                "عينة لكل مرحلة من مهامك الفعلية. " +
                                "الانتظار يشمل موافقتك على الحساس " +
                                "وسهم التنفيذ المرئي — لا يُختصر " +
                                "صامتًا. النموذج صاحب القرار دائمًا؛ " +
                                "القياس وحده لا يسرّع شيئًا.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppleTextSecondary,
                            modifier = Modifier.padding(
                                horizontal = 16.dp, vertical = 8.dp
                            )
                        )
                    }
            }
        }

        item {
            GroupedContainer(title = "حدود القياس") {
                    Text(
                        "• التجميع الدائم يبدأ من إصدار 1.0.56 ويحتفظ " +
                            "بآخر 30 يومًا؛ ما قبل ذلك غير مُقاس ولا " +
                            "يُقدَّر. عدّاد الجلسة وحده يتصفّر بموت " +
                            "العملية.\n" +
                            "• متوسط الخطوات من خطوات مربوطة بمعرّف " +
                            "مهمة فقط؛ السجلات الأقدم بلا معرّف " +
                            "وتُستثنى، ومهمة امتدت عبر حد النافذة " +
                            "تُحسب بخطواتها داخلها.\n" +
                            "• التوكنات تُجمع فقط من ردود أبلغها الخادم؛ " +
                            "لا تقدير ولا تكلفة مالية.\n" +
                            "• سرعة الخطوة من إصدار 1.0.98: مرحلة " +
                            "ومدة فقط على الجهاز، آخر عينات محدودة " +
                            "لكل مرحلة، وتشملها «حذف كل بياناتي». " +
                            "خطوات اللعب والمسارات المحلية خارج " +
                            "حلقة الخطة لا تدخلها بعد.\n" +
                            "• أسباب الفشل من إصدار 1.1.17: " +
                            "سبب رئيسي ومرحلة لكل مهمة فاشلة/" +
                            "متوقفة بدأ تنفيذها، فئات فقط " +
                            "خارج النسخ الاحتياطي وتشملها " +
                            "«حذف كل بياناتي»؛ ما قبلها غير " +
                            "مصنّف وفشل التخطيط قبل التنفيذ " +
                            "خارج العدّ.\n" +
                            "• عدّادات الحصص من إصدار 1.1.13: " +
                            "محاولات الاحتياطي اليوم تشمل اختبار " +
                            "المفتاح، ونداءات Gemini اليوم ما " +
                            "أكمله فعلًا، والمتبقي من حصة كل " +
                            "مزوّد عنده فلا يُعرض.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppleTextSecondary
                    )
            }
        }
    }
}

/** صف مزوّد في بطاقة الحصص: عنوان حالة وسطر تفاصيل. */
@Composable
private fun QuotaProviderRow(title: String, detail: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            color = AppleTextPrimary
        )
        Text(
            detail,
            style = MaterialTheme.typography.bodyMedium,
            color = AppleTextSecondary
        )
    }
    GroupDivider()
}

private fun lastQuotaAr(lastQuotaMs: Long, nowMs: Long): String =
    if (lastQuotaMs <= 0L) {
        "لا نفاد حصة مسجل بعد"
    } else {
        "آخر نفاد حصة: " + com.example.providers.FreeProviders
            .quotaTimeAr(lastQuotaMs, nowMs)
    }

@Composable
private fun UsageRow(label: String, value: String, bold: Boolean = false) {
    StatRow(label = label, value = value, bold = bold)
    GroupDivider()
}

private fun formatCount(value: Long): String =
    String.format(Locale.US, "%,d", value)
