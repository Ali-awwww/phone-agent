// Wake-word detection — v1.0.29 (item 33, Ali 2026-12-04 «نعم نقبل»).
//
// ENGINE CHOICE (RESEARCH-1.0.29.md §7): openWakeWord for DETECTION of
// «يا وكيل», Vosk for transcription AFTER wake only. Vosk is NOT an
// always-listening engine (smallest MSA model 318MB, not ~50MB as
// ITEM4-GAP.md:101 claimed). Porcupine is rejected on licensing (no
// personal plan; commercial from $6,000/year).
//
// HONEST LIMITS (recorded in BUILD-1.0.29.md):
// 1. AlwaysOnHotwordDetector was removed in API 31 — there is NO
//    third-party DSP wakeup. The only path is a foreground service
//    holding the microphone + a software detector (WakeWordService).
// 2. The trained «يا وكيل» openWakeWord model DOES NOT EXIST yet —
//    it needs Ali's own voice samples. The detector reports NO_MODEL
//    and never holds the microphone until the model files are present.
//    Do NOT ship live detection without the voice test (false reject /
//    false accept measured with Ali's voice on his device).
// 3. Battery: NO measurement exists yet. WakeWordStats exposes what QA
//    needs (listening uptime, detections, restarts); the ON-vs-OFF
//    overnight numbers are a device-test item, not an estimate here.
package com.example.wakeword

/** Detector state, visible in the UI — never a silent fake "listening". */
enum class WakeWordStatus {
    /** Toggle is off — nothing listens. */
    DISABLED,
    /** Toggle is on but the trained model files are absent. */
    NO_MODEL,
    /** Listening on-device (foreground service holds the microphone). */
    LISTENING,
    /** The detector failed (mic denied, session error) — see lastError. */
    ERROR
}

/**
 * Always-listening hotword detector. Implementations are ON-DEVICE
 * only — no audio is ever streamed to a server for detection.
 */
interface WakeWordDetector {
    val status: WakeWordStatus
    val lastError: String?

    /**
     * Starts listening. Returns false when the model is missing or the
     * microphone is unavailable — the caller must surface the state,
     * never pretend listening started.
     */
    fun start(onWake: () -> Unit): Boolean
    fun stop()
}

/** The trained-model files (NOT bundled — see the header). */
object WakeWordModelFiles {
    /** openWakeWord embedding model (ONNX). */
    const val EMBEDDING_MODEL = "oww_embedding.onnx"
    /** Trained «يا وكيل» wakeword model (ONNX) — needs Ali's samples. */
    const val WAKEWORD_MODEL = "oww_ya_wakeel.onnx"
    /** Hotword the models listen for. */
    const val HOTWORD_AR = "يا وكيل"
    /** Detection threshold on the wakeword score (0..1). */
    const val SCORE_THRESHOLD = 0.5f
    /** Cooldown between two wake events, so one utterance fires once. */
    const val WAKE_COOLDOWN_MS = 5_000L
}
