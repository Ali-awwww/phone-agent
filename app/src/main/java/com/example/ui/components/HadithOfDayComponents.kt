package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.hadith.HadithOfDay
import com.example.hadith.INDEX_NUMBER_NOTE_AR
import com.example.ui.theme.AppleCard
import com.example.ui.theme.AppleCardHeader
import com.example.ui.theme.ApplePrimaryButton
import com.example.ui.theme.AppleQuietNote
import com.example.ui.theme.AppleRed
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary
import com.ali.theme.aliButtonShape
import com.ali.theme.aliPersonalityShape
import com.example.ui.components.uiNumber

/**
 * وكيل الهاتف v1.0.29 (36): بطاقة حديث اليوم + حوار عرضه.
 *
 * تُستعمل في تبويب الأذونات (البطاقة) وفي تبويب المحادثة (الحوار
 * عند النقر على الإشعار) — مكوّن واحد مشترك، بلا نسختين.
 *
 * حارس التفاف النص: كل Text في Row له weight(1f, fill=false)؛
 * زر «عرض حديث اليوم» بعرض كامل تحت العنوان (لا يضغطه أبداً)؛
 * نص الحديث في الحوار قابل للتمرير عمودياً (لا قصّ عند حافة
 * البطاقة)؛ الساعة «07:00» نص قصير ثابت في صفّ بجانب زرَّي +/−.
 */
@Composable
fun HadithOfDayCard(
    enabled: Boolean,
    morningHour: Int,
    statusAr: String,
    todayHadith: HadithOfDay?,
    onToggle: (Boolean) -> Unit,
    onHourChange: (Int) -> Unit,
    onShowToday: () -> Unit,
    modifier: Modifier = Modifier
) {
    GroupedContainer(modifier = modifier.testTag("hadith_of_day_card")) {
        SettingSwitchRow(
            title = stringResource(R.string.hadith_card_title),
            icon = Icons.Rounded.NotificationsActive,
            subtitle = stringResource(R.string.hadith_card_subtitle) +
                " — " + statusAr,
            checked = enabled,
            onCheckedChange = onToggle,
            testTag = "hadith_switch"
        )
        GroupDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.hadith_morning_hour_label),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = AppleTextPrimary,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { onHourChange((morningHour - 1).mod(24)) },
                enabled = enabled,
                modifier = Modifier.testTag("hadith_hour_minus")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = "ساعة أقل"
                )
            }
            Text(
                text = uiNumber("%02d:00".format(morningHour)),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = AppleTextPrimary
            )
            IconButton(
                onClick = { onHourChange((morningHour + 1).mod(24)) },
                enabled = enabled,
                modifier = Modifier.testTag("hadith_hour_plus")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "ساعة أكثر"
                )
            }
        }
        GroupButtons {
            SecondaryAction(
                text = stringResource(R.string.hadith_show_today),
                onClick = onShowToday,
                enabled = todayHadith != null,
                modifier = Modifier.fillMaxWidth(),
                testTag = "hadith_show_today_button"
            )
        }
        if (todayHadith == null) {
            SettingRow(
                title = stringResource(R.string.hadith_no_hadith_yet),
                icon = Icons.Rounded.NotificationsActive
            )
        }
        WhyExpander(text = stringResource(R.string.hadith_xos_note))
    }
}

/**
 * حوار حديث اليوم: الاستشهاد أولاً، ثم النص العربي الكامل كما في
 * الملف (بلا اختصار ولا إعادة صياغة)، ثم ملاحظة الصدق عن رقم
 * الفهرس. النص قابل للتمرير — لا قصّ عند الحافة أبداً.
 */
@Composable
fun HadithOfDayDialog(
    hadith: HadithOfDay,
    onDismiss: () -> Unit
) {
    AlertDialog(
        shape = aliPersonalityShape(28.dp),
        onDismissRequest = onDismiss,
        confirmButton = {
            DialogPrimaryAction(onClick = onDismiss) {
                Text(text = stringResource(R.string.hadith_close))
            }
        },
        title = {
            Text(
                text = stringResource(R.string.hadith_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                softWrap = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = hadith.citationAr(),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = AppleTextPrimary,
                    softWrap = true
                )
                Text(
                    text = hadith.arabic,
                    style = MaterialTheme.typography.bodyLarge,
                    color = AppleTextPrimary,
                    softWrap = true
                )
                HorizontalDivider()
                Text(
                    text = INDEX_NUMBER_NOTE_AR,
                    style = MaterialTheme.typography.labelSmall,
                    color = AppleTextSecondary,
                    softWrap = true
                )
            }
        },
        modifier = Modifier.testTag("hadith_of_day_dialog")
    )
}
