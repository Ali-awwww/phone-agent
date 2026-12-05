// بوابات أوضاع اللعب الفرعية — v1.0.31 (شريحة الأوضاع، §5.4 / §7.4 / §8).
//
// القاعدة التنفيذية (لا الموجّه وحده) هي التي تفرض «لا يضغط»:
// المدرب لا يصل إلى أي إيماءة في الكود، و«مساعد اللعبة» لا يدخل
// حلقة اللعب أصلاً. وقاعدة التزامن: لا نقرة تنفَّذ من ملاحظة
// أقدم من النقرة نفسها — عدم التطابق يلغي الخطوة بدل النقر.
//
// كل الدوال هنا نقية (بلا Android) لتُفحص في الـ harness —
// بما فيها إعادة التحقق من الهدف (modes R9، شرط المنسّق).
package com.example.game

import com.example.executor.staleLabelMatches
import com.example.service.GameElementBound
import com.example.service.GameScreenObservation
import kotlin.math.abs

/** قرار دخول حلقة اللعب. */
enum class GameplayLoopDecision {
    ENTER,
    DECLINE_FAST_GAME,
    DECLINE_ASSISTANT_NO_LOOP
}

/** مستطيل نقي حول نقطة نقر (بكسل) — يحوّله الإنتاج إلى Rect. */
data class TapPointRect(val left: Int, val top: Int, val right: Int, val bottom: Int)

object PlayModeGates {

    private val GESTURE_ACTIONS = setOf("TAP_TEXT", "TAP_XY", "SWIPE", "SCROLL", "INPUT_TEXT", "BACK")

    /** هل يدخل الوضع الفرعي حلقة اللعب لهذه الحزمة؟ */
    fun decideGameplayLoopEntry(subMode: PlaySubMode, packageName: String?): GameplayLoopDecision {
        return when {
            subMode == PlaySubMode.GAME_ASSISTANT -> GameplayLoopDecision.DECLINE_ASSISTANT_NO_LOOP
            subMode == PlaySubMode.SLOW_PLAYER && GamePace.isKnownFastGame(packageName) ->
                GameplayLoopDecision.DECLINE_FAST_GAME
            else -> GameplayLoopDecision.ENTER
        }
    }

    /**
     * بوابة التنفيذ: هل يُسمح لهذا الوضع الفرعي بتنفيذ هذه الإيماءة؟
     * المدرب لا ينفّذ شيئاً أبداً؛ «مساعد اللعبة» لا ينفّذ داخل
     * الحلقة (عمله عبر مهام مسمّاة خارج المباراة)؛ «لاعب بطيء»
     * ينفّذ الإيماءات فقط (لا WAIT/DONE — ليستا إيماءتين).
     */
    fun shouldExecuteGesture(subMode: PlaySubMode, actionName: String): Boolean {
        return when (subMode) {
            PlaySubMode.COACH -> false
            PlaySubMode.GAME_ASSISTANT -> false
            PlaySubMode.SLOW_PLAYER -> GESTURE_ACTIONS.contains(actionName)
        }
    }

    /** هل يتصرّف توجيه شريط الدردشة المصغّر في هذا الوضع؟ المدرب لا. */
    fun shouldActFromMiniChat(subMode: PlaySubMode): Boolean = subMode != PlaySubMode.COACH

    /**
     * إعادة تحقق نقية من الهدف قبل النقر (G1/G2): يعيد حلّ الهدف
     * ضد الملاحظة الطازجة ويعيد إحداثياتها الحية، أو null فيلغي
     * الخطوة بدل النقر. قاعدة: لا نقرة من ملاحظة أقدم من النقرة.
     *
     * - تسمية معروفة: يجب أن تطابق التسمية الطازجة (حد كلمة كامل،
     *   عبر staleLabelMatches) وأن تكون ضمن 0.08 من النقطة المطلوبة
     *   — تسمية موجودة لكنها انتقلت بعيداً تعني أن الشاشة تغيّرت.
     * - بلا تسمية: يجب أن يوجد عنصر مسمّى ضمن 0.08 من النقطة.
     * - إحداثيات (0,0) تعني «غير معروفة» فيُكتفى بمطابقة التسمية.
     */
    fun revalidateTarget(
        fresh: GameScreenObservation?,
        targetText: String,
        requestedX: Float,
        requestedY: Float
    ): Pair<Float, Float>? {
        if (fresh == null) return null
        val clean = targetText.trim()
        val coordsKnown = !(requestedX == 0f && requestedY == 0f)
        if (clean.isNotEmpty()) {
            val labeled = fresh.elements.filter {
                it.label.isNotBlank() && it.label != "عنصر تفاعلي" &&
                    staleLabelMatches(clean, it.label)
            }
            if (labeled.isEmpty()) return null
            val near = if (coordsKnown) {
                labeled.firstOrNull {
                    abs(it.centerXRatio - requestedX) <= 0.08f &&
                        abs(it.centerYRatio - requestedY) <= 0.08f
                } ?: return null
            } else {
                labeled.first()
            }
            return near.centerXRatio to near.centerYRatio
        }
        if (!coordsKnown) return null
        val near = fresh.elements.firstOrNull {
            it.label.isNotBlank() && it.label != "عنصر تفاعلي" &&
                abs(it.centerXRatio - requestedX) <= 0.08f &&
                abs(it.centerYRatio - requestedY) <= 0.08f
        } ?: return null
        return near.centerXRatio to near.centerYRatio
    }

    /**
     * حلّ خطوة «index:N» ضد ملاحظة طازجة (A1): يعيد العنصر
     * المرقّم نفسه من القائمة المرقّمة التي رآها النموذج، أو null.
     * نص غير «index:» يعيد null — فهو ليس خطوة مرقّمة.
     */
    fun resolveIndexElement(
        observation: GameScreenObservation?,
        query: String
    ): GameElementBound? {
        if (observation == null) return null
        val clean = query.trim().lowercase()
        if (!clean.startsWith("index:")) return null
        val index = clean.removePrefix("index:").trim().toIntOrNull() ?: return null
        return observation.indexedElements().getOrNull(index)
    }

    /**
     * مستطيل بكسل حول نقطة نقر نسبية (§7.4): يشير السهم إليه قبل
     * النقر، حتى في نقرة إحداثيات بلا شجرة (عندما يصل F9).
     */
    fun coordinateRectForTap(
        xRatio: Float,
        yRatio: Float,
        screenW: Int,
        screenH: Int,
        halfSizePx: Int
    ): TapPointRect {
        val cx = (xRatio * screenW).toInt().coerceIn(0, screenW)
        val cy = (yRatio * screenH).toInt().coerceIn(0, screenH)
        return TapPointRect(
            left = (cx - halfSizePx).coerceIn(0, screenW),
            top = (cy - halfSizePx).coerceIn(0, screenH),
            right = (cx + halfSizePx).coerceIn(0, screenW),
            bottom = (cy + halfSizePx).coerceIn(0, screenH)
        )
    }

    /** رفض «لاعب بطيء» للعبة سريعة معروفة. */
    fun fastGameDeclineAr(gameLabel: String): String {
        val label = gameLabel.ifBlank { "هذه اللعبة" }
        return "«$label» مباراة سريعة — لا ألعب المباريات السريعة. أستطيع أن أراقب وأنصحك كـ«مدرب»، أو أساعدك حول اللعبة كـ«مساعد اللعبة»."
    }

    /** رفض «مساعد اللعبة» لطلب داخل مباراة جارية. */
    fun assistantInMatchDeclineAr(): String {
        return "المباراة جارية — أنا «مساعد اللعبة» ولا ألمس المباراة. بدّل إلى «لاعب بطيء» إن أردتني أن ألعب، أو «مدرب» إن أردت نصيحة."
    }

    /** رفض «مدرب» لطلب ضغط، مع تسمية الزر المنصوح به. */
    fun coachDeclineAr(label: String): String {
        val target = label.ifBlank { "الزر الظاهر" }
        return "أنا «مدرب» الآن — لا أضغط، أنصح فقط. أنصحك بالضغط على «$target»."
    }

    /** تأكيد تبديل الوضع الفرعي (جملة قصيرة واحدة). */
    fun switchConfirmAr(mode: PlaySubMode): String {
        return when (mode) {
            PlaySubMode.GAME_ASSISTANT -> "بدّلت إلى «مساعد اللعبة» — أساعد حول اللعبة ولا ألمس المباراة."
            PlaySubMode.COACH -> "بدّلت إلى «مدرب» — أنصح فقط ولا أضغط."
            PlaySubMode.SLOW_PLAYER -> "بدّلت إلى «لاعب بطيء» — ألعب الألعاب البطيئة بنفسي."
        }
    }
}
