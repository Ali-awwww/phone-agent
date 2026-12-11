// شاشة قفل التطبيق الاختياري (1.0.62): تغطي الواجهة كاملة
// بطبقة معتمة بثيم علي المثبّت حتى ينجح تحقق البصمة أو رمز
// الجهاز. زر «فتح» يعيد طلب التحقق؛ الخطأ/الإلغاء يعرض
// رسالة عربية وتبقى الشاشة — بلا حلقة طلبات وبلا قفل دائم
// (اعتماد الجهاز بديل دائم). المحتوى تحتها يبقى مركّبًا حتى
// لا تنقطع مهمة جارية، لكنه محجوب بصريًا ودلاليًا.
package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ali.theme.aliAccentBorder
import com.ali.theme.aliButtonShape
import com.example.ui.theme.AppleOnTeal
import com.example.ui.theme.AppleTeal
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary

/**
 * @param promptRequestCount عدّاد طلبات تحقق تلقائية: كل
 * زيادة تطلب التحقق مرة (فتح أول/عودة بعد مهلة). صفر يعني
 * لا طلب تلقائي (لقطات/معاينة) والفتح بالزر فقط.
 * @param errorAr آخر رسالة خطأ/إلغاء عربية، أو null.
 * @param onUnlockRequest بدء تحقق واحد (المستدعي يمنع
 * الطلبات المتزامنة).
 */
@Composable
fun AppLockScreen(
    promptRequestCount: Int,
    errorAr: String?,
    onUnlockRequest: () -> Unit
) {
    LaunchedEffect(promptRequestCount) {
        if (promptRequestCount > 0) onUnlockRequest()
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            // معتمة تمامًا: محتوى التطبيق تحتها لا يُرى.
            .background(MaterialTheme.colorScheme.background)
            .testTag("app_lock_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = AppleTeal,
                modifier = Modifier.size(56.dp)
            )
            Text(
                "وكيل الهاتف مقفل",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = AppleTextPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                "افتح ببصمتك أو رمز جهازك للمتابعة.",
                style = MaterialTheme.typography.bodyMedium,
                color = AppleTextSecondary,
                textAlign = TextAlign.Center
            )
            errorAr?.let { error ->
                Text(
                    error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("app_lock_error")
                )
            }
            Button(
                onClick = onUnlockRequest,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("app_lock_unlock_button"),
                shape = aliButtonShape(),
                border = aliAccentBorder(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppleTeal,
                    contentColor = AppleOnTeal
                )
            ) {
                Text("فتح", fontWeight = FontWeight.Bold)
            }
            Text(
                "القفل يحمي واجهة التطبيق فقط — لا يوقف مهمة " +
                    "جارية ولا إشعارات التنفيذ.",
                style = MaterialTheme.typography.bodySmall,
                color = AppleTextSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}
