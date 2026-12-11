package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ali.theme.aliButtonShape
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary
import com.example.ui.viewmodel.PendingClarification

/**
 * 1.0.83: بطاقة السؤال التوضيحي المعلّق — حاوية مرتبة
 * واحدة بشخصية الثيم: السؤال، خيارات قابلة للضغط
 * (≥52dp)، تلميح الجواب الحر كتابة/صوتًا، وإلغاء صريح
 * بلا تنفيذ. تبقى معروضة بلا مهلة تجميد إن تجاهلها علي.
 */
@Composable
fun ClarificationCard(
    pending: PendingClarification,
    onAnswer: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    GroupedContainer(modifier = modifier.testTag("clarification_card")) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = pending.questionAr,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = AppleTextPrimary
            )
            pending.optionsAr.forEach { option ->
                OutlinedButton(
                    onClick = { onAnswer(option) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("clarification_option_$option")
                        .semantics {
                            contentDescription = "جواب توضيحي: $option"
                        },
                    shape = aliButtonShape()
                ) {
                    Text(
                        text = option,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "أو اكتب جوابك أو قله صوتيًا",
                    style = MaterialTheme.typography.labelSmall,
                    color = AppleTextSecondary,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("clarification_dismiss"),
                    shape = aliButtonShape()
                ) {
                    Text(text = "إلغاء السؤال")
                }
            }
        }
    }
}
