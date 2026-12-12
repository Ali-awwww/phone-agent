package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ali.theme.AliLinearProgress
import com.example.ui.theme.aliRestyleIcon
import com.ali.theme.AliThemeController
import com.ali.theme.AliThemePicker
import com.ali.theme.aliAccentBorder
import com.ali.theme.aliButtonShape
import com.ali.theme.aliCardBorderStroke
import com.ali.theme.aliPersonalityShape
import com.example.diagnostics.BackgroundReliabilityProbe
import com.example.diagnostics.ReliabilityItemId
import com.example.onboarding.GuidedSetupMeasured
import com.example.onboarding.GuidedSetupPolicy
import com.example.onboarding.GuidedSetupSaved
import com.example.onboarding.GuidedSetupStep
import com.example.onboarding.GuidedSetupStore
import com.example.onboarding.GuidedStepState
import com.example.permissions.AgentPermissionType
import com.example.permissions.PermissionHelper
import com.example.providers.ProviderStore
import com.example.ui.components.ApplePanelCard
import com.example.ui.components.StatusKind
import com.example.ui.components.StatusPill
import com.example.ui.components.uiDigits
import com.example.ui.theme.AppleCardSecondary
import com.example.ui.theme.AppleOnTeal
import com.example.ui.theme.AppleSeparator
import com.example.ui.theme.AppleTeal
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusPendingContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import kotlinx.coroutines.launch

/**
 * حالة مزروعة للقطات/التدقيق فقط؛ في التطبيق null فتُقاس
 * الحالات فعليًا وتُقرأ القرارات من مخزنها عند الفتح
 * والعودة من إعدادات النظام.
 */
data class GuidedSetupSeed(
    val measured: GuidedSetupMeasured,
    val saved: GuidedSetupSaved,
    val step: GuidedSetupStep,
    /** معاينة خطة مزروعة للقطات لحظة الإبهار فقط. */
    val wowPreview:
        com.example.onboarding.WowPlanPreview? = null
)

private fun guidedStepIcon(step: GuidedSetupStep): ImageVector =
    when (step) {
        GuidedSetupStep.WELCOME -> Icons.Rounded.Mic
        GuidedSetupStep.ACCESSIBILITY ->
            Icons.Rounded.AccessibilityNew
        GuidedSetupStep.NOTIFICATIONS ->
            Icons.Rounded.NotificationsActive
        GuidedSetupStep.BATTERY ->
            Icons.Rounded.BatteryChargingFull
        GuidedSetupStep.THEME -> Icons.Rounded.Palette
        GuidedSetupStep.PROVIDER -> Icons.Rounded.CloudSync
        GuidedSetupStep.FIRST_COMMAND -> Icons.Rounded.CheckCircle
    }

/** قياس فعلي رخيص من النظام والمخازن القائمة — بلا شبكة. */
private fun probeGuidedSetup(
    context: android.content.Context
): GuidedSetupMeasured {
    val reliability = BackgroundReliabilityProbe.probe(context)
    val hasBackupKey = runCatching {
        val store = ProviderStore(context)
        store.configs().any { store.hasKey(it.id) }
    }.getOrDefault(false)
    return GuidedSetupMeasured(
        accessibilityEnabled = reliability.accessibilityEnabled,
        notificationsEnabled = reliability.notificationsEnabled,
        batteryExempt = reliability.batteryExempt,
        backupProviderKeyPresent = hasBackupKey
    )
}

/**
 * شاشة «إعداد أول تشغيل موجَّه» (1.0.74): سبع خطوات توسّع
 * بطاقة الترحيب القديمة — ترحيب بحدود صادقة، إمكانية
 * الوصول، الإشعارات، استثناء البطارية، ثيم بمعاينة،
 * مزوّد احتياطي مجاني اختياري صراحة، وأول أمر آمن
 * كمسودة. حالة كل خطوة مقاسة عند الفتح والعودة من
 * إعدادات النظام، والتخطي و«سأكمل لاحقًا» محفوظان
 * فيستأنف من حيث توقف، وإعادة الفتح من مركز الإعدادات
 * والأدوات لمن أكمله. لا حجب لاستعمال التطبيق ولا طلب
 * أذونات مفاجئ: كل زر بضغطة علي وحده.
 */
@Composable
fun GuidedSetupScreen(
    themeController: AliThemeController,
    onOpenProviders: () -> Unit = {},
    onDraftCommand: (String) -> Unit = {},
    onFinish: () -> Unit = {},
    onLater: () -> Unit = {},
    /**
     * لحظة الإبهار (1.0.80): النموذج نفسه يفهم الأمر
     * ويخطط — معاينة فقط بلا تنفيذ وبلا إذن ثقيل قبلها.
     * null في اللقطات/المعاينات فلا نداء شبكة أبدًا.
     */
    onWowPlan: (suspend (String) ->
        com.example.onboarding.WowPlanPreview)? = null,
    seeded: GuidedSetupSeed? = null
) {
    val context = LocalContext.current
    val store = remember(context) { GuidedSetupStore(context) }
    var saved by remember {
        mutableStateOf(seeded?.saved ?: store.saved())
    }
    var measured by remember {
        mutableStateOf(
            seeded?.measured ?: probeGuidedSetup(context)
        )
    }
    val states = GuidedSetupPolicy.states(measured, saved)
    var currentStep by remember {
        mutableStateOf(
            seeded?.step ?: GuidedSetupPolicy.resumeStep(
                GuidedSetupPolicy.states(measured, saved),
                saved,
                restart = saved.completed
            )
        )
    }

    // لحظة الإبهار: أمر يكتبه المستخدم فيفهمه النموذج
    // ويعرض خطته قبل أي إذن — فشلها لا يحجب شيئًا أبدًا.
    // 1.1.16: مثال آمن مملوء سلفًا — نقرة واحدة لطلب
    // الخطة بدل اختيار مثال ثم طلبها، ويعدّله أو يمسحه
    // بحرية. لا خطة ولا تنفيذ قبل ضغطته الصريحة.
    var wowCommand by remember {
        mutableStateOf(
            com.example.onboarding.FirstSuccessPolicy
                .examples[1].commandAr
        )
    }
    var wowLoading by remember { mutableStateOf(false) }
    var wowPreview by remember {
        mutableStateOf(seeded?.wowPreview)
    }
    var wowError by remember { mutableStateOf<String?>(null) }
    // إفصاح بارز قبل تفعيل الوصول (1.0.94).
    var showAccessibilityDisclosure by remember {
        mutableStateOf(false)
    }
    val wowScope =
        androidx.compose.runtime.rememberCoroutineScope()

    fun goTo(step: GuidedSetupStep) {
        currentStep = step
        if (seeded == null) {
            store.saveCurrentStep(step)
            saved = store.saved()
        }
    }

    /** بعد حسم خطوة: التالية غير المحسومة أو ملخص الإكمال. */
    fun advanceFrom(step: GuidedSetupStep) {
        val freshStates = GuidedSetupPolicy.states(
            measured,
            if (seeded == null) store.saved() else saved
        )
        val next = GuidedSetupPolicy.nextPending(freshStates, step)
            ?: GuidedSetupPolicy.steps.firstOrNull {
                freshStates[it] == GuidedStepState.PENDING
            }
        if (next != null) goTo(next)
    }

    fun refresh() {
        if (seeded != null) return
        val before = measured
        val after = probeGuidedSetup(context)
        measured = after
        saved = store.saved()
        // 1.1.16: عاد من إعدادات النظام وقد فعّل الخطوة
        // الحالية فعلًا — تقدّم تلقائي بلا نقرة زائدة.
        if (GuidedSetupPolicy.measuredTransitionDone(
                currentStep, before, after
            )
        ) {
            advanceFrom(currentStep)
        }
    }

    // العودة من إعدادات النظام تعيد القياس فورًا فتظهر
    // الخطوة «تم» بلا إعادة فتح يدوية.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { refresh() }


    fun markDone(step: GuidedSetupStep) {
        if (seeded == null) {
            store.markDone(step)
            saved = store.saved()
        } else {
            saved = saved.copy(
                doneSteps = saved.doneSteps + step,
                skippedSteps = saved.skippedSteps - step
            )
        }
        advanceFrom(step)
    }

    fun markSkipped(step: GuidedSetupStep) {
        if (seeded == null) {
            store.markSkipped(step)
            saved = store.saved()
        } else {
            saved = saved.copy(
                skippedSteps = saved.skippedSteps + step,
                doneSteps = saved.doneSteps - step
            )
        }
        advanceFrom(step)
    }

    val resolved = GuidedSetupPolicy.resolvedCount(states)
    val allResolved = GuidedSetupPolicy.allResolved(states)

    val guidedListState =
        androidx.compose.foundation.lazy.rememberLazyListState()
    // لحظة الإبهار: عند وصول خطة النموذج نمرّر لبطاقة
    // الخطوة حتى يراها المستخدم فورًا لا تحت الطيّة.
    androidx.compose.runtime.LaunchedEffect(wowPreview) {
        if (wowPreview != null) {
            guidedListState.animateScrollToItem(2)
        }
    }
    LazyColumn(
        state = guidedListState,
        modifier = Modifier
            .fillMaxSize()
            .testTag("guided_setup_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "إعداد أول تشغيل موجَّه",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = AppleTextPrimary
                )
                Text(
                    uiDigits(GuidedSetupPolicy.progressLineAr(currentStep)) +
                        " — أُنجز " +
                        resolved.toString() +
                        " من " +
                        GuidedSetupPolicy.steps.size.toString() +
                        ". الترتيب بالأهمية: الأساسي، ثم أول " +
                        "أمر ناجح، ثم الموثوقية، والاختياري " +
                        "أخيرًا. تخطَّ أي خطوة أو أكمل لاحقًا " +
                        "بلا حجب لاستعمال التطبيق.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppleTextSecondary
                )
                AliLinearProgress(
                    progress = resolved.toFloat() /
                        GuidedSetupPolicy.steps.size,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // قائمة الخطوات بحالاتها — النقر يقفز لأي خطوة
        // للمراجعة، فإعادة الفتح بعد الإكمال مفيدة فعلًا.
        item {
            ApplePanelCard {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    GuidedSetupPolicy.steps.forEachIndexed { index, step ->
                        // فواصل داخلية داخل حاوية واحدة:
                        // إعدادات متشابهة مجمّعة لا بطاقة لكل بند.
                        if (index > 0) {
                            HorizontalDivider(
                                color = AppleSeparator
                                    .copy(alpha = 0.5f)
                            )
                        }
                        val state = states.getValue(step)
                        val isCurrent = step == currentStep
                        Surface(
                            shape = aliPersonalityShape(12.dp),
                            color = if (isCurrent) {
                                AppleCardSecondary
                            } else {
                                androidx.compose.ui.graphics
                                    .Color.Transparent
                            },
                            border = if (isCurrent) {
                                aliCardBorderStroke()
                            } else {
                                null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag(
                                    "guided_step_row_${step.name}"
                                )
                                .semantics(mergeDescendants = true) {
                                    contentDescription =
                                        "${step.titleAr} — " +
                                            GuidedSetupPolicy
                                                .stateLabelAr(state) +
                                            if (isCurrent) {
                                                " — الخطوة الحالية"
                                            } else {
                                                ""
                                            }
                                }
                                .clickable(role = Role.Button) {
                                    goTo(step)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    horizontal = 10.dp,
                                    vertical = 8.dp
                                ),
                                verticalAlignment =
                                    Alignment.CenterVertically,
                                horizontalArrangement =
                                    Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector =
                                        aliRestyleIcon(guidedStepIcon(step)),
                                    contentDescription = null,
                                    tint = AppleTeal,
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    step.titleAr,
                                    style = MaterialTheme
                                        .typography.bodyLarge,
                                    fontWeight = if (isCurrent) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Normal
                                    },
                                    color = AppleTextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                GuidedStateChip(state)
                            }
                        }
                    }
                }
            }
        }

        item {
            ApplePanelCard(
                containerColor =
                    com.example.ui.theme.AppleCardSurface,
                borderColor = AppleTeal.copy(alpha = 0.6f),
                modifier = Modifier.testTag("guided_step_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement =
                            Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = guidedStepIcon(currentStep),
                            contentDescription = null,
                            tint = AppleTeal,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            currentStep.titleAr,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = AppleTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        GuidedStateChip(states.getValue(currentStep))
                    }

                    when (currentStep) {
                        GuidedSetupStep.WELCOME -> {
                            GuidedBody(
                                "جرّبني الآن قبل أي إذن: مثال جاهز " +
                                    "في الحقل — اضغط الزر وسأفهمه " +
                                    "وأعرض خطتي خطوة خطوة، أو عدّله " +
                                    "بأمرك. بلا تنفيذ أي شيء. " +
                                    "بلا تنفيذ أي شيء. إن أعجبتك " +
                                    "الخطة نطلب الأذونات واحدة واحدة " +
                                    "مع سببها عند حاجتها فقط."
                            )
                            androidx.compose.material3
                                .OutlinedTextField(
                                    value = wowCommand,
                                    onValueChange = {
                                        wowCommand = it
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
                                        .testTag("wow_command_input")
                                        .semantics {
                                            contentDescription =
                                                "اكتب أمرًا لتجربة " +
                                                    "فهم الوكيل وخطته"
                                        },
                                    label = {
                                        Text("مثال: افتح يوتيوب وابحث عن دروس خط عربي")
                                    },
                                    singleLine = false,
                                    shape = aliButtonShape()
                                )
                            // 1.0.95: أمثلة بضغطة تملأ الحقل
                            // فقط — لا خطة ولا تنفيذ حتى يضغط
                            // المستخدم زر الخطة بنفسه.
                            GuidedBody(
                                "أو المس مثالًا ليملأ الحقل:"
                            )
                            com.example.onboarding
                                .FirstSuccessPolicy.examples
                                .forEachIndexed { index, example ->
                                    GuidedSecondaryButton(
                                        text = "«" +
                                            example.commandAr + "»",
                                        testTag =
                                            "wow_example_$index"
                                    ) {
                                        wowCommand =
                                            example.commandAr
                                    }
                                }
                            GuidedPrimaryButton(
                                text = if (wowLoading) {
                                    "النموذج يفهم ويخطط…"
                                } else {
                                    "خلّيه يفهم ويخطط"
                                },
                                testTag = "wow_plan_button"
                            ) {
                                val planFn = onWowPlan
                                if (planFn != null &&
                                    com.example.onboarding
                                        .WowPolicy.canRequest(
                                            wowCommand, wowLoading
                                        )
                                ) {
                                    wowLoading = true
                                    wowError = null
                                    val command =
                                        wowCommand.trim()
                                    wowScope.launch {
                                        try {
                                            wowPreview =
                                                planFn(command)
                                        } catch (
                                            e: kotlinx.coroutines
                                                .CancellationException
                                        ) {
                                            throw e
                                        } catch (_: Exception) {
                                            // فشل النموذج لا
                                            // يحجب الإعداد
                                            // ولا التطبيق أبدًا.
                                            wowError =
                                                "تعذّرت الخطة الآن " +
                                                    "(شبكة أو حصة " +
                                                    "النموذج) — أكمل " +
                                                    "الإعداد وجرّب " +
                                                    "أمرك من تبويب " +
                                                    "الأوامر متى شئت، " +
                                                    "لا شيء محجوب."
                                        } finally {
                                            wowLoading = false
                                        }
                                    }
                                }
                            }
                            wowError?.let { error ->
                                GuidedBody(error)
                            }
                            wowPreview?.let { preview ->
                                com.example.ui.components
                                    .WowPlanCard(preview)
                                val needed = com.example
                                    .onboarding.WowPolicy
                                    .nextNeeded(measured)
                                if (needed != null) {
                                    GuidedBody(needed.reasonAr)
                                    GuidedPrimaryButton(
                                        text = "يلا: " +
                                            needed.step.titleAr,
                                        testTag =
                                            "wow_next_permission"
                                    ) {
                                        markDone(
                                            GuidedSetupStep.WELCOME
                                        )
                                        goTo(needed.step)
                                    }
                                } else {
                                    GuidedBody(
                                        "كل ما يلزم للتنفيذ جاهز — " +
                                            "ضع أمرك مسودة وأرسله " +
                                            "بنفسك متى شئت."
                                    )
                                    GuidedPrimaryButton(
                                        text = "ضع الأمر مسودة في الأوامر",
                                        testTag = "wow_draft_button"
                                    ) {
                                        if (seeded == null) {
                                            store.markDone(
                                                GuidedSetupStep
                                                    .WELCOME
                                            )
                                            saved = store.saved()
                                        }
                                        onDraftCommand(
                                            preview.command
                                        )
                                    }
                                }
                            }
                            com.example.ui.components.WhyExpander(
                                text = "Agent ai ينفّذ أوامرك " +
                                    "داخل تطبيقات هاتفك: يقرأ " +
                                    "الشاشة، يخطط خطوات، ينفّذ " +
                                    "خطوة خطوة ويتحقق بعد كل " +
                                    "خطوة، ويخبرك بما نجح وما " +
                                    "لم ينجح بصدق. الأفعال " +
                                    "الحساسة (إرسال، ما يمس " +
                                    "حسابًا أو مالًا) تتوقف " +
                                    "لموافقتك دائمًا، ولا شراء " +
                                    "ولا صرف أبدًا. حدوده بصدق: " +
                                    "إيقاعه ثوانٍ لكل حركة فلا " +
                                    "يناسب ألعاب ردة الفعل، وقد " +
                                    "يخطئ فيحتاج تصحيحك، " +
                                    "والأذونات تمنحها أنت من " +
                                    "نظام هاتفك وتسحبها متى شئت.",
                                label = "لماذا؟ حدوده بصدق"
                            )
                            GuidedSecondaryButton(
                                text = "ابدأ الإعداد بلا تجربة",
                                testTag = "guided_welcome_start"
                            ) { markDone(GuidedSetupStep.WELCOME) }
                        }

                        GuidedSetupStep.ACCESSIBILITY -> {
                            GuidedBody(
                                "عين الوكيل ويده: بها يقرأ الشاشة " +
                                    "ويضغط وينفّذ داخل التطبيقات. " +
                                    "بدونها لا يستطيع العمل داخل " +
                                    "التطبيقات أصلًا — هذه أهم خطوة. " +
                                    if (measured
                                            .accessibilityEnabled
                                    ) {
                                        "الحالة المقاسة الآن: مفعّلة."
                                    } else {
                                        "الحالة المقاسة الآن: غير " +
                                            "مفعّلة. الزر يفتح إعدادات " +
                                            "النظام: اختر «Agent ai» " +
                                            "من التطبيقات المثبتة وفعّل " +
                                            "المفتاح ثم عد هنا وستُقاس " +
                                            "الحالة فورًا."
                                    }
                            )
                            if (measured.accessibilityEnabled) {
                                GuidedPrimaryButton(
                                    text = "مفعّلة — التالية",
                                    testTag = "guided_accessibility_next"
                                ) {
                                    advanceFrom(
                                        GuidedSetupStep.ACCESSIBILITY
                                    )
                                }
                            } else {
                                GuidedPrimaryButton(
                                    text = "فتح إعدادات إمكانية الوصول",
                                    testTag =
                                        "guided_accessibility_open"
                                ) {
                                    // إفصاح وموافقة صريحة
                                    // قبل إعدادات النظام.
                                    showAccessibilityDisclosure =
                                        true
                                }
                                GuidedSecondaryButton(
                                    text = "تحقق الآن",
                                    testTag =
                                        "guided_accessibility_recheck"
                                ) { refresh() }
                            }
                        }

                        GuidedSetupStep.NOTIFICATIONS -> {
                            GuidedBody(
                                "بها تصلك تنبيهات التذكيرات وحالة " +
                                    "التنفيذ وزر الإيقاف أثناء عمله " +
                                    "داخل تطبيق آخر، وإخبارك بنتيجة " +
                                    "أمر معلّق اكتمل. بدونها يعمل " +
                                    "الوكيل لكن بصمت. " +
                                    if (measured
                                            .notificationsEnabled
                                    ) {
                                        "الحالة المقاسة الآن: مفعّلة."
                                    } else {
                                        "الحالة المقاسة الآن: غير مفعّلة."
                                    }
                            )
                            if (measured.notificationsEnabled) {
                                GuidedPrimaryButton(
                                    text = "مفعّلة — التالية",
                                    testTag =
                                        "guided_notifications_next"
                                ) {
                                    advanceFrom(
                                        GuidedSetupStep.NOTIFICATIONS
                                    )
                                }
                            } else {
                                GuidedPrimaryButton(
                                    text = "تفعيل الإشعارات",
                                    testTag =
                                        "guided_notifications_open"
                                ) {
                                    if (Build.VERSION.SDK_INT >=
                                        Build.VERSION_CODES.TIRAMISU
                                    ) {
                                        notificationLauncher.launch(
                                            Manifest.permission
                                                .POST_NOTIFICATIONS
                                        )
                                    } else {
                                        PermissionHelper
                                            .openPermissionSettings(
                                                context,
                                                AgentPermissionType
                                                    .NOTIFICATIONS
                                            )
                                    }
                                }
                                GuidedSecondaryButton(
                                    text = "تحقق الآن",
                                    testTag =
                                        "guided_notifications_recheck"
                                ) { refresh() }
                            }
                        }

                        GuidedSetupStep.BATTERY -> {
                            GuidedBody(
                                "بدون استثناء تحسين البطارية قد " +
                                    "يقتل النظام الوكيل في الخلفية " +
                                    "فتتوقف مهمة جارية أو تذكير " +
                                    "مجدول بلا صوت — أكبر سبب عملي " +
                                    "لموت وكلاء الهاتف. " +
                                    if (measured.batteryExempt) {
                                        "الحالة المقاسة الآن: مستثنى."
                                    } else {
                                        "الحالة المقاسة الآن: غير " +
                                            "مستثنى. الزر يفتح حوار " +
                                            "النظام لهذا التطبيق مباشرة."
                                    }
                            )
                            if (measured.batteryExempt) {
                                GuidedPrimaryButton(
                                    text = "مستثنى — التالية",
                                    testTag = "guided_battery_next"
                                ) {
                                    advanceFrom(
                                        GuidedSetupStep.BATTERY
                                    )
                                }
                            } else {
                                GuidedPrimaryButton(
                                    text = "طلب استثناء البطارية",
                                    testTag = "guided_battery_open"
                                ) {
                                    BackgroundReliabilityProbe
                                        .openSettings(
                                            context,
                                            ReliabilityItemId.BATTERY
                                        )
                                }
                                GuidedSecondaryButton(
                                    text = "تحقق الآن",
                                    testTag = "guided_battery_recheck"
                                ) { refresh() }
                            }
                        }

                        GuidedSetupStep.THEME -> {
                            GuidedBody(
                                "الثيمات هويات كاملة (خلفية وزوايا " +
                                    "وحدود وأزرار وشريط سفلي) لا " +
                                    "ألوان فقط. المس أي نمط لمعاينته " +
                                    "على التطبيق كاملًا قبل تثبيته — " +
                                    "لا يتغير شيء نهائيًا قبل " +
                                    "تثبيتك. المثبّت الآن: «" +
                                    themeController.currentTheme
                                        .nameAr + "»."
                            )
                            if (themeController.isPreviewing) {
                                GuidedPrimaryButton(
                                    text = "تثبيت الثيم المعايَن: «" +
                                        themeController
                                            .effectiveTheme.nameAr +
                                        "»",
                                    testTag = "guided_theme_confirm"
                                ) {
                                    themeController.confirmPreview()
                                    markDone(GuidedSetupStep.THEME)
                                }
                                GuidedSecondaryButton(
                                    text = "إلغاء المعاينة",
                                    testTag = "guided_theme_cancel"
                                ) {
                                    themeController.cancelPreview()
                                }
                            } else {
                                GuidedPrimaryButton(
                                    text = "إبقاء «" +
                                        themeController.currentTheme
                                            .nameAr + "» والمتابعة",
                                    testTag = "guided_theme_keep"
                                ) { markDone(GuidedSetupStep.THEME) }
                            }
                            AliThemePicker(
                                controller = themeController
                            )
                        }

                        GuidedSetupStep.PROVIDER -> {
                            GuidedBody(
                                "اختياري تمامًا وتخطيه بلا أي نقص: " +
                                    "Gemini المجاني أساسي لأنه يرى " +
                                    "صور الشاشة ويستدعي الأدوات، " +
                                    "ويعمل وحده كما اليوم. الاحتياطي " +
                                    "مزوّد مجاني نصي بمفتاحك (Groq " +
                                    "وOpenRouter جاهزان بالإعداد) " +
                                    "يبدّل إليه الوكيل تلقائيًا عند " +
                                    "نفاد حصة Gemini للقرارات النصية " +
                                    "فقط ويخبرك بالتبديل. لا اقتراح " +
                                    "مدفوع هنا أبدًا، ومفتاحك يُحفظ " +
                                    "مشفرًا على هاتفك ولا يخرج في " +
                                    "نسخة أو تقرير. " +
                                    if (measured
                                            .backupProviderKeyPresent
                                    ) {
                                        "الحالة المقاسة الآن: يوجد " +
                                            "مفتاح احتياطي محفوظ " +
                                            "(وجوده لا يثبت أنه سيعمل " +
                                            "الآن — اختبره من شاشة " +
                                            "المزوّدات)."
                                    } else {
                                        "الحالة المقاسة الآن: بلا مفتاح."
                                    }
                            )
                            GuidedPrimaryButton(
                                text = if (measured
                                        .backupProviderKeyPresent
                                ) {
                                    "فتح المزوّدات المجانية"
                                } else {
                                    "إضافة مزوّد مجاني اختياري"
                                },
                                testTag = "guided_provider_open"
                            ) { onOpenProviders() }
                            if (measured.backupProviderKeyPresent) {
                                GuidedSecondaryButton(
                                    text = "يوجد مفتاح — التالية",
                                    testTag = "guided_provider_next"
                                ) {
                                    advanceFrom(
                                        GuidedSetupStep.PROVIDER
                                    )
                                }
                            }
                        }

                        GuidedSetupStep.FIRST_COMMAND -> {
                            GuidedBody(
                                "لحظة القيمة: جرّب أمرًا آمنًا " +
                                    "يُظهر عمل الوكيل فعلًا. النقر " +
                                    "يضعه مسودة في حقل الإدخال " +
                                    "بتبويب الأوامر ولا ينفّذ شيئًا " +
                                    "حتى تضغط إرسال بنفسك — راجع " +
                                    "النص وعدّله كما تشاء أولًا. " +
                                    "الإشعارات والبطارية والمزوّد " +
                                    "والثيم تأتي بعد أول نجاح، " +
                                    "لا قبله."
                            )
                            if (!measured.accessibilityEnabled) {
                                GuidedBody(
                                    "تنبيه صادق: إمكانية الوصول " +
                                        "غير مفعّلة بعد، فأمر يفتح " +
                                        "تطبيقًا آخر لن يكتمل حتى " +
                                        "تفعّلها — «شو فيك تعمل؟» " +
                                        "و«اعرض مهامي» يعملان " +
                                        "بدونها."
                                )
                                GuidedSecondaryButton(
                                    text = "إلى خطوة إمكانية الوصول",
                                    testTag =
                                        "guided_first_to_accessibility"
                                ) {
                                    goTo(
                                        GuidedSetupStep
                                            .ACCESSIBILITY
                                    )
                                }
                            }
                            com.example.onboarding
                                .FirstSuccessPolicy.examples
                                .forEachIndexed { index, example ->
                                    GuidedSecondaryButton(
                                        text = "مسودة: «" +
                                            example.commandAr +
                                            "» — " +
                                            example.whySafeAr,
                                        testTag =
                                            "guided_draft_$index"
                                    ) {
                                        if (seeded == null) {
                                            store.markDone(
                                                GuidedSetupStep
                                                    .FIRST_COMMAND
                                            )
                                            saved = store.saved()
                                        }
                                        onDraftCommand(
                                            example.commandAr
                                        )
                                    }
                                }
                        }
                    }

                    // تخطي الخطوة الحالية متاح دائمًا ما لم
                    // تكن محسومة أصلًا — بلا إلحاح ولا حجب.
                    if (states.getValue(currentStep) ==
                        GuidedStepState.PENDING
                    ) {
                        OutlinedButton(
                            onClick = { markSkipped(currentStep) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("guided_skip_button"),
                            shape = aliButtonShape(),
                            border = aliAccentBorder()
                                ?: BorderStroke(1.dp, AppleSeparator)
                        ) {
                            Icon(
                                Icons.Rounded.SkipNext,
                                contentDescription = null,
                                tint = AppleTeal,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                if (currentStep.optional) {
                                    " تخطي — اختياري"
                                } else {
                                    " تخطي هذه الخطوة"
                                },
                                color = AppleTeal
                            )
                        }
                    }
                }
            }
        }

        // ثقة مرئية (1.0.80): «شو بشوف وشو ما بشوف»
        // بلغة بسيطة داخل الإعداد نفسه — إبراز لا إعادة بناء.
        item {
            com.example.ui.components.TrustVisibilityCard()
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (allResolved) {
                    ApplePanelCard(
                        containerColor = StatusSuccessContainer,
                        borderColor = StatusSuccess.copy(alpha = 0.6f),
                        modifier = Modifier.testTag("guided_done_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement =
                                Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "اكتمل الإعداد",
                                style = MaterialTheme
                                    .typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = AppleTextPrimary
                            )
                            Text(
                                GuidedSetupPolicy.steps.joinToString(
                                    "، "
                                ) { step ->
                                    step.titleAr + ": " +
                                        GuidedSetupPolicy
                                            .stateLabelAr(
                                                states.getValue(step)
                                            )
                                } + ". تستطيع إعادة فتح " +
                                    "الإعداد متى شئت من مركز " +
                                    "الإعدادات والأدوات في تبويب " +
                                    "الإعدادات (مجموعة المساعدة).",
                                style = MaterialTheme
                                    .typography.bodyMedium,
                                color = AppleTextSecondary
                            )
                        }
                    }
                    GuidedPrimaryButton(
                        text = "إنهاء والذهاب للأوامر",
                        testTag = "guided_finish_button"
                    ) {
                        if (seeded == null) {
                            store.markCompleted()
                            saved = store.saved()
                        }
                        onFinish()
                    }
                }
                // 1.1.16: الأساسي اكتمل وبقي الاختياري فقط —
                // إنهاء فوري بلا قراري مزوّد وثيم، ويبقيان
                // متاحين من الإعدادات متى شاء.
                if (GuidedSetupPolicy.canFinishEarly(states)) {
                    GuidedPrimaryButton(
                        text = "الأساسي جاهز — إنهاء الآن " +
                            "(المزوّد والثيم اختياريان لاحقًا)",
                        testTag = "guided_finish_early_button"
                    ) {
                        if (seeded == null) {
                            GuidedSetupPolicy.deferrableSteps
                                .filter {
                                    states[it] ==
                                        GuidedStepState.PENDING
                                }
                                .forEach { store.markSkipped(it) }
                            store.markCompleted()
                            saved = store.saved()
                        } else {
                            saved = saved.copy(
                                skippedSteps = saved.skippedSteps +
                                    GuidedSetupPolicy
                                        .deferrableSteps,
                                completed = true
                            )
                        }
                        onFinish()
                    }
                }
                OutlinedButton(
                    onClick = {
                        if (seeded == null) {
                            store.markLater(currentStep)
                            saved = store.saved()
                        }
                        onLater()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("guided_later_button"),
                    shape = aliButtonShape(),
                    border = aliAccentBorder()
                        ?: BorderStroke(1.dp, AppleSeparator)
                ) {
                    Text(
                        "سأكمل لاحقًا — استأنف من هذه الخطوة",
                        color = AppleTeal
                    )
                }
            }
        }
    }
    if (showAccessibilityDisclosure) {
        com.example.ui.components.AccessibilityDisclosureDialog(
            onConsent = {
                showAccessibilityDisclosure = false
                PermissionHelper.openPermissionSettings(
                    context,
                    AgentPermissionType.ACCESSIBILITY
                )
            },
            onDismiss = {
                showAccessibilityDisclosure = false
            }
        )
    }
}

@Composable
private fun GuidedBody(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = AppleTextSecondary
    )
}

@Composable
private fun GuidedPrimaryButton(
    text: String,
    testTag: String,
    onClick: () -> Unit
) {
    Button(
        border = aliAccentBorder(),
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .testTag(testTag),
        shape = aliButtonShape(),
        colors = ButtonDefaults.buttonColors(
            containerColor = AppleTeal,
            contentColor = AppleOnTeal
        )
    ) { Text(text) }
}

@Composable
private fun GuidedSecondaryButton(
    text: String,
    testTag: String,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(testTag),
        shape = aliButtonShape(),
        border = aliAccentBorder()
            ?: BorderStroke(1.dp, AppleSeparator)
    ) { Text(text, color = AppleTeal) }
}

@Composable
private fun GuidedStateChip(state: GuidedStepState) {
    StatusPill(
        text = GuidedSetupPolicy.stateLabelAr(state),
        kind = when (state) {
            GuidedStepState.DONE -> StatusKind.OK
            GuidedStepState.SKIPPED -> StatusKind.NEUTRAL
            GuidedStepState.PENDING -> StatusKind.WARN
        }
    )
}
