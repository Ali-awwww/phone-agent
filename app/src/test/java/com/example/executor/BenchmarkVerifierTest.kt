package com.example.executor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * اختبارات التحقق الآلي الحتمي لمهام القياس — كود خالص بلا أندرويد.
 * القاعدة: PASS فقط حيث يثبت المعيار حالة النهاية، وUNKNOWN حيث لا
 * معيار حتميًا أو لا دليل ملتقطًا — لا نجاح مدّعى.
 */
class BenchmarkVerifierTest {

    private val own = "com.example.phoneagent"

    private fun task(id: String): BenchmarkTask =
        BENCHMARK_TASKS.single { it.id == id }

    private fun obs(
        pkg: String,
        texts: List<String>,
        atMs: Long = 5_000L
    ) = BenchmarkObservation(pkg, texts, atMs)

    // ---- تغطية المعايير ----

    @Test
    fun `only sensible tasks carry a deterministic criterion`() {
        val withCriterion = BENCHMARK_TASKS
            .filter { it.expectation.hasCriterion }
            .map { it.id }
            .toSet()
        assertEquals(
            setOf(
                "open-app-search",
                "settings-toggle-dark-mode",
                "set-alarm",
                "scroll-find-item",
                "adjust-brightness"
            ),
            withCriterion
        )
        val sufficient = BENCHMARK_TASKS
            .filter { it.expectation.sufficientForPass && it.expectation.hasCriterion }
            .map { it.id }
            .toSet()
        assertEquals(
            setOf("open-app-search", "set-alarm", "scroll-find-item"),
            sufficient
        )
    }

    // ---- PASS ----

    @Test
    fun `weather search passes in browser with arabic weather text`() {
        val v = verifyBenchmark(
            task("open-app-search"),
            obs("com.android.chrome", listOf("الطقس اليوم", "مشمس 30°")),
            ownPackage = own
        )
        assertEquals(BenchmarkAutoVerdict.PASS, v.verdict)
        assertEquals("com.android.chrome", v.observedPackage)
        assertTrue(v.evidenceAr.contains("الطقس"))
    }

    @Test
    fun `weather search passes with english variant in another browser`() {
        val v = verifyBenchmark(
            task("open-app-search"),
            obs("org.mozilla.firefox", listOf("Weather today", "Sunny")),
            ownPackage = own
        )
        assertEquals(BenchmarkAutoVerdict.PASS, v.verdict)
    }

    @Test
    fun `alarm passes with arabic-indic digits normalized`() {
        val v = verifyBenchmark(
            task("set-alarm"),
            obs("com.google.android.deskclock", listOf("المنبهات", "٧:٠٠ ص")),
            ownPackage = own
        )
        assertEquals(BenchmarkAutoVerdict.PASS, v.verdict)
    }

    @Test
    fun `about phone passes only with in-page detail`() {
        val v = verifyBenchmark(
            task("scroll-find-item"),
            obs(
                "com.android.settings",
                listOf("حول الهاتف", "إصدار أندرويد", "14")
            ),
            ownPackage = own
        )
        assertEquals(BenchmarkAutoVerdict.PASS, v.verdict)
        assertEquals(2, v.matchedTexts.size)
    }

    // ---- FAIL ----

    @Test
    fun `wrong foreground package fails`() {
        val v = verifyBenchmark(
            task("open-app-search"),
            obs("com.whatsapp", listOf("الطقس اليوم")),
            ownPackage = own
        )
        assertEquals(BenchmarkAutoVerdict.FAIL, v.verdict)
        assertTrue(v.evidenceAr.contains("com.whatsapp"))
    }

    @Test
    fun `missing required text on captured screen fails`() {
        val v = verifyBenchmark(
            task("set-alarm"),
            obs("com.google.android.deskclock", listOf("المنبهات", "8:30 ص")),
            ownPackage = own
        )
        assertEquals(BenchmarkAutoVerdict.FAIL, v.verdict)
        assertEquals(1, v.missingTextGroups.size)
    }

    @Test
    fun `about phone label in settings list alone fails the in-page group`() {
        val v = verifyBenchmark(
            task("scroll-find-item"),
            obs(
                "com.android.settings",
                listOf("الإعدادات", "حول الهاتف", "البطارية")
            ),
            ownPackage = own
        )
        assertEquals(BenchmarkAutoVerdict.FAIL, v.verdict)
    }

    // ---- UNKNOWN: لا ادعاء ----

    @Test
    fun `task without deterministic criterion is unknown even on matching screen`() {
        val v = verifyBenchmark(
            task("create-reminder"),
            obs(own, listOf("ذكّرني بعد ساعة أن أشرب الماء")),
            ownPackage = own
        )
        assertEquals(BenchmarkAutoVerdict.UNKNOWN, v.verdict)
        assertTrue(v.evidenceAr.contains("لا معيار حتميًا"))
    }

    @Test
    fun `own app capture is unknown never a false pass`() {
        // شاشة القياس نفسها تحوي كلمات المعيار — لا تصلح دليلًا.
        val v = verifyBenchmark(
            task("open-app-search"),
            obs(own, listOf("افتح تطبيق المتصفح وابحث عن حالة الطقس اليوم")),
            ownPackage = own
        )
        assertEquals(BenchmarkAutoVerdict.UNKNOWN, v.verdict)
    }

    @Test
    fun `no capture is unknown`() {
        val v = verifyBenchmark(task("set-alarm"), null, ownPackage = own)
        assertEquals(BenchmarkAutoVerdict.UNKNOWN, v.verdict)
    }

    @Test
    fun `empty capture is unknown not fail`() {
        val v = verifyBenchmark(
            task("set-alarm"),
            obs("", emptyList()),
            ownPackage = own
        )
        assertEquals(BenchmarkAutoVerdict.UNKNOWN, v.verdict)
    }

    @Test
    fun `matching package but no captured texts is unknown not fail`() {
        val v = verifyBenchmark(
            task("set-alarm"),
            obs("com.google.android.deskclock", emptyList()),
            ownPackage = own
        )
        assertEquals(BenchmarkAutoVerdict.UNKNOWN, v.verdict)
    }

    @Test
    fun `unknown package is unknown even if text matches`() {
        val v = verifyBenchmark(
            task("open-app-search"),
            obs("", listOf("الطقس اليوم")),
            ownPackage = own
        )
        assertEquals(BenchmarkAutoVerdict.UNKNOWN, v.verdict)
    }

    // ---- شروط ضرورية غير كافية ----

    @Test
    fun `dark mode label present is unknown not pass`() {
        val v = verifyBenchmark(
            task("settings-toggle-dark-mode"),
            obs("com.android.settings", listOf("الشاشة", "الوضع الليلي")),
            ownPackage = own
        )
        assertEquals(BenchmarkAutoVerdict.UNKNOWN, v.verdict)
        assertTrue(v.evidenceAr.contains("لا يثبت"))
    }

    @Test
    fun `dark mode screen never reached fails`() {
        val v = verifyBenchmark(
            task("settings-toggle-dark-mode"),
            obs("com.android.settings", listOf("الشبكة والإنترنت", "البطارية")),
            ownPackage = own
        )
        assertEquals(BenchmarkAutoVerdict.FAIL, v.verdict)
    }

    @Test
    fun `brightness label present is unknown not pass`() {
        val v = verifyBenchmark(
            task("adjust-brightness"),
            obs("com.android.settings", listOf("Brightness level")),
            ownPackage = own
        )
        assertEquals(BenchmarkAutoVerdict.UNKNOWN, v.verdict)
    }

    // ---- اختيار الالتقاط ----

    @Test
    fun `retained other-app capture beats fresh own-app capture`() {
        val fresh = obs(own, listOf("قياس الأداء المرجعي"), atMs = 9_000L)
        val retained = obs("com.android.chrome", listOf("الطقس"), atMs = 5_000L)
        val picked = selectBenchmarkObservation(
            fresh, retained, pendingStartedAtMs = 1_000L, ownPackage = own
        )
        assertEquals(retained, picked)
    }

    @Test
    fun `stale retained capture from before this run is ignored`() {
        val fresh = obs(own, listOf("قياس الأداء"), atMs = 9_000L)
        val retained = obs("com.android.chrome", listOf("الطقس"), atMs = 500L)
        val picked = selectBenchmarkObservation(
            fresh, retained, pendingStartedAtMs = 1_000L, ownPackage = own
        )
        assertEquals(fresh, picked)
    }

    @Test
    fun `fresh other-app capture beats retained`() {
        val fresh = obs("com.android.chrome", listOf("الطقس"), atMs = 9_000L)
        val retained = obs("com.android.chrome", listOf("أخبار"), atMs = 5_000L)
        val picked = selectBenchmarkObservation(
            fresh, retained, pendingStartedAtMs = 1_000L, ownPackage = own
        )
        assertEquals(fresh, picked)
    }

    // ---- السجل ----

    @Test
    fun `history round trips auto verdict and evidence`() {
        val runs = listOf(
            BenchmarkRun(
                taskId = "set-alarm",
                startedAtMs = 1_000L,
                finishedAtMs = 9_000L,
                succeeded = false,
                stepsUsed = 3,
                modelCalls = 2,
                autoVerdict = "PASS",
                autoEvidenceAr = "ظهر النص المطلوب «7:00».",
                observedPackage = "com.google.android.deskclock"
            )
        )
        // حكم علي اليدوي (فشل) يبقى كما هو رغم الآلي PASS — تجاوز مسجل.
        assertEquals(runs, BenchmarkHistoryCodec.decode(
            BenchmarkHistoryCodec.encode(runs)
        ))
    }

    @Test
    fun `old history lines without auto columns still decode`() {
        val old = "set-alarm\t1000\t9000\t1\t3\t2\tملاحظة"
        val decoded = BenchmarkHistoryCodec.decode(old)
        assertEquals(1, decoded.size)
        assertEquals("", decoded[0].autoVerdict)
        assertEquals("", decoded[0].autoEvidenceAr)
        assertTrue(decoded[0].succeeded)
    }

    @Test
    fun `auto verdict labels`() {
        assertEquals("ناجح", benchmarkAutoVerdictLabelAr("PASS"))
        assertEquals("فاشل", benchmarkAutoVerdictLabelAr("FAIL"))
        assertEquals("غير حاسم", benchmarkAutoVerdictLabelAr("UNKNOWN"))
        assertNull(benchmarkAutoVerdictLabelAr(""))
    }

    @Test
    fun `expectation summary is honest per task kind`() {
        assertTrue(
            benchmarkExpectationSummaryAr(task("create-reminder"))
                .contains("لا معيار حتميًا")
        )
        assertTrue(
            benchmarkExpectationSummaryAr(task("settings-toggle-dark-mode"))
                .contains("شرط ضروري فقط")
        )
        assertTrue(
            benchmarkExpectationSummaryAr(task("open-app-search"))
                .contains("يعبّئ الحكم مسبقًا")
        )
    }
}
