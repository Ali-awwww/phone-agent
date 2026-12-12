package com.example.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaySessionTest {
    @Test fun detectsInterruptions() {
        assertEquals(PlaySession.Interruption.ENERGY_OUT,
            PlaySession.detectInterruption(listOf("نفدت الطاقة", "اشترِ المزيد")))
        assertEquals(PlaySession.Interruption.PURCHASE_OFFER,
            PlaySession.detectInterruption(listOf("عرض خاص اليوم")))
        assertEquals(PlaySession.Interruption.NONE,
            PlaySession.detectInterruption(listOf("العب", "المستوى 5")))
    }
    @Test fun competitiveGate() {
        assertTrue(PlaySession.looksCompetitive(listOf("مباراة مصنّف")))
        assertFalse(PlaySession.looksCompetitive(listOf("مرحلة 12")))
    }
    @Test fun loopDetectorStopsAtThree() {
        val d = PlaySession.LoopDetector()
        assertFalse(d.record("a", "TAP"))
        assertFalse(d.record("a", "TAP"))
        assertTrue(d.record("a", "TAP"))
    }
    @Test fun reportsAreHonest() {
        val pre = PlaySession.preGameReportAr("لعبة", "اجمع نجوم", listOf("عملات 50"), listOf("العب"))
        assertTrue(pre.contains("صفر شراء"))
        assertTrue(pre.contains("العب"))
        val post = PlaySession.sessionReportAr("لعبة", "هدف", 7, 125,
            listOf(PlaySession.Interruption.AD), "انتهت", true)
        assertTrue(post.contains("الصرف: صفر"))
        assertTrue(post.contains("7"))
    }

    // 1.1.3: مين ماسك التحكم — التسليم يغلب الإيقاف، والشارة والتلميح
    // يقولان الحالة وكيف يبدّل علي أو يوقف منها.
    @Test fun controlHolderIsAlwaysExplicit() {
        assertEquals(PlaySession.ControlHolder.AGENT,
            PlaySession.controlHolder(handedOver = false, paused = false))
        assertEquals(PlaySession.ControlHolder.PAUSED,
            PlaySession.controlHolder(handedOver = false, paused = true))
        assertEquals(PlaySession.ControlHolder.USER,
            PlaySession.controlHolder(handedOver = true, paused = true))
        assertEquals("أنت تتحكم",
            PlaySession.controlChipAr(PlaySession.ControlHolder.USER))
        assertEquals("أنت",
            PlaySession.controlChipShortAr(PlaySession.ControlHolder.USER))
        assertTrue(PlaySession.controlHintAr(PlaySession.ControlHolder.USER)
            .contains("لا يلمس شيئًا"))
        assertTrue(PlaySession.controlHintAr(PlaySession.ControlHolder.AGENT)
            .contains("الأحمر يوقف فورًا"))
    }

    // 1.1.3: عدّاد التسليمات لا ينسب لعب علي للوكيل، والتكرار بلا
    // تبديل لا يضخّم العدّ، والجلسة المفتوحة تُحسب حتى لحظة الملخص.
    @Test fun handoverTrackerCountsHonestly() {
        val t = PlaySession.HandoverTracker()
        t.onHandedOverChanged(false, 0)
        assertEquals(0, t.handovers)
        t.onHandedOverChanged(true, 10_000)
        t.onHandedOverChanged(true, 12_000) // تكرار بلا تبديل
        assertEquals(1, t.handovers)
        assertEquals(30L, t.userControlSeconds(40_000)) // مفتوحة بعد
        t.onHandedOverChanged(false, 40_000)
        t.onHandedOverChanged(true, 50_000)
        t.onHandedOverChanged(false, 65_000)
        assertEquals(2, t.handovers)
        assertEquals(45L, t.userControlSeconds(90_000))
    }

    // 1.1.3: ملخص الإيقاف الفوري يصرّح بالتسليمات ولعب علي بنفسه.
    @Test fun stoppedSummaryReportsHandovers() {
        val post = PlaySession.sessionReportAr(
            "لعبة", "هدف", 5, 180, emptyList(),
            "أوقفتَ الجلسة فورًا بزر الإيقاف", false,
            handovers = 2, userControlSeconds = 65
        )
        assertTrue(post.contains("حركات الوكيل المنفذة: 5"))
        assertTrue(post.contains("تسليمات التحكم: 2"))
        assertTrue(post.contains("أنت لعبت بنفسك 1 دقيقة و5 ثانية"))
        assertTrue(post.contains("الصرف: صفر"))
        val pre = PlaySession.preGameReportAr("لعبة", "هدف", emptyList(), emptyList())
        assertTrue(pre.contains("مين ماسك"))
        assertTrue(pre.contains("ملخص جلسة صادق"))
    }
}
