package com.example.distribution

import com.example.files.SafScanEntry
import com.example.files.SafTreeScanner
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** نسخة Play أضيق أذونات (1.0.99، خطة القمة ٢). */
class DistributionFlavorTest {

    @Test
    fun `github flavor has no limitations or disclosure`() {
        assertTrue(DistributionFlavor.limitedCapabilitiesAr(isPlay = false).isEmpty())
        assertNull(DistributionFlavor.playDisclosureAr(isPlay = false))
        assertTrue(
            DistributionFlavor.queryPackagesTitleAr(isPlay = false)
                .contains("QUERY_ALL_PACKAGES")
        )
        assertTrue(
            DistributionFlavor.storageTitleAr(isPlay = false)
                .contains("MANAGE_EXTERNAL_STORAGE")
        )
    }

    @Test
    fun `play flavor discloses every limited capability`() {
        val limited = DistributionFlavor.limitedCapabilitiesAr(isPlay = true)
        assertEquals(3, limited.size)
        val disclosure = DistributionFlavor.playDisclosureAr(isPlay = true)!!
        assertTrue(disclosure.contains("أضيق أذونات"))
        assertTrue(disclosure.contains("قابلة للفتح"))
        assertTrue(disclosure.contains("SAF"))
        assertTrue(disclosure.contains("Google Play"))
        // نصوص الصفوف لا تطلب إذنًا غير موجود في نسخة Play.
        assertFalse(
            DistributionFlavor.queryPackagesTitleAr(isPlay = true)
                .contains("QUERY_ALL_PACKAGES")
        )
        assertFalse(
            DistributionFlavor.storageTitleAr(isPlay = true)
                .contains("MANAGE_EXTERNAL_STORAGE")
        )
        assertTrue(
            DistributionFlavor.fileScanIntroAr(isPlay = true)
                .contains("اختر مجلدًا")
        )
        assertFalse(
            DistributionFlavor.fileScanIntroAr(isPlay = true)
                .contains("أحتاج أولاً إذن")
        )
    }

    @Test
    fun `play manifest removes both restricted permissions`() {
        val candidates = listOf(
            File("src/play/AndroidManifest.xml"),
            File("app/src/play/AndroidManifest.xml")
        )
        val manifest = candidates.firstOrNull { it.exists() }
        assertTrue("بيان نكهة play موجود", manifest != null)
        val text = manifest!!.readText()
        assertTrue(text.contains("android.permission.MANAGE_EXTERNAL_STORAGE"))
        assertTrue(text.contains("android.permission.QUERY_ALL_PACKAGES"))
        assertEquals(2, Regex("""tools:node="remove"""").findAll(text).count())
        // البيان الرئيسي يبقي الإذنين لنسخة GitHub كاملة القدرات.
        val main = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml")
        ).first { it.exists() }.readText()
        assertTrue(main.contains("android.permission.MANAGE_EXTERNAL_STORAGE"))
        assertTrue(main.contains("android.permission.QUERY_ALL_PACKAGES"))
        // استعلام التطبيقات القابلة للفتح معلن أصلًا.
        assertTrue(main.contains("android.intent.category.LAUNCHER"))
    }

    @Test
    fun `saf scanner classifies read only report`() {
        val big = SafTreeScanner.LARGE_THRESHOLD_BYTES + 1
        val report = SafTreeScanner.classify(
            rootName = "تنزيلات",
            entries = listOf(
                SafScanEntry("فارغ", isDirectory = true, sizeBytes = 0, childCount = 0),
                SafScanEntry("ممتلئ", isDirectory = true, sizeBytes = 0, childCount = 3),
                SafScanEntry("فيديو.mp4", isDirectory = false, sizeBytes = big),
                SafScanEntry("نسخة.tmp", isDirectory = false, sizeBytes = 10),
                SafScanEntry("صورة.jpg", isDirectory = false, sizeBytes = 100),
                SafScanEntry("صورة.jpg", isDirectory = false, sizeBytes = 100)
            ),
            truncated = true
        )
        assertEquals(listOf("فارغ"), report.emptyFolders)
        assertEquals(1, report.largeFiles.size)
        assertEquals(1, report.temporaryFiles.size)
        assertEquals(1, report.duplicateFiles.size)
        val summary = report.toArabicSummaryText()
        assertTrue(summary.contains("قراءة فقط"))
        assertTrue(summary.contains("جزئي"))
        assertTrue(summary.contains("لم يُحذف أي عنصر"))
    }
}
