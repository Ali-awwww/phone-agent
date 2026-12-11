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
import com.example.ui.viewmodel.AppMapOpenAction

/**
 * 1.0.89: زر فتح وجهة خريطة التطبيق بعد جواب «وين بلاقي
 * كذا؟» — حاوية مرتبة بشخصية الثيم، زر أساسي ≥52dp ينقّل
 * بمسارات التطبيق القائمة وإلغاء صريح بلا تنقّل.
 */
@Composable
fun AppMapOpenCard(
    action: AppMapOpenAction,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    GroupedContainer(modifier = modifier.testTag("app_map_open_card")) {
        Column(
            modifier = Modifier.padding(
                horizontal = 16.dp, vertical = 12.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = action.labelAr,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = AppleTextPrimary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onOpen,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("app_map_open_button")
                        .semantics {
                            contentDescription = action.labelAr +
                                " من خريطة التطبيق"
                        },
                    shape = aliButtonShape()
                ) {
                    Text(
                        text = action.labelAr,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("app_map_open_dismiss")
                        .semantics {
                            contentDescription =
                                "إلغاء زر فتح وجهة الخريطة"
                        },
                    shape = aliButtonShape()
                ) {
                    Text(text = "لاحقًا")
                }
            }
        }
    }
}
