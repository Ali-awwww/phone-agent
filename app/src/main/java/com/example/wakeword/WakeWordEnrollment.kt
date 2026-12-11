package com.example.wakeword

import android.content.Context
import java.io.File
import kotlin.math.sqrt

/**
 * تسجيل عينات صوت علي لتدريب نموذج «يا وكيل» — هيكل جاهزية صادق.
 *
 * لا نموذج وهمي هنا: العينات تُسجَّل محليًا (WAV ‏16kHz أحادي) مع
 * بوابة جودة (مدة/مستوى/تشبع)، وعند اكتمال العدد تصبح «جاهزة
 * للتدريب» خارج الجهاز (openWakeWord). الكاشف يبقى NO_MODEL حتى
 * يُثبَّت نموذج مدرَّب فعليًا ويُقاس على صوت علي.
 */
enum class WakeSampleKind { POSITIVE, NEGATIVE }

data class WakeSample(
    val fileName: String,
    val kind: WakeSampleKind,
    val durationMs: Long,
    val rms: Double,
    val peak: Int,
    val accepted: Boolean,
    val verdictAr: String
)

object WakeSampleQuality {
    const val MIN_DURATION_MS = 600L
    const val MAX_DURATION_MS = 2_500L
    const val MIN_RMS = 300.0
    const val MAX_PEAK = 32_000

    /** حكم جودة نقي قابل للاختبار من إحصاءات العينة. */
    fun verdict(durationMs: Long, rms: Double, peak: Int): Pair<Boolean, String> = when {
        durationMs < MIN_DURATION_MS ->
            false to "قصيرة جدًا — قل «يا وكيل» كاملة بهدوء."
        durationMs > MAX_DURATION_MS ->
            false to "طويلة جدًا — العينة لكلمة التنبيه فقط."
        rms < MIN_RMS ->
            false to "الصوت منخفض — قرّب الهاتف وتكلم بوضوح."
        peak >= MAX_PEAK ->
            false to "الصوت مشبّع — ابتعد قليلًا عن الميكروفون."
        else -> true to "عينة مقبولة."
    }

    fun stats(samples: ShortArray): Pair<Double, Int> {
        if (samples.isEmpty()) return 0.0 to 0
        var sumSquares = 0.0
        var peak = 0
        for (s in samples) {
            val v = s.toInt()
            sumSquares += v.toDouble() * v
            val a = if (v < 0) -v else v
            if (a > peak) peak = a
        }
        return sqrt(sumSquares / samples.size) to peak
    }
}

object WakeEnrollmentGoal {
    const val POSITIVE_TARGET = 20
    const val NEGATIVE_TARGET = 10

    fun progressAr(positiveAccepted: Int, negativeAccepted: Int): String =
        "إيجابية «يا وكيل»: $positiveAccepted/$POSITIVE_TARGET\n" +
            "سلبية (كلام عادي): $negativeAccepted/$NEGATIVE_TARGET"

    fun readyToTrain(positiveAccepted: Int, negativeAccepted: Int): Boolean =
        positiveAccepted >= POSITIVE_TARGET && negativeAccepted >= NEGATIVE_TARGET

    fun readinessAr(positiveAccepted: Int, negativeAccepted: Int): String =
        if (readyToTrain(positiveAccepted, negativeAccepted)) {
            "العينات مكتملة وجاهزة لتدريب نموذج openWakeWord خارج " +
                "الجهاز. الكاشف يبقى بلا نموذج حتى يُثبَّت النموذج " +
                "المدرَّب ويُقاس قبولًا ورفضًا على صوتك."
        } else {
            "سجّل العينات بصوتك في أماكن ومسافات مختلفة. لا كشف " +
                "حقيقي قبل تدريب النموذج — لا نموذج وهمي."
        }
}

/** مخزن العينات: ملفات WAV + فهرس نصي في التخزين الخاص بالتطبيق. */
class WakeSampleStore(context: Context) {
    private val dir = File(context.applicationContext.filesDir, "wakeword_samples")
    private val indexFile = File(dir, "index.tsv")

    fun samples(): List<WakeSample> {
        if (!indexFile.exists()) return emptyList()
        return indexFile.readLines().mapNotNull { line ->
            val p = line.split("\t")
            if (p.size < 7) return@mapNotNull null
            WakeSample(
                fileName = p[0],
                kind = runCatching { WakeSampleKind.valueOf(p[1]) }
                    .getOrNull() ?: return@mapNotNull null,
                durationMs = p[2].toLongOrNull() ?: 0L,
                rms = p[3].toDoubleOrNull() ?: 0.0,
                peak = p[4].toIntOrNull() ?: 0,
                accepted = p[5] == "1",
                verdictAr = p[6]
            )
        }.filter { File(dir, it.fileName).exists() }
    }

    /** يكتب WAV ‏PCM16 ويضيف للفهرس؛ يعيد العينة بحكم جودتها. */
    fun save(kind: WakeSampleKind, pcm: ShortArray, sampleRate: Int = 16_000): WakeSample {
        dir.mkdirs()
        val durationMs = if (sampleRate > 0) pcm.size * 1000L / sampleRate else 0L
        val (rms, peak) = WakeSampleQuality.stats(pcm)
        val (accepted, verdict) = WakeSampleQuality.verdict(durationMs, rms, peak)
        val name = "${kind.name.lowercase()}_${System.currentTimeMillis()}.wav"
        writeWav(File(dir, name), pcm, sampleRate)
        val sample = WakeSample(name, kind, durationMs, rms, peak, accepted, verdict)
        indexFile.appendText(
            listOf(
                name, kind.name, durationMs.toString(),
                rms.toString(), peak.toString(),
                if (accepted) "1" else "0",
                verdict.replace("\t", " ").replace("\n", " ")
            ).joinToString("\t") + "\n"
        )
        return sample
    }

    fun deleteAll() {
        dir.listFiles()?.forEach { it.delete() }
    }

    /** بيان تدريب نصي يصف العينات المقبولة (لمن يدرّب النموذج). */
    fun trainingManifest(): String = buildString {
        appendLine("# wakeword enrollment manifest — hotword: ${WakeWordModelFiles.HOTWORD_AR}")
        appendLine("# format: WAV PCM16 16000Hz mono, app-private storage")
        samples().filter { it.accepted }.forEach {
            appendLine("${it.fileName}\t${it.kind}\t${it.durationMs}ms")
        }
    }

    private fun writeWav(file: File, pcm: ShortArray, sampleRate: Int) {
        val dataBytes = pcm.size * 2
        file.outputStream().buffered().use { out ->
            fun writeIntLE(v: Int) {
                out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
                out.write((v shr 16) and 0xFF); out.write((v shr 24) and 0xFF)
            }
            fun writeShortLE(v: Int) {
                out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
            }
            out.write("RIFF".toByteArray(Charsets.US_ASCII))
            writeIntLE(36 + dataBytes)
            out.write("WAVEfmt ".toByteArray(Charsets.US_ASCII))
            writeIntLE(16); writeShortLE(1); writeShortLE(1)
            writeIntLE(sampleRate); writeIntLE(sampleRate * 2)
            writeShortLE(2); writeShortLE(16)
            out.write("data".toByteArray(Charsets.US_ASCII))
            writeIntLE(dataBytes)
            for (s in pcm) writeShortLE(s.toInt())
        }
    }
}
