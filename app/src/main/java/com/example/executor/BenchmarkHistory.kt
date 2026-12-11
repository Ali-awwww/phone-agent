package com.example.executor

/**
 * سجل تشغيلات قياس الأداء — كود خالص قابل للاختبار.
 *
 * التشغيل يمر بالمسار الحقيقي للأوامر. حيث يوجد معيار حتمي
 * (حزمة/نص ظاهر) يُحسب حكم آلي PASS/FAIL/UNKNOWN من التقاط الشاشة
 * ويعبّئ حكم المستخدم مسبقًا، وحكمه اليدوي النهائي يبقى له ويستطيع
 * تجاوزه؛ يُحفظ الحكمان مع دليل الآلي. تُحفظ التشغيلات سطورًا
 * مفصولة بعلامات جدولة في التفضيلات، بلا بيانات شخصية (معرّف
 * المهمة وأرقام وحزمة ودليل من كلمات المعيار فقط، لا نصوص شاشة خام).
 */
data class BenchmarkRun(
    val taskId: String,
    val startedAtMs: Long,
    val finishedAtMs: Long,
    val succeeded: Boolean,
    val stepsUsed: Int,
    val modelCalls: Int,
    val noteAr: String = "",
    /** الحكم الآلي: PASS/FAIL/UNKNOWN، أو فارغ لسجل قديم بلا تحقق آلي. */
    val autoVerdict: String = "",
    /** دليل الحكم الآلي كما عُرض على المستخدم عند الحكم. */
    val autoEvidenceAr: String = "",
    /** حزمة التطبيق الأمامي الملتقطة عند التحقق، إن عُرفت. */
    val observedPackage: String = ""
) {
    val durationMs: Long get() = (finishedAtMs - startedAtMs).coerceAtLeast(0L)
    fun toResult(): BenchmarkResult =
        BenchmarkResult(taskId, succeeded, stepsUsed, modelCalls, durationMs)
}

object BenchmarkHistoryCodec {
    private const val SEP = "\t"
    private const val MAX_RUNS = 200

    private fun clean(value: String): String =
        value.replace("\t", " ").replace("\n", " ").replace("\r", " ")

    fun encode(runs: List<BenchmarkRun>): String =
        runs.takeLast(MAX_RUNS).joinToString("\n") { r ->
            listOf(
                r.taskId,
                r.startedAtMs.toString(),
                r.finishedAtMs.toString(),
                if (r.succeeded) "1" else "0",
                r.stepsUsed.toString(),
                r.modelCalls.toString(),
                clean(r.noteAr),
                clean(r.autoVerdict),
                clean(r.autoEvidenceAr),
                clean(r.observedPackage)
            ).joinToString(SEP)
        }

    fun decode(raw: String?): List<BenchmarkRun> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val p = line.split(SEP)
            if (p.size < 6) return@mapNotNull null
            val started = p[1].toLongOrNull() ?: return@mapNotNull null
            val finished = p[2].toLongOrNull() ?: return@mapNotNull null
            BenchmarkRun(
                taskId = p[0],
                startedAtMs = started,
                finishedAtMs = finished,
                succeeded = p[3] == "1",
                stepsUsed = p[4].toIntOrNull() ?: 0,
                modelCalls = p[5].toIntOrNull() ?: 0,
                noteAr = p.getOrNull(6) ?: "",
                // أعمدة التحقق الآلي أُضيفت لاحقًا: سجل قديم بلا بها
                // يُقرأ بقيم فارغة لا يُرفض.
                autoVerdict = p.getOrNull(7) ?: "",
                autoEvidenceAr = p.getOrNull(8) ?: "",
                observedPackage = p.getOrNull(9) ?: ""
            )
        }.toList()
    }
}

/** آخر تشغيل لكل مهمة + نسبة نجاح آخر تشغيلات مكتملة المجموعة. */
fun latestRunPerTask(runs: List<BenchmarkRun>): Map<String, BenchmarkRun> =
    runs.groupBy { it.taskId }.mapValues { (_, list) -> list.maxBy { it.finishedAtMs } }

/**
 * درجة المجموعة الحالية: من آخر تشغيل لكل مهمة من الاثنتي عشرة،
 * كم نجح. مهام لم تُشغَّل بعد لا تُحسب نجاحًا ولا فشلًا.
 */
fun benchmarkSuiteScoreAr(runs: List<BenchmarkRun>): String {
    val latest = latestRunPerTask(runs)
    val attempted = BENCHMARK_TASKS.count { latest.containsKey(it.id) }
    val passed = BENCHMARK_TASKS.count { latest[it.id]?.succeeded == true }
    return if (attempted == 0) {
        "لم تُشغَّل أي مهمة قياس بعد (0 من ${BENCHMARK_TASKS.size})."
    } else {
        "آخر تشغيل لكل مهمة: نجح $passed من $attempted مُجرَّبة " +
            "(المجموعة ${BENCHMARK_TASKS.size} مهمة)."
    }
}
