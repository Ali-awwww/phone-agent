package com.example.voice

import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Slice 4: decode recorded audio (AAC/mp4 from MediaRecorder, WAV from the
 * SpeechRecognizer buffer) to the raw 16 kHz mono PCM16 Vosk actually
 * accepts. Before this, AAC/WAV bytes were fed straight to the recognizer
 * and offline transcription always returned empty. Pure helpers
 * (WAV parse, downmix, resample) are unit-testable; MediaCodec path runs
 * on the caller's background thread.
 */
object AudioPcmDecoder {
    const val TARGET_SAMPLE_RATE = 16_000

    fun decodeToPcm16kMono(bytes: ByteArray, mimeType: String): ByteArray? {
        if (bytes.isEmpty()) return null
        val mime = mimeType.lowercase()
        return try {
            when {
                mime.contains("pcm") -> bytes
                mime.contains("wav") || isWav(bytes) -> decodeWav(bytes)
                else -> decodeWithMediaCodec(bytes)
            }?.takeIf { it.isNotEmpty() }
        } catch (e: Exception) {
            null
        }
    }

    fun isWav(bytes: ByteArray): Boolean =
        bytes.size >= 44 &&
            bytes.copyOfRange(0, 4).toString(Charsets.US_ASCII) == "RIFF" &&
            bytes.copyOfRange(8, 12).toString(Charsets.US_ASCII) == "WAVE"

    /** Parse a PCM WAV (fmt + data chunks), downmix + resample to 16k mono. */
    fun decodeWav(bytes: ByteArray): ByteArray? {
        if (!isWav(bytes)) return null
        var channels = 1
        var sampleRate = TARGET_SAMPLE_RATE
        var bitsPerSample = 16
        var offset = 12
        var data: ByteArray? = null
        while (offset + 8 <= bytes.size) {
            val id = bytes.copyOfRange(offset, offset + 4).toString(Charsets.US_ASCII)
            val size = ByteBuffer.wrap(bytes, offset + 4, 4)
                .order(ByteOrder.LITTLE_ENDIAN).int
            val start = offset + 8
            if (size < 0 || start > bytes.size) break
            val end = minOf(start + size, bytes.size)
            when (id) {
                "fmt " -> if (end - start >= 16) {
                    // Absolute indices are relative to the backing array,
                    // not to wrap()'s offset — index from `start`.
                    val fmt = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                    channels = fmt.getShort(start + 2).toInt().coerceAtLeast(1)
                    sampleRate = fmt.getInt(start + 4).coerceAtLeast(1)
                    bitsPerSample = fmt.getShort(start + 14).toInt()
                }
                "data" -> data = bytes.copyOfRange(start, end)
            }
            offset = start + size + (size % 2)
        }
        val pcm = data ?: return null
        if (bitsPerSample != 16) return null
        return resampleMono(downmixToMono(pcm, channels), sampleRate, TARGET_SAMPLE_RATE)
    }

    /** Interleaved PCM16 -> mono PCM16 (channel average). */
    fun downmixToMono(pcm: ByteArray, channels: Int): ByteArray {
        if (channels <= 1) return pcm
        val frames = pcm.size / (2 * channels)
        val out = ByteBuffer.allocate(frames * 2).order(ByteOrder.LITTLE_ENDIAN)
        val input = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
        for (f in 0 until frames) {
            var sum = 0
            for (c in 0 until channels) sum += input.getShort((f * channels + c) * 2).toInt()
            out.putShort((sum / channels).toShort())
        }
        return out.array()
    }

    /** Linear-interpolation resample of mono PCM16. */
    fun resampleMono(pcm: ByteArray, fromRate: Int, toRate: Int): ByteArray {
        if (fromRate == toRate || pcm.size < 4) return pcm
        val inSamples = pcm.size / 2
        val outSamples = (inSamples.toLong() * toRate / fromRate).toInt().coerceAtLeast(1)
        val input = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
        val out = ByteBuffer.allocate(outSamples * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until outSamples) {
            val pos = i.toDouble() * fromRate / toRate
            val idx = pos.toInt().coerceAtMost(inSamples - 1)
            val next = minOf(idx + 1, inSamples - 1)
            val frac = pos - idx
            val v = input.getShort(idx * 2) * (1 - frac) + input.getShort(next * 2) * frac
            out.putShort(v.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
        }
        return out.array()
    }

    private fun decodeWithMediaCodec(bytes: ByteArray): ByteArray? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(object : MediaDataSource() {
                override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
                    if (position >= bytes.size) return -1
                    val n = minOf(size, bytes.size - position.toInt())
                    System.arraycopy(bytes, position.toInt(), buffer, offset, n)
                    return n
                }
                override fun getSize(): Long = bytes.size.toLong()
                override fun close() {}
            })
            var track = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    track = i; format = f; break
                }
            }
            if (track < 0 || format == null) return null
            extractor.selectTrack(track)
            val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(1)
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(format, null, null, 0)
            codec.start()
            val out = ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var guard = 0
            while (!outputDone && guard++ < 10_000) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val buf = codec.getInputBuffer(inIdx)!!
                        val n = extractor.readSampleData(buf, 0)
                        if (n < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, n, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                if (outIdx >= 0) {
                    if (info.size > 0) {
                        val buf = codec.getOutputBuffer(outIdx)!!
                        val chunk = ByteArray(info.size)
                        buf.position(info.offset); buf.get(chunk)
                        out.write(chunk)
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                }
            }
            val decoded = out.toByteArray()
            if (decoded.isEmpty()) return null
            return resampleMono(downmixToMono(decoded, channels), sampleRate, TARGET_SAMPLE_RATE)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }
}
