package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AppleBgNavy
import com.example.ui.theme.PhoneAgentTheme

// 1.0.96 (حجم الإصدار): المعاينة في src/debug فقط حتى لا
// تُشحن مكتبة ui-tooling-preview في release. البطاقات نفسها
// قائمة في main وتُستعمل فعليًا في الواجهة.
@Preview(showBackground = true, backgroundColor = 0xFF05060B, locale = "ar")
@Composable
private fun FloatingControlsShowcasePreview() {
    PhoneAgentTheme {
        Column(
            modifier = Modifier
                .background(AppleBgNavy)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            FloatingPillShowcaseCard()
            MiniChatBarShowcaseCard()
        }
    }
}
