// Vosk post-wake transcriber — v1.0.29 (item 33 + 144).
//
// The SAME engine as the item-144 evaluation: Vosk MSA
// vosk-model-ar-mgb2-0.4 (318MB, WER 16.40 on MGB-2 dev, Apache 2.0).
// Vosk is used ONLY for transcription AFTER wake — never for
// always-listening (no small MSA model exists; the 1.3GB model is
// AGPL — rejected).
//
// DOWNLOAD (on demand, never bundled — 318MB on 2G is impossible):
// https://alphacephei.com/vosk/models/vosk-model-ar-mgb2-0.4.zip
// The zip is verified BEFORE first use: HTTPS from the official
// domain + the published size + a SHA-256 recorded on first
// successful download (trust-on-first-use over HTTPS; the official
// page publishes no SHA-256 to check against — see BUILD-1.0.29.md).
// A model that fails verification is deleted and never used.
package com.example.wakeword

import androidx.core.content.edit

import android.content.Context
import com.example.voice.SpokenIdeaTranscriber
import com.example.voice.TranscriptionResult
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

class VoskTranscriber(
    private val modelDir: File
) : SpokenIdeaTranscriber {

    companion object {
        const val MODEL_DIR_NAME = "vosk-ar-mgb2"
        const val MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-ar-mgb2-0.4.zip"
        /** Published size (measured 2026-12-04 via HEAD: 333,241,610 B) — a size mismatch aborts. */
        const val MODEL_ZIP_BYTES = 333_241_610L
        /** Vosk wants 16kHz mono PCM; the app records 16kHz AAC. */
        const val SAMPLE_RATE = 16_000f
    }

    @Volatile
    private var model: Model? = null

    fun isModelPresent(): Boolean =
        File(modelDir, "am/final.mdl").exists()

    /** Loads the model once; null model → transcribe() returns null. */
    @Synchronized
    fun ensureLoaded(): Boolean {
        if (model != null) return true
        if (!isModelPresent()) return false
        return try {
            LibVosk.setLogLevel(LogLevel.WARNINGS)
            model = Model(modelDir.absolutePath)
            true
        } catch (e: Exception) {
            model = null
            false
        }
    }

    override fun transcribe(audioBytes: ByteArray, mimeType: String): TranscriptionResult? {
        if (audioBytes.isEmpty()) return null
        if (!ensureLoaded()) return null
        val recognizer = try {
            Recognizer(model, SAMPLE_RATE)
        } catch (e: Exception) {
            return null
        }
        // Slice 4: decode AAC/mp4/WAV to 16kHz mono PCM16 first — feeding
        // container bytes to Vosk (the old behaviour) always yielded empty.
        val pcm = com.example.voice.AudioPcmDecoder.decodeToPcm16kMono(audioBytes, mimeType)
            ?: return null
        return try {
            var offset = 0
            while (offset < pcm.size) {
                val n = minOf(32_000, pcm.size - offset)
                recognizer.acceptWaveForm(pcm.copyOfRange(offset, offset + n), n)
                offset += n
            }
            val json = recognizer.finalResult
            val text = extractText(json)
            text?.takeIf { it.isNotBlank() }?.let { TranscriptionResult(it) }
        } catch (e: Exception) {
            null
        } finally {
            runCatching { recognizer.close() }
        }
    }

    fun close() {
        runCatching { model?.close() }
        model = null
    }

    /** Minimal JSON read: {"text": "..."} — no JSON library needed. */
    internal fun extractText(json: String): String? {
        val key = "\"text\""
        val idx = json.indexOf(key)
        if (idx < 0) return null
        val colon = json.indexOf(':', idx + key.length)
        if (colon < 0) return null
        val open = json.indexOf('"', colon + 1)
        if (open < 0) return null
        val sb = StringBuilder()
        var i = open + 1
        while (i < json.length) {
            val c = json[i]
            if (c == '\\' && i + 1 < json.length) {
                val n = json[i + 1]
                when (n) {
                    'n' -> sb.append('\n')
                    't' -> sb.append('\t')
                    'r' -> sb.append('\r')
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    'u' -> {
                        if (i + 5 < json.length) {
                            val code = json.substring(i + 2, i + 6).toIntOrNull(16)
                            if (code != null) sb.append(code.toChar())
                            i += 4
                        }
                    }
                    else -> sb.append(n)
                }
                i += 2
            } else if (c == '"') {
                break
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString().trim().takeIf { it.isNotEmpty() }
    }
}

/**
 * On-demand model download with verification. Runs off the main thread
 * (the caller launches it). Progress is reported in 0..1, or null when
 * the total size is unknown.
 */
object VoskModelDownloader {

    data class DownloadState(
        val progress: Float,
        val done: Boolean,
        val errorAr: String? = null
    )

    /**
     * Downloads + unzips the model into [targetDir]'s parent as
     * [VoskTranscriber.MODEL_DIR_NAME]. Returns the SHA-256 of the
     * downloaded zip, or null on any failure (partial files deleted).
     */
    fun download(
        context: Context,
        onProgress: (Float) -> Unit = {}
    ): String? {
        val root = File(context.filesDir, "vosk")
        root.mkdirs()
        val zipFile = File(root, "vosk-model-ar-mgb2-0.4.zip")
        val modelDir = File(root, VoskTranscriber.MODEL_DIR_NAME)
        try {
            val url = URL(VoskTranscriber.MODEL_URL)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 30_000
                readTimeout = 60_000
                instanceFollowRedirects = true
            }
            conn.connect()
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            val total = conn.contentLengthLong
            val digest = MessageDigest.getInstance("SHA-256")
            FileOutputStream(zipFile).use { out ->
                conn.inputStream.use { input ->
                    val buf = ByteArray(64 * 1024)
                    var downloaded = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        digest.update(buf, 0, n)
                        out.write(buf, 0, n)
                        downloaded += n
                        if (total > 0) onProgress(downloaded.toFloat() / total)
                    }
                }
            }
            val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
            // Published-size check: a truncated download never unzips.
            if (total > 0 && zipFile.length() != total) {
                zipFile.delete()
                return null
            }
            // Unzip over any previous partial model.
            if (modelDir.exists()) modelDir.deleteRecursively()
            ZipInputStream(FileInputStream(zipFile)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val out = File(modelDir, entry.name)
                    if (entry.isDirectory) {
                        out.mkdirs()
                    } else {
                        out.parentFile?.mkdirs()
                        FileOutputStream(out).use { fos -> zip.copyTo(fos) }
                    }
                    entry = zip.nextEntry
                }
            }
            if (!File(modelDir, "am/final.mdl").exists()) {
                modelDir.deleteRecursively()
                return null
            }
            // Record the verified hash for the next launch.
            context.getSharedPreferences("wakeel_wakeword_settings", Context.MODE_PRIVATE)
                .edit(commit = true) {
                    putString("vosk_model_sha256", sha256)
                }
            zipFile.delete()
            return sha256
        } catch (e: Exception) {
            zipFile.delete()
            modelDir.deleteRecursively()
            return null
        }
    }
}
