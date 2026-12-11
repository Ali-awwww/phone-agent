package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.onboarding.FirstSuccessPolicy
import com.example.onboarding.MorningBrief
import com.example.onboarding.ServiceAlert
import com.example.onboarding.TrustVisibility
import com.example.onboarding.WowPlanPreview
import com.example.onboarding.WowPolicy

/**
 * بطاقات «أول خمس دقائق» (1.0.80) بنظام الحاويات المرتبة
 * القائم نفسه: حاوية واحدة بفواصل داخلية، وصف قصير وحالة
 * بمكان ثابت، شرح طويل خلف «لماذا؟»، أهداف لمس ≥48dp،
 * وشخصية الثيم من الحاوية والأزرار لا تلوين فقط.
 * المكونات نقية العرض — القرار في منطق FirstMinutes.
 */

/**
 * ثقة مرئية: «شو بشوف وشو ما بشوف» بلغة بسيطة، في
 * الإعداد الموجَّه ومركز الإعدادات. سجل الأفعال وزر
 * الإيقاف قائمان كما هما — هنا إبرازهما فقط.
 */
@Composable
fun TrustVisibilityCard(modifier: Modifier = Modifier) {
    GroupedContainer(
        modifier = modifier.testTag("trust_visibility_card"),
        title = "شو بشوف وشو ما بشوف"
    ) {
        TrustVisibility.sees.forEachIndexed { index, line ->
            if (index > 0) GroupDivider()
            SettingRow(
                title = line.titleAr,
                icon = Icons.Rounded.Visibility,
                subtitle = line.bodyAr,
                statusText = "بشوف",
                statusKind = StatusKind.INFO
            )
        }
        GroupDivider()
        TrustVisibility.doesNotSee.forEachIndexed { index, line ->
            if (index > 0) GroupDivider()
            SettingRow(
                title = line.titleAr,
                icon = Icons.Rounded.VisibilityOff,
                subtitle = line.bodyAr,
                statusText = "ما بشوف",
                statusKind = StatusKind.OK
            )
        }
        WhyExpander(
            text = TrustVisibility.LOG_AND_STOP_AR +
                ". الأذونات تمنحها أنت من نظام هاتفك " +
                "وتسحبها متى شئت، والأفعال الحساسة تتوقف " +
                "لموافقتك دائمًا."
        )
    }
}

/**
 * معاينة خطة النموذج في لحظة الإبهار: فهمه وخطواته كما
 * قررها هو، بلا تنفيذ أي شيء وبلا إذن بعد. الخطوة
 * الحساسة موسومة بأنها ستتوقف للموافقة عند التنفيذ.
 */
@Composable
fun WowPlanCard(
    preview: WowPlanPreview,
    modifier: Modifier = Modifier
) {
    val (visible, rest) = WowPolicy.visibleSteps(preview)
    GroupedContainer(
        modifier = modifier.testTag("wow_plan_card"),
        title = "فهمت عليك — وهذه خطتي",
        count = preview.steps.size.toString() + " خطوات"
    ) {
        SettingRow(
            title = preview.understandingAr,
            subtitle = "أمرك: «" + preview.command + "» — " +
                "لم يُنفَّذ شيء بعد، هذه خطة فقط"
        )
        visible.forEachIndexed { index, step ->
            GroupDivider()
            SettingRow(
                title = uiDigits((index + 1).toString()) +
                    ". " + step.titleAr,
                statusText = if (step.requiresApproval) {
                    "بموافقتك"
                } else {
                    null
                },
                statusKind = StatusKind.WARN
            )
        }
        if (rest > 0) {
            GroupDivider()
            SettingRow(
                title = "و" + rest.toString() +
                    " خطوات أخرى في الخطة الكاملة"
            )
        }
    }
}

/**
 * تنبيه موت الخدمة المهذب: مرة باليوم كحد أقصى (يقرره
 * المنطق)، زر إصلاح يفتح الصفحة الصحيحة، و«لا تنبهني»
 * يصمته نهائيًا، والإغلاق لليوم فقط.
 */
@Composable
fun ServiceAlertBanner(
    alert: ServiceAlert,
    onFix: () -> Unit,
    onDismissToday: () -> Unit,
    onOptOut: () -> Unit,
    modifier: Modifier = Modifier,
    // 1.0.85 ضد الازدواج: إن كان شريط الحالة يعرض زر
    // «تفعيل» لنفس السبب، لا زر إصلاح ثانٍ هنا.
    showFixButton: Boolean = true
) {
    GroupedContainer(
        modifier = modifier.testTag("service_alert_banner")
    ) {
        SettingRow(
            title = "مهام الوكيل قد تتوقف",
            icon = Icons.Rounded.WarningAmber,
            subtitle = alert.messageAr,
            statusText = "تنبيه",
            statusKind = StatusKind.WARN
        )
        GroupButtons {
            if (showFixButton) {
                PrimaryAction(
                    text = "إصلاح الآن",
                    onClick = onFix,
                    testTag = "service_alert_fix"
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SecondaryAction(
                    text = "لاحقًا اليوم",
                    onClick = onDismissToday,
                    modifier = Modifier.weight(1f),
                    testTag = "service_alert_dismiss"
                )
                SecondaryAction(
                    text = "لا تنبهني",
                    onClick = onOptOut,
                    modifier = Modifier.weight(1f),
                    testTag = "service_alert_opt_out"
                )
            }
        }
    }
}

/**
 * بطاقة الصباح الواحدة: موجز يوم من بيانات موجودة فقط،
 * قابلة للإغلاق لليوم، وزرها يضع «الروتين الصباحي»
 * مسودة — الإرسال والقرار للنموذج كالعادة.
 */
@Composable
fun MorningBriefCard(
    brief: MorningBrief,
    onRunRoutineDraft: () -> Unit,
    onDismissToday: () -> Unit,
    modifier: Modifier = Modifier
) {
    GroupedContainer(
        modifier = modifier.testTag("morning_brief_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RowIconChip(Icons.Rounded.WbSunny)
            Text(
                text = brief.greetingAr,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismissToday,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("morning_brief_dismiss")
                    .semantics {
                        contentDescription =
                            "إغلاق بطاقة الصباح لليوم"
                    }
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme
                        .onSurfaceVariant
                )
            }
        }
        Column(
            modifier = Modifier.padding(
                horizontal = 16.dp,
                vertical = 4.dp
            ),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            brief.linesAr.forEach { line ->
                Text(
                    text = uiDigits(line),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = brief.statusAr,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme
                    .onSurfaceVariant,
                modifier = Modifier
                    .heightIn(min = 20.dp)
                    .padding(top = 4.dp)
            )
        }
        GroupButtons {
            PrimaryAction(
                text = "الروتين الصباحي كمسودة",
                onClick = onRunRoutineDraft,
                testTag = "morning_brief_routine"
            )
        }
    }
}

/**
 * احتفال أول نجاح (1.0.95): تأكيد أن أول مهمة نجحت فعلًا
 * مع اقتراح تالٍ واحد يملأ حقل الإدخال مسودة فقط — لا
 * تنفيذ تلقائي، والإغلاق يحسم البطاقة نهائيًا (مرة واحدة
 * يقررها منطق FirstSuccessPolicy والمخزن).
 */
@Composable
fun FirstSuccessCard(
    onNextSuggestionDraft: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    GroupedContainer(
        modifier = modifier.testTag("first_success_card"),
        title = "أول مهمة نجحت — أحسنت"
    ) {
        SettingRow(
            title = "الوكيل فهم أمرك ونفّذه وتحقّق منه",
            subtitle = "أمر منك، خطة من النموذج، تنفيذ " +
                "وتقرير صادق. التالي يملأ الحقل فقط.",
            statusText = "نجاح",
            statusKind = StatusKind.OK
        )
        GroupButtons {
            PrimaryAction(
                text = "مسودة: «" +
                    FirstSuccessPolicy.NEXT_SUGGESTION_AR + "»",
                onClick = {
                    onNextSuggestionDraft(
                        FirstSuccessPolicy.NEXT_SUGGESTION_AR
                    )
                },
                testTag = "first_success_next"
            )
            SecondaryAction(
                text = "تمام، أغلق",
                onClick = onDismiss,
                testTag = "first_success_dismiss"
            )
        }
    }
}
