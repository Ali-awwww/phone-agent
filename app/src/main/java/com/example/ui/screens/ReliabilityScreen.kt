package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ali.theme.aliAccentBorder
import com.ali.theme.aliButtonShape
import com.example.diagnostics.BackgroundReliability
import com.example.diagnostics.BackgroundReliabilityProbe
import com.example.diagnostics.ReliabilityCheck
import com.example.diagnostics.ReliabilityItemId
import com.example.diagnostics.ReliabilityStatus
import com.example.ui.components.ApplePanelCard
import com.example.ui.components.GroupButtons
import com.example.ui.components.GroupDivider
import com.example.ui.components.GroupedContainer
import com.example.ui.components.ScreenIntro
import com.example.ui.components.SecondaryAction
import com.example.ui.components.SettingRow
import com.example.ui.components.StatusKind
import com.example.ui.components.WhyExpander
import com.example.ui.components.uiNumber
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

private data class ReliabilityItemUi(
    val icon: ImageVector,
    val titleAr: String,
    val explanationAr: String
)

private fun reliabilityItemUi(id: ReliabilityItemId): ReliabilityItemUi =
    when (id) {
        ReliabilityItemId.BATTERY -> ReliabilityItemUi(
            Icons.Rounded.Refresh,
            "إعفاء تحسين البطارية",
            "بدونه قد يقتل النظام الوكيل في الخلفية فتتوقف " +
                "مهمة جارية أو تذكير مجدول بلا صوت — هذا أكبر " +
                "سبب عملي لموت وكلاء الهاتف."
        )
        ReliabilityItemId.ACCESSIBILITY -> ReliabilityItemUi(
            Icons.Rounded.AccessibilityNew,
            "خدمة إمكانية الوصول",
            "عين الوكيل ويده: يقرأ الشاشة ويضغط وينفّذ. " +
                "بدونها لا يستطيع العمل داخل التطبيقات أصلًا."
        )
        ReliabilityItemId.NOTIFICATIONS -> ReliabilityItemUi(
            Icons.Rounded.NotificationsActive,
            "الإشعارات",
            "تصلك بها تنبيهات التذكيرات وحالة التنفيذ وزر " +
                "الإيقاف أثناء عمله داخل تطبيق آخر."
        )
        ReliabilityItemId.OVERLAY -> ReliabilityItemUi(
            Icons.Rounded.Layers,
            "الظهور فوق التطبيقات",
            "للسهم المرئي وحبّة التحكم وبطاقة الموافقة " +
                "العائمة فوق اللعبة أو التطبيق الذي يعمل فيه."
        )
        ReliabilityItemId.EXACT_ALARMS -> ReliabilityItemUi(
            Icons.Rounded.Alarm,
            "المنبهات والتذكيرات الدقيقة",
            "حتى يرنّ المنبه والتذكير في وقتهما بالضبط لا " +
                "متأخرين بسبب توفير البطارية."
        )
        ReliabilityItemId.APP_LOCK -> ReliabilityItemUi(
            Icons.Rounded.Lock,
            "قفل التطبيق",
            "اختياري ويحمي الواجهة فقط — إن فعّلته لا " +
                "يتعارض مع عمل الخلفية ولا يوقف مهمة جارية."
        )
    }

/**
 * شاشة «موثوقية الخلفية» (أدوات متقدمة): قائمة فحص بحالات مقاسة
 * فعليًا من النظام عند الدخول وعند العودة من الإعدادات — لا
 * طلبات أذونات مفاجئة عند الفتح، وكل زر يفتح صفحة إعدادات
 * النظام الصحيحة مباشرة مع بديل آمن. التشغيل التلقائي عند بعض
 * المصنّعين لا يُكشف تلقائيًا من داخل التطبيق؛ يُرشَد إليه
 * نصًا بصدق في آخر الشاشة.
 *
 * [seededChecks] للقطات الاختبار فقط (حالات مزروعة بثيمين)؛
 * في التطبيق الحقيقي null فيُفحص النظام فعليًا.
 */
@Composable
fun ReliabilityScreen(
    onOpenAbout: () -> Unit = {},
    seededChecks: List<ReliabilityCheck>? = null
) {
    val context = LocalContext.current
    var showAccessibilityDisclosure by remember {
        mutableStateOf(false)
    }
    var checks by remember {
        mutableStateOf(
            seededChecks ?: BackgroundReliability.evaluate(
                BackgroundReliabilityProbe.probe(context)
            )
        )
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, seededChecks) {
        if (seededChecks != null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                checks = BackgroundReliability.evaluate(
                    BackgroundReliabilityProbe.probe(context)
                )
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val summary = remember(checks) {
        BackgroundReliability.summarize(checks)
    }
    val criticalWarning = BackgroundReliability.criticalWarningAr(summary)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("reliability_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenIntro(
                title = "موثوقية الخلفية",
                shortLine = "حالات مقاسة فعليًا من جهازك الآن، " +
                    "وتتحدث عند عودتك من الإعدادات",
                why = "قيود البطارية والخلفية أكبر سبب لتوقف " +
                    "وكلاء الهاتف؛ بند حرج ناقص قد يقتل مهمة " +
                    "جارية أو تذكيرًا مجدولًا بلا صوت."
            )
        }

        item {
            GroupedContainer {
                SettingRow(
                    modifier = Modifier.testTag("reliability_summary"),
                    title = "\u200F" + uiNumber(
                        BackgroundReliability.summaryLineAr(summary)
                    ),
                    icon = Icons.Rounded.BatteryChargingFull,
                    subtitle = when {
                        criticalWarning != null -> criticalWarning
                        summary.allReady ->
                            "كل البنود المنطبقة جاهزة — الوكيل يقدر " +
                                "يكمل مهامه وتذكيراته في الخلفية"
                        else ->
                            "بنود غير حرجة ناقصة — أكملها لموثوقية " +
                                "كاملة، ومهام الخلفية الأساسية تعمل"
                    },
                    statusText = when {
                        criticalWarning != null -> "إجراء حرج"
                        summary.allReady -> "كل شيء جاهز"
                        else -> "يحتاج إجراء"
                    },
                    statusKind = when {
                        criticalWarning != null -> StatusKind.ERROR
                        summary.allReady -> StatusKind.OK
                        else -> StatusKind.WARN
                    }
                )
            }
        }

        item {
            GroupedContainer(
                title = "بنود الموثوقية",
                count = uiNumber(checks.size) + " بند"
            ) {
                checks.forEachIndexed { index, check ->
                    if (index > 0) GroupDivider()
                    ReliabilityItemRow(
                        check = check,
                        onOpenSettings = {
                            when {
                                check.id ==
                                    ReliabilityItemId.APP_LOCK ->
                                    onOpenAbout()
                                check.id ==
                                    ReliabilityItemId
                                        .ACCESSIBILITY &&
                                    !com.example.permissions
                                        .PermissionHelper
                                        .isAccessibilityEnabled(
                                            context
                                        ) ->
                                    // إفصاح وموافقة صريحة
                                    // قبل إعدادات النظام.
                                    showAccessibilityDisclosure =
                                        true
                                else ->
                                    BackgroundReliabilityProbe
                                        .openSettings(
                                            context, check.id
                                        )
                            }
                        }
                    )
                }
            }
        }

        item {
            GroupedContainer {
                SettingRow(
                    title = "التشغيل التلقائي عند المصنّع",
                    icon = Icons.Rounded.Settings,
                    subtitle = "قيد إضافي عند بعض المصنّعين لا يُكشف " +
                        "تلقائيًا — لا ندّعي فحصه هنا"
                )
                WhyExpander(
                    text = "بعض المصنّعين (شاومي وهواوي وأوبو وفيفو " +
                        "وغيرهم) يضيفون قيد «تشغيل تلقائي» خاصًا بهم " +
                        "فوق قيود أندرويد. إن توقفت التذكيرات أو كلمة " +
                        "التنبيه بعد إغلاق التطبيق من قائمة التطبيقات " +
                        "الأخيرة، افتح صفحة التطبيق في الإعدادات وابحث " +
                        "عن «التشغيل التلقائي» أو «إدارة البطارية» " +
                        "واسمح للوكيل بالعمل في الخلفية."
                )
                GroupButtons {
                    SecondaryAction(
                        text = "فتح صفحة التطبيق في الإعدادات",
                        onClick = {
                            BackgroundReliabilityProbe
                                .openAppDetails(context)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "reliability_open_app_details"
                    )
                }
            }
        }
    }
    if (showAccessibilityDisclosure) {
        com.example.ui.components.AccessibilityDisclosureDialog(
            onConsent = {
                showAccessibilityDisclosure = false
                BackgroundReliabilityProbe.openSettings(
                    context, ReliabilityItemId.ACCESSIBILITY
                )
            },
            onDismiss = {
                showAccessibilityDisclosure = false
            }
        )
    }
}

@Composable
private fun ReliabilityItemRow(
    check: ReliabilityCheck,
    onOpenSettings: () -> Unit
) {
    val ui = reliabilityItemUi(check.id)
    val explanation = when {
        check.id == ReliabilityItemId.EXACT_ALARMS &&
            check.status == ReliabilityStatus.NOT_APPLICABLE ->
            "إصدار أندرويد على جهازك لا يقيّد المنبهات الدقيقة " +
                "بإذن خاص — لا إجراء مطلوبًا."
        check.id == ReliabilityItemId.APP_LOCK &&
            check.status == ReliabilityStatus.NOT_APPLICABLE ->
            "غير مفعّل — اختياري تمامًا ولا يُحسب نقصًا. فعّله من " +
                "«حول» إن أردت حماية الواجهة ببصمتك أو رمز جهازك."
        check.id == ReliabilityItemId.APP_LOCK ->
            "مفعّل — يحمي الواجهة فقط ولا يتعارض مع عمل الخلفية " +
                "ولا يوقف مهمة جارية."
        else -> ui.explanationAr
    }
    SettingRow(
        title = ui.titleAr,
        icon = ui.icon,
        subtitle = (if (check.critical) "بند حرج — " else "") +
            explanation,
        statusText = when (check.status) {
            ReliabilityStatus.READY -> "جاهز"
            ReliabilityStatus.NEEDS_ACTION -> "يحتاج إجراء"
            ReliabilityStatus.NOT_APPLICABLE -> "لا ينطبق"
        },
        statusKind = when (check.status) {
            ReliabilityStatus.READY -> StatusKind.OK
            ReliabilityStatus.NEEDS_ACTION ->
                if (check.critical) StatusKind.ERROR else StatusKind.WARN
            ReliabilityStatus.NOT_APPLICABLE -> StatusKind.NEUTRAL
        }
    )
    when {
        check.status == ReliabilityStatus.NEEDS_ACTION -> {
            GroupButtons {
                SecondaryAction(
                    text = "إصلاح من إعدادات النظام",
                    onClick = onOpenSettings,
                    icon = Icons.Rounded.Settings,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "reliability_fix_${check.id.name}"
                )
            }
        }
        check.id == ReliabilityItemId.APP_LOCK -> {
            GroupButtons {
                SecondaryAction(
                    text = "إعداد القفل في «حول»",
                    onClick = onOpenSettings,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "reliability_open_app_lock"
                )
            }
        }
        check.status == ReliabilityStatus.READY -> {
            GroupButtons {
                SecondaryAction(
                    text = "فتح إعدادات النظام",
                    onClick = onOpenSettings,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "reliability_open_${check.id.name}"
                )
            }
        }
        else -> Unit
    }
}
