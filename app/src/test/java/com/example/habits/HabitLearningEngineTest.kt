package com.example.habits

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import com.ali.theme.AliTheme
import com.ali.theme.AliThemes
import com.example.data.local.ActionLogEntity
import com.example.data.local.ActionStatus
import com.example.ui.theme.AppleOnTeal
import com.example.ui.theme.AppleTeal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * v1.0.35 (UI cycle, U-01/U-02/U-03): اختبارات البطاقة الذكية وتباين التيل.
 * - U-01: اقتطاع اسم العادة عند حدّ كلمة لا وسطها.
 * - U-03: «تجهيز الأمر» يجهّز الأمر نفسه لا «اعرض مهامي».
 * - U-02: نص داكن على حاويات التيل يمرّ WCAG AA (4.5:1).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HabitLearningEngineTest {

    @get:Rule
    val composeRule = createComposeRule()

    /**
     * رمزا التيل صارا قراءتين حيّتين من مخطط الثيم (@Composable) منذ دمج
     * مكتبة الثيمات، فتُقرأ قيمتاهما داخل تركيب تحت الثيم الافتراضي
     * «ليلي عميق» — نفس القيم الحية التي يراها المستخدم افتراضيًا.
     */
    private fun tealTokens(): Pair<Color, Color> {
        var onTeal = Color.Unspecified
        var teal = Color.Unspecified
        composeRule.setContent {
            AliTheme(AliThemes.deepNight) {
                onTeal = AppleOnTeal
                teal = AppleTeal
            }
        }
        composeRule.runOnIdle { }
        return onTeal to teal
    }

    private fun log(title: String, actionType: String = "GENERAL") = ActionLogEntity(
        title = title,
        details = "",
        status = ActionStatus.SUCCESS.name,
        actionType = actionType
    )

    // ---- U-01: word-boundary truncation ----

    @Test
    fun `long title is cut at a word boundary not mid word`() {
        // عنوان طويل تتوسط كلمةٌ موضعَ الحرف 60: «التقويم» تبدأ قبل 60 وتنتهي بعده.
        val title = "فتح تطبيق التقويم والمهام اليومية لمراجعة المواعيد والاجتماعات القادمة هذا الأسبوع"
        assertTrue(title.length > 60)
        val name = HabitLearningEngine.normalizeActionLogToHabitName(log(title))
        assertTrue(name != null)
        assertTrue("cut must stay within 60 chars, was ${name!!.length}", name.length <= 60)
        // الكلمة التي تعبر الحد («الاجتماعات») يجب ألا تظهر مكسورة.
        assertFalse("mid-word cut: '$name'", name.contains("الاجتماع"))
        assertTrue("cut should end at a word boundary, was '$name'", name.endsWith("المواعيد"))
    }

    @Test
    fun `short title is unchanged`() {
        val title = "فتح تطبيق واتساب"
        assertEquals(title, HabitLearningEngine.normalizeActionLogToHabitName(log(title)))
    }

    @Test
    fun `truncateAtWordBoundary falls back to a hard cut without spaces`() {
        val solid = "أ".repeat(80)
        val cut = HabitLearningEngine.truncateAtWordBoundary(solid)
        assertEquals(60, cut.length)
        assertEquals("أ".repeat(60), cut)
    }

    // ---- v1.0.36 (A-06): OPEN_APP branch is capped at a word boundary ----

    @Test
    fun `long open app title is cut at a word boundary not mid word`() {
        // عنوان طويل لفتح تطبيق تتوسط كلمةٌ موضعَ الحرف 60.
        val title = "فتح تطبيق «التقويم والمهام اليومية لمراجعة المواعيد والاجتماعات القادمة هذا الأسبوع»"
        val name = HabitLearningEngine.normalizeActionLogToHabitName(log(title, "OPEN_APP"))
        assertTrue(name != null)
        assertTrue("card name must stay within 60 chars, was ${name!!.length}", name.length <= 60)
        assertTrue("card name keeps the open-app prefix, was '$name'", name.startsWith("فتح تطبيق: "))
        assertFalse("mid-word cut: '$name'", name.contains("الاجتماع"))
    }

    // ---- U-03: suggested command matches the card ----

    @Test
    fun `alarm habit suggests an alarm command`() {
        assertEquals("اضبط منبه", HabitLearningEngine.toSuggestedCommand("ضبط منبه"))
    }

    @Test
    fun `task habit suggests a task command`() {
        assertEquals("أضف مهمة", HabitLearningEngine.toSuggestedCommand("إضافة مهمة"))
    }

    @Test
    fun `reminder mapping is unchanged`() {
        assertEquals("ذكّرني", HabitLearningEngine.toSuggestedCommand("إنشاء تذكير"))
    }

    // ---- U-02: contrast of the on-teal token ----

    private fun relativeLuminance(color: Color): Double {
        fun lin(c: Double) = if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        return 0.2126 * lin(color.red.toDouble()) + 0.7152 * lin(color.green.toDouble()) + 0.0722 * lin(color.blue.toDouble())
    }

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        val hi = maxOf(l1, l2)
        val lo = minOf(l1, l2)
        return (hi + 0.05) / (lo + 0.05)
    }

    @Test
    fun `dark text on teal passes WCAG AA`() {
        // v1.0.35 fix round (D2): النسبة تُحسب من قيمة التوكن الحيّة نفسها
        // (AppleOnTeal / AppleTeal، عبر مكوّناتها red/green/blue) لا من ثوابت
        // مكتوبة — فأي تغيير في التوكن (مثلاً إلى الأبيض) يُسقط هذا الاختبار.
        // ملاحظة: لا يُستخدم Color.value هنا لأنه مخزّن معبّأً مع حيّز اللون.
        val (onTeal, teal) = tealTokens()
        val ratio = contrastRatio(onTeal, teal)
        assertTrue("AppleOnTeal on AppleTeal must be >= 4.5:1, was $ratio", ratio >= 4.5)
    }

    @Test
    fun `white on teal fails WCAG AA documenting why the fix exists`() {
        val (_, teal) = tealTokens()
        val ratio = contrastRatio(Color.White, teal)
        assertTrue("white on teal must be < 4.5:1, was $ratio", ratio < 4.5)
    }
}
