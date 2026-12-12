package com.ali.theme

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * عناصر تحكم بشخصية الثيم — سد فجوة مصرّحة (2026-12-12):
 * المفاتيح والمنزلقات وأشرطة التقدم كانت مكونات Material
 * القياسية بلون الثيم فقط، فتبدو واحدة في كل العائلات رغم
 * وعد المعاينة. هنا الشكل والحدود والحركة من هوية العائلة:
 * سايبربانك حاد بحد نيون وحركة خاطفة، آيفون/One UI كبسولة
 * ناعمة، عربي بحد ذهبي. القياسات وهدف اللمس ثابتة دائمًا،
 * والألوان أزواج مخطط الثيم نفسه (تباين AA كما هو موثق).
 */

/** مواصفة شخصية عنصر تحكم — نقية وقابلة للاختبار بلا Compose. */
data class AliControlSpec(
    /** نصف قطر زاوية المسار/المقبض؛ 50% كبسولة عند PILL. */
    val cornerPercent: Int,
    val cornerDp: Dp,
    /** طرف قوس مؤشر التقدم الدائري: حاد للعائلات الحادة. */
    val strokeCap: StrokeCap,
    /** أيقونة داخل مقبض المفتاح بأسلوب أيقونات العائلة. */
    val thumbIconStyle: AliIconStyle,
    val motionMs: Int,
)

fun aliControlSpec(identity: AliThemeIdentity): AliControlSpec = when (identity.buttonShape) {
    AliButtonShape.SHARP -> AliControlSpec(0, 2.dp, StrokeCap.Square, identity.iconStyle, identity.motion.durationMs)
    AliButtonShape.PILL -> AliControlSpec(50, 0.dp, StrokeCap.Round, identity.iconStyle, identity.motion.durationMs)
    AliButtonShape.SOFT -> AliControlSpec(0, 12.dp, StrokeCap.Round, identity.iconStyle, identity.motion.durationMs)
    AliButtonShape.STANDARD -> AliControlSpec(0, 8.dp, StrokeCap.Round, identity.iconStyle, identity.motion.durationMs)
}

/** شكل مسار/مقبض عناصر التحكم بشخصية العائلة. */
@Composable
fun aliControlShape(): Shape {
    val spec = aliControlSpec(LocalAliTheme.current.identity)
    return if (spec.cornerPercent > 0) {
        RoundedCornerShape(percent = spec.cornerPercent)
    } else {
        RoundedCornerShape(spec.cornerDp)
    }
}

/**
 * مفتاح بشخصية الثيم: مسار ومقبض بشكل العائلة وحد تمييزها،
 * أيقونة صح/إغلاق داخل المقبض بأسلوب أيقوناتها، وحركة
 * المقبض بإيقاع حركتها. هدف اللمس 48dp على الأقل عندما
 * يكون تفاعليًا؛ [onCheckedChange] ‏null = عرض فقط (الصف
 * الأب يحمل الدلالة واللمس، كما في صفوف الإعدادات).
 */
@Composable
fun AliSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String? = null,
) {
    val theme = LocalAliTheme.current
    val scheme = MaterialTheme.colorScheme
    val shape = aliControlShape()
    val thumbStart by animateDpAsState(
        targetValue = if (checked) 25.dp else 3.dp,
        animationSpec = theme.identity.motion.spec(),
        label = "aliSwitchThumb",
    )
    val trackColor = if (checked) scheme.primary else scheme.surfaceVariant
    val thumbColor = if (checked) scheme.onPrimary else scheme.surface
    val iconColor = if (checked) scheme.primary else scheme.onSurfaceVariant
    val border = aliAccentBorder()
        ?: androidx.compose.foundation.BorderStroke(
            1.dp,
            if (checked) scheme.primary else scheme.outline,
        )
    val interactive = if (onCheckedChange != null) {
        Modifier
            .height(AliSizes.minTouchTarget)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .then(
                if (contentDescription != null) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else {
                    Modifier
                }
            )
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .then(interactive)
            .alpha(if (enabled) 1f else 0.45f),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 54.dp, height = 32.dp)
                .clip(shape)
                .background(trackColor)
                .border(border, shape),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .padding(start = thumbStart)
                    .size(26.dp)
                    .clip(shape)
                    .background(thumbColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    aliIconVector(
                        if (checked) AliIconName.CHECK else AliIconName.CLOSE,
                        theme.identity.iconStyle,
                    ),
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/**
 * منزلق بشخصية الثيم: مقبض ومسار بشكل العائلة وحد تمييزها،
 * فوق منزلق Material نفسه حتى تبقى دلالات الوصول والسحب
 * والسهمين كما هي. هدف اللمس القياسي 48dp محفوظ.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AliSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = aliControlShape()
    val border = aliAccentBorder()
    Slider(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.height(AliSizes.minTouchTarget),
        valueRange = valueRange,
        steps = steps,
        enabled = enabled,
        thumb = {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(shape)
                    .background(scheme.primary)
                    .then(
                        if (border != null) Modifier.border(border, shape) else Modifier
                    ),
            )
        },
        track = { state ->
            val fraction = if (valueRange.endInclusive > valueRange.start) {
                ((state.value - valueRange.start) /
                    (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
            } else {
                0f
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(shape)
                    .background(scheme.surfaceVariant)
                    .then(
                        if (border != null) Modifier.border(border, shape) else Modifier
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .clip(shape)
                        .background(scheme.primary),
                )
            }
        },
    )
}

/**
 * شريط تقدم خطي بشخصية الثيم: مسار بشكل العائلة وحد تمييزها
 * وحركة امتلاء بإيقاعها. [progress] ‏null = غير محدد بقطعة
 * متحركة. اللون من مخطط الثيم لا لون ثابت في التطبيق.
 */
@Composable
fun AliLinearProgress(
    progress: Float?,
    modifier: Modifier = Modifier,
) {
    val theme = LocalAliTheme.current
    val scheme = MaterialTheme.colorScheme
    val shape = aliControlShape()
    val border = aliAccentBorder()
    val animated by animateFloatAsState(
        targetValue = (progress ?: 0f).coerceIn(0f, 1f),
        animationSpec = theme.identity.motion.spec(),
        label = "aliLinearProgress",
    )
    val transition = rememberInfiniteTransition(label = "aliLinearIndeterminate")
    val sweep by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            tween(theme.identity.motion.durationMs * 4, easing = LinearEasing),
        ),
        label = "aliLinearSweep",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(shape)
            .background(scheme.surfaceVariant)
            .then(if (border != null) Modifier.border(border, shape) else Modifier),
    ) {
        if (progress != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animated)
                    .fillMaxHeight()
                    .clip(shape)
                    .background(scheme.primary),
            )
        } else {
            // قطعة بطول ثلث المسار تنساب من البداية للنهاية
            val start = (sweep - 0.34f).coerceIn(0f, 1f)
            val end = sweep.coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .padding(start = 0.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(end)
                        .fillMaxHeight()
                        .padding(start = 0.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(
                                if (end > 0f) ((end - start) / end).coerceIn(0f, 1f) else 0f
                            )
                            .fillMaxHeight()
                            .align(Alignment.CenterEnd)
                            .clip(shape)
                            .background(scheme.primary),
                    )
                }
            }
        }
    }
}

/**
 * مؤشر تقدم دائري بشخصية الثيم: طرف قوس حاد للعائلات الحادة
 * ومستدير لغيرها، لون من مخطط الثيم، وسرعة دوران من إيقاع
 * حركة العائلة (سايبربانك أسرع، طبيعة/زجاجي أهدأ).
 */
@Composable
fun AliCircularProgress(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    strokeWidth: Dp = 4.dp,
) {
    val theme = LocalAliTheme.current
    val scheme = MaterialTheme.colorScheme
    val spec = aliControlSpec(theme.identity)
    val transition = rememberInfiniteTransition(label = "aliCircularProgress")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            tween(theme.identity.motion.durationMs * 4, easing = LinearEasing),
        ),
        label = "aliCircularRotation",
    )
    Canvas(modifier = modifier.size(size)) {
        val stroke = strokeWidth.toPx()
        val inset = stroke / 2f
        val arcSize = androidx.compose.ui.geometry.Size(
            this.size.width - stroke,
            this.size.height - stroke,
        )
        drawArc(
            color = scheme.surfaceVariant,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = stroke, cap = spec.strokeCap),
        )
        drawArc(
            color = scheme.primary,
            startAngle = rotation - 90f,
            sweepAngle = 270f,
            useCenter = false,
            topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = stroke, cap = spec.strokeCap),
        )
    }
}
