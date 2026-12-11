package com.example.executor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * اختبارات مجموعة قياس أداء وكيل الهاتف (الشريحة 2).
 * كود خالص Kotlin بلا أندرويد — نفس نمط GenericTaskEngineTest.
 */
class BenchmarkTasksTest {

    // ---- مجموعة المهام ----

    @Test
    fun `benchmark has exactly 12 tasks`() {
        assertEquals(12, BENCHMARK_TASKS.size)
    }

    @Test
    fun `task ids are unique and non-blank`() {
        val ids = BENCHMARK_TASKS.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.all { it.isNotBlank() })
    }

    @Test
    fun `every task has non-blank command category and success criteria`() {
        BENCHMARK_TASKS.forEach { task ->
            assertTrue("command blank: ${task.id}", task.commandAr.isNotBlank())
            assertTrue("category blank: ${task.id}", task.category.isNotBlank())
            assertTrue("criteria blank: ${task.id}", task.successCriteriaAr.isNotBlank())
        }
    }

    @Test
    fun `every task has a positive step limit`() {
        assertTrue(BENCHMARK_TASKS.all { it.maxSteps > 0 })
    }

    @Test
    fun `message task requires approval`() {
        val message = BENCHMARK_TASKS.single { it.id == "send-message-approval" }
        assertTrue(message.requiresApproval)
    }

    // ---- حساب الملخص ----

    @Test
    fun `summary of no results says there are none`() {
        val summary = summarizeBenchmark(emptyList())
        assertTrue(summary.contains("لا توجد نتائج"))
    }

    @Test
    fun `summary math for mixed results`() {
        // 3 ناجحة من 4 = 75%، خطوات 2+4+6+8 متوسطها 5.0،
        // استدعاءات 1+2+3+4 متوسطها 2.5
        val results = listOf(
            BenchmarkResult("open-app-search", true, stepsUsed = 2, modelCalls = 1, durationMs = 1000),
            BenchmarkResult("set-alarm", true, stepsUsed = 4, modelCalls = 2, durationMs = 2000),
            BenchmarkResult("create-reminder", true, stepsUsed = 6, modelCalls = 3, durationMs = 3000),
            BenchmarkResult("read-screen-summary", false, stepsUsed = 8, modelCalls = 4, durationMs = 4000)
        )
        val summary = summarizeBenchmark(results)
        assertTrue(summary.contains("المهام المنفذة: 4"))
        assertTrue(summary.contains("الناجحة: 3 من 4 (75%)"))
        assertTrue(summary.contains("متوسط الخطوات: 5.0"))
        assertTrue(summary.contains("متوسط استدعاءات النموذج: 2.5"))
        assertTrue(summary.contains("متوسط المدة: 2.5 ثانية"))
    }

    @Test
    fun `summary breaks down by category`() {
        // مهمتان من فئة «إعدادات النظام»: واحدة نجحت وواحدة فشلت = 50%
        val results = listOf(
            BenchmarkResult("settings-toggle-dark-mode", true, stepsUsed = 3, modelCalls = 2, durationMs = 1000),
            BenchmarkResult("adjust-brightness", false, stepsUsed = 6, modelCalls = 4, durationMs = 3000),
            BenchmarkResult("set-alarm", true, stepsUsed = 5, modelCalls = 3, durationMs = 2000)
        )
        val summary = summarizeBenchmark(results)
        assertTrue(summary.contains("- إعدادات النظام: 1 من 2 (50%)"))
        assertTrue(summary.contains("- وقت وتذكير: 1 من 1 (100%)"))
        assertTrue(summary.contains("الناجحة: 2 من 3 (67%)"))
    }

    @Test
    fun `all succeeded gives 100 percent and all failed gives 0`() {
        val allOk = BENCHMARK_TASKS.map {
            BenchmarkResult(it.id, true, stepsUsed = 1, modelCalls = 1, durationMs = 100)
        }
        assertTrue(summarizeBenchmark(allOk).contains("الناجحة: 12 من 12 (100%)"))

        val allFailed = BENCHMARK_TASKS.map {
            BenchmarkResult(it.id, false, stepsUsed = 1, modelCalls = 1, durationMs = 100)
        }
        assertTrue(summarizeBenchmark(allFailed).contains("الناجحة: 0 من 12 (0%)"))
    }

    @Test
    fun `unknown task id is counted under unknown category not dropped`() {
        val results = listOf(
            BenchmarkResult("no-such-task", true, stepsUsed = 2, modelCalls = 1, durationMs = 500)
        )
        val summary = summarizeBenchmark(results)
        assertTrue(summary.contains("المهام المنفذة: 1"))
        assertTrue(summary.contains("- غير معروفة: 1 من 1 (100%)"))
        assertFalse(summary.contains("لا توجد نتائج"))
    }
}
