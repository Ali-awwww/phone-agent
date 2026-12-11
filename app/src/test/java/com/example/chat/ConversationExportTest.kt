package com.example.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.0.68: تصدير المحادثة — ترتيب/مرسل/وقت، تنقية، حد حجم بقص
 * مصرّح، فارغ، عدّاد/مدى صادقان.
 */
class ConversationExportTest {

    private fun format(ms: Long): String = "T$ms"

    private fun msg(isUser: Boolean, text: String, at: Long) =
        ConversationExport.ExportMessage(isUser, text, at)

    @Test
    fun chronologicalOrderWithSenderAndTime() {
        val result = ConversationExport.build(
            messages = listOf(
                msg(false, "تم فتح واتساب", 3000),
                msg(true, "افتح واتساب", 1000),
                msg(false, "أفتحه الآن", 2000)
            ),
            hasOlderUnloaded = false,
            exportedAtMs = 9000,
            formatTime = ::format
        )
        assertFalse(result.isEmpty)
        assertEquals(3, result.includedCount)
        assertEquals(3, result.loadedCount)
        assertEquals(0, result.truncatedCount)
        val first = result.text.indexOf("[أنت — T1000]")
        val second = result.text.indexOf("[الوكيل — T2000]")
        val third = result.text.indexOf("[الوكيل — T3000]")
        assertTrue(first in 0 until second)
        assertTrue(second < third)
        assertTrue(result.text.contains("افتح واتساب"))
        // عدّاد ومدى صادقان ولقطة معاينة مصرّح بها.
        assertTrue(result.text.contains("الرسائل المصدَّرة: 3 من 3"))
        assertTrue(result.text.contains("من T1000 إلى T3000"))
        assertTrue(result.text.contains("لقطة لحظة المعاينة"))
        assertFalse(result.text.contains("غير محمّلة"))
    }

    @Test
    fun secretsAreScrubbedBeforeExport() {
        val result = ConversationExport.build(
            messages = listOf(
                msg(true, "بريدي ali@example.com وكلمة المرور: hunter2secret", 1000),
                msg(false, "حفظتها", 2000)
            ),
            hasOlderUnloaded = false,
            exportedAtMs = 9000,
            formatTime = ::format
        )
        assertFalse(result.text.contains("ali@example.com"))
        assertFalse(result.text.contains("hunter2secret"))
        assertTrue(result.text.contains("[بريد-محذوف]"))
    }

    @Test
    fun olderUnloadedIsDeclared() {
        val result = ConversationExport.build(
            messages = listOf(msg(true, "مرحبا", 1000)),
            hasOlderUnloaded = true,
            exportedAtMs = 9000,
            formatTime = ::format
        )
        assertTrue(result.text.contains("رسائل أقدم غير محمّلة"))
        assertTrue(result.text.contains("تحميل رسائل أقدم"))
    }

    @Test
    fun sizeLimitTruncatesOldestWithDeclaration() {
        val messages = (1..20).map { i ->
            msg(i % 2 == 1, "رسالة رقم $i " + "ن".repeat(50), i * 1000L)
        }
        val result = ConversationExport.build(
            messages = messages,
            hasOlderUnloaded = false,
            exportedAtMs = 99999,
            formatTime = ::format,
            maxChars = 900
        )
        assertTrue(result.text.length <= 900)
        assertTrue(result.truncatedCount > 0)
        assertEquals(20, result.loadedCount)
        assertEquals(20 - result.truncatedCount, result.includedCount)
        // القص مصرّح بعدده، والأحدث باقٍ والأقدم مقصوص.
        assertTrue(
            result.text.contains("قُصّت ${result.truncatedCount} رسالة")
        )
        assertTrue(result.text.contains("رسالة رقم 20"))
        assertFalse(result.text.contains("رسالة رقم 1 "))
        assertTrue(
            result.text.contains(
                "الرسائل المصدَّرة: ${result.includedCount} من 20"
            )
        )
    }

    @Test
    fun singleHugeMessageIsCutWithExplicitMarker() {
        val result = ConversationExport.build(
            messages = listOf(msg(true, "س".repeat(5000), 1000)),
            hasOlderUnloaded = false,
            exportedAtMs = 9000,
            formatTime = ::format,
            maxChars = 800
        )
        assertTrue(result.text.length <= 800)
        assertEquals(1, result.includedCount)
        assertEquals(0, result.truncatedCount)
        assertTrue(result.text.contains("قُصّ باقي هذه الرسالة"))
    }

    @Test
    fun emptyConversationIsHonest() {
        val result = ConversationExport.build(
            messages = emptyList(),
            hasOlderUnloaded = false,
            exportedAtMs = 9000,
            formatTime = ::format
        )
        assertTrue(result.isEmpty)
        assertEquals(0, result.includedCount)
        assertTrue(result.text.contains("لا رسائل في المحادثة بعد"))
    }

    @Test
    fun blankMessageIsLabeledNotDropped() {
        val result = ConversationExport.build(
            messages = listOf(msg(false, "   ", 1000)),
            hasOlderUnloaded = false,
            exportedAtMs = 9000,
            formatTime = ::format
        )
        assertEquals(1, result.includedCount)
        assertTrue(result.text.contains("[رسالة فارغة]"))
    }
}
