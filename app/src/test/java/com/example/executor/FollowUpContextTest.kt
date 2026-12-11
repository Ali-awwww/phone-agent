package com.example.executor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.0.84: سياق متابعة المحادثة — متابعة تُربط بقرار النموذج،
 * أمر جديد لا يُربط قسرًا، منتهٍ لا يُستخدم، أسرار منقّاة،
 * ولا تجاوز موافقة عبر السياق.
 */
class FollowUpContextTest {

    private val now = 1_000_000L

    @Test
    fun `fresh context prompt lets model decide follow-up or independent`() {
        val ctx = FollowUpContext.build(
            lastCommand = "افتح واتساب وجهّز رسالة لمعاذ",
            lastResultAr = "فتحت واتساب وجهّزت الرسالة",
            lastTargetAr = "واتساب",
            nowMs = now
        )
        assertNotNull(ctx)
        val prompt = ctx!!.freshOrNull(now + 60_000)!!.promptAr()
        assertTrue(prompt.contains("افتح واتساب"))
        assertTrue(prompt.contains("واتساب"))
        // النموذج يقرر: ربط مع تصريح، أو تجاهل كامل للمستقل.
        assertTrue(prompt.contains("usedFollowUpContextAr"))
        assertTrue(prompt.contains("لا تربط قسرًا"))
        // غموض باقٍ = سؤال توضيحي لا تخمين.
        assertTrue(prompt.contains("السؤال التوضيحي"))
    }

    @Test
    fun `expired or future context is never used`() {
        val ctx = FollowUpContext.build("افتح واتساب", "تم", nowMs = now)!!
        assertNotNull(ctx.freshOrNull(now + FollowUpContext.MAX_AGE_MS))
        assertNull(ctx.freshOrNull(now + FollowUpContext.MAX_AGE_MS + 1))
        assertNull(ctx.freshOrNull(now - 1))
    }

    @Test
    fun `secrets are scrubbed and lengths capped`() {
        val ctx = FollowUpContext.build(
            lastCommand = "ابعث كلمة المرور هي hunter2secret لمعاذ " +
                "أ".repeat(400),
            lastResultAr = "المفتاح gsk_1234567890abcdefghij " +
                "ب".repeat(400),
            lastTargetAr = "ج".repeat(200),
            nowMs = now
        )!!
        assertFalse(ctx.lastCommandAr.contains("hunter2secret"))
        assertFalse(ctx.lastResultAr.contains("gsk_1234567890"))
        assertTrue(
            ctx.lastCommandAr.length <= FollowUpContext.MAX_COMMAND_CHARS
        )
        assertTrue(
            ctx.lastResultAr.length <= FollowUpContext.MAX_RESULT_CHARS
        )
        assertTrue(
            ctx.lastTargetAr.length <= FollowUpContext.MAX_TARGET_CHARS
        )
        assertNull(FollowUpContext.build("   ", "تم", nowMs = now))
    }

    @Test
    fun `used reference is scrubbed capped and empty means independent`() {
        assertEquals("", FollowUpContext.validateUsedReference(""))
        assertEquals("", FollowUpContext.validateUsedReference(null))
        val ref = FollowUpContext.validateUsedReference(
            "آخر أمر: فتح واتساب " + "د".repeat(300)
        )
        assertTrue(ref.startsWith("آخر أمر: فتح واتساب"))
        assertTrue(ref.length <= FollowUpContext.MAX_USED_REFERENCE_CHARS)
    }

    @Test
    fun `context prompt never waives sensitive approval`() {
        val prompt = FollowUpContext.build(
            "جهّز رسالة لمعاذ", "جهّزتها", nowMs = now
        )!!.promptAr()
        assertTrue(prompt.contains("لا يلغي موافقة"))
    }
}
