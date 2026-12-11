package com.example.appmap

import com.example.ui.SettingsCenterCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.0.89 خريطة التطبيق: اكتمال مقابل المسارات وبنود
 * المركز، بحث عربي متسامح، بوابة حقن لا تسرق أمرًا
 * خارجيًا، وحلّ موصّل مسمّى بلا اختراع.
 */
class AppMapTest {

    @Test
    fun everyRouteAndCenterItemHasMapEntry() {
        val entryRoutes = AppMap.entries
            .map { it.route.substringBefore("?") }.toSet()
        assertEquals(AppRoutes.all.toSet(), entryRoutes)
        // كل بند مركز إعدادات له مدخل بعنوانه نفسه.
        val titles = AppMap.entries.map { it.titleAr }.toSet()
        SettingsCenterCatalog.allItems.forEach { item ->
            assertTrue(
                "لا مدخل خريطة لبند المركز ${item.titleAr}",
                item.titleAr in titles
            )
        }
        // معرفات فريدة ووصف ومكان غير فارغين.
        assertEquals(
            AppMap.entries.size,
            AppMap.entries.map { it.id }.distinct().size
        )
        AppMap.entries.forEach { entry ->
            assertTrue(entry.descriptionAr.isNotBlank())
            assertTrue(entry.locationAr.isNotBlank())
            assertTrue(entry.route.isNotBlank())
        }
    }

    @Test
    fun tolerantArabicSearchFindsPlaces() {
        assertEquals(
            "permanent-allow",
            AppMap.search("وين بلاقي السماح الدائم")
                .firstOrNull()?.id
        )
        assertEquals(
            "connectors",
            AppMap.search("اظهر موصل").firstOrNull()?.id
        )
        assertEquals(
            "themes",
            AppMap.search("افتح الثيمات").firstOrNull()?.id
        )
        assertEquals(
            "usage",
            AppMap.search("استهلاك التوكنات").firstOrNull()?.id
        )
        // تسامح ة/ه وإ/ا.
        assertEquals(
            "quiet-hours",
            AppMap.search("ساعات الهدوء").firstOrNull()?.id
        )
        assertEquals(
            "settings",
            AppMap.search("الاعدادات").firstOrNull()?.id
        )
        assertTrue(AppMap.search("طقس بكره").isEmpty())
        assertTrue(AppMap.search("افتح").isEmpty())
    }

    @Test
    fun classifyOnlyAppInternalCommands() {
        val installed = listOf("واتساب", "Agent ai", "يوتيوب")
        assertEquals(
            AppMapKind.SHOW,
            AppMap.classify("أظهر موصّل ملاحظاتي", installed)
        )
        assertEquals(
            AppMapKind.SHOW,
            AppMap.classify("افتح الثيمات", installed)
        )
        assertEquals(
            AppMapKind.WHERE,
            AppMap.classify("وين بلاقي السماح الدائم؟", installed)
        )
        assertEquals(
            AppMapKind.CAPABILITIES,
            AppMap.classify("شو فيك تعمل؟", installed)
        )
        // أوامر خارجية عادية: لا حقن خريطة.
        assertNull(
            AppMap.classify(
                "افتح واتساب وابعت لمعاذ مرحبا", installed
            )
        )
        assertNull(
            AppMap.classify("افتح إعدادات الواي فاي", installed)
        )
        assertNull(AppMap.classify("شو الطقس اليوم؟", installed))
        assertNull(
            AppMap.classify("افتح يوتيوب", installed)
        )
    }

    @Test
    fun connectorResolutionNeverInvents() {
        val names = listOf("موصّل ملاحظاتي", "بحث الويب")
        assertEquals(
            "موصّل ملاحظاتي",
            AppMap.resolveConnectorName("موصل ملاحظاتي", names)
        )
        assertEquals(
            "بحث الويب",
            AppMap.resolveConnectorName("بحث", names)
        )
        assertNull(
            AppMap.resolveConnectorName("موصّل الطقس", names)
        )
        assertNull(AppMap.resolveConnectorName("", names))
        assertNull(
            AppMap.resolveConnectorName("ملاحظاتي", emptyList())
        )
    }

    @Test
    fun promptContextIsStructureOnly() {
        val prompt = AppMap.promptContextAr(AppMapKind.SHOW)
        AppMap.entries.forEach { entry ->
            assertTrue(prompt.contains(entry.id))
        }
        // لا أنماط أسرار في سياق الخريطة.
        assertFalse(prompt.contains("gsk_"))
        assertFalse(prompt.contains("sk-or-"))
        assertFalse(prompt.contains("Bearer"))
        assertTrue(
            AppMap.capabilitiesSummaryAr()
                .contains("الموصّلات")
        )
    }
}
