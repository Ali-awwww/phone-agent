// السهم المرئي للتنفيذ — هندسة الموضع النقية — v1.0.29 (arrow).
//
// يضع السهم بحيث يلامس طرفه حافة الهدف العلوية من فوق (فيشير
// إليه دون أن يغطّيه)، وإن كان الهدف قريباً من أعلى الشاشة
// ينقلب السهم تحته ويشير إلى الأعلى. خالٍ من أي اعتماد على
// Android حتى يُفحص في الـ harness.
//
// الإحداثيات بالبكسل، والأصل أعلى-يسار الشاشة.
package com.example.overlay

/** موضع نافذة السهم + اتجاهه. pointsDown=true: السهم فوق الهدف ويشير للأسفل. */
data class ArrowPlacement(
    val x: Int,
    val y: Int,
    val pointsDown: Boolean
)

object ExecutionArrowGeometry {

    /**
     * يحسب موضع نافذة السهم من مستطيل الهدف وأبعاد الشاشة.
     *
     * - أفقياً: مركز السهم فوق مركز الهدف، مقيَّداً داخل الشاشة.
     * - عمودياً: فوق الهدف بفجوة gapPx؛ إن لم يتسع (الهدف قرب الأعلى)
     *   يُوضع تحت الهدف ويشير إلى الأعلى.
     */
    fun computePlacement(
        targetLeft: Int,
        targetTop: Int,
        targetRight: Int,
        targetBottom: Int,
        screenW: Int,
        screenH: Int,
        arrowW: Int,
        arrowH: Int,
        gapPx: Int = 8
    ): ArrowPlacement {
        val centerX = (targetLeft + targetRight) / 2
        val x = (centerX - arrowW / 2)
            .coerceIn(0, (screenW - arrowW).coerceAtLeast(0))
        val aboveY = targetTop - arrowH - gapPx
        return if (aboveY >= 0) {
            ArrowPlacement(x = x, y = aboveY, pointsDown = true)
        } else {
            val belowY = (targetBottom + gapPx)
                .coerceIn(0, (screenH - arrowH).coerceAtLeast(0))
            ArrowPlacement(x = x, y = belowY, pointsDown = false)
        }
    }
}
