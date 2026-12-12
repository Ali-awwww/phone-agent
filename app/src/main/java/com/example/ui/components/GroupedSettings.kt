package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ali.theme.AliSizes
import com.ali.theme.AliSpacing
import com.ali.theme.LocalAliTheme
import com.ali.theme.aliAccentBorder
import com.ali.theme.aliButtonShape
import com.ali.theme.AliSwitch
import com.example.ui.theme.aliRestyleIcon

/**
 * نظام الحاويات الموحد (ذوق علي 2026-12-11): الشكل المرتب النظيف،
 * والإعدادات المتشابهة داخل حاوية واحدة بفواصل داخلية — لا بطاقة
 * ضخمة منفصلة لكل بند. شخصية الثيم تبقى ظاهرة: شكل الحاوية من
 * سلّم زوايا العائلة، وشفافيتها وحدودها (نيون/ذهبي/زجاجي) من
 * هوية الثيم القائمة نفسها.
 *
 * قواعد النظام:
 * - صف إعداد موحد: أيقونة بحجم ثابت داخل رقاقة، عنوان، وصف سطر
 *   واحد (سطرين كحد أقصى)، شارة حالة بمكان ثابت أو شيفرون/مفتاح.
 * - هرمية أزرار واحدة: أساسي ممتلئ واحد لكل حاوية كحد أقصى،
 *   ثانوي محدد الإطار، خطير بلون الخطأ محدد الإطار. لا أزرار
 *   نصية عائمة بلا إطار إلا روابط صريحة («لماذا؟»).
 * - سياسة أرقام واحدة: أرقام لاتينية معزولة الاتجاه في القيم
 *   والتواريخ والأوقات، حتى لا تنعكس مقاطعها في النص العربي.
 * - الشرح الطويل يُطوى خلف «لماذا؟»؛ المعلومة لا تُحذف.
 */

/**
 * سياسة الأرقام الواحدة للواجهة: أرقام لاتينية دائمًا، وعزل
 * اتجاه فقط للقيم المركبة (تاريخ/وقت/إصدار) حتى لا تنعكس
 * مقاطعها. عبارة عربية تتخللها أرقام تُحوَّل أرقامها فقط —
 * عزلها كاملة يعكس ترتيب كلماتها بصريًا.
 */
fun uiNumber(value: String): String {
    val latin = uiDigits(value)
    val hasArabic = latin.any { it in '\u0600'..'\u06FF' }
    val isPureNumber = latin.all { it.isDigit() }
    return if (hasArabic || isPureNumber) latin else "\u2066$latin\u2069"
}

fun uiNumber(value: Int): String = uiNumber(value.toString())

/**
 * تحويل أرقام نص طويل إلى لاتينية دون عزل الاتجاه كله —
 * للفقرات العربية التي تتخللها أرقام.
 */
fun uiDigits(text: String): String {
    val latin = StringBuilder(text.length)
    for (ch in text) {
        latin.append(
            when (ch) {
                in '\u0660'..'\u0669' -> '0' + (ch - '\u0660')
                in '\u06F0'..'\u06F9' -> '0' + (ch - '\u06F0')
                else -> ch
            }
        )
    }
    return latin.toString()
}
fun uiNumber(value: Long): String = uiNumber(value.toString())

/** عنوان قسم صغير فوق حاويته، مع عدّاد اختياري بمكان ثابت. */
@Composable
fun GroupTitle(
    title: String,
    modifier: Modifier = Modifier,
    count: String? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = AliSpacing.lg, bottom = AliSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        if (count != null) {
            Text(
                text = uiNumber(count),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * حاوية مجموعة واحدة: كل البنود المتشابهة داخلها بفواصل داخلية
 * عبر [GroupDivider]، بحشوة رأسية صغيرة فقط حتى تلتصق الصفوف
 * بفواصلها كقائمة إعدادات مرتبة.
 */
@Composable
fun GroupedContainer(
    modifier: Modifier = Modifier,
    title: String? = null,
    count: String? = null,
    content: @Composable () -> Unit,
) {
    val theme = LocalAliTheme.current
    Column(modifier = modifier.fillMaxWidth()) {
        if (title != null) GroupTitle(title = title, count = count)
        val border = aliAccentBorder() ?: if (theme.cardBorderAlpha > 0f) {
            BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = theme.cardBorderAlpha),
            )
        } else {
            null
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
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
            Column(
                modifier = Modifier.padding(vertical = AliSpacing.xs),
            ) {
                content()
            }
        }
    }
}

/** فاصل داخلي رفيع مبدوء بعد رقاقة الأيقونة، كقوائم الإعدادات. */
@Composable
fun GroupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 64.dp, end = AliSpacing.lg),
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
    )
}

enum class StatusKind { OK, WARN, ERROR, INFO, NEUTRAL }

/** شارة حالة واحدة الأسلوب والمكان في كل الأقسام. */
@Composable
fun StatusPill(text: String, kind: StatusKind, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val (fg, icon) = when (kind) {
        StatusKind.OK -> Color(0xFF2E9E5B) to Icons.Filled.CheckCircle
        StatusKind.WARN -> Color(0xFFD97706) to Icons.Filled.WarningAmber
        StatusKind.ERROR -> scheme.error to Icons.Filled.ErrorOutline
        StatusKind.INFO -> scheme.primary to Icons.Filled.Info
        StatusKind.NEUTRAL -> scheme.onSurfaceVariant to null
    }
    Row(
        modifier = modifier
            .clip(aliButtonShape())
            .background(fg.copy(alpha = 0.14f))
            .padding(horizontal = AliSpacing.sm, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) {
            Icon(aliRestyleIcon(icon), contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** رقاقة أيقونة بحجم ثابت لكل صفوف الإعدادات. */
@Composable
fun RowIconChip(icon: ImageVector, tint: Color? = null) {
    val color = tint ?: MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(color.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(aliRestyleIcon(icon), contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
    }
}

/**
 * صف إعداد موحد داخل حاوية: رقاقة أيقونة، عنوان ووصف سطر واحد،
 * وشارة حالة أو قيمة أو شيفرون بمكان ثابت في الطرف. هدف لمس
 * لا يقل عن 56dp، ووصف صوتي يجمع العنوان والوصف والحالة.
 */
@Composable
fun SettingRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    subtitle: String? = null,
    statusText: String? = null,
    statusKind: StatusKind = StatusKind.NEUTRAL,
    value: String? = null,
    showChevron: Boolean = false,
    enabled: Boolean = true,
    testTag: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val spoken = listOfNotNull(title, subtitle, statusText, value).joinToString("، ")
    var rowModifier = modifier
        .fillMaxWidth()
        .heightIn(min = 56.dp)
    if (testTag != null) rowModifier = rowModifier.testTag(testTag)
    if (onClick != null) {
        rowModifier = rowModifier
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = spoken }
    }
    Row(
        modifier = rowModifier.padding(horizontal = AliSpacing.lg, vertical = AliSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AliSpacing.md),
    ) {
        if (icon != null) RowIconChip(icon)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (value != null) {
            Text(
                text = uiNumber(value),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (statusText != null) StatusPill(statusText, statusKind)
        if (showChevron) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * صف مفتاح: العنوان ووصفه والمفتاح ملاصق له في الصف نفسه،
 * والصف كله هدف لمس واحد بدور مفتاح ووصف حالة صوتي.
 */
@Composable
fun SettingSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    subtitle: String? = null,
    enabled: Boolean = true,
    testTag: String? = null,
) {
    var rowModifier = modifier
        .fillMaxWidth()
        .heightIn(min = 56.dp)
    if (testTag != null) rowModifier = rowModifier.testTag(testTag)
    Row(
        modifier = rowModifier
            .clickable(enabled = enabled, role = Role.Switch) { onCheckedChange(!checked) }
            .semantics {
                role = Role.Switch
                contentDescription = listOfNotNull(title, subtitle).joinToString("، ")
                stateDescription = if (checked) "مفعّل" else "مطفأ"
            }
            .padding(horizontal = AliSpacing.lg, vertical = AliSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AliSpacing.md),
    ) {
        if (icon != null) RowIconChip(icon)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        AliSwitch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
        )
    }
}

/** صف إحصاء موحد: تسمية وقيمة معزولة الاتجاه بمكان ثابت. */
@Composable
fun StatRow(label: String, value: String, bold: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AliSizes.minTouchTarget)
            .padding(horizontal = AliSpacing.lg, vertical = AliSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = uiNumber(value),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
        )
    }
}

/**
 * شرح طويل مطوي خلف رابط «لماذا؟» صريح: المعلومة كاملة عند
 * الطلب، ولا تزاحم الإعداد نفسه في العرض المرتب.
 */
@Composable
fun WhyExpander(
    text: String,
    modifier: Modifier = Modifier,
    label: String = "لماذا؟",
    horizontalPadding: androidx.compose.ui.unit.Dp = AliSpacing.lg,
) {
    var expanded by remember(text) { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .heightIn(min = AliSizes.minTouchTarget)
                .clickable(role = Role.Button) { expanded = !expanded }
                .semantics {
                    contentDescription =
                        if (expanded) "إخفاء الشرح" else "إظهار شرح: $label"
                }
                .padding(horizontal = horizontalPadding, vertical = AliSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Icon(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        if (expanded) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(
                    start = horizontalPadding,
                    end = horizontalPadding,
                    bottom = AliSpacing.md,
                ),
            )
        }
    }
}

/** حشوة أزرار داخل حاوية: صف أزرار موحد الارتفاع والمسافات. */
@Composable
fun GroupButtons(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AliSpacing.lg, vertical = AliSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(AliSpacing.sm),
    ) {
        content()
    }
}

/** زر أساسي ممتلئ — واحد لكل حاوية كحد أقصى. */
@Composable
fun PrimaryAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    testTag: String? = null,
) {
    var m = modifier.fillMaxWidth().heightIn(min = AliSizes.buttonHeight)
    if (testTag != null) m = m.testTag(testTag)
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = m,
        shape = aliButtonShape(),
        border = aliAccentBorder(),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
    ) {
        if (icon != null) {
            Icon(aliRestyleIcon(icon), contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(AliSpacing.sm))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

/** زر ثانوي محدد الإطار — الأسلوب الوحيد لغير الأساسي. */
@Composable
fun SecondaryAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    testTag: String? = null,
) {
    var m = modifier.heightIn(min = AliSizes.buttonHeight)
    if (testTag != null) m = m.testTag(testTag)
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = m,
        shape = aliButtonShape(),
        border = aliAccentBorder()
            ?: BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        if (icon != null) {
            Icon(aliRestyleIcon(icon), contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(AliSpacing.sm))
        }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** زر خطير: محدد الإطار بلون الخطأ، لا ممتلئ حتى لا يصرخ. */
@Composable
fun DangerAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    testTag: String? = null,
) {
    var m = modifier.heightIn(min = AliSizes.buttonHeight)
    if (testTag != null) m = m.testTag(testTag)
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = m,
        shape = aliButtonShape(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.error,
        ),
    ) {
        if (icon != null) {
            Icon(aliRestyleIcon(icon), contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(AliSpacing.sm))
        }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * مقدمة شاشة مرتبة: عنوان ووصف سطر أو سطرين كحد أقصى، والشرح
 * الطويل مطوي خلف «لماذا؟» بدل فقرة تملأ أول الشاشة. بلا نقطة
 * يتيمة: الوصف القصير بلا نقطة أخيرة تُركت للالتفاف.
 */
@Composable
fun ScreenIntro(
    title: String,
    shortLine: String,
    modifier: Modifier = Modifier,
    why: String? = null,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(AliSpacing.xs))
        Text(
            text = shortLine,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (why != null) {
            WhyExpander(text = why, horizontalPadding = 0.dp)
        }
    }
}

/**
 * أزرار الحوارات بنفس هرمية النظام (1.0.76): أساسي ممتلئ واحد،
 * ثانوي محدد الإطار، خطير محدد بلون الخطأ — لا زر نصي عائم في
 * أي حوار. مضغوطة العرض (صف أزرار الحوار) بارتفاع لا يقل عن 48dp
 * وشكل زوايا شخصية الثيم، والمحتوى نص المتصل كما هو.
 */
@Composable
fun DialogPrimaryAction(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp),
        shape = aliButtonShape(),
        border = aliAccentBorder(),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
    ) { content() }
}

@Composable
fun DialogSecondaryAction(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp),
        shape = aliButtonShape(),
        border = aliAccentBorder()
            ?: BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) { content() }
}

@Composable
fun DialogDangerAction(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp),
        shape = aliButtonShape(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.error,
        ),
    ) { content() }
}

/**
 * قطعة حاوية مقسمة بصريًا لعناصر قائمة كسولة (1.0.76): كل عنصر
 * يبقى عنصر Lazy مستقلًا (الافتراضية والأداء كما هما) لكن القطع
 * تتصل بصريًا كحاوية واحدة — زوايا مستديرة في أول قطعة وآخرها
 * فقط، حدود جانبية متصلة، وفاصل داخلي بين القطع. شخصية الثيم
 * في نصف قطر الزاوية والحدود والشفافية كما في [GroupedContainer].
 */
@Composable
fun GroupedSegment(
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val theme = LocalAliTheme.current
    val radius = (16f * theme.cornerScale).dp
    val small = 2.dp
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(
        topStart = if (index == 0) radius else small,
        topEnd = if (index == 0) radius else small,
        bottomStart = if (index == count - 1) radius else small,
        bottomEnd = if (index == count - 1) radius else small,
    )
    val accent = aliAccentBorder()
    val borderColor = accent?.brush?.let { null }
        ?: MaterialTheme.colorScheme.outline.copy(
            alpha = if (theme.cardBorderAlpha > 0f) theme.cardBorderAlpha else 0.35f,
        )
    val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val isFirst = index == 0
    val isLast = index == count - 1
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                MaterialTheme.colorScheme.surface.copy(alpha = theme.surfaceAlpha),
            )
            .drawBehind {
                val stroke = 1.dp.toPx()
                val bc = borderColor ?: dividerColor
                // حدود جانبية متصلة عبر القطع
                drawLine(bc, androidx.compose.ui.geometry.Offset(stroke / 2, 0f),
                    androidx.compose.ui.geometry.Offset(stroke / 2, size.height), stroke)
                drawLine(bc, androidx.compose.ui.geometry.Offset(size.width - stroke / 2, 0f),
                    androidx.compose.ui.geometry.Offset(size.width - stroke / 2, size.height), stroke)
                if (isFirst) drawLine(bc, androidx.compose.ui.geometry.Offset(0f, stroke / 2),
                    androidx.compose.ui.geometry.Offset(size.width, stroke / 2), stroke)
                if (isLast) drawLine(bc, androidx.compose.ui.geometry.Offset(0f, size.height - stroke / 2),
                    androidx.compose.ui.geometry.Offset(size.width, size.height - stroke / 2), stroke)
                else drawLine(dividerColor,
                    androidx.compose.ui.geometry.Offset(64.dp.toPx(), size.height - stroke / 2),
                    androidx.compose.ui.geometry.Offset(size.width - AliSpacing.lg.toPx(), size.height - stroke / 2), stroke)
            },
    ) {
        content()
    }
}
