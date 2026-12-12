package com.example.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.distribution.DistributionFlavor

/**
 * إفصاح نسخة Play أضيق الأذونات (1.0.99): يظهر قبل الأذونات
 * في نسخة Play فقط، بحدود مصرّحة كاملة لا مقصوصة ولا صامتة.
 * المعامل الصريح يتيح تصويره وتدقيقه من نكهة GitHub أيضًا.
 */
@Composable
fun PlayFlavorDisclosureCard(
    isPlayFlavor: Boolean = DistributionFlavor.isPlay,
    modifier: Modifier = Modifier
) {
    val disclosure = DistributionFlavor.playDisclosureAr(isPlayFlavor)
        ?: return
    GroupedContainer(modifier = modifier.testTag("play_flavor_disclosure_card")) {
        SettingRow(
            title = "نسخة Google Play أضيق أذونات",
            icon = Icons.Rounded.Shield
        )
        // نص كامل بلا قصّ: عنوان الصف الفرعي يُقصّ لسطرين،
        // والإفصاح لا يجوز أن يُخفى نصفه (رُصد في لقطة).
        Text(
            text = disclosure,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}
