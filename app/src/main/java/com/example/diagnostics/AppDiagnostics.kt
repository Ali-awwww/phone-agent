package com.example.diagnostics

import androidx.core.content.edit

import android.content.Context

/**
 * تشخيص احترافي محلي: سجل أعطال (آخر 5) وقياس إقلاع بارد.
 * كل شيء على الجهاز فقط، بلا تقارير خارجية ولا تحليلات.
 * لا يُبتلع أي عطل: المعالج الأصلي يكمل عمله دائمًا.
 *
 * 1.1.0 (تصليب ضد التعطل): السجل اختياري (مفتاح إطفاء ومسح
 * في «صحة الوكيل») ولا يحفظ محتوى حساسًا: اسم صنف الخطأ
 * ومواضع الكود (صنف.طريقة:سطر) فقط — لا رسالة خطأ (قد تحمل
 * نص شاشة/أمر) ولا وسائط. السجلات القديمة تُنقّى عند القراءة.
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
                summary = sanitizeSummary(p[1]),
                stack = sanitizeStack(p.drop(2).joinToString(FIELD_SEP))
            )
        }
    }

    /**
     * تنقية سجل قديم (قبل 1.1.0 كان يحفظ «الصنف: الرسالة»):
     * يُبقى اسم الصنف فقط. ملخص محروس جديد «فئة-كباب: الصنف»
     * يبقى كما هو لأن فئته فيها شرطة لا اسم صنف.
     */
    fun sanitizeSummary(summary: String): String {
        val prefix = summary.substringBefore(": ", summary)
        val looksLikeClass = prefix.isNotBlank() &&
            prefix.none { it == '-' || it == ' ' } &&
            prefix.first().isUpperCase()
        return if (looksLikeClass) prefix else summary
    }

    /** يُبقي أسطر مواضع الكود فقط ويسقط سطر الرسالة الأول. */
    fun sanitizeStack(stack: String): String {
        val frames = stack.lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("at ") }
            .joinToString("\n") { it.removePrefix("at ") }
        // مكدّس حقيقي فيه أسطر مواضع؛ غيره يُترك مقصوصًا كما هو.
        return (frames.ifBlank { stack }).take(MAX_STACK_CHARS)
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

    /** السجل اختياري: مفعّل افتراضيًا ويطفئه علي من صحة الوكيل. */
    fun crashLogEnabled(): Boolean =
        prefs.getBoolean(KEY_CRASH_LOG_ENABLED, true)

    fun setCrashLogEnabled(enabled: Boolean) {
        prefs.edit(commit = true) {
            putBoolean(KEY_CRASH_LOG_ENABLED, enabled)
        }
    }

    fun recordCrash(error: Throwable) {
        if (!crashLogEnabled()) return
        // اسم الصنف ومواضع الكود فقط — لا رسالة خطأ أبدًا.
        val summary = error.javaClass.simpleName
        val stack = error.stackTrace.joinToString("\n") { frame ->
            "${frame.className}.${frame.methodName}:${frame.lineNumber}"
        }.take(CrashLogCodec.MAX_STACK_CHARS)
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

    /**
     * خطأ محروس غير قاتل (مثل حدث وصول شاذ): يُسجَّل بفئته
     * واسم صنفه فقط، مرة كل دقيقة لكل فئة حتى لا يغرق السجل
     * أو يبطئ مسارًا ساخنًا. لا يُبتلع بصمت ولا يُسقط الخدمة.
     */
    fun recordGuarded(category: String, error: Throwable) {
        if (!crashLogEnabled()) return
        val now = System.currentTimeMillis()
        synchronized(guardedLock) {
            val last = lastGuardedAtMs[category] ?: 0L
            if (now - last < GUARDED_THROTTLE_MS) return
            lastGuardedAtMs[category] = now
        }
        val summary = "$category: ${error.javaClass.simpleName}"
        val stack = error.stackTrace.take(8).joinToString("\n") { frame ->
            "${frame.className}.${frame.methodName}:${frame.lineNumber}"
        }
        val updated = CrashLogCodec.append(
            crashes(), CrashRecord(now, summary, stack)
        )
        prefs.edit(commit = true) {
            putString(KEY_CRASHES, CrashLogCodec.encode(updated))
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
        private const val KEY_CRASH_LOG_ENABLED = "crash_log_enabled"
        private const val GUARDED_THROTTLE_MS = 60_000L
        private val guardedLock = Any()
        private val lastGuardedAtMs = mutableMapOf<String, Long>()
        private const val KEY_STARTUP = "startup_samples_ms"
    }
}
