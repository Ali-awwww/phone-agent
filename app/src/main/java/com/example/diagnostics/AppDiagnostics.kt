package com.example.diagnostics

import androidx.core.content.edit

import android.content.Context
import com.example.security.SensitiveDataScrubber

/**
 * تشخيص احترافي محلي: سجل أعطال (آخر 5) وقياس إقلاع بارد.
 * كل شيء على الجهاز فقط، والنصوص تُنقّى من الأسرار قبل الحفظ.
 * لا يُبتلع أي عطل: المعالج الأصلي يكمل عمله دائمًا.
 */
data class CrashRecord(
    val atMs: Long,
    val summary: String,
    val stack: String
)

object CrashLogCodec {
    const val MAX_RECORDS = 5
    private const val RECORD_SEP = "\n@@@CRASH@@@\n"
    private const val FIELD_SEP = "\n@@@\n"
    const val MAX_STACK_CHARS = 4_000

    fun encode(records: List<CrashRecord>): String =
        records.takeLast(MAX_RECORDS).joinToString(RECORD_SEP) {
            "${it.atMs}$FIELD_SEP${it.summary}$FIELD_SEP${it.stack.take(MAX_STACK_CHARS)}"
        }

    fun decode(raw: String?): List<CrashRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(RECORD_SEP).mapNotNull { chunk ->
            val p = chunk.split(FIELD_SEP)
            if (p.size < 3) return@mapNotNull null
            CrashRecord(
                atMs = p[0].toLongOrNull() ?: return@mapNotNull null,
                summary = p[1],
                stack = p.drop(2).joinToString(FIELD_SEP)
            )
        }
    }

    fun append(existing: List<CrashRecord>, record: CrashRecord): List<CrashRecord> =
        (existing + record).takeLast(MAX_RECORDS)

    /**
     * 1.0.60: احتفاظ بالبيانات — يُبقي الأعطال عند الحد أو
     * أحدث منه ويعيد (الباقي، عدد المحذوف فعلًا).
     */
    fun pruneOlderThan(
        records: List<CrashRecord>,
        cutoffMs: Long
    ): Pair<List<CrashRecord>, Int> {
        val kept = records.filter { it.atMs >= cutoffMs }
        return kept to (records.size - kept.size)
    }
}

object StartupMetrics {
    const val MAX_SAMPLES = 10

    fun appendSample(existing: List<Long>, sampleMs: Long): List<Long> =
        (existing + sampleMs.coerceAtLeast(0L)).takeLast(MAX_SAMPLES)

    fun median(samples: List<Long>): Long? {
        if (samples.isEmpty()) return null
        val sorted = samples.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid]
        else (sorted[mid - 1] + sorted[mid]) / 2
    }

    fun summaryAr(samples: List<Long>): String {
        if (samples.isEmpty()) return "لا قياسات إقلاع بعد."
        val last = samples.last()
        val med = median(samples) ?: last
        return "آخر إقلاع بارد: $last مللي ثانية • الوسيط: $med " +
            "(${samples.size} قياسات)"
    }
}

class DiagnosticsStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun crashes(): List<CrashRecord> =
        CrashLogCodec.decode(prefs.getString(KEY_CRASHES, null))

    fun recordCrash(error: Throwable) {
        val summary = SensitiveDataScrubber.scrub(
            "${error.javaClass.simpleName}: ${error.message ?: ""}"
        )
        val stack = SensitiveDataScrubber.scrub(
            error.stackTraceToString()
        ).take(CrashLogCodec.MAX_STACK_CHARS)
        val updated = CrashLogCodec.append(
            crashes(),
            CrashRecord(System.currentTimeMillis(), summary, stack)
        )
        prefs.edit(commit = true) {
            putString(KEY_CRASHES, CrashLogCodec.encode(updated))
        }
        // التوافق مع مفتاح الشريحة 3 القديم.
        prefs.edit(commit = true) {
            putString("last_crash", "$summary @ ${System.currentTimeMillis()}")
        }
    }

    fun clearCrashes() {
        prefs.edit(commit = true) {
            remove(KEY_CRASHES)
            remove("last_crash")
        }
    }

    /**
     * 1.0.60: حذف الأعطال الأقدم من حد الاحتفاظ، ويعيد عدد ما
     * حُذف فعلًا. مفتاح last_crash القديم يُزال إن كان أقدم من
     * الحد أيضًا (لا يُحسب في العدد حتى لا يتضاعف).
     */
    fun pruneCrashesOlderThan(cutoffMs: Long): Int {
        val (kept, removed) = CrashLogCodec.pruneOlderThan(crashes(), cutoffMs)
        val legacyTs = prefs.getString("last_crash", null)
            ?.substringAfterLast(" @ ")?.toLongOrNull()
        // commit مقصود: سجل الأعطال يجب أن ينجو من موت العملية نفسه.
        prefs.edit(commit = true) {
            if (kept.isEmpty()) {
                remove(KEY_CRASHES)
            } else {
                putString(KEY_CRASHES, CrashLogCodec.encode(kept))
            }
            if (legacyTs != null && legacyTs < cutoffMs) {
                remove("last_crash")
            }
        }
        return removed
    }

    fun startupSamples(): List<Long> =
        prefs.getString(KEY_STARTUP, null)
            ?.split(",")?.mapNotNull { it.toLongOrNull() } ?: emptyList()

    fun recordStartup(sampleMs: Long) {
        val updated = StartupMetrics.appendSample(startupSamples(), sampleMs)
        prefs.edit {
            putString(KEY_STARTUP, updated.joinToString(","))
        }
    }

    companion object {
        // نفس ملف الشريحة 3 حتى يبقى last_crash في مكانه.
        const val PREFS = "task_survival"
        private const val KEY_CRASHES = "crash_log_v1"
        private const val KEY_STARTUP = "startup_samples_ms"
    }
}
