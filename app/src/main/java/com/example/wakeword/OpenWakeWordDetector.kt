// openWakeWord detector — v1.0.29 (item 33).
//
// Real plumbing, gated on the trained model (see WakeWordDetector.kt):
// AudioRecord 16kHz mono → 80ms frames → log-mel spectrogram (96 bins,
// 25ms window, 10ms hop, per openWakeWord's documented preprocessing)
// → embedding ONNX session → wakeword ONNX session → score ≥ threshold.
//
// VALIDATION GATE: the mel preprocessing constants and the session
// input/output shapes are read from the exported models where possible
// (input names come from session metadata), but the end-to-end chain
// — mel → embedding → score — can only be validated against the
// TRAINED model with Ali's voice. Until that voice test passes, the
// detector stays in NO_MODEL and never holds the microphone. Do not
// "fix" a shape mismatch by guessing: the training export defines it.
package com.example.wakeword

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sqrt

class OpenWakeWordDetector(
    private val modelsDir: File,
    private val sampleRate: Int = SAMPLE_RATE,
    // 1.1.4: حساسية علي المختارة؛ الافتراضية هي العتبة السابقة.
    private val scoreThreshold: Float = WakeWordModelFiles.SCORE_THRESHOLD
) : WakeWordDetector {

    companion object {
        const val SAMPLE_RATE = 16_000
        /** 80ms frame — openWakeWord's frame size. */
        const val FRAME_SAMPLES = 1280
        /** Mel bins — openWakeWord uses 96. */
        const val MEL_BINS = 96
        /** 25ms analysis window. */
        const val WINDOW_SAMPLES = 400
        /** 10ms hop. */
        const val HOP_SAMPLES = 160
        /** FFT size (next power of two ≥ window). */
        const val FFT_SIZE = 512
        /** Embedding context: how many mel frames feed one embedding. */
        const val EMBEDDING_FRAMES = 76
    }

    @Volatile
    override var status: WakeWordStatus = WakeWordStatus.DISABLED
        private set

    @Volatile
    override var lastError: String? = null
        private set

    private var captureThread: Thread? = null
    @Volatile
    private var running = false

    private fun modelFile(name: String): File = File(modelsDir, name)

    /** True only when BOTH exported models are present on disk. */
    fun isModelPresent(): Boolean =
        modelFile(WakeWordModelFiles.EMBEDDING_MODEL).exists() &&
            modelFile(WakeWordModelFiles.WAKEWORD_MODEL).exists()

    override fun start(onWake: () -> Unit): Boolean {
        if (running) return true
        if (!isModelPresent()) {
            status = WakeWordStatus.NO_MODEL
            lastError = "نموذج «يا وكيل» غير موجود بعد — يحتاج تسجيل صوتك أولاً."
            return false
        }
        lastError = null
        running = true
        status = WakeWordStatus.LISTENING
        captureThread = Thread({
            try {
                runCaptureLoop(onWake)
            } catch (e: Exception) {
                lastError = e.message
                status = WakeWordStatus.ERROR
            } finally {
                running = false
                if (status == WakeWordStatus.LISTENING) status = WakeWordStatus.DISABLED
            }
        }, "wakeword-capture").also { it.start() }
        return true
    }

    override fun stop() {
        running = false
        captureThread?.interrupt()
        captureThread = null
        status = WakeWordStatus.DISABLED
    }

    // إذن RECORD_AUDIO تتحقق منه WakeWordService قبل بدء الكاشف.
    @android.annotation.SuppressLint("MissingPermission")
    private fun runCaptureLoop(onWake: () -> Unit) {
        val env = OrtEnvironment.getEnvironment()
        val embeddingSession = env.createSession(
            modelFile(WakeWordModelFiles.EMBEDDING_MODEL).absolutePath,
            OrtSession.SessionOptions()
        )
        val wakewordSession = env.createSession(
            modelFile(WakeWordModelFiles.WAKEWORD_MODEL).absolutePath,
            OrtSession.SessionOptions()
        )
        val mel = LogMelSpectrogram(sampleRate)
        val audioRecord = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(FRAME_SAMPLES * 4)
        )
        try {
            audioRecord.startRecording()
            val frame = ShortArray(FRAME_SAMPLES)
            // Rolling mel frames; one embedding per EMBEDDING_FRAMES.
            val melWindow = ArrayDeque<FloatArray>()
            val embeddingWindow = ArrayDeque<FloatArray>()
            var lastWakeMs = 0L
            while (running) {
                val read = audioRecord.read(frame, 0, FRAME_SAMPLES)
                if (read <= 0) continue
                val pcm = FloatArray(read) { i -> frame[i] / 32768f }
                for (melFrame in mel.frames(pcm)) {
                    melWindow.addLast(melFrame)
                    if (melWindow.size > EMBEDDING_FRAMES) melWindow.removeFirst()
                    if (melWindow.size < EMBEDDING_FRAMES) continue
                    val embedding = runEmbedding(embeddingSession, melWindow)
                        ?: continue
                    embeddingWindow.addLast(embedding)
                    if (embeddingWindow.size > 16) embeddingWindow.removeFirst()
                    if (embeddingWindow.size < 16) continue
                    val score = runWakeword(wakewordSession, embeddingWindow)
                    if (score != null && score >= scoreThreshold) {
                        val now = System.currentTimeMillis()
                        if (now - lastWakeMs >= WakeWordModelFiles.WAKE_COOLDOWN_MS) {
                            lastWakeMs = now
                            onWake()
                        }
                        embeddingWindow.clear()
                    }
                }
            }
        } finally {
            runCatching { audioRecord.stop() }
            runCatching { audioRecord.release() }
            runCatching { embeddingSession.close() }
            runCatching { wakewordSession.close() }
        }
    }

    private fun runEmbedding(
        session: OrtSession,
        melWindow: ArrayDeque<FloatArray>
    ): FloatArray? {
        // Input name from the exported model itself — never hardcoded.
        val inputName = session.inputNames.firstOrNull() ?: return null
        val flat = FloatArray(MEL_BINS * EMBEDDING_FRAMES)
        melWindow.forEachIndexed { fi, frame ->
            frame.copyInto(flat, fi * MEL_BINS)
        }
        val env = OrtEnvironment.getEnvironment()
        val tensor = OnnxTensor.createTensor(
            env,
            FloatBuffer.wrap(flat),
            longArrayOf(1, MEL_BINS.toLong(), EMBEDDING_FRAMES.toLong())
        )
        return try {
            val result = session.run(mapOf(inputName to tensor))
            val out = result[0].value
            val arr = when (out) {
                is Array<*> -> (out.firstOrNull() as? FloatArray)
                is FloatArray -> out
                else -> null
            }
            result.close()
            arr
        } catch (e: Exception) {
            lastError = e.message
            null
        } finally {
            tensor.close()
        }
    }

    private fun runWakeword(
        session: OrtSession,
        embeddings: ArrayDeque<FloatArray>
    ): Float? {
        val inputName = session.inputNames.firstOrNull() ?: return null
        val dim = embeddings.firstOrNull()?.size ?: return null
        val flat = FloatArray(dim * embeddings.size)
        embeddings.forEachIndexed { ei, emb -> emb.copyInto(flat, ei * dim) }
        val env = OrtEnvironment.getEnvironment()
        val tensor = OnnxTensor.createTensor(
            env,
            FloatBuffer.wrap(flat),
            longArrayOf(1, embeddings.size.toLong(), dim.toLong())
        )
        return try {
            val result = session.run(mapOf(inputName to tensor))
            val out = result[0].value
            val score = when (out) {
                is Array<*> -> (out.firstOrNull() as? FloatArray)?.firstOrNull()
                    ?: (out.firstOrNull() as? Array<*>)?.firstOrNull() as? Float
                is FloatArray -> out.firstOrNull()
                is Float -> out
                else -> null
            }
            result.close()
            score
        } catch (e: Exception) {
            lastError = e.message
            null
        } finally {
            tensor.close()
        }
    }
}

/**
 * Log-mel spectrogram, per openWakeWord's documented preprocessing:
 * 16kHz, Hann window 25ms, hop 10ms, 96 mel bins (0–8kHz), log floor.
 * Pure Kotlin — no native dependency. The FFT is radix-2.
 */
class LogMelSpectrogram(private val sampleRate: Int) {

    private val fftSize = OpenWakeWordDetector.FFT_SIZE
    private val window = FloatArray(OpenWakeWordDetector.WINDOW_SAMPLES) { i ->
        (0.5f * (1f - cos(2f * PI.toFloat() * i / (OpenWakeWordDetector.WINDOW_SAMPLES - 1)))).toFloat()
    }
    private val melFilterbank: Array<FloatArray> = buildMelFilterbank()

    // Rolling PCM across 80ms frames so hops align to 10ms.
    private val pcmBuffer = ArrayDeque<Float>()
    private var samplesConsumed = 0

    /** Splits 80ms of PCM into its 10ms-hop mel frames (8 per call). */
    fun frames(pcm: FloatArray): List<FloatArray> {
        pcm.forEach { pcmBuffer.addLast(it) }
        val out = mutableListOf<FloatArray>()
        while (pcmBuffer.size - samplesConsumed >= OpenWakeWordDetector.WINDOW_SAMPLES) {
            val win = FloatArray(OpenWakeWordDetector.WINDOW_SAMPLES) { i ->
                pcmBuffer.elementAt(samplesConsumed + i) * window[i]
            }
            out.add(melFrame(win))
            samplesConsumed += OpenWakeWordDetector.HOP_SAMPLES
        }
        while (samplesConsumed > 0 && pcmBuffer.isNotEmpty()) {
            pcmBuffer.removeFirst()
            samplesConsumed--
        }
        return out
    }

    private fun melFrame(windowed: FloatArray): FloatArray {
        val re = FloatArray(fftSize)
        val im = FloatArray(fftSize)
        windowed.copyInto(re)
        fft(re, im)
        val power = FloatArray(fftSize / 2 + 1) { k ->
            re[k] * re[k] + im[k] * im[k]
        }
        return FloatArray(OpenWakeWordDetector.MEL_BINS) { m ->
            val filter = melFilterbank[m]
            var sum = 0f
            for (k in filter.indices) sum += filter[k] * power[k]
            ln(sum.coerceAtLeast(1e-6f))
        }
    }

    private fun buildMelFilterbank(): Array<FloatArray> {
        val bins = OpenWakeWordDetector.MEL_BINS
        val fftBins = fftSize / 2 + 1
        fun hzToMel(hz: Float): Float = 2595f * kotlin.math.log10(1f + hz / 700f)
        fun melToHz(mel: Float): Float = 700f * (10f.pow(mel / 2595f) - 1f)
        val minMel = hzToMel(0f)
        val maxMel = hzToMel(sampleRate / 2f)
        val points = FloatArray(bins + 2) { i ->
            melToHz(minMel + (maxMel - minMel) * i / (bins + 1))
        }
        return Array(bins) { m ->
            FloatArray(fftBins) { k ->
                val freq = k * sampleRate.toFloat() / fftSize
                val left = points[m]
                val center = points[m + 1]
                val right = points[m + 2]
                when {
                    freq < left || freq > right -> 0f
                    freq <= center -> (freq - left) / (center - left)
                    else -> (right - freq) / (right - center)
                }
            }
        }
    }

    /** Iterative radix-2 FFT (in place, real + imaginary parts). */
    private fun fft(re: FloatArray, im: FloatArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val angle = -2f * PI.toFloat() / len
            val wr = cos(angle)
            val wi = kotlin.math.sin(angle)
            var i = 0
            while (i < n) {
                var wRe = 1f
                var wIm = 0f
                for (k in 0 until len / 2) {
                    val uRe = re[i + k]
                    val uIm = im[i + k]
                    val vRe = re[i + k + len / 2] * wRe - im[i + k + len / 2] * wIm
                    val vIm = re[i + k + len / 2] * wIm + im[i + k + len / 2] * wRe
                    re[i + k] = uRe + vRe
                    im[i + k] = uIm + vIm
                    re[i + k + len / 2] = uRe - vRe
                    im[i + k + len / 2] = uIm - vIm
                    val nextWRe = wRe * wr - wIm * wi
                    wIm = wRe * wi + wIm * wr
                    wRe = nextWRe
                }
                i += len
            }
            len = len shl 1
        }
        // Normalise by sqrt(n) so magnitudes stay in a sane range.
        val scale = 1f / sqrt(n.toFloat())
        for (i in re.indices) {
            re[i] *= scale
            im[i] *= scale
        }
    }

    private fun Float.pow(exp: Float): Float =
        kotlin.math.exp(exp * ln(this)).toFloat()
}
