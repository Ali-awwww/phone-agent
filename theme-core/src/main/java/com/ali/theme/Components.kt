package com.ali.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * مكونات جاهزة بالمقاسات الصحيحة — تُبنى مرة واحدة هنا،
 * وكل تطبيقات علي تستخدمها كما هي دون أرقام مرتجلة.
 * القياسات ثابتة دائمًا، وشخصية الشكل تأتي من هوية العائلة:
 * كبسولة أو حاد أو ناعم، حدود نيون أو ذهبية، شريط عائم أو شفاف.
 */

/** شكل الأزرار حسب هوية العائلة. */
@Composable
fun aliButtonShape(): Shape = when (LocalAliTheme.current.identity.buttonShape) {
    AliButtonShape.PILL -> RoundedCornerShape(percent = 50)
    AliButtonShape.SHARP -> RoundedCornerShape(2.dp)
    AliButtonShape.SOFT -> RoundedCornerShape(AliRadii.large)
    AliButtonShape.STANDARD -> MaterialTheme.shapes.medium
}

/** لون حدود التمييز للعائلة (نيون/ذهبي/زجاجي) أو null للافتراضي. */
@Composable
fun aliAccentBorder(): BorderStroke? {
    val theme = LocalAliTheme.current
    val scheme = MaterialTheme.colorScheme
    return when (theme.identity.background) {
        AliBackgroundStyle.CYBER_GRID ->
            BorderStroke(1.dp, scheme.primary.copy(alpha = 0.8f))
        AliBackgroundStyle.ARABIC_GIRIH ->
            BorderStroke(1.dp, scheme.secondary.copy(alpha = 0.65f))
        AliBackgroundStyle.GLASS_BLOBS ->
            BorderStroke(
                1.dp,
                (if (theme.dark) Color.White else scheme.outline).copy(alpha = 0.5f),
            )
        else -> null
    }
}

/** زر أساسي: ارتفاع 52dp دائمًا، شكله وحدوده من هوية العائلة. */
@Composable
fun AliPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val identity = LocalAliTheme.current.identity
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(AliSizes.buttonHeight),
        shape = aliButtonShape(),
        border = aliAccentBorder(),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = if (identity.background == AliBackgroundStyle.NEUMORPHIC) 6.dp else 0.dp,
        ),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(AliSpacing.sm))
        }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** زر ثانوي مفرّغ: نفس مقاسات الأساسي وحدود بلون تمييز العائلة. */
@Composable
fun AliSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(AliSizes.buttonHeight),
        shape = aliButtonShape(),
        border = aliAccentBorder()
            ?: BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.onBackground,
        ),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(AliSpacing.sm))
        }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** حقل إدخال: ارتفاع لا يقل عن 56dp، مع أيقونة بداية اختيارية. */
@Composable
fun AliTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        leadingIcon = leadingIcon?.let {
            {
                Icon(
                    it,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AliSizes.inputHeight),
        shape = aliButtonShape(),
    )
}

/**
 * بطاقة: حشوة داخلية 16dp دائمًا.
 * شخصيتها من الهوية: زجاجية شفافة بحدود، نيومورفيزم بظل ناعم،
 * سايبربانك بحدود نيون، عربية بحدود ذهبية رفيعة.
 */
@Composable
fun AliCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val theme = LocalAliTheme.current
    val cardModifier = if (onClick != null) {
        modifier.fillMaxWidth().clickable(onClick = onClick)
    } else {
        modifier.fillMaxWidth()
    }
    val border = aliAccentBorder() ?: if (theme.cardBorderAlpha > 0f) {
        BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = theme.cardBorderAlpha),
        )
    } else {
        null
    }
    Card(
        modifier = cardModifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
                .copy(alpha = theme.surfaceAlpha),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = border,
        elevation = CardDefaults.cardElevation(
            defaultElevation = theme.cardElevationDp.dp,
        ),
    ) {
        Box(modifier = Modifier.padding(AliSizes.cardPadding)) {
            content()
        }
    }
}

/**
 * شريط علوي: يحسب حشوة شريط الحالة والنتوء تلقائيًا،
 * فلا يدخل العنوان تحت أيقونات النظام أبدًا.
 * شخصيته من الهوية: نظيف، أو خط تمييز تحت العنوان، أو لوح زجاجي.
 * [applyInsets] تُعطَّل داخل إطار معاينة الأحجام فقط.
 */
@Composable
fun AliTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    applyInsets: Boolean = true,
) {
    val theme = LocalAliTheme.current
    val scheme = MaterialTheme.colorScheme
    val panelModifier = if (theme.identity.topBar == AliTopBarStyle.PANEL) {
        Modifier
            .padding(vertical = AliSpacing.sm)
            .clip(MaterialTheme.shapes.large)
            .background(scheme.surface.copy(alpha = theme.surfaceAlpha))
            .padding(horizontal = AliSpacing.lg)
    } else {
        Modifier
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (applyInsets) Modifier.windowInsetsPadding(WindowInsets.statusBars)
                else Modifier
            )
            .then(panelModifier)
            .heightIn(min = AliSizes.topBarHeight)
            .padding(vertical = AliSpacing.md),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = scheme.onBackground,
        )
        if (subtitle != null) {
            Spacer(Modifier.height(AliSpacing.xs))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }
        if (theme.identity.topBar == AliTopBarStyle.ACCENT_RULE) {
            Spacer(Modifier.height(AliSpacing.sm))
            Box(
                modifier = Modifier
                    .width(AliSizes.minTouchTarget)
                    .height(3.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(
                        if (theme.identity.background == AliBackgroundStyle.ARABIC_GIRIH) {
                            scheme.secondary
                        } else {
                            scheme.primary
                        }
                    ),
            )
        }
    }
}

/**
 * عنصر في الشريط السفلي: اسم أيقونة دلالي، والمكتبة تختار
 * أسلوبها (ممتلئ/خطّي/مستدير/حاد) من هوية العائلة.
 */
data class AliBottomBarItem(
    val label: String,
    val icon: AliIconName,
    /** أيقونة جاهزة من التطبيق المضيف (أسلوبها محسوم عنده) تتقدم على [icon]. */
    val vector: ImageVector? = null,
    /** وسم اختبار اختياري لعنصر الشريط (توافق مع اختبارات التطبيق المضيف). */
    val testTag: String? = null,
)

/**
 * شريط سفلي: يحسب حشوة شريط التنقل تلقائيًا،
 * وكل عنصر فيه هدف لمس لا يقل عن 48dp.
 * معالجته من الهوية: كامل العرض، كبسولة عائمة، شفاف، أو بارز ناعم.
 * [applyInsets] تُعطَّل داخل إطار معاينة الأحجام فقط.
 */
@Composable
fun AliBottomBar(
    items: List<AliBottomBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    applyInsets: Boolean = true,
) {
    val theme = LocalAliTheme.current
    val scheme = MaterialTheme.colorScheme
    val style = theme.identity.bottomBar

    val outerModifier = modifier
        .fillMaxWidth()
        .then(
            if (applyInsets) Modifier.windowInsetsPadding(WindowInsets.navigationBars)
            else Modifier
        )

    when (style) {
        AliBottomBarStyle.FULL_WIDTH, AliBottomBarStyle.TRANSLUCENT -> {
            Column(modifier = outerModifier) {
                // خط علوي بلون تمييز العائلة
                val lineColor = when (theme.identity.background) {
                    AliBackgroundStyle.CYBER_GRID -> scheme.primary.copy(alpha = 0.8f)
                    AliBackgroundStyle.ARABIC_GIRIH -> scheme.secondary.copy(alpha = 0.6f)
                    AliBackgroundStyle.GLASS_BLOBS ->
                        (if (theme.dark) Color.White else scheme.outline).copy(alpha = 0.4f)
                    else -> scheme.outline.copy(alpha = 0.5f)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(lineColor),
                )
                BottomBarRow(
                    items = items,
                    selectedIndex = selectedIndex,
                    onSelect = onSelect,
                    modifier = Modifier.background(
                        scheme.surface.copy(
                            alpha = if (style == AliBottomBarStyle.TRANSLUCENT) {
                                theme.surfaceAlpha
                            } else {
                                1f
                            }
                        )
                    ),
                )
            }
        }
        AliBottomBarStyle.FLOATING_PILL, AliBottomBarStyle.NEUMORPHIC -> {
            val shape = if (style == AliBottomBarStyle.FLOATING_PILL) {
                RoundedCornerShape(percent = 50)
            } else {
                RoundedCornerShape(AliRadii.xlarge)
            }
            Box(
                modifier = outerModifier.padding(vertical = AliSpacing.sm),
            ) {
                BottomBarRow(
                    items = items,
                    selectedIndex = selectedIndex,
                    onSelect = onSelect,
                    modifier = Modifier
                        .shadow(
                            elevation = if (style == AliBottomBarStyle.NEUMORPHIC) 6.dp else 8.dp,
                            shape = shape,
                        )
                        .clip(shape)
                        .background(scheme.surface)
                        .padding(horizontal = AliSpacing.sm),
                )
            }
        }
    }
}

@Composable
private fun BottomBarRow(
    items: List<AliBottomBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = LocalAliTheme.current
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AliSizes.bottomBarHeight)
            .padding(vertical = AliSpacing.sm),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, item ->
            val selected = index == selectedIndex
            val color: Color = if (selected) scheme.primary else scheme.onSurfaceVariant
            val indicator = when {
                !selected -> Color.Transparent
                theme.identity.bottomBar == AliBottomBarStyle.NEUMORPHIC ->
                    scheme.surfaceVariant
                else -> scheme.primary.copy(alpha = 0.14f)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .then(item.testTag?.let { Modifier.testTag(it) } ?: Modifier)
                    .height(AliSizes.minTouchTarget)
                    .clip(aliButtonShape())
                    .background(indicator)
                    .clickable(role = Role.Tab) { onSelect(index) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    item.vector ?: aliIconVector(item.icon, theme.identity.iconStyle),
                    contentDescription = item.label,
                    tint = color,
                    modifier = Modifier.size(24.dp),
                )
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = color,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                )
            }
        }
    }
}

/** شريحة اختيار (تبويب/فلتر): ارتفاع لمس آمن 48dp وشكل من الهوية. */
@Composable
fun AliChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = LocalAliTheme.current
    val container = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = theme.surfaceAlpha)
    }
    val content = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .heightIn(min = AliSizes.minTouchTarget)
            .clip(aliButtonShape())
            .background(container)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = AliSpacing.lg, vertical = AliSpacing.md),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = content)
    }
}
