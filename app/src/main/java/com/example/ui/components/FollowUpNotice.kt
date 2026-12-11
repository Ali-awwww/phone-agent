package com.example.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ali.theme.aliButtonShape
import com.example.ui.theme.AppleTextSecondary

/**
 * 1.0.84: سطر شفافية سياق المتابعة — «اعتمدت على: آخر
 * أمر…» حين ربط النموذج الأمر بسياق المحادثة. زر التجاهل
 * (≥48dp) يمسح السياق أيضًا فلا يُربط الأمر التالي قسرًا.
 */
@Composable
fun FollowUpNotice(
    noticeAr: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    dismissTextAr: String = "تجاهل السياق",
    dismissDescriptionAr: String = "تجاهل سياق المتابعة",
    noticeTag: String = "follow_up_notice",
    dismissTag: String = "follow_up_dismiss"
) {
    GroupedContainer(modifier = modifier.testTag(noticeTag)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = noticeAr,
                style = MaterialTheme.typography.labelMedium,
                color = AppleTextSecondary,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(dismissTag)
                    .semantics {
                        contentDescription = dismissDescriptionAr
                    },
                shape = aliButtonShape()
            ) {
                Text(text = dismissTextAr)
            }
        }
    }
}
