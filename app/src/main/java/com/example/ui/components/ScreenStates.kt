package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.ali.theme.AliCircularProgress
import com.example.ui.theme.aliRestyleIcon
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AppleTeal
import com.example.ui.theme.AppleTextSecondary

/**
 * Slice 5 (professional polish): one consistent empty/loading treatment
 * for every screen instead of each screen inventing its own. The icon is
 * decorative (the text carries the meaning), the loading spinner is
 * announced to accessibility services.
 */
@Composable
fun EmptyState(
    icon: ImageVector,
    message: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Icon(
                imageVector = aliRestyleIcon(icon),
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = AppleTeal.copy(alpha = 0.7f)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = AppleTextSecondary
            )
        }
    }
}

@Composable
fun LoadingState(
    message: String = "جارٍ التحميل…",
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = message },
        contentAlignment = Alignment.Center
    ) {
        AliCircularProgress()
    }
}
