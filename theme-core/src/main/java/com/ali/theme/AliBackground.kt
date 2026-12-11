package com.ali.theme

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * خلفية الشاشة الكاملة بهوية العائلة — الشريحة الثالثة.
 * كل عائلة ترسم معالجتها الخاصة بـ Canvas (لا صور خارجية ولا شبكة):
 * فقاعات زجاجية، شبكة نيون، تلال طبيعة، نمط عربي هندسي، وغيرها.
 * شفافية الزخارف منخفضة عمدًا حتى يبقى تباين النص فوقها WCAG AA
 * (تحقق حسابي بأسوأ تركيب ممكن عند التوليد).
 */
@Composable
fun AliThemeBackground(
    theme: AliThemeData,
    scheme: ColorScheme,
    modifier: Modifier = Modifier,
    /**
     * مقياس أنماط الخلفية (شبكة/نقاط/نمط هندسي): 1 للشاشة الكاملة،
     * وأقل من 1 عند رسم نفس الهوية داخل بطاقة معاينة مصغّرة حتى
     * تبقى الزخرفة مقروءة ولا تختفي أو تطغى.
     */
    patternScale: Float = 1f,
) {
    val gradient = if (theme.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        listOf(scheme.surfaceVariant, scheme.background, scheme.background)
    } else {
        theme.backgroundGradient
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(gradient)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            when (theme.identity.background) {
                AliBackgroundStyle.DYNAMIC_MESH -> drawDynamicMesh(theme, scheme)
                AliBackgroundStyle.GLASS_BLOBS -> drawGlassBlobs(theme, patternScale)
                AliBackgroundStyle.AMOLED_GLOW -> drawAmoledGlow(theme, patternScale)
                AliBackgroundStyle.NEUMORPHIC -> drawNeumorphic(theme, patternScale)
                AliBackgroundStyle.CYBER_GRID -> drawCyberGrid(theme, patternScale)
                AliBackgroundStyle.NATURE_HILLS -> drawNatureHills(theme, patternScale)
                AliBackgroundStyle.CLASSIC_PAPER -> drawClassicPaper(theme, patternScale)
                AliBackgroundStyle.ARABIC_GIRIH -> drawArabicGirih(theme, patternScale)
                AliBackgroundStyle.IOS_GROUPED -> drawIosGrouped(theme, patternScale)
                AliBackgroundStyle.FLUENT_ACRYLIC -> drawFluentAcrylic(theme, patternScale)
                AliBackgroundStyle.ONEUI_PASTEL -> drawOneUiPastel(theme, patternScale)
                AliBackgroundStyle.HYPEROS_AIRY -> drawHyperOsAiry(theme, patternScale)
                AliBackgroundStyle.HARMONY_CALM -> drawHarmonyCalm(theme, patternScale)
            }
        }
    }
}

/** فقاعة لونية ناعمة بتدرّج شعاعي يذوب في الخلفية. */
private fun DrawScope.blob(center: Offset, radius: Float, color: Color, alpha: Float) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = alpha), color.copy(alpha = 0f)),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}

private fun DrawScope.drawDynamicMesh(theme: AliThemeData, scheme: ColorScheme) {
    val w = size.width
    val h = size.height
    val r = min(w, h) * 0.75f
    val a = if (theme.dark) 0.22f else 0.18f
    blob(Offset(w * 0.12f, h * 0.06f), r, scheme.primary, a)
    blob(Offset(w * 0.92f, h * 0.30f), r * 0.85f, scheme.secondary, a * 0.85f)
    blob(Offset(w * 0.25f, h * 0.92f), r * 0.9f, scheme.surfaceVariant, a)
}

private fun DrawScope.drawGlassBlobs(theme: AliThemeData, patternScale: Float = 1f) {
    val w = size.width
    val h = size.height
    val r = min(w, h) * 0.62f
    // فقاعات مشبعة: في الداكن درجات عميقة حتى لا تُفتّح الخلفية
    // تحت النص الأبيض وتكسر التباين (تحقق حسابي بأسوأ تركيب)
    val blobA = if (theme.dark) Color(0xFF5B3DF0) else theme.colors.primary
    val blobB = if (theme.dark) Color(0xFF0E7C86) else theme.colors.secondary
    val blobAlpha = if (theme.dark) 0.38f else 0.25f
    blob(Offset(w * 0.08f, h * 0.10f), r, blobA, blobAlpha)
    blob(Offset(w * 0.95f, h * 0.22f), r * 0.8f, blobB, blobAlpha)
    blob(Offset(w * 0.85f, h * 0.85f), r * 0.95f, theme.backgroundGradient.first(), 0.35f)
    blob(Offset(w * 0.05f, h * 0.78f), r * 0.7f, theme.backgroundGradient.last(), 0.35f)
    // حلقات زجاجية رفيعة فوق الفقاعات
    val ring = if (theme.dark) Color.White else theme.colors.onBackground
    drawCircle(
        color = ring.copy(alpha = 0.14f),
        radius = r * 0.34f,
        center = Offset(w * 0.88f, h * 0.62f),
        style = Stroke(width = 1.5f),
    )
    drawCircle(
        color = ring.copy(alpha = 0.10f),
        radius = r * 0.22f,
        center = Offset(w * 0.14f, h * 0.48f),
        style = Stroke(width = 1.5f),
    )
}

private fun DrawScope.drawAmoledGlow(theme: AliThemeData, patternScale: Float = 1f) {
    val w = size.width
    val h = size.height
    val r = min(w, h) * 0.9f
    blob(Offset(w * 0.5f, -h * 0.08f), r, theme.colors.primary, 0.14f)
    blob(Offset(w * 0.95f, h * 1.02f), r * 0.8f, theme.colors.secondary, 0.10f)
    // نجوم خافتة جدًا — نقاط صغيرة لا تمس قراءة النص
    val star = Color.White.copy(alpha = 0.35f)
    val positions = listOf(
        0.12f to 0.14f, 0.78f to 0.09f, 0.34f to 0.26f, 0.9f to 0.34f,
        0.08f to 0.52f, 0.62f to 0.58f, 0.22f to 0.74f, 0.84f to 0.8f,
        0.45f to 0.88f, 0.68f to 0.2f,
    )
    positions.forEach { (x, y) ->
        drawCircle(color = star, radius = 2f, center = Offset(w * x, h * y))
    }
}

private fun DrawScope.drawNeumorphic(theme: AliThemeData, patternScale: Float = 1f) {
    val w = size.width
    val h = size.height
    val r = min(w, h) * 0.55f
    val shadow = if (theme.dark) Color.Black else theme.colors.outline
    val light = if (theme.dark) theme.colors.surfaceVariant else Color.White
    // دوائر بارزة: ظل مزاح وإضاءة مقابلة، بلون قريب من الخلفية
    listOf(
        Offset(w * 0.85f, h * 0.12f) to r,
        Offset(w * 0.05f, h * 0.88f) to r * 0.8f,
    ).forEach { (center, radius) ->
        drawCircle(
            color = shadow.copy(alpha = 0.20f),
            radius = radius,
            center = center + Offset(radius * 0.05f, radius * 0.05f),
        )
        drawCircle(
            color = light.copy(alpha = 0.35f),
            radius = radius,
            center = center - Offset(radius * 0.05f, radius * 0.05f),
        )
        drawCircle(color = theme.colors.background, radius = radius, center = center)
    }
}

private fun DrawScope.drawCyberGrid(theme: AliThemeData, patternScale: Float = 1f) {
    val w = size.width
    val h = size.height
    val step = 48f * density * patternScale
    val gridAlpha = if (theme.dark) 0.10f else 0.08f
    var x = step
    while (x < w) {
        drawLine(
            color = theme.colors.primary.copy(alpha = gridAlpha),
            start = Offset(x, 0f),
            end = Offset(x, h),
            strokeWidth = 1f,
        )
        x += step
    }
    var y = step
    while (y < h) {
        drawLine(
            color = theme.colors.primary.copy(alpha = gridAlpha),
            start = Offset(0f, y),
            end = Offset(w, y),
            strokeWidth = 1f,
        )
        y += step
    }
    // خطوط مسح أفقية خفيفة وتوهّج أفق سفلي
    var scan = 0f
    while (scan < h) {
        drawLine(
            color = theme.colors.secondary.copy(alpha = 0.04f),
            start = Offset(0f, scan),
            end = Offset(w, scan),
            strokeWidth = 2f,
        )
        scan += 6f * density * patternScale
    }
    blob(Offset(w * 0.5f, h * 1.05f), min(w, h) * 0.8f, theme.colors.secondary, 0.12f)
    blob(Offset(w * 0.5f, -h * 0.05f), min(w, h) * 0.7f, theme.colors.primary, 0.10f)
}

private fun DrawScope.drawNatureHills(theme: AliThemeData, patternScale: Float = 1f) {
    val w = size.width
    val h = size.height
    // شمس/قمر ناعم أعلى الشاشة
    blob(
        Offset(w * 0.82f, h * 0.10f),
        min(w, h) * 0.42f,
        theme.colors.secondary,
        0.18f,
    )
    // تلال متطبقة أسفل الشاشة
    val layers = listOf(0.10f, 0.14f, 0.18f)
    layers.forEachIndexed { index, alpha ->
        val baseY = h * (0.86f + index * 0.045f)
        val amp = h * (0.05f - index * 0.01f)
        val path = Path().apply {
            moveTo(0f, baseY)
            cubicTo(w * 0.25f, baseY - amp, w * 0.4f, baseY + amp, w * 0.62f, baseY - amp * 0.4f)
            cubicTo(w * 0.8f, baseY - amp, w * 0.92f, baseY + amp * 0.5f, w, baseY - amp * 0.2f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(path, color = theme.colors.primary.copy(alpha = alpha))
    }
    // أوراق خفيفة مائلة في الزاوية العلوية
    val leaf = theme.colors.primary.copy(alpha = 0.08f)
    listOf(
        Triple(0.10f, 0.08f, -30f),
        Triple(0.20f, 0.05f, 20f),
        Triple(0.06f, 0.18f, -60f),
    ).forEach { (x, y, angle) ->
        rotate(degrees = angle, pivot = Offset(w * x, h * y)) {
            drawOval(
                color = leaf,
                topLeft = Offset(w * x - 14f * density * patternScale, h * y - 32f * density * patternScale),
                size = Size(28f * density * patternScale, 64f * density * patternScale),
            )
        }
    }
}

private fun DrawScope.drawClassicPaper(theme: AliThemeData, patternScale: Float = 1f) {
    val step = 24f * density * patternScale
    val dot = theme.colors.outline.copy(alpha = 0.16f)
    var y = step
    while (y < size.height) {
        var x = step
        while (x < size.width) {
            drawCircle(color = dot, radius = 1.5f * density * patternScale, center = Offset(x, y))
            x += step
        }
        y += step
    }
}

/** نجمة ثمانية (خاتم سليمان) كمسار مغلق حول مركز. */
private fun eightPointStar(center: Offset, outer: Float, inner: Float): Path {
    val path = Path()
    for (i in 0 until 16) {
        val radius = if (i % 2 == 0) outer else inner
        val angle = (PI / 8 * i - PI / 2).toFloat()
        val point = Offset(
            center.x + radius * cos(angle),
            center.y + radius * sin(angle),
        )
        if (i == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
    }
    path.close()
    return path
}

private fun DrawScope.drawArabicGirih(theme: AliThemeData, patternScale: Float = 1f) {
    val gold = theme.colors.secondary
    val emerald = theme.colors.primary
    val cell = 96f * density * patternScale
    var row = 0
    var y = cell / 2
    while (y < size.height + cell) {
        var x = if (row % 2 == 0) cell / 2 else cell
        while (x < size.width + cell) {
            drawPath(
                eightPointStar(Offset(x, y), cell * 0.30f, cell * 0.14f),
                color = gold.copy(alpha = 0.07f),
                style = Stroke(width = 1.2f * density * patternScale),
            )
            drawCircle(
                color = emerald.copy(alpha = 0.06f),
                radius = 3f * density * patternScale,
                center = Offset(x, y),
            )
            x += cell
        }
        y += cell * 0.75f
        row++
    }
    // ميدالية كبيرة خافتة في الزاوية العلوية
    val medallion = Offset(size.width * 0.92f, size.height * 0.06f)
    drawPath(
        eightPointStar(medallion, 72f * density * patternScale, 34f * density * patternScale),
        color = gold.copy(alpha = 0.10f),
        style = Stroke(width = 1.5f * density * patternScale),
    )
    drawCircle(
        color = gold.copy(alpha = 0.10f),
        radius = 52f * density * patternScale,
        center = medallion,
        style = Stroke(width = 1.2f * density * patternScale),
    )
}

/**
 * مظهر نظام نظيف مجمّع (آيفون): تدرّج هادئ مع لمحة زرقاء خفيفة جدًا
 * في الأعلى وخطوط فاصلة شعرية متباعدة — بلا أي أصول أو شعارات منسوخة.
 * الشفافية منخفضة عمدًا ليبقى تباين النص فوقها WCAG AA.
 */
private fun DrawScope.drawIosGrouped(theme: AliThemeData, patternScale: Float = 1f) {
    val w = size.width
    val h = size.height
    // لمحة لونية ناعمة أعلى الشاشة تحت العنوان الكبير
    blob(Offset(w * 0.5f, -h * 0.06f), min(w, h) * 0.85f, theme.colors.primary, 0.06f)
    blob(Offset(w * 0.95f, h * 1.02f), min(w, h) * 0.6f, theme.colors.secondary, 0.04f)
    // خطوط فاصلة شعرية بأسلوب القوائم المجمّعة
    val hairline = theme.colors.outline.copy(alpha = if (theme.dark) 0.35f else 0.45f)
    val step = 72f * density * patternScale
    var y = step
    while (y < h) {
        drawLine(
            color = hairline,
            start = Offset(16f * density * patternScale, y),
            end = Offset(w - 16f * density * patternScale, y),
            strokeWidth = 1f,
        )
        y += step
    }
}

/** أكريليك (Fluent): فقاعات لونية ضبابية تحت أسطح شفافة ولمعة ضوئية مائلة. */
private fun DrawScope.drawFluentAcrylic(theme: AliThemeData, patternScale: Float = 1f) {
    val w = size.width
    val h = size.height
    val r = min(w, h) * 0.7f
    val a = if (theme.dark) 0.20f else 0.14f
    blob(Offset(w * 0.1f, h * 0.08f), r, theme.colors.primary, a)
    blob(Offset(w * 0.95f, h * 0.45f), r * 0.8f, theme.colors.secondary, a * 0.8f)
    blob(Offset(w * 0.3f, h * 0.95f), r * 0.85f, theme.colors.surfaceVariant, a)
    // لمعة أكريليك مائلة خفيفة جدًا
    val streak = if (theme.dark) Color.White else theme.colors.primary
    drawLine(
        color = streak.copy(alpha = 0.05f),
        start = Offset(-w * 0.2f, h * 0.35f),
        end = Offset(w * 1.2f, h * 0.05f),
        strokeWidth = 56f * density * patternScale,
    )
}

/** باستيل (One UI): دوائر ناعمة كبيرة أسفل الشاشة وألوان هادئة. */
private fun DrawScope.drawOneUiPastel(theme: AliThemeData, patternScale: Float = 1f) {
    val w = size.width
    val h = size.height
    val r = min(w, h) * 0.62f
    val a = if (theme.dark) 0.18f else 0.12f
    blob(Offset(w * 0.9f, h * 0.06f), r, theme.colors.secondary, a)
    blob(Offset(w * 0.05f, h * 0.3f), r * 0.8f, theme.colors.primary, a * 0.85f)
    // دوائر كبيرة مستديرة قرب الأسفل بأسلوب البطاقات الودودة
    drawCircle(
        color = theme.colors.primary.copy(alpha = if (theme.dark) 0.10f else 0.07f),
        radius = r * 0.55f,
        center = Offset(w * 0.85f, h * 0.98f),
    )
    drawCircle(
        color = theme.colors.secondary.copy(alpha = if (theme.dark) 0.10f else 0.07f),
        radius = r * 0.4f,
        center = Offset(w * 0.08f, h * 0.92f),
    )
}

/** هوائي (HyperOS): تدرّج دافئ خفيف وأقواس رفيعة متحدة المركز. */
private fun DrawScope.drawHyperOsAiry(theme: AliThemeData, patternScale: Float = 1f) {
    val w = size.width
    val h = size.height
    val r = min(w, h) * 0.75f
    val a = if (theme.dark) 0.16f else 0.10f
    blob(Offset(w * 0.85f, h * 0.05f), r, theme.colors.primary, a)
    blob(Offset(w * 0.1f, h * 0.9f), r * 0.8f, theme.colors.secondary, a * 0.7f)
    val arc = theme.colors.primary.copy(alpha = if (theme.dark) 0.14f else 0.10f)
    listOf(0.32f, 0.46f, 0.60f).forEach { f ->
        drawCircle(
            color = arc,
            radius = min(w, h) * f,
            center = Offset(w * 1.02f, h * 0.02f),
            style = Stroke(width = 1.2f * density * patternScale),
        )
    }
}

/** هادئ (HarmonyOS): موجات واسعة متطبقة بأزرق ورمادي ناعمين أسفل الشاشة. */
private fun DrawScope.drawHarmonyCalm(theme: AliThemeData, patternScale: Float = 1f) {
    val w = size.width
    val h = size.height
    blob(Offset(w * 0.15f, h * 0.04f), min(w, h) * 0.65f, theme.colors.primary,
        if (theme.dark) 0.14f else 0.08f)
    listOf(0.06f, 0.09f, 0.12f).forEachIndexed { index, alpha ->
        val baseY = h * (0.88f + index * 0.04f)
        val amp = h * 0.025f
        val path = Path().apply {
            moveTo(0f, baseY)
            cubicTo(w * 0.3f, baseY - amp, w * 0.55f, baseY + amp, w * 0.8f, baseY - amp * 0.5f)
            cubicTo(w * 0.92f, baseY - amp, w * 0.97f, baseY + amp * 0.4f, w, baseY)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(path, color = theme.colors.primary.copy(alpha = alpha))
    }
}
