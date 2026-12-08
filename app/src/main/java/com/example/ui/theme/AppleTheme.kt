// Apple dark theme — v1.0.29 (restyle, Ali 2026-12-04).
//
// Ali disliked the cyber style («لم يعجبني ابدا») and asked for the Apple
// dark style from Muslim Assistant's home screen: dark navy background,
// soft rounded cards with subtle borders, teal accent, grouped sections
// with iOS system colors, clean and tidy.
//
// ONE shared component (quality standard rule 1 — no duplicated style
// code anywhere). Tokens follow MA's Apple dark palette, read from
// ~/workspace/muslim-assistant/repo-main/.../ui/theme/Color.kt and
// .../ui/components/AppleUiKit.kt (reference only — MA files untouched):
//   bg AppleDarkBackground 0xFF000000 → here dark NAVY 0xFF070B16 per
//   Ali's screenshot wording («dark navy»); cards/surfaces/separator/
//   text/section colors are the iOS values verbatim.
//   card corner 14dp (hero 18dp), border 1dp separator alpha 0.62,
//   elevation flat 0dp dark; spacing xxs 4 / xs 8 / sm 12 / md 16 / lg 20;
//   inset divider 0.5dp, start padding 58dp; list-row icon badge 29dp.
// Teal accent 0xFF14B8A6 (MA home accent) for primary actions.
//
// Text-wrap-guard (standing skill) is built into these components:
// cards lay out in a Column (never a squeezing Row); a button that
// would squeeze a title drops BELOW it (Column) instead; no fixed
// width on any text container; no maxLines=1 on a title without
// ellipsis — and ellipsis is a last resort, not a first solution.
package com.example.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---------- Tokens (iOS dark system colors, MA AppleUiKit verbatim) ----------

val AppleBgNavy = Color(0xFF070B16)            // dark navy — Ali's screenshot wording
val AppleCardSurface = Color(0xFF1C1C1E)       // iOS secondarySystemGroupedBackground
val AppleCardSecondary = Color(0xFF2C2C2E)     // iOS tertiarySystemGroupedBackground
val AppleSeparator = Color(0xFF38383A)         // iOS separator
val AppleTextPrimary = Color(0xFFFFFFFF)       // iOS label
val AppleTextSecondary = Color(0xFF98989F)     // iOS secondaryLabel
val AppleTeal = Color(0xFF14B8A6)              // MA home teal accent — primary actions
val AppleOnTeal = Color(0xFF04211D)          // v1.0.35 (U-02): near-black text/icons ON teal — 6.8:1, passes WCAG AA 4.5:1 (white on teal was 2.49:1)
val AppleTealSoft = Color(0xFF2DD4BF)         // softer teal for small accent text
val AppleBlue = Color(0xFF0A84FF)              // iOS systemBlue
val AppleGreen = Color(0xFF30D158)             // iOS systemGreen
val AppleOrange = Color(0xFFFF9F0A)            // iOS systemOrange
val AppleRed = Color(0xFFFF453A)               // iOS systemRed

object AppleSpacing {
    val xxs: Dp = 4.dp
    val xs: Dp = 8.dp
    val sm: Dp = 12.dp
    val md: Dp = 16.dp
    val lg: Dp = 20.dp
}

object AppleShapes {
    val card: RoundedCornerShape = RoundedCornerShape(14.dp)
    val heroCard: RoundedCornerShape = RoundedCornerShape(18.dp)
    val control: RoundedCornerShape = RoundedCornerShape(12.dp)
    val pill: RoundedCornerShape = RoundedCornerShape(999.dp)
}

// ---------- Card ----------

/**
 * The ONE card in the app. Soft rounded card, subtle 1dp border, no
 * glow, no neon outline. Content is a Column — a button that would
 * squeeze a title goes BELOW it, never beside it squeezing.
 */
@Composable
fun AppleCard(
    modifier: Modifier = Modifier,
    hero: Boolean = false,
    containerColor: Color = AppleCardSurface,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = if (hero) AppleShapes.heroCard else AppleShapes.card,
        color = containerColor,
        border = BorderStroke(1.dp, AppleSeparator.copy(alpha = 0.62f)),
        shadowElevation = 0.dp,
        content = { Column(modifier = Modifier.fillMaxWidth()) { content() } }
    )
}

// ---------- Grouped section ----------

/**
 * iOS grouped section: small semibold secondary header, one card,
 * small secondary footer. 16dp horizontal padding, 10–12dp vertical
 * rhythm — the tidy grouping Ali asked for.
 */
@Composable
fun AppleGroupedSection(
    modifier: Modifier = Modifier,
    header: String? = null,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppleSpacing.xs)
    ) {
        if (!header.isNullOrBlank()) {
            Text(
                text = header,
                color = AppleTextSecondary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppleSpacing.md)
            )
        }
        AppleCard(content = content)
        if (!footer.isNullOrBlank()) {
            Text(
                text = footer,
                color = AppleTextSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppleSpacing.md)
            )
        }
    }
}

@Composable
fun AppleInsetDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 58.dp),
        thickness = 0.5.dp,
        color = AppleSeparator.copy(alpha = 0.5f)
    )
}

// ---------- Buttons ----------

/** Primary action: teal fill, dark text, 48dp min height, wraps freely. */
@Composable
fun ApplePrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp),
        enabled = enabled,
        shape = AppleShapes.control,
        colors = ButtonDefaults.buttonColors(
            containerColor = AppleTeal,
            contentColor = AppleOnTeal,
            disabledContainerColor = AppleCardSecondary,
            disabledContentColor = AppleTextSecondary
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            softWrap = true
        )
    }
}

/** Secondary action: secondary surface, teal text. */
@Composable
fun AppleSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp),
        enabled = enabled,
        shape = AppleShapes.control,
        colors = ButtonDefaults.buttonColors(
            containerColor = AppleCardSecondary,
            contentColor = AppleTeal,
            disabledContainerColor = AppleCardSecondary,
            disabledContentColor = AppleTextSecondary
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            text = text,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            softWrap = true
        )
    }
}

// ---------- Quiet note (replaces the amber warning banner) ----------

/**
 * The amber banner is gone. A warning is a quiet line under the title
 * — secondary text, no background, no border, nothing clipped: the
 * text wraps freely in a Column, never inside a fixed-height box.
 */
@Composable
fun AppleQuietNote(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        color = AppleTextSecondary,
        fontSize = 13.sp,
        lineHeight = 19.sp,
        softWrap = true,
        modifier = modifier.fillMaxWidth()
    )
}

// ---------- Card header row (title + optional trailing, wrap-safe) ----------

/**
 * Card header: icon + title (weight 1f, fill=false — the title NEVER
 * breaks mid-word for a neighbour) + optional trailing content.
 * If the trailing content is a button, prefer placing it BELOW the
 * header (Column) instead — see AppleCard usage in PermissionsScreen.
 */
@Composable
fun AppleCardHeader(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color = AppleTeal,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint
            )
            Spacer(modifier = Modifier.width(10.dp))
        }
        Text(
            text = title,
            color = AppleTextPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            softWrap = true,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

// ---------- Small text button (for inline actions inside a card) ----------

@Composable
fun AppleTextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = AppleTeal
) {
    TextButton(
        onClick = onClick,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            color = tint,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            softWrap = true,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
