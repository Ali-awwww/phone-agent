package com.ali.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * منتقي الثيمات بصور معاينة — قسم «الثيمات» الجاهز لأي تطبيق من
 * تطبيقات علي يضمّن المكتبة.
 *
 * كل ثيم يظهر كبطاقة هاتف مصغّرة مرسومة بالكامل بـ Compose/Canvas
 * من رموز الثيم نفسه: خلفية هويته المرسومة (شبكة نيون، فقاعات
 * زجاجية، نمط عربي…) وألوان سطحه وتمييزه وشكل أزراره وشريطه
 * السفلي وأسلوب أيقوناته — بلا أي صور أو أصول خارجية، ودون تطبيق
 * الثيم على الشاشة كلها. هكذا يرى المستخدم الستايل قبل أن يختاره.
 *
 * القياسات من نظام المكتبة الثابت (مسافات 4dp، فجوات موحّدة)،
 * والبطاقة كلها هدف لمس أكبر بكثير من 48dp، وحالة الاختيار واضحة:
 * إطار بلون تمييز الثيم الحالي وعلامة صح.
 */

/** شكل زر/شريط مصغّر حسب شخصية هوية العائلة. */
private fun previewButtonShape(theme: AliThemeData, height: Dp): Shape =
    when (theme.identity.buttonShape) {
        AliButtonShape.PILL -> RoundedCornerShape(percent = 50)
        AliButtonShape.SHARP -> RoundedCornerShape(2.dp)
        AliButtonShape.SOFT -> RoundedCornerShape(height / 3)
        AliButtonShape.STANDARD ->
            RoundedCornerShape(AliRadii.medium * theme.cornerScale * 0.6f)
    }

/** خط نص وهمي مستدير داخل الهاتف المصغّر. */
@Composable
private fun FakeLine(
    color: Color,
    widthFraction: Float,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth(widthFraction)
            .height(height)
            .clip(RoundedCornerShape(percent = 50))
            .background(color),
    )
}

/**
 * بطاقة معاينة ثيم واحد: هاتف مصغّر بهوية الثيم + اسمه وفاتح/داكن.
 *
 * [badgeText] سطر حالة اختياري تحت الاسم (مثل «المثبّت حاليًا»
 * أو «قيد المعاينة»)؛ إن غاب يظهر «فاتح»/«داكن» فقط.
 */
@Composable
fun AliThemePreviewCard(
    theme: AliThemeData,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val c = theme.colors
    val lightDarkAr = if (theme.dark) "داكن" else "فاتح"
    val frameShape = RoundedCornerShape(AliRadii.xlarge)

    Column(
        modifier = modifier
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = "ثيم ${theme.nameAr} — ${theme.familyAr} — $lightDarkAr"
            },
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.62f)
                .clip(frameShape)
                .border(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) scheme.primary else scheme.outline.copy(alpha = 0.7f),
                    shape = frameShape,
                ),
        ) {
            // أنماط الخلفية تُصغَّر بنسبة عرض البطاقة إلى عرض هاتف كامل
            val patternScale = (maxWidth.value / 360f).coerceIn(0.3f, 1f)
            // خلفية هوية هذا الثيم نفسه، لا الثيم المطبّق حاليًا.
            // Material You يعرض ألوانه الاحتياطية هنا؛ ألوان خلفية
            // الجهاز الحقيقية تظهر عند معاينته على الشاشة كاملة.
            AliThemeBackground(
                theme = theme,
                scheme = theme.toColorScheme(),
                modifier = Modifier.fillMaxSize(),
                patternScale = patternScale,
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = AliSpacing.sm, vertical = AliSpacing.sm),
            ) {
                // شريط حالة وهمي: نقطة كاميرا وخطوط صغيرة
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FakeLine(c.onBackground.copy(alpha = 0.55f), 0.22f, 4.dp)
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(c.onBackground.copy(alpha = 0.55f)),
                    )
                }
                Spacer(Modifier.height(AliSpacing.md))

                // عنوان وهمي + خط تمييز العائلة إن وجد
                FakeLine(c.onBackground.copy(alpha = 0.9f), 0.58f, 9.dp)
                if (theme.identity.topBar == AliTopBarStyle.ACCENT_RULE) {
                    Spacer(Modifier.height(AliSpacing.xs))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.3f)
                            .height(3.dp)
                            .clip(RoundedCornerShape(percent = 50))
                            .background(
                                if (theme.identity.background ==
                                    AliBackgroundStyle.ARABIC_GIRIH
                                ) c.secondary else c.primary
                            ),
                    )
                }
                Spacer(Modifier.height(AliSpacing.xs))
                FakeLine(c.onBackground.copy(alpha = 0.45f), 0.8f, 5.dp)
                Spacer(Modifier.height(AliSpacing.md))

                // بطاقة سطح بلون وشفافية وحدود وزوايا هذا الثيم
                val cardShape = RoundedCornerShape(AliRadii.large * theme.cornerScale * 0.7f)
                val cardBorder = when {
                    theme.identity.background == AliBackgroundStyle.CYBER_GRID ->
                        c.primary.copy(alpha = 0.8f)
                    theme.identity.background == AliBackgroundStyle.ARABIC_GIRIH ->
                        c.secondary.copy(alpha = 0.65f)
                    theme.cardBorderAlpha > 0f ->
                        c.outline.copy(alpha = theme.cardBorderAlpha)
                    else -> null
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (theme.cardElevationDp > 0f) {
                                Modifier.shadow(theme.cardElevationDp.dp, cardShape)
                            } else {
                                Modifier
                            }
                        )
                        .clip(cardShape)
                        .background(c.surface.copy(alpha = theme.surfaceAlpha))
                        .then(
                            if (cardBorder != null) {
                                Modifier.border(1.dp, cardBorder, cardShape)
                            } else {
                                Modifier
                            }
                        )
                        .padding(AliSpacing.sm),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(c.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                aliIconVector(AliIconName.STAR, theme.identity.iconStyle),
                                contentDescription = null,
                                tint = c.onPrimary,
                                modifier = Modifier.size(11.dp),
                            )
                        }
                        Spacer(Modifier.size(AliSpacing.sm))
                        Column(modifier = Modifier.weight(1f)) {
                            FakeLine(c.onSurface.copy(alpha = 0.85f), 0.75f, 6.dp)
                            Spacer(Modifier.height(AliSpacing.xs))
                            FakeLine(c.onSurfaceVariant.copy(alpha = 0.6f), 0.95f, 4.dp)
                        }
                    }
                    Spacer(Modifier.height(AliSpacing.sm))
                    FakeLine(c.onSurfaceVariant.copy(alpha = 0.45f), 0.9f, 4.dp)
                    Spacer(Modifier.height(AliSpacing.xs))
                    FakeLine(c.secondary.copy(alpha = 0.85f), 0.45f, 4.dp)
                }
                Spacer(Modifier.height(AliSpacing.sm))

                // صف قائمة وهمي بسطح variant
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(c.surfaceVariant.copy(alpha = theme.surfaceAlpha))
                        .padding(AliSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(c.secondary.copy(alpha = 0.85f)),
                    )
                    Spacer(Modifier.size(AliSpacing.sm))
                    Column(modifier = Modifier.weight(1f)) {
                        FakeLine(c.onSurfaceVariant.copy(alpha = 0.8f), 0.7f, 5.dp)
                        Spacer(Modifier.height(AliSpacing.xs))
                        FakeLine(c.onSurfaceVariant.copy(alpha = 0.5f), 0.9f, 4.dp)
                    }
                }

                Spacer(Modifier.weight(1f))

                // زر أساسي بشكل شخصية العائلة ولون تمييزها
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .clip(previewButtonShape(theme, 22.dp))
                        .background(c.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.4f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(percent = 50))
                            .background(c.onPrimary.copy(alpha = 0.9f)),
                    )
                }
                Spacer(Modifier.height(AliSpacing.sm))

                // شريط سفلي بمعالجة العائلة وأيقونات بأسلوبها
                val barShape = when (theme.identity.bottomBar) {
                    AliBottomBarStyle.FLOATING_PILL -> RoundedCornerShape(percent = 50)
                    AliBottomBarStyle.NEUMORPHIC -> RoundedCornerShape(AliRadii.large)
                    else -> RoundedCornerShape(AliRadii.small * theme.cornerScale)
                }
                val barAlpha = if (theme.identity.bottomBar == AliBottomBarStyle.TRANSLUCENT) {
                    theme.surfaceAlpha
                } else {
                    1f
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (theme.identity.bottomBar == AliBottomBarStyle.FLOATING_PILL ||
                                theme.identity.bottomBar == AliBottomBarStyle.NEUMORPHIC
                            ) {
                                Modifier.shadow(4.dp, barShape)
                            } else {
                                Modifier
                            }
                        )
                        .clip(barShape)
                        .background(c.surface.copy(alpha = barAlpha))
                        .padding(vertical = AliSpacing.xs),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(
                        AliIconName.HOME, AliIconName.LIST,
                        AliIconName.STAR, AliIconName.SETTINGS,
                    ).forEachIndexed { index, icon ->
                        Icon(
                            aliIconVector(icon, theme.identity.iconStyle),
                            contentDescription = null,
                            tint = if (index == 0) c.primary else c.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }

            // علامة اختيار واضحة فوق زاوية الهاتف المصغّر
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(AliSpacing.sm)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(scheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        aliIconVector(AliIconName.CHECK, AliIconStyle.FILLED),
                        contentDescription = "مختار",
                        tint = scheme.onPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(AliSpacing.sm))
        Text(
            text = theme.nameAr,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = scheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = badgeText ?: lightDarkAr,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) scheme.primary else scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * منتقي الثيمات الكامل بصور المعاينة، مجمّعًا بالعائلات.
 *
 * هذا هو قسم «الثيمات» الذي يضمّنه أي تطبيق من تطبيقات علي:
 * شبكة بطاقات معاينة (فاتح/داكن لكل عائلة) دون تمرير داخلي،
 * فيعمل داخل أي عمود قابل للتمرير في التطبيق المضيف.
 *
 * [columns] عدد الأعمدة؛ إن غاب يُحسب من العرض (2 للهاتف،
 * 3 للشاشات ≥600dp، 4 للشاشات ≥840dp). مرّر 3 لقسم مدمج
 * كما في تبويب «تطبيقاتي» بالمتحكّم.
 * [badgeFor] سطر حالة اختياري لكل ثيم (مثبّت/قيد المعاينة…).
 */
@Composable
fun AliThemePicker(
    selectedThemeId: String?,
    onThemeSelected: (AliThemeData) -> Unit,
    modifier: Modifier = Modifier,
    themes: List<AliThemeData> = AliThemes.all,
    columns: Int? = null,
    showFamilyDescriptions: Boolean = false,
    badgeFor: ((AliThemeData) -> String?)? = null,
) {
    val families = remember(themes) { themes.groupBy { it.familyAr } }
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val cols = (columns ?: when {
            maxWidth >= 840.dp -> 4
            maxWidth >= 600.dp -> 3
            else -> 2
        }).coerceAtLeast(1)
        Column(verticalArrangement = Arrangement.spacedBy(AliSpacing.lg)) {
            families.forEach { (family, familyThemes) ->
                Column(verticalArrangement = Arrangement.spacedBy(AliSpacing.md)) {
                    Column {
                        Text(
                            text = family,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (showFamilyDescriptions) {
                            Text(
                                text = familyThemes.first().identity.descriptionAr,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    familyThemes.chunked(cols).forEach { rowThemes ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(AliSpacing.md),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            rowThemes.forEach { theme ->
                                AliThemePreviewCard(
                                    theme = theme,
                                    selected = theme.id == selectedThemeId,
                                    onClick = { onThemeSelected(theme) },
                                    modifier = Modifier.weight(1f),
                                    badgeText = badgeFor?.invoke(theme),
                                )
                            }
                            // خلايا فارغة حتى تبقى البطاقات بنفس العرض
                            repeat(cols - rowThemes.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * منتقي الثيمات مربوطًا بمتحكم الثيم مباشرة — قسم «الثيمات»
 * الجاهز داخل التطبيق: لمس بطاقة يبدأ معاينة الثيم على الشاشة
 * كاملة، و«تثبيت»/«إلغاء» يبقيان بيد التطبيق المضيف عبر
 * [AliThemeController.confirmPreview] و[AliThemeController.cancelPreview]
 * كما كانا قبل صور المعاينة تمامًا.
 */
@Composable
fun AliThemePicker(
    controller: AliThemeController,
    modifier: Modifier = Modifier,
    columns: Int? = null,
    showFamilyDescriptions: Boolean = false,
) {
    AliThemePicker(
        selectedThemeId = controller.effectiveTheme.id,
        onThemeSelected = { controller.startPreview(it) },
        modifier = modifier,
        columns = columns,
        showFamilyDescriptions = showFamilyDescriptions,
        badgeFor = { theme ->
            when {
                theme.id == controller.previewTheme?.id -> "قيد المعاينة الآن"
                theme.id == controller.currentTheme.id -> "المثبّت حاليًا"
                theme.dynamicColor -> "ألوان من خلفية هاتفك"
                else -> if (theme.dark) "داكن" else "فاتح"
            }
        },
    )
}
