package com.example.executor

import android.content.Context
import androidx.core.content.edit
import java.util.Locale

/**
 * خطة القمة ٤ — قياس سرعة الخطوة (1.0.98): قياس صادق قبل أي
 * تسريع. زمن كل خطوة يُفكَّك لمراحل ويُسجَّل محليًا على الجهاز
 * فقط: مرحلة + مدة بالمللي ثانية، بلا أي محتوى — لا أمر، لا
 * نص شاشة، لا اسم تطبيق، لا نتيجة موصّل. النموذج صاحب القرار
 * دائمًا؛ القياس لا يغيّر أي قرار، والتسريع المرافق (إعادة
 * استخدام ملاحظة التحقق لقرار الخطوة التالية) لا يلغي أي
 * ملاحظة لازمة ولا أي موافقة.
 */
enum class StepPhase(val labelAr: String, val hintAr: String) {
    OBSERVE("ملاحظة الشاشة", "قراءة شجرة الشاشة قبل القرار"),
    MODEL("نداء النموذج", "انتظار قرار النموذج صاحب القرار"),
    EXECUTE("تنفيذ الخطوة", "الفعل نفسه على الهاتف"),
    VERIFY("التحقق", "قراءة الشاشة بعد الخطوة ومقارنتها"),
    WAIT("انتظار", "موافقتك على الحساس وسهم التنفيذ المرئي")
}

data class StepPhaseStats(
    val phase: StepPhase,
    val samples: Int,
    val meanMs: Long,
    val medianMs: Long
)

object StepTiming {

    /** آخر عينات لكل مرحلة — سقف يمنع نموًا بلا حد. */
    const val MAX_SAMPLES_PER_PHASE = 200

    /** مدة شاذة فوق هذا تُرفض (ساعة/تعليق) ولا تلوّث المتوسط. */
    const val MAX_PLAUSIBLE_MS = 600_000L

    /**
     * عمر ملاحظة التحقق الأقصى لإعادة استخدامها في قرار الخطوة
     * التالية بدل التقاط الشجرة من جديد: لحظات، وبعد فتح تطبيق
     * لا إعادة أبدًا (الشاشة ما تزال تستقر).
     */
    const val REUSE_OBSERVATION_MAX_AGE_MS = 1_500L

    fun sanitizeMs(ms: Long): Long? =
        ms.takeIf { it in 0..MAX_PLAUSIBLE_MS }

    fun canReuseObservation(ageMs: Long, openedApp: Boolean): Boolean =
        !openedApp && ageMs in 0..REUSE_OBSERVATION_MAX_AGE_MS

    /**
     * قياس محاكى مصرّح: التقاطات شجرة الشاشة في خطوة ناجحة
     * يليها قرار — قبل: قبل الخطوة + بعدها للتحقق + ملاحظة
     * قرار جديدة. بعد: ملاحظة التحقق نفسها تُسلَّم للقرار.
     * الحقيقي (زمن كل التقاط) يُقاس على هاتف علي في «الاستهلاك».
     */
    fun simulatedTreeCapturesPerDecidedStep(reuse: Boolean): Int =
        if (reuse) 2 else 3

    /**
     * 1.1.14 قياس محاكى مصرّح: التقاطات شجرة كاملة في خطوة
     * محروسة بسهم مرئي وهدف مرقّم — قبل: حارس + سهم + قبل
     * المنفّذ + داخل النقر + بعد المنفّذ + تحقق الحلقة = 6.
     * بعد: حارس (يخدم السهم وقبل المنفّذ) + داخل النقر +
     * بعد المنفّذ (يخدم تحقق الحلقة وقرار التالية) = 3.
     * النقر الداخلي يبقى: يحلّ الهدف من شجرة لحظة اللمس.
     */
    fun simulatedTreeCapturesPerGuardedStep(reuse: Boolean): Int =
        if (reuse) 3 else 6

    /** أقل عينات قبل تسمية أبطأ مرحلة — عينة أو اثنتان صدفة. */
    const val MIN_SAMPLES_FOR_SLOWEST = 3

    /**
     * أبطأ مرحلة مقاسة فعلًا على هاتف علي (بالوسيط، لا
     * المتوسط الذي تجرّه قيمة شاذة)، أو null إن لم تكفِ
     * العينات — لا تسمية بلا قياس.
     */
    fun slowestPhase(stats: List<StepPhaseStats>): StepPhaseStats? =
        stats.filter { it.samples >= MIN_SAMPLES_FOR_SLOWEST }
            .maxByOrNull { it.medianMs }

    /** خطوة عملية واحدة مبنية على أبطأ مرحلة مقاسة. */
    fun slowestAdviceAr(slowest: StepPhaseStats?): String =
        if (slowest == null) {
            "أجمع عينات بعد — بعد " +
                "$MIN_SAMPLES_FOR_SLOWEST خطوات مقاسة على " +
                "الأقل أسمّي أبطأ مرحلة وخطوتها العملية."
        } else {
            "أبطأ مرحلة مقاسة على هاتفك: " +
                "${slowest.phase.labelAr} (وسيط " +
                formatDurationAr(slowest.medianMs) +
                " من ${slowest.samples} عينة). " +
                when (slowest.phase) {
                    StepPhase.MODEL ->
                        "جرّب مستوى قرار أسرع أو مزوّدًا " +
                            "مجانيًا آخر من الإعدادات — " +
                            "النموذج يبقى صاحب القرار."
                    StepPhase.OBSERVE, StepPhase.VERIFY ->
                        "قراءة الشجرة ثقيلة على هذا الهاتف؛ " +
                            "إغلاق تطبيقات الخلفية يخففها، " +
                            "وأنا أعيد استخدام الرصد الطازج " +
                            "بدل التقاط مكرر."
                    StepPhase.EXECUTE ->
                        "الفعل نفسه بطيء — غالبًا التطبيق " +
                            "المستهدف يستقر ببطء؛ لا اختصار " +
                            "آمنًا هنا بلا كسر التحقق."
                    StepPhase.WAIT ->
                        "الانتظار موافقتك على الحساس وسهم " +
                            "التنفيذ المرئي — السماح الدائم " +
                            "لنوع تثق به يقلله، والسهم " +
                            "يُطفأ من الإعدادات إن أردت."
                }
        }

    fun summarize(
        samplesByPhase: Map<StepPhase, List<Long>>
    ): List<StepPhaseStats> = StepPhase.entries.mapNotNull { phase ->
        val samples = samplesByPhase[phase]
            .orEmpty()
            .mapNotNull(::sanitizeMs)
            .takeLast(MAX_SAMPLES_PER_PHASE)
        if (samples.isEmpty()) {
            null
        } else {
            StepPhaseStats(
                phase = phase,
                samples = samples.size,
                meanMs = samples.sum() / samples.size,
                medianMs = medianMs(samples)
            )
        }
    }

    fun medianMs(samples: List<Long>): Long {
        if (samples.isEmpty()) return 0L
        val sorted = samples.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[mid]
        } else {
            (sorted[mid - 1] + sorted[mid]) / 2
        }
    }

    /** «340 مللي» أو «2.4 ث» — أرقام لاتينية معزولة الاتجاه. */
    fun formatDurationAr(ms: Long): String = if (ms < 1_000L) {
        "\u2066$ms\u2069 مللي"
    } else {
        "\u2066" + String.format(Locale.US, "%.1f", ms / 1_000.0) +
            "\u2069 ث"
    }

    /** ترميز عينات مرحلة واحدة: أرقام مفصولة بفواصل فقط. */
    fun encodeSamples(samples: List<Long>): String =
        samples.mapNotNull(::sanitizeMs)
            .takeLast(MAX_SAMPLES_PER_PHASE)
            .joinToString(",")

    fun decodeSamples(raw: String?): List<Long> = raw.orEmpty()
        .split(",")
        .mapNotNull { it.trim().toLongOrNull() }
        .mapNotNull(::sanitizeMs)
        .takeLast(MAX_SAMPLES_PER_PHASE)
}

/**
 * مخزن أزمنة المراحل: ملف تفضيلات خاص، أرقام فقط. يشمله
 * «حذف كل بياناتي» (يعدّ ملفات shared_prefs الفعلية) وتستبعده
 * قواعد النسخ الاحتياطي ككل التفضيلات.
 */
class StepTimingStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun record(phase: StepPhase, durationMs: Long) {
        val clean = StepTiming.sanitizeMs(durationMs) ?: return
        val next = (loadPhase(phase) + clean)
            .takeLast(StepTiming.MAX_SAMPLES_PER_PHASE)
        prefs.edit { putString(key(phase), StepTiming.encodeSamples(next)) }
    }

    fun load(): Map<StepPhase, List<Long>> =
        StepPhase.entries.associateWith(::loadPhase)

    fun clear() {
        prefs.edit { clear() }
    }

    private fun loadPhase(phase: StepPhase): List<Long> =
        StepTiming.decodeSamples(prefs.getString(key(phase), null))

    private fun key(phase: StepPhase): String = "phase_" + phase.name

    private companion object {
        const val PREFS = "step_timing"
    }
}
