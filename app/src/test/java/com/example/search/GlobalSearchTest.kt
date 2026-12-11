package com.example.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 1.0.67 — بحث شامل داخل الوكيل: تصنيف وتجميع النتائج بأقسام،
 * حد قص لكل قسم مع عدّاد صادق، مطابقة عربية متسامحة، تنقية
 * أسرار في العنوان والسياق والمسودة، وفارغ بلا نتائج. لا فعل
 * تنفيذ أو حذف في المنطق أصلًا — مسودة أو انتقال فقط.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GlobalSearchTest {

    private fun sampleItems(): List<GlobalSearchItem> = listOf(
        GlobalSearch.item(
            GlobalSearchCategory.TASKS,
            "افتح واتساب وابعث لمعاذ",
            "نجحت — ٣ خطوات",
            action = GlobalSearchAction.Draft("افتح واتساب وابعث لمعاذ")
        ),
        GlobalSearch.item(
            GlobalSearchCategory.FACTS,
            "علي يفضل القهوة صباحًا",
            "تفضيل صريح",
            action = GlobalSearchAction.Learned
        ),
        GlobalSearch.item(
            GlobalSearchCategory.FAVORITES,
            "شغّل منبه الساعة سبعة",
            "أمر مفضّل",
            action = GlobalSearchAction.Draft("شغّل منبه الساعة سبعة")
        ),
        GlobalSearch.item(
            GlobalSearchCategory.GAMES,
            "لعبة المطابقة",
            "٤ جلسات — ٤٠ حركة",
            action = GlobalSearchAction.Learned
        )
    ) + GlobalSearch.settingsItems()

    @Test
    fun `تصنيف وتجميع بأقسام وترتيب ثابت`() {
        val results = GlobalSearch.search("واتساب", sampleItems())
        assertEquals(1, results.totalMatches)
        assertEquals(1, results.sections.size)
        assertEquals(
            GlobalSearchCategory.TASKS, results.sections[0].category
        )
        assertEquals(
            "كمسودة", results.sections[0].shown[0].actionLabelAr
        )
    }

    @Test
    fun `مطابقة متسامحة ة وه وإ وا`() {
        // ة←ه في «موثوقيه/البطاريه» يجد «موثوقية الخلفية».
        val battery = GlobalSearch.search("موثوقيه البطاريه", sampleItems())
        assertTrue(battery.totalMatches >= 1)
        assertTrue(
            battery.sections.any {
                it.category == GlobalSearchCategory.GUIDE
            }
        )
        // 1.0.73: الهدوء بند مستقل بوجهة قفز لقسمه في «حول».
        val quiet = GlobalSearch.search("هدوء", sampleItems())
        assertTrue(
            quiet.sections.flatMap { it.shown }
                .any { it.titleAr.contains("هدوء") }
        )
    }

    @Test
    fun `حد القص والعدّاد الصادق لكل قسم`() {
        val many = (1..8).map { i ->
            GlobalSearch.item(
                GlobalSearchCategory.FACTS,
                "حقيقة رقم $i عن القهوة",
                "من محادثة",
                action = GlobalSearchAction.Learned
            )
        }
        val results = GlobalSearch.search("قهوة", many)
        assertEquals(1, results.sections.size)
        val section = results.sections[0]
        assertEquals(8, section.totalMatches)
        assertEquals(GlobalSearch.MAX_PER_SECTION, section.shown.size)
        assertTrue(section.truncated)
        assertEquals(8, results.totalMatches)
    }

    @Test
    fun `استعلام فارغ أو بلا مطابق بلا نتائج`() {
        assertTrue(GlobalSearch.search("", sampleItems()).isEmpty)
        assertTrue(GlobalSearch.search("   ", sampleItems()).isEmpty)
        assertTrue(
            GlobalSearch.search("كلمةغيرموجودةأبدًا", sampleItems())
                .isEmpty
        )
    }

    @Test
    fun `تنقية الأسرار في العنوان والسياق والمسودة`() {
        val item = GlobalSearch.item(
            GlobalSearchCategory.TASKS,
            "ابعث إلى ali@example.com كلمة المرور: hunter2secret",
            "تواصل ali@example.com",
            action = GlobalSearchAction.Draft(
                "ابعث إلى ali@example.com"
            )
        )
        assertFalse(item.titleAr.contains("ali@example.com"))
        assertFalse(item.titleAr.contains("hunter2secret"))
        assertFalse(item.contextAr.contains("ali@example.com"))
        val draft = item.action as GlobalSearchAction.Draft
        assertFalse(draft.text.contains("ali@example.com"))
        assertTrue(item.titleAr.contains("[بريد-محذوف]"))
    }

    @Test
    fun `أقسام الإعدادات وجهات حقيقية فقط بلا مسودة`() {
        val settings = GlobalSearch.settingsItems()
        assertTrue(settings.isNotEmpty())
        assertTrue(
            settings.all {
                it.action is GlobalSearchAction.Destination
            }
        )
        val routes = settings.map {
            (it.action as GlobalSearchAction.Destination).route
        }
        // مسارات موجودة فعلًا في تنقّل التطبيق.
        assertTrue(
            routes.all {
                it in setOf(
                    "about", "usage", "reliability", "pending",
                    "learned", "guide", "themes", "permissions",
                    "logs", "benchmark", "diagnostics", "wake-enroll",
                    "weekly-summary", "providers", "health",
                    "connectors",
                    "guided-setup",
                    // قفزات أقسام «حول» من المركز (1.0.73).
                    "about?section=lock", "about?section=quiet",
                    "about?section=backup",
                    "about?section=retention",
                    "about?section=problem"
                )
            }
        )
        assertEquals(routes.size, routes.toSet().size)
    }

    @Test
    fun `أفعال آمنة فقط مسودة أو انتقال`() {
        val results = GlobalSearch.search("قهوة", sampleItems())
        val fact = results.sections.flatMap { it.shown }.single()
        assertEquals(GlobalSearchAction.Learned, fact.action)
        assertEquals("في «ما تعلّمه الوكيل»", fact.actionLabelAr)
    }
}
