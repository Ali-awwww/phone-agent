package com.ali.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * شاشة بداية داخل التطبيق تعكس هوية الثيم المثبّت:
 * خلفيته المرسومة وعلامة شعار واسم التطبيق، تظهر لحظة ثم تنساب.
 * (خلفية الإقلاع الثابتة من النظام لا تتغير بالثيم؛ هذه هي النسخة الممكنة.)
 * اللمس يتخطاها فورًا.
 */
@Composable
fun AliSplash(
    appName: String,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    durationMs: Long = 1100,
) {
    val theme = LocalAliTheme.current
    val scheme = MaterialTheme.colorScheme
    val motion = theme.identity.motion
    val progress = remember { Animatable(0f) }

    LaunchedEffect(theme.id) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = motion.durationMs * 2,
                easing = motion.easingFunction(),
            ),
        )
        delay(durationMs)
        onFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable { onFinished() },
        contentAlignment = Alignment.Center,
    ) {
        AliThemeBackground(theme = theme, scheme = scheme)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                alpha = progress.value
                val scale = 0.85f + 0.15f * progress.value
                scaleX = scale
                scaleY = scale
            },
        ) {
            // علامة الشعار: نجمة ثمانية بلوني الثيم داخل حلقة
            Canvas(modifier = Modifier.size(96.dp)) {
                val center = Offset(size.width / 2, size.height / 2)
                val outer = size.minDimension / 2
                drawCircle(
                    color = scheme.primary.copy(alpha = 0.55f),
                    radius = outer * 0.92f,
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )
                val star = Path()
                for (i in 0 until 16) {
                    val radius = if (i % 2 == 0) outer * 0.78f else outer * 0.36f
                    val angle = (PI / 8 * i - PI / 2).toFloat()
                    val point = Offset(
                        center.x + radius * cos(angle),
                        center.y + radius * sin(angle),
                    )
                    if (i == 0) star.moveTo(point.x, point.y) else star.lineTo(point.x, point.y)
                }
                star.close()
                drawPath(star, color = scheme.primary)
                drawCircle(color = scheme.secondary, radius = outer * 0.16f, center = center)
            }
            Spacer(Modifier.height(AliSpacing.lg))
            Text(
                text = appName,
                style = MaterialTheme.typography.headlineMedium,
                color = scheme.onBackground,
            )
            Spacer(Modifier.height(AliSpacing.sm))
            Text(
                text = theme.nameAr,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}
