package com.example.executor

import com.example.diagnostics.CrashLogCodec
import com.example.diagnostics.CrashRecord
import com.example.diagnostics.StartupMetrics
import com.example.wakeword.WakeEnrollmentGoal
import com.example.wakeword.WakeSampleQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfessionalToolsTest {

    @Test
    fun benchmarkHistoryRoundTrips() {
        val runs = listOf(
            BenchmarkRun("set-alarm", 1000, 9000, true, 3, 2, "ملاحظة"),
            BenchmarkRun("read-screen-summary", 2000, 5000, false, 1, 1)
        )
        val decoded = BenchmarkHistoryCodec.decode(BenchmarkHistoryCodec.encode(runs))
        assertEquals(runs, decoded)
        assertEquals(8000L, decoded[0].durationMs)
    }

    @Test
    fun suiteScoreUsesLatestPerTask() {
        val runs = listOf(
            BenchmarkRun("set-alarm", 0, 10, false, 1, 1),
            BenchmarkRun("set-alarm", 20, 30, true, 1, 1),
            BenchmarkRun("create-reminder", 0, 10, false, 1, 1)
        )
        assertTrue(benchmarkSuiteScoreAr(runs).contains("نجح 1 من 2"))
        assertTrue(benchmarkSuiteScoreAr(emptyList()).contains("0 من 12"))
    }

    @Test
    fun crashLogKeepsLastFive() {
        var records = emptyList<CrashRecord>()
        repeat(7) { i ->
            records = CrashLogCodec.append(
                records, CrashRecord(i.toLong(), "E$i", "stack$i")
            )
        }
        assertEquals(5, records.size)
        assertEquals("E2", records.first().summary)
        assertEquals(records, CrashLogCodec.decode(CrashLogCodec.encode(records)))
    }

    @Test
    fun startupMedianAndCap() {
        assertEquals(300L, StartupMetrics.median(listOf(100, 300, 900)))
        assertEquals(200L, StartupMetrics.median(listOf(100, 300)))
        var samples = emptyList<Long>()
        repeat(15) { samples = StartupMetrics.appendSample(samples, it.toLong()) }
        assertEquals(10, samples.size)
    }

    @Test
    fun wakeSampleQualityGates() {
        assertTrue(WakeSampleQuality.verdict(1_200, 2_000.0, 12_000).first)
        assertFalse(WakeSampleQuality.verdict(300, 2_000.0, 12_000).first)
        assertFalse(WakeSampleQuality.verdict(1_200, 100.0, 12_000).first)
        assertFalse(WakeSampleQuality.verdict(1_200, 2_000.0, 32_767).first)
        val (rms, peak) = WakeSampleQuality.stats(shortArrayOf(1000, -1000, 500))
        assertTrue(rms > 800.0)
        assertEquals(1000, peak)
    }

    @Test
    fun enrollmentReadinessNeedsBothKinds() {
        assertFalse(WakeEnrollmentGoal.readyToTrain(20, 0))
        assertTrue(
            WakeEnrollmentGoal.readyToTrain(
                WakeEnrollmentGoal.POSITIVE_TARGET,
                WakeEnrollmentGoal.NEGATIVE_TARGET
            )
        )
    }
}
