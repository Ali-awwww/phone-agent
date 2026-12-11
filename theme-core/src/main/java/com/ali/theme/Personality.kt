package com.ali.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * رموز شخصية الثيم للمكونات الجاهزة في التطبيقات المضيفة.
 *
 * الدرس المستفاد (2026-12-10، فيديو علي في مشغل الوسائط):
 * اشتقاق مخطط الألوان وحده = تغيير لون فقط. بطاقات وأزرار
 * التطبيق المضيف المكتوبة بمكونات Material القياسية وأشكال
 * صلبة (RoundedCornerShape(14.dp)) لا ترى شخصية الثيم أبدًا،
 * فيبدو الثيم «ألوانًا فقط» رغم أن بطاقة المعاينة تعد بزوايا
 * حادة وحدود نيون وشريط بشخصية العائلة.
 *
 * الحل: كل شكل/حد في التطبيق المضيف يمر من هنا —
 * [aliPersonalityShape] بدل RoundedCornerShape الصلب،
 * و[aliButtonShape]/[aliChipShape] لأزرار وشرائح Material،
 * و[aliCardBorderStroke] لحدود البطاقات والأسطح،
 * و[AliBottomBar] بدل NavigationBar القياسي.
 * عندها يطابق التطبيق وعد بطاقة المعاينة فعلًا.
 */

/**
 * نصف قطر زاوية بشخصية الثيم الحالي انطلاقًا من قياس التطبيق
 * الأصلي [base]: يُضرب بمضاعف زوايا الثيم (سايبربانك 0.4،
 * آيفون 1.25، One UI ‏1.75…)، وعائلات الزوايا الحادة
 * (سايبربانك) تُسقَّف عند 3dp فتبدو حادة فعلًا لا «أقل استدارة».
 */
@Composable
fun aliScaledRadius(base: Dp): Dp {
    val theme = LocalAliTheme.current
    val scaled = base * theme.cornerScale
    return if (theme.identity.buttonShape == AliButtonShape.SHARP) {
        minOf(scaled, 3.dp)
    } else {
        scaled
    }
}

/** شكل بشخصية الثيم بدل RoundedCornerShape(N.dp) الصلب. */
@Composable
fun aliPersonalityShape(base: Dp): Shape = RoundedCornerShape(aliScaledRadius(base))

/** شكل علوي فقط (أوراق سفلية/حوارات) بشخصية الثيم. */
@Composable
fun aliPersonalityTopShape(base: Dp): Shape {
    val r = aliScaledRadius(base)
    return RoundedCornerShape(topStart = r, topEnd = r)
}

/** شكل الشرائح: نفس شخصية شكل الأزرار للعائلة. */
@Composable
fun aliChipShape(): Shape = aliButtonShape()

/**
 * حد بطاقة/سطح بشخصية الثيم: حد التمييز للعائلة إن وُجد
 * (نيون سايبربانك، ذهبي عربي، زجاجي)، وإلا حد خطي خفيف
 * بنسبة شفافية حدود بطاقات الثيم، وإلا لا حد.
 * يُمرَّر لمعامل border في Card/Surface/OutlinedCard.
 */
@Composable
fun aliCardBorderStroke(): BorderStroke? {
    val theme = LocalAliTheme.current
    return aliAccentBorder() ?: if (theme.cardBorderAlpha > 0f) {
        BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = theme.cardBorderAlpha),
        )
    } else {
        null
    }
}

/**
 * حد شخصية يُرسم فوق أي مكوّن لا يقبل معامل border
 * (مثل ElevatedCard) بنفس شكل المكوّن [shape].
 */
@Composable
fun Modifier.aliPersonalityBorder(shape: Shape): Modifier {
    val stroke = aliCardBorderStroke() ?: return this
    return this.border(stroke, shape)
}
