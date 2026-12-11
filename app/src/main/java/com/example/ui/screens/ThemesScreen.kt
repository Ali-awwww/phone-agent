package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.ali.theme.AliCard
import com.ali.theme.AliIconName
import com.ali.theme.AliPrimaryButton
import com.ali.theme.AliSecondaryButton
import com.ali.theme.AliSpacing
import com.ali.theme.AliThemeController
import com.ali.theme.AliThemePicker
import com.ali.theme.aliThemedIcon
import com.example.ui.components.ScreenIntro

/**
 * شاشة «الثيمات»: منتقي مكتبة ثيمات علي داخل وكيل الهاتف،
 * بصور معاينة مصغّرة (نموذج هاتف مرسوم من ألوان كل ثيم وخلفيته).
 * المس ثيمًا فيُعايَن على الشاشة كاملة فورًا دون حفظ؛ شريط
 * «تثبيت/إلغاء» (في PhoneAgentApp) يثبّت الاختيار أو يرجع عنه.
 * الثيم نفسه يمكن تطبيقه أيضًا من تطبيق الثيمات المتحكّم،
 * تبويب «تطبيقاتي»، فيصل هنا حيًا أثناء عمل التطبيق.
 */
@Composable
fun ThemesScreen(controller: AliThemeController) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = AliSpacing.md),
        verticalArrangement = Arrangement.spacedBy(AliSpacing.md),
    ) {
        ScreenIntro(
            title = "الثيمات",
            shortLine = "المس ثيمًا لمعاينته على الشاشة كاملة قبل " +
                "تثبيته — المثبّت الآن: «" +
                controller.currentTheme.nameAr + "»",
            why = "كل بطاقة نموذج مصغّر لشكل الثيم بألوانه " +
                "وخلفيته وشخصيته. المعاينة لا تحفظ شيئًا حتى " +
                "تضغط «تثبيت الثيم»، ويمكن تطبيق الثيم أيضًا من " +
                "تطبيق الثيمات المتحكّم فيصل هنا حيًا."
        )
        AliThemePicker(controller = controller)
        Spacer(Modifier.size(AliSpacing.lg))
    }
}

/**
 * شريط تثبيت/إلغاء المعاينة — يظهر فوق أي شاشة أثناء المعاينة،
 * فلا يتغيّر شيء نهائيًا قبل موافقة المستخدم.
 */
@Composable
fun ThemePreviewConfirmBar(controller: AliThemeController) {
    AliCard(modifier = Modifier.padding(vertical = AliSpacing.sm)) {
        Column {
            Text(
                "تعاين الآن ثيم «${controller.effectiveTheme.nameAr}» على الشاشة كاملة.",
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.size(AliSpacing.md))
            Row(horizontalArrangement = Arrangement.spacedBy(AliSpacing.md)) {
                AliPrimaryButton(
                    text = "تثبيت الثيم",
                    onClick = { controller.confirmPreview() },
                    modifier = Modifier.weight(1f),
                    icon = aliThemedIcon(AliIconName.CHECK_CIRCLE),
                )
                AliSecondaryButton(
                    text = "إلغاء",
                    onClick = { controller.cancelPreview() },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
