package com.example.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * مركز الإعدادات والأدوات (1.0.73): كل وجهة قديمة موجودة
 * مرة واحدة، التصفية بالبحث، وحالات مختصرة صادقة.
 */
class SettingsCenterTest {

    @Test
    fun `كل وجهة موجودة مرة واحدة ووسوم فريدة`() {
        val items = SettingsCenterCatalog.allItems
        assertEquals(
            SettingsCenterAction.entries.size, items.size
        )
        assertEquals(
            items.size, items.map { it.action }.toSet().size
        )
        assertEquals(
            items.size, items.map { it.testTag }.toSet().size
        )
        // وسوم أزرار «أدوات متقدمة» القديمة محفوظة.
        val tags = items.map { it.testTag }.toSet()
        listOf(
            "open_health_button", "open_global_search_button",
            "open_weekly_summary_button", "open_providers_button",
            "open_testloop_button", "open_benchmark_button",
            "open_diagnostics_button", "open_wake_enroll_button",
            "open_usage_button", "open_guide_button",
            "open_learned_button", "open_reliability_button",
            "open_pending_button", "open_about_button"
        ).forEach { assertTrue(it, it in tags) }
    }

    @Test
    fun `ست مجموعات بعناوين بسيطة ولا مجموعة فارغة`() {
        val groups = SettingsCenterCatalog.groups
        assertEquals(6, groups.size)
        assertTrue(groups.all { it.items.isNotEmpty() })
        assertEquals(
            listOf(
                "الحالة والصحة", "الذكاء والمزوّدات",
                "الذاكرة والتعلم", "الخصوصية والأمان",
                "النسخ والبيانات", "المساعدة"
            ),
            groups.map { it.titleAr }
        )
    }

    @Test
    fun `بحث فارغ يعرض الكل وبحث يصفّي البنود والمجموعات`() {
        assertEquals(
            6, SettingsCenterCatalog.filter("").size
        )
        // 1.1.20: بطارية تصل لموثوقية الخلفية وبطاقة
        // «بطاريتي» في الاستهلاك معًا.
        val battery = SettingsCenterCatalog.filter("بطاريه")
        assertEquals(
            setOf(
                SettingsCenterAction.RELIABILITY,
                SettingsCenterAction.USAGE
            ),
            battery.flatMap { it.items }.map { it.action }.toSet()
        )
        // عنوان المجموعة نفسه قابل للبحث.
        val privacy = SettingsCenterCatalog.filter("خصوصية")
        assertTrue(
            privacy.any { it.titleAr == "الخصوصية والأمان" }
        )
        // الاسم القديم يصل للمركز.
        assertTrue(
            SettingsCenterCatalog.filter("أدوات متقدمة")
                .isNotEmpty()
        )
        assertTrue(
            SettingsCenterCatalog.filter("كلمةلا توجد أبدًا")
                .isEmpty()
        )
    }

    @Test
    fun `حالات مختصرة صادقة بلا ادعاء`() {
        assertEquals(
            "الأذونات الجاهزة 3 من 8",
            SettingsCenterStatus.permissionsReady(3, 8)
        )
        assertNull(SettingsCenterStatus.permissionsReady(0, 0))
        assertEquals(
            "احتياطي جاهز: 2",
            SettingsCenterStatus.providers(2, 2)
        )
        assertEquals(
            "مفتاح موجود — غير جاهز الآن",
            SettingsCenterStatus.providers(0, 1)
        )
        assertEquals(
            "بلا مفتاح — Gemini وحده",
            SettingsCenterStatus.providers(0, 0)
        )
        assertEquals(
            "5 حقيقة و2 عادة محفوظة",
            SettingsCenterStatus.learned(5, 2)
        )
        assertEquals("مفعّل", SettingsCenterStatus.appLock(true))
        assertEquals("مطفأ", SettingsCenterStatus.appLock(false))
    }

    @Test
    fun `هدوء ونسخ بعمر نسبي وفشل مسمّى`() {
        assertEquals(
            "مطفأة",
            SettingsCenterStatus.quiet(false, false, "23:00", "07:00")
        )
        assertEquals(
            "فعّالة الآن حتى 07:00",
            SettingsCenterStatus.quiet(true, true, "23:00", "07:00")
        )
        assertEquals(
            "تبدأ 23:00 وتنتهي 07:00",
            SettingsCenterStatus.quiet(true, false, "23:00", "07:00")
        )
        assertEquals(
            "آخر نسخة قبل يوم (3 محفوظة)",
            SettingsCenterStatus.autoBackup(
                true, 3, SettingsCenterStatus.ageAr(86_400_000L),
                false
            )
        )
        assertEquals(
            "فشل آخر إنشاء — افتح للتفاصيل",
            SettingsCenterStatus.autoBackup(true, 3, "قبل يوم", true)
        )
        assertEquals(
            "مفعّل — لا نسخة بعد",
            SettingsCenterStatus.autoBackup(true, 0, null, false)
        )
        assertEquals(
            "مطفأ — لا نسخ محفوظة",
            SettingsCenterStatus.autoBackup(false, 0, null, false)
        )
        assertEquals("قبل لحظات", SettingsCenterStatus.ageAr(5_000L))
        assertEquals(
            "قبل 30 دقيقة", SettingsCenterStatus.ageAr(1_800_000L)
        )
        assertEquals(
            "قبل 5 ساعة", SettingsCenterStatus.ageAr(18_000_000L)
        )
        assertEquals(
            "قبل 9 يوم", SettingsCenterStatus.ageAr(777_600_000L)
        )
    }
}
