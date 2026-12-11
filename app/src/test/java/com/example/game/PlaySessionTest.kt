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
}
