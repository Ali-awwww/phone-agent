package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.example.ui.SettingsCenterAction
import com.example.ui.Suggestion

/**
 * 1.0.85 «اقتراحات لك» أعلى مركز الإعدادات: حاوية مرتبة
 * واحدة بفواصل داخلية، كل اقتراح صف ≥48dp يفتح وجهته
 * القائمة فقط — اقتراح لا تثبيت ولا تفعيل تلقائي.
 */
@Composable
fun SuggestionsCard(
    suggestions: List<Suggestion>,
    onOpen: (SettingsCenterAction) -> Unit,
    modifier: Modifier = Modifier
) {
    if (suggestions.isEmpty()) return
    GroupedContainer(
        title = "اقتراحات لك",
        modifier = modifier.testTag("suggestions_card")
    ) {
        suggestions.forEachIndexed { index, suggestion ->
            if (index > 0) GroupDivider()
            SettingRow(
                title = suggestion.titleAr,
                icon = Icons.Rounded.AutoAwesome,
                subtitle = suggestion.reasonAr,
                showChevron = true,
                testTag = suggestion.testTag,
                onClick = { onOpen(suggestion.action) }
            )
        }
    }
}
