package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.privacy.DeleteAllDataPolicy

/**
 * إفصاح بارز قبل تفعيل إمكانية الوصول (1.0.94، خطة
 * القمة 1): بطاقة عربية واضحة قبل فتح إعدادات النظام —
 * ماذا يرى الوكيل ولماذا وأين يذهب نص الشاشة — وموافقة
 * صريحة من علي قبل أي انتقال. إن كانت الخدمة مفعّلة
 * أصلًا لا يُعرض الحوار ولا يُحجب الطريق (يقرره المستدعي
 * بقياس الحالة). النص من وقائع التطبيق: لا خوادم لنا،
 * والملاحظة تذهب لمزوّد النموذج الذي اختاره علي.
 */
@Composable
fun AccessibilityDisclosureDialog(
    onConsent: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("accessibility_disclosure_dialog"),
        title = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Rounded.AccessibilityNew,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    "قبل تفعيل إمكانية الوصول",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = { AccessibilityDisclosureContent() },
        confirmButton = {
            DialogPrimaryAction(
                onClick = onConsent,
                modifier = Modifier.testTag(
                    "accessibility_disclosure_consent"
                )
            ) {
                Text("فهمت وأوافق — افتح إعدادات النظام")
            }
        },
        dismissButton = {
            DialogSecondaryAction(
                onClick = onDismiss,
                modifier = Modifier.testTag(
                    "accessibility_disclosure_cancel"
                )
            ) {
                Text("ليس الآن")
            }
        }
    )
}

/** محتوى الإفصاح وحده — يُصوَّر مباشرة في اللقطات. */
@Composable
fun AccessibilityDisclosureContent(
    modifier: Modifier = Modifier,
    maxContentHeight: androidx.compose.ui.unit.Dp = 460.dp
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = maxContentHeight)
            .verticalScroll(rememberScrollState())
            .testTag("accessibility_disclosure_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        DisclosureSection(
            title = "ماذا يرى الوكيل؟",
            body = "نص الشاشة الحالية وأزرارها واسم التطبيق " +
                "المفتوح، وأحيانًا لقطة شاشة مصغّرة عندما " +
                "لا يكفي النص. بهذا يقرأ وينفّذ داخل " +
                "تطبيقاتك: ضغط وتمرير وكتابة بأمرك."
        )
        DisclosureSection(
            title = "لماذا؟",
            body = "هذه عين الوكيل ويده — بدونها لا يستطيع " +
                "العمل داخل التطبيقات أصلًا. لا يعمل إلا " +
                "عند تنفيذ أمرك، ويتوقف عند كلمات المرور " +
                "والدفع ويسألك قبل أي إجراء حساس."
        )
        DisclosureSection(
            title = "أين يذهب نص الشاشة؟",
            body = "يُرسل مع أمرك إلى مزوّد النموذج الذي " +
                "اخترته أنت (Gemini أو مزوّدك المجاني " +
                "بمفتاحك) ليقرر الخطوة التالية. لا خوادم " +
                "لنا ولا حسابات ولا إعلانات ولا تتبع، " +
                "وسجل ما فعله يبقى على هاتفك."
        )
        DisclosureSection(
            title = "تحكمك",
            body = "التفعيل من إعدادات نظام هاتفك بيدك، " +
                "وتسحبه متى شئت من المكان نفسه فيتوقف " +
                "الوكيل عن رؤية الشاشة فورًا. زر الإيقاف " +
                "الفوري حاضر أثناء أي تنفيذ."
        )
    }
}

@Composable
private fun DisclosureSection(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * حذف كل بياناتي (1.0.94): تأكيد صريح مزدوج — خطوة
 * أولى بجرد مصرّح بما يُحذف وما لا يملكه التطبيق، وخطوة
 * أخيرة منفصلة بزر خطر. لا حذف قبل الخطوتين معًا،
 * والتراجع متاح في كل خطوة. الحذف نفسه عند المستدعي.
 */
@Composable
fun DeleteAllDataDialog(
    busy: Boolean,
    onDismiss: () -> Unit,
    onFinalConfirm: () -> Unit
) {
    var step by remember { mutableStateOf(1) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        modifier = Modifier.testTag("delete_all_data_dialog"),
        title = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    if (step == 1) {
                        Icons.Rounded.DeleteSweep
                    } else {
                        Icons.Rounded.Shield
                    },
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    if (step == 1) {
                        "حذف كل بياناتي"
                    } else {
                        "تأكيد أخير — لا تراجع بعده"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = { DeleteAllDataContent(step = step) },
        confirmButton = {
            if (step == 1) {
                DialogDangerAction(
                    onClick = { step = 2 },
                    modifier = Modifier.testTag(
                        "delete_all_data_continue"
                    )
                ) {
                    Text("فهمت — أكمل")
                }
            } else {
                DialogDangerAction(
                    onClick = onFinalConfirm,
                    enabled = !busy,
                    modifier = Modifier.testTag(
                        "delete_all_data_final_confirm"
                    )
                ) {
                    Text(
                        if (busy) {
                            "جارٍ الحذف…"
                        } else {
                            "احذف كل شيء نهائيًا"
                        }
                    )
                }
            }
        },
        dismissButton = {
            DialogSecondaryAction(
                onClick = {
                    if (step == 2) step = 1 else onDismiss()
                },
                enabled = !busy,
                modifier = Modifier.testTag(
                    "delete_all_data_cancel"
                )
            ) {
                Text(if (step == 2) "رجوع" else "تراجع")
            }
        }
    )
}

/** محتوى خطوة الحذف وحده — يُصوَّر مباشرة في اللقطات. */
@Composable
fun DeleteAllDataContent(
    step: Int,
    modifier: Modifier = Modifier,
    maxContentHeight: androidx.compose.ui.unit.Dp = 460.dp
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = maxContentHeight)
            .verticalScroll(rememberScrollState())
            .testTag("delete_all_data_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (step == 1) {
            Text(
                text = "سيُحذف كل ما يملكه التطبيق محليًا " +
                    "على هذا الهاتف، نهائيًا وبلا استرجاع:",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            InventoryList(DeleteAllDataPolicy.deletedInventoryAr)
            Text(
                text = "لا يصله هذا الحذف لأنه ليس بيد التطبيق:",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            InventoryList(DeleteAllDataPolicy.notOwnedInventoryAr)
            Text(
                text = "يبقى سجل حدث واحد بتاريخ الحذف فقط، " +
                    "بلا أي محتوى محذوف. إن أردت نسخة قبل " +
                    "الحذف، صدّرها من «النسخ الاحتياطي» أولًا.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                text = "هذه الخطوة الأخيرة. بالضغط على " +
                    "«احذف كل شيء نهائيًا» تُحذف مهامك " +
                    "ومحادثاتك وذاكرة الوكيل ومفاتيح " +
                    "المزوّدات والموصّلات والسماح الدائم " +
                    "والنسخ المحلية وكل الإعدادات، ولا " +
                    "يمكن التراجع أو الاسترجاع من التطبيق.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "أذونات النظام الممنوحة تبقى كما هي — " +
                    "اسحبها من إعدادات النظام إن أردت.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun InventoryList(items: List<String>) {
    Column(
        modifier = Modifier.padding(start = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEach { item ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "•",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = item,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
