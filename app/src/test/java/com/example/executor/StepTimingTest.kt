package com.example.executor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** خطة القمة ٤ (1.0.98): قياس سرعة الخطوة بلا محتوى. */
class StepTimingTest {

    @Test
    fun summarizeMeanMedianAndSampleCountPerPhase() {
        val stats = StepTiming.summarize(
            mapOf(
                StepPhase.MODEL to listOf(1_000L, 2_000L, 9_000L),
                StepPhase.OBSERVE to listOf(100L, 300L)
            )
        )
        assertEquals(2, stats.size)
        val model = stats.first { it.phase == StepPhase.MODEL }
        assertEquals(3, model.samples)
        assertEquals(4_000L, model.meanMs)
        assertEquals(2_000L, model.medianMs)
        val observe = stats.first { it.phase == StepPhase.OBSERVE }
        assertEquals(200L, observe.meanMs)
        assertEquals(200L, observe.medianMs)
    }

    @Test
    fun emptyAndImplausibleSamplesNeverInventNumbers() {
        assertTrue(StepTiming.summarize(emptyMap()).isEmpty())
        assertTrue(
            StepTiming.summarize(
                mapOf(StepPhase.WAIT to listOf(-5L, 999_999_999L))
            ).isEmpty()
        )
        assertNull(StepTiming.sanitizeMs(-1L))
        assertEquals(0L, StepTiming.sanitizeMs(0L))
    }

    @Test
    fun samplesAreCappedToTheLatestWindow() {
        val many = (1L..500L).toList()
        val stats = StepTiming.summarize(
            mapOf(StepPhase.EXECUTE to many)
        ).single()
        assertEquals(StepTiming.MAX_SAMPLES_PER_PHASE, stats.samples)
        // آخر ٢٠٠ عينة: 301..500 وسيطها 400.
        assertEquals(400L, stats.medianMs)
        assertEquals(
            StepTiming.MAX_SAMPLES_PER_PHASE,
            StepTiming.decodeSamples(StepTiming.encodeSamples(many)).size
        )
    }

    @Test
    fun encodeDecodeRoundTripKeepsNumbersOnly() {
        val raw = StepTiming.encodeSamples(listOf(120L, 2_400L, 400L))
        assertEquals("120,2400,400", raw)
        assertEquals(
            listOf(120L, 2_400L, 400L),
            StepTiming.decodeSamples(raw)
        )
        // أي محتوى غير رقمي يُسقط لا يُحفظ.
        assertEquals(
            listOf(120L),
            StepTiming.decodeSamples("120,نص شاشة,أمر علي")
        )
    }

    @Test
    fun observationReuseOnlyWhenFreshAndNotAfterOpeningApp() {
        assertTrue(StepTiming.canReuseObservation(0L, openedApp = false))
        assertTrue(
            StepTiming.canReuseObservation(
                StepTiming.REUSE_OBSERVATION_MAX_AGE_MS,
                openedApp = false
            )
        )
        assertFalse(
            StepTiming.canReuseObservation(
                StepTiming.REUSE_OBSERVATION_MAX_AGE_MS + 1,
                openedApp = false
            )
        )
        assertFalse(StepTiming.canReuseObservation(0L, openedApp = true))
        assertFalse(StepTiming.canReuseObservation(-1L, openedApp = false))
    }

    @Test
    fun simulatedCaptureCountDeclaresTheSaving() {
        // محاكاة مصرّحة: ٣ التقاطات شجرة قبل، ٢ بعد إعادة
        // استخدام ملاحظة التحقق لقرار الخطوة التالية.
        assertEquals(3, StepTiming.simulatedTreeCapturesPerDecidedStep(false))
        assertEquals(2, StepTiming.simulatedTreeCapturesPerDecidedStep(true))
    }

    @Test
    fun durationFormattingIsHonestAtBothScales() {
        assertTrue(StepTiming.formatDurationAr(340L).contains("340"))
        assertTrue(StepTiming.formatDurationAr(340L).contains("مللي"))
        assertTrue(StepTiming.formatDurationAr(2_400L).contains("2.4"))
        assertTrue(StepTiming.formatDurationAr(2_400L).contains("ث"))
    }
}
