// شاشة «صحة الوكيل» (1.0.72): فحص فعلي لحظة فتحها يجمع حالة
// الوكيل من مصادرها القائمة فقط — موثوقية خلفية، مزوّدات، نسخ
// تلقائي، أوامر معلقة، أعطال، إقلاع، قفل، هدوء، استهلاك —
// بلا فحص شبكة مفاجئ ولا طلب أذونات مفاجئ. كل بند بحالة مقاسة
// وزر لوجهته الصحيحة، ومشاركة تقرير بمعاينة حرفية منقّاة.
package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ali.theme.aliAccentBorder
import com.ali.theme.aliButtonShape
import com.ali.theme.aliPersonalityShape
import com.example.backup.AutoBackupStore
import com.example.data.ai.ModelUsageDaily
import com.example.data.local.ModelUsageDailyStore
import com.example.data.local.PhoneAgentDatabase
import com.example.diagnostics.AgentHealth
import com.example.diagnostics.AgentHealthInput
import com.example.diagnostics.AgentHealthReport
import com.example.diagnostics.BackgroundReliability
import com.example.diagnostics.BackgroundReliabilityProbe
import com.example.diagnostics.DiagnosticsStore
import com.example.diagnostics.HealthAction
import com.example.diagnostics.HealthItem
import com.example.diagnostics.HealthPendingInput
import com.example.diagnostics.HealthProviderInput
import com.example.diagnostics.HealthStatus
import com.example.providers.ProviderStore
import com.example.quiet.QuietHoursPolicy
import com.example.quiet.QuietHoursStore
import com.example.reports.WeeklySummary
import com.example.reports.WeeklyUsageInput
import com.example.security.AppLockStore
import com.example.ui.components.ApplePanelCard
import com.example.ui.components.GroupButtons
import com.example.ui.components.GroupDivider
import com.example.ui.components.GroupedContainer
import com.example.ui.components.PrimaryAction
import com.example.ui.components.ScreenIntro
import com.example.ui.components.SecondaryAction
import com.example.ui.components.SettingRow
import com.example.ui.components.SettingSwitchRow
import com.example.ui.components.StatusKind
import com.example.ui.components.WhyExpander
import com.example.ui.components.uiNumber
import com.example.ui.components.LoadingState
import com.example.ui.theme.AppleCardSurface
import com.example.ui.theme.AppleOnTeal
import com.example.ui.theme.AppleSeparator
import com.example.ui.theme.AppleTeal
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary
import com.example.ui.theme.StatusCancelled
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusPendingContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun healthDateAr(ms: Long): String =
    SimpleDateFormat("HH:mm - dd/MM/yyyy", Locale.US).format(Date(ms))

/**
 * جمع الفحص من مصادره القائمة على IO: كل مصدر runCatching
 * مستقل فتعذّر مصدر لا يسقط الشاشة ولا يخترع حالة. لا شبكة
 * ولا طلب أذونات هنا — قراءة محلية فقط.
 */
internal suspend fun loadAgentHealth(
    context: android.content.Context
): AgentHealthReport = withContext(Dispatchers.IO) {
    val now = System.currentTimeMillis()
    val db = PhoneAgentDatabase.getInstance(context)
    val providerStore = ProviderStore(context)
    val diagnostics = DiagnosticsStore(context)

    val pending = runCatching {
        val active = db.queuedCommandDao()
            .observeActiveCommands().first()
        val states = active.map {
            pendingCommandState(it.status, it.createdAt, now)
        }
        HealthPendingInput(
            waiting = states.count { it == PendingCommandState.WAITING },
            running = states.count { it == PendingCommandState.RUNNING },
            needsConfirm = states.count {
                it == PendingCommandState.NEEDS_CONFIRM
            },
            expired = states.count { it == PendingCommandState.EXPIRED }
        )
    }.getOrDefault(HealthPendingInput())

    val usage = runCatching {
        val period = ModelUsageDaily.summarizePeriod(
            records = ModelUsageDailyStore(db.modelUsageDailyDao())
                .loadLastDays(WeeklySummary.WINDOW_DAYS),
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

    AgentHealth.build(
        AgentHealthInput(
            reliabilityChecks = BackgroundReliability.evaluate(
                BackgroundReliabilityProbe.probe(context)
            ),
            geminiCooldownUntilMs = runCatching {
                providerStore.geminiCooldownUntilMs()
            }.getOrDefault(0L),
            providers = runCatching {
                providerStore.uiStates(now).map {
                    HealthProviderInput(it.config.nameAr, it.status)
                }
            }.getOrDefault(emptyList()),
            autoBackup = runCatching {
                AutoBackupStore(context).status()
            }.getOrDefault(
                com.example.backup.AutoBackupStatus(
                    enabled = true, latestAtMs = null,
                    count = 0, lastFailureAtMs = null
                )
            ),
            pending = pending,
            lastCrashAtMs = runCatching {
                diagnostics.crashes().maxOfOrNull { it.atMs }
            }.getOrNull(),
            startupSamplesMs = runCatching {
                diagnostics.startupSamples()
            }.getOrDefault(emptyList()),
            appLockEnabled = runCatching {
                AppLockStore(context).isEnabled()
            }.getOrDefault(false),
            quietSettings = runCatching {
                QuietHoursStore(context).settings()
            }.getOrDefault(com.example.quiet.QuietHoursSettings()),
            quietMinuteOfDay = QuietHoursPolicy.nowMinuteOfDay(),
            usage7Days = usage,
            nowMs = now
        )
    )
}

private fun healthIcon(item: HealthItem): ImageVector = when (item.id) {
    "reliability_accessibility" -> Icons.Rounded.AccessibilityNew
    "reliability_battery" -> Icons.Rounded.BatteryChargingFull
    "reliability_notifications" -> Icons.Rounded.NotificationsActive
    "reliability_overlay" -> Icons.Rounded.Layers
    "reliability_exact_alarms" -> Icons.Rounded.Alarm
    "gemini" -> Icons.Rounded.SmartToy
    "fallback_providers" -> Icons.Rounded.CloudSync
    "auto_backup" -> Icons.Rounded.Backup
    "pending" -> Icons.Rounded.HourglassEmpty
    "crashes" -> Icons.Rounded.BugReport
    "startup" -> Icons.Rounded.RocketLaunch
    "app_lock" -> Icons.Rounded.Lock
    "quiet_hours" -> Icons.Rounded.NightsStay
    "usage_7d" -> Icons.Rounded.BarChart
    else -> Icons.Rounded.Favorite
}

@Composable
fun HealthScreen(
    onOpenRoute: (String) -> Unit = {},
    // للقطات/التدقيق فقط: تقرير مزروع؛ في التطبيق null
    // فيُفحص فعليًا عند الفتح والعودة وزر إعادة الفحص.
    seededReport: AgentHealthReport? = null,
    // للقطات فقط: سجل أعطال مزروع وحالة مفتاحه.
    seededCrashes: List<com.example.diagnostics.CrashRecord>? = null,
    seededCrashLogEnabled: Boolean? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf(seededReport) }
    var checking by remember { mutableStateOf(seededReport == null) }
    // 1.1.0: فشل الفحص نفسه يُصرَّح ولا يعلّق الشاشة على تحميل.
    var loadFailed by remember { mutableStateOf(false) }
    val diagnosticsStore = remember { DiagnosticsStore(context) }
    var crashLogEnabled by remember {
        mutableStateOf(
            seededCrashLogEnabled ?: diagnosticsStore.crashLogEnabled()
        )
    }
    var crashes by remember {
        mutableStateOf(seededCrashes ?: diagnosticsStore.crashes())
    }
    var previewText by remember { mutableStateOf<String?>(null) }
    var showAccessibilityDisclosure by remember {
        mutableStateOf(false)
    }

    fun recheck() {
        if (seededReport != null) return
        checking = true
        loadFailed = false
        scope.launch {
            val loaded = runCatching { loadAgentHealth(context) }
            report = loaded.getOrNull()
            loadFailed = loaded.isFailure
            if (seededCrashes == null) {
                crashes = diagnosticsStore.crashes()
            }
            checking = false
        }
    }

    LaunchedEffect(seededReport) {
        if (seededReport == null) recheck()
    }
    // العودة من إعدادات النظام تحدّث الفحص فورًا.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, seededReport) {
        if (seededReport != null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) recheck()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val data = report
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("health_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenIntro(
                title = "صحة الوكيل",
                shortLine = "فحص محلي لحظة فتحك الشاشة — بلا شبكة " +
                    "ولا أذونات مفاجئة"
            )
        }

        if (data == null && loadFailed && !checking) {
            item {
                GroupedContainer(title = "تعذّر الفحص") {
                    SettingRow(
                        title = "لم يكتمل فحص الصحة",
                        icon = Icons.Rounded.ErrorOutline,
                        subtitle = "حدث خطأ محلي أثناء جمع الحالة — " +
                            "لم يُرسل شيء لأي مكان. جرّب إعادة الفحص.",
                        statusText = "خطأ",
                        statusKind = StatusKind.ERROR
                    )
                }
            }
        } else if (data == null) {
            item { LoadingState("جارٍ فحص صحة الوكيل…") }
        } else {
            item {
                GroupedContainer {
                    SettingRow(
                        modifier = Modifier.testTag("health_summary"),
                        title = "\u200F" + uiNumber(data.summaryLineAr()),
                        icon = Icons.Rounded.Favorite,
                        subtitle = data.headlineAr(),
                        statusText = if (data.allReady) {
                            "كل شيء جاهز"
                        } else if (data.topAction?.critical == true) {
                            "إجراء حرج"
                        } else {
                            "يحتاج إجراء"
                        },
                        statusKind = when {
                            data.allReady -> StatusKind.OK
                            data.topAction?.critical == true ->
                                StatusKind.ERROR
                            else -> StatusKind.WARN
                        }
                    )
                    SettingRow(
                        title = "وقت الفحص",
                        icon = Icons.Rounded.Schedule,
                        subtitle = "الاختياري لا يُحسب ضدك",
                        value = healthDateAr(data.generatedAtMs)
                    )
                }
            }

            item {
                GroupedContainer(
                    title = "بنود الفحص",
                    count = uiNumber(data.items.size) + " بند"
                ) {
                    data.items.forEachIndexed { index, item ->
                        if (index > 0) GroupDivider()
                        HealthItemRow(
                            item = item,
                            onAction = {
                                when (item.action) {
                                    HealthAction.SYSTEM_SETTINGS ->
                                        item.reliabilityId?.let { id ->
                                            if (id ==
                                                com.example
                                                    .diagnostics
                                                    .ReliabilityItemId
                                                    .ACCESSIBILITY &&
                                                !com.example
                                                    .permissions
                                                    .PermissionHelper
                                                    .isAccessibilityEnabled(
                                                        context
                                                    )
                                            ) {
                                                // إفصاح وموافقة
                                                // صريحة أولًا.
                                                showAccessibilityDisclosure =
                                                    true
                                            } else {
                                                BackgroundReliabilityProbe
                                                    .openSettings(
                                                        context, id
                                                    )
                                            }
                                        }
                                    HealthAction.PROVIDERS ->
                                        onOpenRoute("providers")
                                    HealthAction.ABOUT ->
                                        onOpenRoute("about")
                                    HealthAction.PENDING ->
                                        onOpenRoute("pending")
                                    HealthAction.DIAGNOSTICS ->
                                        onOpenRoute("diagnostics")
                                    HealthAction.USAGE ->
                                        onOpenRoute("usage")
                                    HealthAction.RELIABILITY ->
                                        onOpenRoute("reliability")
                                    HealthAction.NONE -> Unit
                                }
                            }
                        )
                    }
                }
            }
        }

        item {
            // 1.1.0: سجل أعطال محلي اختياري بلا محتوى حساس.
            GroupedContainer(
                title = "سجل الأعطال المحلي",
                count = uiNumber(crashes.size) + " سجل"
            ) {
                SettingSwitchRow(
                    title = "تسجيل الأعطال على هذا الهاتف",
                    icon = Icons.Rounded.BugReport,
                    subtitle = "صنف الخطأ ومواضع الكود فقط — " +
                        "بلا رسائل ولا إرسال خارجي",
                    checked = crashLogEnabled,
                    testTag = "crash_log_switch",
                    onCheckedChange = { enabled ->
                        crashLogEnabled = enabled
                        if (seededCrashes == null) {
                            diagnosticsStore.setCrashLogEnabled(enabled)
                        }
                    }
                )
                if (crashes.isEmpty()) {
                    GroupDivider()
                    SettingRow(
                        title = "لا أعطال مسجلة",
                        subtitle = if (crashLogEnabled) {
                            "إن تعطل شيء سيظهر هنا بوقته وصنفه"
                        } else {
                            "التسجيل مطفأ — لن يُحفظ شيء"
                        }
                    )
                } else {
                    crashes.asReversed().forEach { record ->
                        GroupDivider()
                        SettingRow(
                            title = record.summary,
                            subtitle = healthDateAr(record.atMs),
                            statusText = "محلي",
                            statusKind = StatusKind.NEUTRAL
                        )
                    }
                    GroupDivider()
                    SecondaryAction(
                        text = "مسح سجل الأعطال",
                        onClick = {
                            if (seededCrashes == null) {
                                diagnosticsStore.clearCrashes()
                            }
                            crashes = emptyList()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "crash_log_clear_button"
                    )
                }
            }
        }
        item {
            SecondaryAction(
                text = if (checking) "جارٍ الفحص…" else "إعادة الفحص",
                onClick = { recheck() },
                enabled = !checking,
                icon = Icons.Rounded.Refresh,
                modifier = Modifier.fillMaxWidth(),
                testTag = "health_recheck_button"
            )
        }
        item {
            PrimaryAction(
                text = "مشاركة تقرير الصحة — معاينة أولًا",
                onClick = {
                    report?.let {
                        previewText = AgentHealth.shareTextAr(
                            it, ::healthDateAr
                        )
                    }
                },
                enabled = report != null,
                testTag = "health_share_button"
            )
        }
        item {
            WhyExpander(
                label = "حدود الفحص بصراحة",
                horizontalPadding = 0.dp,
                text = "التشغيل التلقائي عند بعض المصنّعين لا يُكشف " +
                    "من داخل التطبيق فلا ندّعي فحصه (إرشاده في " +
                    "«موثوقية الخلفية»)، وحالة المزوّدات من وقائع " +
                    "مسجلة لا من نداء شبكة جديد، والفحص لقطة لحظة " +
                    "فتح الشاشة أو العودة إليها أو ضغط «إعادة الفحص»."
            )
        }
    }

    if (showAccessibilityDisclosure) {
        com.example.ui.components.AccessibilityDisclosureDialog(
            onConsent = {
                showAccessibilityDisclosure = false
                BackgroundReliabilityProbe.openSettings(
                    context,
                    com.example.diagnostics.ReliabilityItemId
                        .ACCESSIBILITY
                )
            },
            onDismiss = {
                showAccessibilityDisclosure = false
            }
        )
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
                    text = "مشاركة تقرير الصحة",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = "هذا هو النص الكامل الذي سيخرج حرفيًا — " +
                            "لقطة لحظة فتح هذه المعاينة، بلا " +
                            "مفاتيح ولا نصوص شاشة ولا حقائق. " +
                            "راجعه ثم شاركه كما هو.",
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
                                    "معاينة نص تقرير صحة الوكيل كاملًا"
                            }
                            .testTag("health_preview")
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
                                Intent.createChooser(
                                    send, "مشاركة تقرير الصحة"
                                )
                            )
                        }
                        previewText = null
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("health_share_confirm_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppleTeal,
                        contentColor = AppleOnTeal
                    )
                ) {
                    Text(
                        "مشاركة هذا النص كما هو",
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                OutlinedButton(
                    shape = aliButtonShape(),
                    onClick = { previewText = null },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("health_share_close_button"),
                    border = aliAccentBorder()
                        ?: BorderStroke(1.dp, AppleSeparator)
                ) {
                    Text("إغلاق", color = AppleTextPrimary)
                }
            }
        )
    }
}

@Composable
private fun HealthItemRow(item: HealthItem, onAction: () -> Unit) {
    SettingRow(
        title = item.titleAr,
        icon = healthIcon(item),
        subtitle = (if (item.critical) "بند حرج — " else "") +
            item.detailAr,
        statusText = when (item.status) {
            HealthStatus.READY -> "جاهز"
            HealthStatus.NEEDS_ACTION -> "يحتاج إجراء"
            HealthStatus.NOT_APPLICABLE -> "لا ينطبق"
        },
        statusKind = when (item.status) {
            HealthStatus.READY -> StatusKind.OK
            HealthStatus.NEEDS_ACTION ->
                if (item.critical) StatusKind.ERROR else StatusKind.WARN
            HealthStatus.NOT_APPLICABLE -> StatusKind.NEUTRAL
        }
    )
    WhyExpander(text = item.whyAr)
    if (item.action != HealthAction.NONE) {
        GroupButtons {
            SecondaryAction(
                text = item.actionLabelAr,
                onClick = onAction,
                modifier = Modifier.fillMaxWidth(),
                testTag = "health_action_${item.id}"
            )
        }
    }
}
