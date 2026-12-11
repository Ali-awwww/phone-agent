package com.example.ui.theme

import androidx.compose.runtime.Composable
import com.ali.theme.AliTheme
import com.ali.theme.rememberAliThemeController

/**
 * غلاف ثيم التطبيق — صار يفوّض لنظام ثيمات علي (theme-core):
 * الثيم المثبّت/المعايَن من AliThemeController، وألوانه وخطوطه
 * وأشكاله من مكتبة الثيمات. بقي الاسم والواجهة كما هما حتى
 * تعمل المعاينات والاختبارات القديمة دون تغيير؛ MainActivity
 * يبني المتحكم بنفسه ويمرّره لشاشة «الثيمات».
 */
@Composable
fun PhoneAgentTheme(
    content: @Composable () -> Unit
) {
    val controller = rememberAliThemeController()
    AliTheme(theme = controller.effectiveTheme, content = content)
}
