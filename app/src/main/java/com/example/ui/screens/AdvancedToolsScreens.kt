package com.example.ui.screens

import androidx.core.content.edit

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.ali.theme.aliButtonShape
import com.example.diagnostics.DiagnosticsStore
import com.example.diagnostics.StartupMetrics
import com.example.executor.BENCHMARK_TASKS
import com.example.executor.BenchmarkAutoVerdict
import com.example.executor.BenchmarkHistoryCodec
import com.example.executor.BenchmarkObservation
import com.example.executor.BenchmarkRun
import com.example.executor.BenchmarkTask
import com.example.executor.BenchmarkVerification
import com.example.executor.benchmarkAutoVerdictLabelAr
import com.example.executor.benchmarkExpectationSummaryAr
import com.example.executor.benchmarkSuiteScoreAr
import com.example.executor.latestRunPerTask
import com.example.executor.selectBenchmarkObservation
import com.example.executor.summarizeBenchmark
import com.example.executor.verifyBenchmark
import com.example.model.ScreenSnapshot
import com.example.service.ScreenStateBridge
import com.example.ui.components.ApplePanelCard
import com.example.ui.components.DangerAction
import com.example.ui.components.GroupButtons
import com.example.ui.components.GroupDivider
import com.example.ui.components.GroupedContainer
import com.example.ui.components.PrimaryAction
import com.example.ui.components.ScreenIntro
import com.example.ui.components.SecondaryAction
import com.example.ui.components.SettingRow
import com.example.ui.components.StatRow
import com.example.ui.components.StatusKind
import com.example.ui.components.WhyExpander
import com.example.ui.components.uiDigits
import com.example.ui.components.uiNumber
import com.example.ui.components.EmptyState
import com.example.ui.theme.AppleTeal
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary
import com.example.ui.theme.StatusSuccess
import com.example.wakeword.WakeEnrollmentGoal
import com.example.wakeword.WakeSampleKind
import com.example.wakeword.WakeSampleQuality
import com.example.wakeword.WakeSampleStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.ui.components.DialogPrimaryAction
import com.example.ui.components.DialogSecondaryAction

private fun formatTime(ms: Long): String =
    SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(ms))

@Composable
private fun ToolHeader(title: String, subtitle: String) {
    ScreenIntro(title = title, shortLine = uiDigits(subtitle))
}

/**
 * مشغّل قياس الأداء: المهام الاثنتا عشرة تمر بمسار الأوامر الحقيقي.
 * حيث يوجد معيار حتمي (حزمة/نص ظاهر) يُلتقط آخر تطبيق أمامي آخر
 * أثناء التشغيل ويُحسب حكم آلي PASS/FAIL/UNKNOWN يعبّئ حكم علي
 * مسبقًا مع دليله، وحكمه اليدوي النهائي يبقى له ويستطيع تجاوزه؛
 * بلا معيار حتمي الحكم الآلي «غير حاسم» صراحة. التاريخ محلي.
 */
private fun ScreenSnapshot.toBenchmarkObservation(): BenchmarkObservation =
    BenchmarkObservation(
        packageName = packageName,
        // تسميات العناصر القابلة للنقر نصوص ظاهرة أيضًا؛ تلميحات
        // الحقول ليست قيمًا فلا تُحسب دليلًا.
        visibleTexts = visibleTexts + clickableLabels,
        capturedAtMs = capturedAt
    )

@Composable
fun BenchmarkScreen(onRunTask: (BenchmarkTask) -> Unit) {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("benchmark_history", Context.MODE_PRIVATE)
    }
    var runs by remember {
        mutableStateOf(BenchmarkHistoryCodec.decode(prefs.getString("runs", null)))
    }
    var pending by remember {
        val raw = prefs.getString("pending", null)?.split("\t")
        mutableStateOf(
            if (raw != null && raw.size == 2) {
                raw[0] to (raw[1].toLongOrNull() ?: 0L)
            } else null
        )
    }
    var verdictTask by remember { mutableStateOf<BenchmarkTask?>(null) }
    var autoVerification by remember {
        mutableStateOf<BenchmarkVerification?>(null)
    }
    // حكم علي المختار: يُعبَّأ من الآلي (PASS=نجح، FAIL=فشل) ويبقى
    // قابلًا للتجاوز يدويًا؛ UNKNOWN يتركه بلا اختيار.
    var selectedVerdict by remember { mutableStateOf<Boolean?>(null) }
    var steps by remember { mutableStateOf(1) }
    var calls by remember { mutableStateOf(1) }
    val latest = remember(runs) { latestRunPerTask(runs) }

    fun persist(newRuns: List<BenchmarkRun>) {
        runs = newRuns
        prefs.edit {
            putString("runs", BenchmarkHistoryCodec.encode(newRuns))
        }
    }

    /**
     * التقاط شاشة النهاية وحساب الحكم الآلي: لقطة طازجة إن كان
     * الأمامي تطبيقًا آخر، وإلا آخر لقطة محفوظة من أثناء هذا
     * التشغيل (عودة علي إلينا تجعل الطازجة شاشة القياس نفسها).
     */
    fun captureVerification(task: BenchmarkTask): BenchmarkVerification {
        val fresh = runCatching {
            ScreenStateBridge.getService()?.captureCurrentScreen()
        }.getOrNull()?.toBenchmarkObservation()
        val retained = ScreenStateBridge.retainedBenchmarkSnapshot()
            ?.toBenchmarkObservation()
        val observation = selectBenchmarkObservation(
            fresh = fresh,
            retained = retained,
            pendingStartedAtMs = pending?.second ?: 0L,
            ownPackage = context.packageName
        )
        return verifyBenchmark(task, observation, ownPackage = context.packageName)
    }

    fun openVerdict(task: BenchmarkTask) {
        steps = 1
        calls = 1
        val verification = captureVerification(task)
        autoVerification = verification
        selectedVerdict = when (verification.verdict) {
            BenchmarkAutoVerdict.PASS -> true
            BenchmarkAutoVerdict.FAIL -> false
            BenchmarkAutoVerdict.UNKNOWN -> null
        }
        verdictTask = task
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ToolHeader(
                "قياس الأداء المرجعي",
                "١٢ مهمة واقعية بمعايير نجاح واضحة. شغّل المهمة وراقبها؛ " +
                    "حيث يوجد معيار حتمي يعبّئ التحقق الآلي حكمك مسبقًا مع دليله، " +
                    "وحكمك النهائي يبقى لك وتستطيع تجاوزه."
            )
        }
        item {
            GroupedContainer(title = "خلاصة القياس") {
                SettingRow(
                    title = uiDigits(benchmarkSuiteScoreAr(runs)),
                    subtitle = uiDigits(
                        summarizeBenchmark(runs.map { it.toResult() })
                    )
                )
                if (runs.isNotEmpty()) {
                    GroupButtons {
                        DangerAction(
                            text = "مسح سجل القياس",
                            onClick = { persist(emptyList()) },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "benchmark_clear_history"
                        )
                    }
                }
            }
        }
        item {
            GroupedContainer(
                title = "مهام القياس",
                count = uiNumber(BENCHMARK_TASKS.size) + " مهمة"
            ) {
                BENCHMARK_TASKS.forEachIndexed { index, task ->
                    if (index > 0) GroupDivider()
                    val last = latest[task.id]
                    val isPending = pending?.first == task.id
                    SettingRow(
                        title = task.commandAr,
                        subtitle = "الفئة: " + task.category +
                            " • حد الخطوات: " + uiNumber(task.maxSteps) +
                            if (task.requiresApproval) {
                                " • تحتاج موافقتك"
                            } else {
                                ""
                            },
                        statusText = when {
                            isPending -> "بانتظار الحكم"
                            last == null -> "لم تُشغّل بعد"
                            last.succeeded -> "آخر تشغيل: ناجح"
                            else -> "آخر تشغيل: فاشل"
                        },
                        statusKind = when {
                            isPending -> StatusKind.WARN
                            last == null -> StatusKind.NEUTRAL
                            last.succeeded -> StatusKind.OK
                            else -> StatusKind.ERROR
                        }
                    )
                    WhyExpander(
                        label = "معيار النجاح والتحقق",
                        text = "معيار النجاح: " + task.successCriteriaAr +
                            "\n" + benchmarkExpectationSummaryAr(task) +
                            if (last != null) {
                                "\nآخر تشغيل " +
                                    uiNumber(formatTime(last.finishedAtMs)) +
                                    ": " +
                                    (if (last.succeeded) "ناجح" else "فاشل") +
                                    (benchmarkAutoVerdictLabelAr(
                                        last.autoVerdict
                                    )?.let { " • آلي: $it" } ?: "") +
                                    " • " + uiNumber(last.stepsUsed) +
                                    " خطوات • " +
                                    uiNumber(last.durationMs / 1000) +
                                    " ثانية"
                            } else {
                                ""
                            }
                    )
                    GroupButtons {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PrimaryAction(
                                text = "تشغيل المهمة",
                                onClick = {
                                    val now = System.currentTimeMillis()
                                    pending = task.id to now
                                    prefs.edit {
                                        putString("pending", "${task.id}\t$now")
                                    }
                                    // احتفظ بآخر لقطة لتطبيق آخر أثناء
                                    // التشغيل دليلًا للتحقق الآلي.
                                    ScreenStateBridge.armBenchmarkCapture(
                                        context.packageName
                                    )
                                    onRunTask(task)
                                },
                                modifier = Modifier.weight(1f),
                                testTag = "benchmark_run_${task.id}"
                            )
                            if (isPending) {
                                SecondaryAction(
                                    text = "تسجيل الحكم",
                                    onClick = { openVerdict(task) },
                                    modifier = Modifier.weight(1f),
                                    testTag = "benchmark_verdict_${task.id}"
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            GroupedContainer(
                title = "سجل التشغيلات",
                count = uiNumber(runs.size) + " تشغيل"
            ) {
                if (runs.isEmpty()) {
                    SettingRow(
                        title = "لا تشغيلات قياس بعد",
                        subtitle = "شغّل أول مهمة من الأعلى"
                    )
                } else {
                    runs.reversed().take(30)
                        .forEachIndexed { index, run ->
                            if (index > 0) GroupDivider()
                            val task = BENCHMARK_TASKS
                                .firstOrNull { it.id == run.taskId }
                            SettingRow(
                                title = (task?.category ?: run.taskId) +
                                    " — " +
                                    if (run.succeeded) "ناجح" else "فاشل",
                                subtitle = uiNumber(
                                    formatTime(run.finishedAtMs)
                                ) +
                                    (benchmarkAutoVerdictLabelAr(
                                        run.autoVerdict
                                    )?.let { " • آلي: $it" } ?: "") +
                                    " • " + uiNumber(run.stepsUsed) +
                                    " خطوات • " +
                                    uiNumber(run.modelCalls) +
                                    " استدعاءات • " +
                                    uiNumber(run.durationMs / 1000) + "ث" +
                                    if (run.autoEvidenceAr.isNotBlank()) {
                                        " • دليل التحقق الآلي: " +
                                            run.autoEvidenceAr
                                    } else {
                                        ""
                                    },
                                statusText = if (run.succeeded) {
                                    "ناجح"
                                } else {
                                    "فاشل"
                                },
                                statusKind = if (run.succeeded) {
                                    StatusKind.OK
                                } else {
                                    StatusKind.ERROR
                                }
                            )
                        }
                }
            }
        }
    }
verdictTask?.let { task ->
        AlertDialog(
            onDismissRequest = { verdictTask = null },
            title = { Text("حكمك على المهمة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("معيار النجاح: ${task.successCriteriaAr}")
                    autoVerification?.let { verification ->
                        Text(
                            "التحقق الآلي: ${verification.verdict.labelAr}" +
                                if (verification.capturedAtMs > 0L) {
                                    " • التُقطت الشاشة " +
                                        formatTime(verification.capturedAtMs)
                                } else {
                                    ""
                                },
                            fontWeight = FontWeight.Bold,
                            color = if (
                                verification.verdict == BenchmarkAutoVerdict.PASS
                            ) {
                                StatusSuccess
                            } else {
                                AppleTextPrimary
                            }
                        )
                        Text(verification.evidenceAr)
                        Text(
                            if (verification.verdict ==
                                BenchmarkAutoVerdict.UNKNOWN
                            ) {
                                "اختر حكمك بنفسك: نجح أو فشل."
                            } else {
                                "عُبّئ حكمك من الآلي مسبقًا — تستطيع تجاوزه يدويًا."
                            }
                        )
                        OutlinedButton(
                            onClick = {
                                val rechecked = captureVerification(task)
                                autoVerification = rechecked
                                selectedVerdict = when (rechecked.verdict) {
                                    BenchmarkAutoVerdict.PASS -> true
                                    BenchmarkAutoVerdict.FAIL -> false
                                    BenchmarkAutoVerdict.UNKNOWN -> null
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                                .testTag("benchmark_recheck"),
                            shape = aliButtonShape()
                        ) { Text("إعادة الفحص الآلي الآن", color = AppleTeal) }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (selectedVerdict == true) {
                            Button(
                                onClick = { selectedVerdict = true },
                                modifier = Modifier.weight(1f).height(48.dp)
                                    .testTag("benchmark_verdict_success"),
                                shape = aliButtonShape(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AppleTeal
                                )
                            ) { Text("نجح ✅") }
                        } else {
                            OutlinedButton(
                                onClick = { selectedVerdict = true },
                                modifier = Modifier.weight(1f).height(48.dp)
                                    .testTag("benchmark_verdict_success"),
                                shape = aliButtonShape()
                            ) { Text("نجح ✅", color = AppleTeal) }
                        }
                        if (selectedVerdict == false) {
                            Button(
                                onClick = { selectedVerdict = false },
                                modifier = Modifier.weight(1f).height(48.dp)
                                    .testTag("benchmark_verdict_fail"),
                                shape = aliButtonShape(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AppleTeal
                                )
                            ) { Text("فشل ❌") }
                        } else {
                            OutlinedButton(
                                onClick = { selectedVerdict = false },
                                modifier = Modifier.weight(1f).height(48.dp)
                                    .testTag("benchmark_verdict_fail"),
                                shape = aliButtonShape()
                            ) { Text("فشل ❌", color = AppleTeal) }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("الخطوات المستعملة: ${uiNumber(steps)}")
                        Row {
                            DialogSecondaryAction(onClick = { if (steps > 0) steps-- }) { Text("−") }
                            DialogSecondaryAction(onClick = { steps++ }) { Text("+") }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("استدعاءات النموذج: ${uiNumber(calls)}")
                        Row {
                            DialogSecondaryAction(onClick = { if (calls > 0) calls-- }) { Text("−") }
                            DialogSecondaryAction(onClick = { calls++ }) { Text("+") }
                        }
                    }
                }
            },
            confirmButton = {
                DialogPrimaryAction(
                    onClick = {
                        val succeeded = selectedVerdict ?: return@DialogPrimaryAction
                        val started = pending?.second
                            ?: System.currentTimeMillis()
                        persist(
                            runs + BenchmarkRun(
                                taskId = task.id,
                                startedAtMs = started,
                                finishedAtMs = System.currentTimeMillis(),
                                succeeded = succeeded,
                                stepsUsed = steps,
                                modelCalls = calls,
                                autoVerdict = autoVerification?.verdict?.name
                                    ?: "",
                                autoEvidenceAr = autoVerification?.evidenceAr
                                    ?: "",
                                observedPackage = autoVerification
                                    ?.observedPackage ?: ""
                            )
                        )
                        pending = null
                        prefs.edit {
                            remove("pending")
                        }
                        ScreenStateBridge.disarmBenchmarkCapture()
                        verdictTask = null
                    },
                    enabled = selectedVerdict != null,
                    modifier = Modifier.testTag("benchmark_verdict_confirm")
                ) { Text("تسجيل الحكم") }
            },
            dismissButton = {
                DialogSecondaryAction(onClick = { verdictTask = null }) { Text("إلغاء") }
            }
        )
    }
}

/** عارض التشخيص: قياسات إقلاع + سجل أعطال محلي قابل للنسخ والمسح. */
@Composable
fun DiagnosticsScreen() {
    val context = LocalContext.current
    val store = remember { DiagnosticsStore(context) }
    var crashes by remember { mutableStateOf(store.crashes()) }
    val samples = remember { store.startupSamples() }
    var expanded by remember { mutableStateOf<Long?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ToolHeader(
                "التشخيص والأداء",
                "قياسات إقلاع وسجل أعطال محليان على جهازك فقط، " +
                    "منقّيان من الأسرار قبل الحفظ."
            )
        }
        item {
            GroupedContainer(title = "الإقلاع البارد") {
                SettingRow(
                    title = uiDigits(StartupMetrics.summaryAr(samples)),
                    subtitle = if (samples.isNotEmpty()) {
                        "القياسات: " +
                            samples.joinToString("، ") { uiNumber(it) } +
                            " مللي ثانية"
                    } else {
                        null
                    }
                )
            }
        }
        item {
            GroupedContainer(
                title = "سجل الأعطال",
                count = uiNumber(crashes.size) + " عطل"
            ) {
                if (crashes.isEmpty()) {
                    SettingRow(
                        title = "لا أعطال مسجلة",
                        subtitle = "إن حدث عطل سيظهر هنا بدل أن يختفي"
                    )
                } else {
                    crashes.reversed().forEachIndexed { index, crash ->
                        if (index > 0) GroupDivider()
                        SettingRow(
                            title = crash.summary,
                            subtitle = uiNumber(formatTime(crash.atMs)),
                            statusText = "عطل مسجل",
                            statusKind = StatusKind.ERROR
                        )
                        GroupButtons {
                            Row(
                                horizontalArrangement =
                                    Arrangement.spacedBy(8.dp)
                            ) {
                                SecondaryAction(
                                    text = if (expanded == crash.atMs) {
                                        "إخفاء التفاصيل"
                                    } else {
                                        "عرض التفاصيل"
                                    },
                                    onClick = {
                                        expanded =
                                            if (expanded == crash.atMs) {
                                                null
                                            } else {
                                                crash.atMs
                                            }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                SecondaryAction(
                                    text = "نسخ",
                                    onClick = {
                                        val clipboard =
                                            context.getSystemService(
                                                Context.CLIPBOARD_SERVICE
                                            ) as ClipboardManager
                                        clipboard.setPrimaryClip(
                                            ClipData.newPlainText(
                                                "crash",
                                                "${crash.summary}\n" +
                                                    crash.stack
                                            )
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        if (expanded == crash.atMs) {
                            Text(
                                crash.stack,
                                style = MaterialTheme.typography.labelSmall,
                                color = AppleTextSecondary,
                                modifier = Modifier.padding(
                                    horizontal = 16.dp, vertical = 8.dp
                                )
                            )
                        }
                    }
                    GroupDivider()
                    GroupButtons {
                        DangerAction(
                            text = "مسح السجل",
                            onClick = {
                                store.clearCrashes()
                                crashes = emptyList()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "diagnostics_clear_crashes"
                        )
                    }
                }
            }
        }
    }
}

/**
 * تسجيل عينات «يا وكيل» بصوت علي مع بوابة جودة. لا كشف وهمي:
 * العينات تجهّز التدريب، والكاشف يبقى بلا نموذج حتى يُثبَّت.
 */
@Composable
fun WakeEnrollmentScreen() {
    val context = LocalContext.current
    val store = remember { WakeSampleStore(context) }
    val scope = rememberCoroutineScope()
    var samples by remember { mutableStateOf(store.samples()) }
    var recording by remember { mutableStateOf<WakeSampleKind?>(null) }
    var lastVerdict by remember { mutableStateOf("") }
    val positive = samples.count { it.kind == WakeSampleKind.POSITIVE && it.accepted }
    val negative = samples.count { it.kind == WakeSampleKind.NEGATIVE && it.accepted }
    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var testingMic by remember { mutableStateOf(false) }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        micGranted = granted
        lastVerdict = if (granted) {
            "مُنح إذن الميكروفون — جرّب اختبار الميكروفون أولًا."
        } else {
            "رُفض إذن الميكروفون — بلا إذن لا تسجيل ولا كشف. " +
                "فعّله من إعدادات الهاتف متى شئت."
        }
    }

    // اختبار عينة موجّه (1.1.4): ثانية ونصف بصوت طبيعي، حكم
    // جودة فوري، ولا يُحفظ شيء — لتعرف المسافة والضجيج قبل
    // استهلاك عينات حقيقية.
    fun testMic() {
        if (recording != null || testingMic || !micGranted) return
        testingMic = true
        lastVerdict = "اختبار الميكروفون: قل «يا وكيل» بصوتك الطبيعي…"
        scope.launch {
            val pcm = withContext(Dispatchers.IO) { recordPcm16k(maxMs = 1_500) }
            testingMic = false
            if (pcm == null || pcm.isEmpty()) {
                lastVerdict = "فشل اختبار الميكروفون — تأكد من الإذن " +
                    "وأن لا تطبيق آخر يمسك الميكروفون."
                return@launch
            }
            val durationMs = pcm.size * 1000L / 16_000
            val (rms, peak) = WakeSampleQuality.stats(pcm)
            val (accepted, verdict) =
                WakeSampleQuality.verdict(durationMs, rms, peak)
            lastVerdict = if (accepted) {
                "اختبار ناجح: مستوى صوتك مناسب لهذه المسافة. " +
                    "لم يُحفظ شيء — سجّل عيناتك الآن."
            } else {
                "اختبار الميكروفون: $verdict لم يُحفظ شيء."
            }
        }
    }

    fun record(kind: WakeSampleKind) {
        if (recording != null || !micGranted) return
        recording = kind
        lastVerdict = "يسجّل… قل " +
            if (kind == WakeSampleKind.POSITIVE) "«يا وكيل»" else "جملة عادية"
        scope.launch {
            val pcm = withContext(Dispatchers.IO) { recordPcm16k(maxMs = 2_500) }
            recording = null
            if (pcm == null || pcm.isEmpty()) {
                lastVerdict = "فشل التسجيل — تأكد من إذن الميكروفون."
                return@launch
            }
            val sample = withContext(Dispatchers.IO) { store.save(kind, pcm) }
            samples = store.samples()
            lastVerdict = sample.verdictAr +
                " (${sample.durationMs} مللي ثانية)"
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ToolHeader(
                "عينات كلمة التنبيه «يا وكيل»",
                WakeEnrollmentGoal.readinessAr(positive, negative)
            )
        }
        item {
            GroupedContainer(title = "تقدّم العينات") {
                SettingRow(
                    title = uiDigits(
                        WakeEnrollmentGoal.progressAr(positive, negative)
                    ),
                    subtitle = when {
                        !micGranted ->
                            "إذن الميكروفون غير ممنوح — اضغط زر " +
                                "التفعيل أسفله"
                        lastVerdict.isNotBlank() -> uiDigits(lastVerdict)
                        else -> null
                    },
                    statusText = if (micGranted) {
                        "الميكروفون جاهز"
                    } else {
                        "بلا إذن ميكروفون"
                    },
                    statusKind = if (micGranted) {
                        StatusKind.OK
                    } else {
                        StatusKind.WARN
                    }
                )
                GroupButtons {
                    if (!micGranted) {
                        PrimaryAction(
                            text = "فعّل إذن الميكروفون",
                            onClick = {
                                micPermissionLauncher.launch(
                                    Manifest.permission.RECORD_AUDIO
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "wake_mic_permission"
                        )
                    } else {
                        SecondaryAction(
                            text = if (testingMic) {
                                "يختبر الميكروفون…"
                            } else {
                                "اختبار الميكروفون (لا يُحفظ)"
                            },
                            onClick = { testMic() },
                            enabled = recording == null && !testingMic,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "wake_mic_test"
                        )
                    }
                    PrimaryAction(
                        text = if (recording == WakeSampleKind.POSITIVE) {
                            "يسجّل الآن…"
                        } else {
                            "سجّل عينة «يا وكيل»"
                        },
                        onClick = { record(WakeSampleKind.POSITIVE) },
                        enabled = recording == null && micGranted,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "wake_record_positive"
                    )
                    SecondaryAction(
                        text = if (recording == WakeSampleKind.NEGATIVE) {
                            "يسجّل الآن…"
                        } else {
                            "سجّل عينة سلبية (كلام عادي)"
                        },
                        onClick = { record(WakeSampleKind.NEGATIVE) },
                        enabled = recording == null && micGranted,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "wake_record_negative"
                    )
                    if (samples.isNotEmpty()) {
                        DangerAction(
                            text = "حذف كل العينات",
                            onClick = {
                                store.deleteAll()
                                samples = emptyList()
                                lastVerdict = "حُذفت كل العينات من الجهاز."
                            },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "wake_delete_samples"
                        )
                    }
                }
            }
        }
        item {
            GroupedContainer(title = "خصوصية صوتك") {
                SettingRow(
                    title = "عيناتك على هاتفك فقط",
                    subtitle = "تخزين التطبيق الخاص، لا تُرسَل " +
                        "لأي خادم، وحذفها بزر واحد أعلاه"
                )
                GroupDivider()
                SettingRow(
                    title = "الكشف على جهازك، التفريغ بمحرّك النظام",
                    subtitle = "كشف «يا وكيل» محلي فقط؛ تفريغ " +
                        "أمرك بمحرّك النظام، وإن تعذّر يُرسَل " +
                        "التسجيل لمزوّدك — عند استعمالك الصوت فقط"
                )
            }
        }
        item {
            GroupedContainer(
                title = "العينات المسجلة",
                count = uiNumber(samples.size) + " عينة"
            ) {
                if (samples.isEmpty()) {
                    SettingRow(
                        title = "لا عينات بعد",
                        subtitle = "ابدأ بعينة «يا وكيل» بصوتك الطبيعي"
                    )
                } else {
                    samples.reversed().forEachIndexed { index, sample ->
                        if (index > 0) GroupDivider()
                        SettingRow(
                            title = if (
                                sample.kind == WakeSampleKind.POSITIVE
                            ) {
                                "إيجابية «يا وكيل»"
                            } else {
                                "سلبية (كلام عادي)"
                            },
                            subtitle = uiNumber(sample.durationMs) +
                                " مللي ثانية" +
                                if (sample.accepted) {
                                    ""
                                } else {
                                    " • " + sample.verdictAr
                                },
                            statusText = if (sample.accepted) {
                                "مقبولة"
                            } else {
                                "مرفوضة"
                            },
                            statusKind = if (sample.accepted) {
                                StatusKind.OK
                            } else {
                                StatusKind.ERROR
                            }
                        )
                    }
                }
            }
        }
    }
}

/** تسجيل PCM16 أحادي 16kHz حتى maxMs — يُستدعى من خيط IO فقط. */
private fun recordPcm16k(maxMs: Int): ShortArray? {
    val sampleRate = 16_000
    val minBuffer = AudioRecord.getMinBufferSize(
        sampleRate,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT
    )
    if (minBuffer <= 0) return null
    val recorder = try {
        @Suppress("MissingPermission")
        AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBuffer, sampleRate * 2)
        )
    } catch (e: Exception) {
        return null
    }
    if (recorder.state != AudioRecord.STATE_INITIALIZED) {
        recorder.release()
        return null
    }
    val maxSamples = sampleRate * maxMs / 1000
    val buffer = ShortArray(maxSamples)
    var total = 0
    try {
        recorder.startRecording()
        while (total < maxSamples) {
            val read = recorder.read(buffer, total, maxSamples - total)
            if (read <= 0) break
            total += read
        }
    } catch (e: Exception) {
        // نرجع بما التُقط إن وجد.
    } finally {
        runCatching { recorder.stop() }
        recorder.release()
    }
    return if (total == 0) null else buffer.copyOf(total)
}
