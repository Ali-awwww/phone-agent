package com.example.verifier

/**
 * Delivery status after SEND_MESSAGE (v1.0.30, item 141 — remainder).
 *
 * v1.0.29 established: never claim "تم الإرسال" — the agent opened the
 * message UI only, and `verifySendMessageReadBack` reported the text
 * as visible-or-not. What was missing: reading the DELIVERY state the
 * target app itself reveals (e.g. WhatsApp ticks). This is the
 * per-app reader (RESEARCH-1.0.28 §141: «مقبول ≠ مُسلَّم» — a message
 * accepted into history is not proof it reached the recipient).
 *
 * Rules:
 * - READ: the app says the message was read ("تمت القراءة", "Read",
 *   "Seen", "مقروءة").
 * - DELIVERED: the app says it was delivered ("تم التسليم", "Delivered",
 *   "تم الاستلام") or shows double ticks (✓✓ / ✔✔).
 * - SENT_UNVERIFIED: the message text is visible in the chat, but the
 *   app reveals no delivery cue — the honest reply is "نُفذ الإرسال",
 *   never "تم الإرسال".
 * - NOT_SENT: the text is nowhere on screen (or the body is blank).
 * - A READ/DELIVERED cue is trusted ONLY when the message body is
 *   itself visible: a stale "Seen" from another message on the same
 *   chat must never grade this message (fix round, reviewer 141).
 * The model must NEVER upgrade SENT_UNVERIFIED to DELIVERED.
 */
enum class DeliveryStatus {
    NOT_SENT,
    SENT_UNVERIFIED,
    DELIVERED,
    READ
}

private val READ_CUES = listOf(
    "تمت القراءة", "تمت قراءة", "تمت قراءتها", "مقروءة", "قُرئت",
    "read", "seen"
)
private val DELIVERED_CUES = listOf(
    "تم التسليم", "تم تسليمها", "تم الاستلام",
    "delivered", "✓✓", "✔✔", "✓ ✓"
)

private fun normalizeDeliveryText(text: String): String =
    text.replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        .replace('أ', 'ا')
        .replace('إ', 'ا')
        .replace('آ', 'ا')
        .replace('ى', 'ي')
        .lowercase()

/**
 * Read the delivery state from what the target app shows.
 *
 * v1.0.30 fix round (reviewer item 141): the message body must be
 * confirmed visible FIRST. A READ/DELIVERED cue is trusted only then —
 * a stale "Seen"/"read" cue from another message on the same visible
 * chat must never grade a message whose body is not on screen.
 *
 * @param visibleTexts texts on the current screen.
 * @param contentDescriptions accessibility descriptions (where WhatsApp
 *   puts its tick states).
 * @param messageBody the message text that was sent.
 */
fun detectDeliveryStatus(
    visibleTexts: List<String>,
    contentDescriptions: List<String>,
    messageBody: String
): DeliveryStatus {
    val body = messageBody.trim()
    if (body.isBlank()) return DeliveryStatus.NOT_SENT
    val probe = body.take(40)
    val bodyVisible = visibleTexts.any {
        normalizeDeliveryText(it).contains(normalizeDeliveryText(probe))
    }
    if (!bodyVisible) return DeliveryStatus.NOT_SENT
    val combined = (visibleTexts + contentDescriptions)
        .joinToString(" ") { normalizeDeliveryText(it) }
    if (READ_CUES.any { combined.contains(normalizeDeliveryText(it)) }) {
        return DeliveryStatus.READ
    }
    if (DELIVERED_CUES.any { combined.contains(normalizeDeliveryText(it)) }) {
        return DeliveryStatus.DELIVERED
    }
    return DeliveryStatus.SENT_UNVERIFIED
}

/** Honest Arabic reply for a delivery status — never upgrades the
 * unverified case to a delivery claim. */
fun deliveryStatusReplyAr(status: DeliveryStatus): String = when (status) {
    DeliveryStatus.READ -> "أُرسلت الرسالة وتمت قراءتها."
    DeliveryStatus.DELIVERED -> "أُرسلت الرسالة ووصلت إلى المستلم."
    DeliveryStatus.SENT_UNVERIFIED -> "نُفذ الإرسال — ظهرت الرسالة في المحادثة لكن لم أستطع تأكيد وصولها."
    DeliveryStatus.NOT_SENT -> "لم أستطع تأكيد إرسال الرسالة — راجع المحادثة بنفسك."
}
