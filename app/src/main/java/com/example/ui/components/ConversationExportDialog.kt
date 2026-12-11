package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ali.theme.aliAccentBorder
import com.ali.theme.aliButtonShape
import com.ali.theme.aliPersonalityShape
import com.example.ui.theme.AppleCardSurface
import com.example.ui.theme.AppleOnTeal
import com.example.ui.theme.AppleSeparator
import com.example.ui.theme.AppleTeal
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary

/**
 * 1.0.68: حوار «تصدير المحادثة» — معاينة حرفية قبل المشاركة كتقرير
 * المشكلة: علي يرى النص الكامل القابل للتمرير الذي سيخرج حرفيًا،
 * وزر المشاركة يشاركه كما هو. النص لقطة لحظة فتح الحوار (يُبنى في
 * الشاشة مرة واحدة) فلا يتغير تحت عينيه؛ لا حذف ولا أرشفة مرتبطة.
 * فارغًا: حالة صادقة وزر مشاركة معطّل بلون معتّم فعلًا.
 */
@Composable
fun ConversationExportDialog(
    previewText: String,
    isEmpty: Boolean,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        shape = aliPersonalityShape(28.dp),
        onDismissRequest = onDismiss,
        containerColor = AppleCardSurface,
        titleContentColor = AppleTextPrimary,
        textContentColor = AppleTextPrimary,
        title = {
            Text(
                text = "تصدير المحادثة",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column {
                Text(
                    text = if (isEmpty) {
                        "لا رسائل في المحادثة بعد — لا شيء لتصديره. " +
                            "حين تتحدث مع الوكيل تقدر أخذ المحادثة " +
                            "معك من هنا."
                    } else {
                        "هذا هو النص الكامل الذي سيخرج حرفيًا — " +
                            "لقطة لحظة فتح هذه المعاينة، منقّى من " +
                            "الأسرار. راجعه ثم شاركه كما هو."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppleTextSecondary
                )
                if (!isEmpty) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = previewText,
                        style = MaterialTheme.typography.bodySmall,
                        color = AppleTextPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState())
                            .semantics {
                                contentDescription =
                                    "معاينة نص تصدير المحادثة كاملًا"
                            }
                            .testTag("conversation_export_preview")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                border = aliAccentBorder(),
                shape = aliButtonShape(),
                onClick = onShare,
                enabled = !isEmpty,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("conversation_export_share_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppleTeal,
                    contentColor = AppleOnTeal
                )
            ) {
                Text("مشاركة هذا النص كما هو", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(
                shape = aliButtonShape(),
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("conversation_export_close_button"),
                border = aliAccentBorder()
                    ?: BorderStroke(1.dp, AppleSeparator)
            ) {
                Text("إغلاق", color = AppleTextPrimary)
            }
        }
    )
}
