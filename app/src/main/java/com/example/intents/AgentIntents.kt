// Agent intents — البند 146، v1.0.29.
//
// العقد: أي تطبيق (أو اختصار، أو زر خارجي) يستطيع أن يطلب من الوكيل
// تنفيذ أمر، وأن يستلم النتيجة — طلب + نتيجة مُعادة، موثّقان هنا.
//
// الطلب (وارد):
//   1. رابط عميق:  phoneagent://command?text=<الأمر>
//                  phoneagent://open?app=<اسم التطبيق أو حزمته>
//      (الفلتر معلن في AndroidManifest — VIEW + BROWSABLE + scheme
//      phoneagent؛ لا حاجة لأي إذن إضافي.)
//   2. مشاركة نص: ACTION_SEND + EXTRA_TEXT — «مشاركة إلى وكيل الهاتف»
//      من أي تطبيق (متصفح، ملاحظات، …) تفتح المحادثة والنص مسودة
//      في حقل الإدخال جاهزًا لمراجعة علي وإرساله بضغطته — لا تنفيذ
//      تلقائي أبدًا لنص جاء من تطبيق آخر.
//   3. إجراء صريح: com.example.phoneagent.COMMAND + extra "text"
//      (للمطوّرين — نفس أثر الرابط العميق دون URI).
//
// النتيجة (صادرة — best-effort، لا يعتمد عليها المتصل لصحّة عمله):
//   إن أرفق المتصل PendingIntent في extra "result_pending_intent" أرسل
//   الوكيل إليه — عند انتهاء التنفيذ — حزمة extras:
//     result_status: "ok" | "refused" | "failed"
//     result_text:   ملخص عربي قصير (ما فُعل فعلاً / لماذا رُفض)
//     result_steps:  عدد الخطوات المنفذة (0 إن لم يُنفَّذ شيء)
//   لا نتيجة إن قُتل التطبيق قبل الانتهاء، ولا نتيجة إن لم يُرفق
//   PendingIntent — الأمر يُنفَّذ في الحالتين ويظهر في سجل الوكيل.
//
// أمان: الطلب الوارد هو نص أمر عادي — يمر بكل بوابات الوكيل نفسها
// (السياسة، بوابة الإجراءات الحساسة، الموافقة المتدرجة، سقف 10 خطوات).
// لا طلب وارد يتخطى موافقة، ولا طلب وارد يشتري أو يرسل نيابة عن علي.
package com.example.intents

sealed interface InboundAgentRequest {
    /** أمر نصي عادي — يُحلَّل ويُنفَّذ كأنه كُتب في المحادثة. */
    data class Command(val text: String) : InboundAgentRequest

    /** افتح تطبيقاً بالاسم أو بالحزمة. */
    data class OpenApp(val query: String) : InboundAgentRequest

    /**
     * نص مُشارَك من تطبيق آخر: مسودة في حقل الإدخال فقط.
     * لا يُنفَّذ إلا بضغطة إرسال من علي نفسه.
     */
    data class SharedDraft(val text: String) : InboundAgentRequest

    /** ليس طلب وكيل — يُتجاهل. */
    data object None : InboundAgentRequest
}

object AgentIntents {
    const val ACTION_AGENT_COMMAND: String = "com.example.phoneagent.COMMAND"
    const val SCHEME: String = "phoneagent"
    const val HOST_COMMAND: String = "command"
    const val HOST_OPEN_APP: String = "open"
    const val EXTRA_TEXT: String = "text"
    const val EXTRA_APP: String = "app"
    const val EXTRA_RESULT_PENDING_INTENT: String = "result_pending_intent"

    const val RESULT_OK: String = "ok"
    const val RESULT_REFUSED: String = "refused"
    const val RESULT_FAILED: String = "failed"
    const val EXTRA_RESULT_STATUS: String = "result_status"
    const val EXTRA_RESULT_TEXT: String = "result_text"
    const val EXTRA_RESULT_STEPS: String = "result_steps"

    /**
     * تحليل طلب وارد — دالة خالصة (تُختبر على JVM).
     * [action] إجراء الـ Intent (ACTION_SEND / ACTION_VIEW / الإجراء
     * الصريح / null)، و[dataUri] الـ URI كنص، و[sharedText] نص
     * EXTRA_TEXT إن وُجد. الأولوية: الرابط العميق، ثم الإجراء الصريح،
     * ثم مشاركة النص.
     */
    fun parse(action: String?, dataUri: String?, sharedText: String?): InboundAgentRequest {
        val uri = dataUri?.trim().orEmpty()
        if (uri.startsWith("$SCHEME://")) {
            val afterScheme = uri.removePrefix("$SCHEME://")
            val host = afterScheme.substringBefore('?').substringBefore('/').trim()
            val query = afterScheme.substringAfter('?', "")
            val params = parseQuery(query)
            when (host) {
                HOST_COMMAND -> {
                    val text = params[EXTRA_TEXT]?.trim().orEmpty()
                    if (text.isNotBlank()) return InboundAgentRequest.Command(text)
                }
                HOST_OPEN_APP -> {
                    val app = params[EXTRA_APP]?.trim().orEmpty()
                    if (app.isNotBlank()) return InboundAgentRequest.OpenApp(app)
                }
            }
        }
        if (action == ACTION_AGENT_COMMAND) {
            val text = sharedText?.trim().orEmpty()
            if (text.isNotBlank()) return InboundAgentRequest.Command(text)
        }
        if (action == "android.intent.action.SEND") {
            val text = sharedText?.trim().orEmpty()
            if (text.isNotBlank()) return InboundAgentRequest.SharedDraft(text)
        }
        return InboundAgentRequest.None
    }

    /** حزمة extras النتيجة — خريطة خالصة يبني منها المتصل Intent حقيقياً. */
    fun buildResultExtras(
        status: String,
        summaryAr: String,
        stepsExecuted: Int
    ): Map<String, Any> = mapOf(
        EXTRA_RESULT_STATUS to status,
        EXTRA_RESULT_TEXT to summaryAr,
        EXTRA_RESULT_STEPS to stepsExecuted
    )

    internal fun parseQuery(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        for (part in query.split('&')) {
            val eq = part.indexOf('=')
            if (eq < 0) continue
            val key = percentDecode(part.substring(0, eq))
            val value = percentDecode(part.substring(eq + 1))
            if (key.isNotEmpty()) out[key] = value
        }
        return out
    }

    /**
     * فك ترميز %-XX و + (مسافة) — بلا اعتماد على java.net.
     * مهم: %XX وحدات بايت UTF-8 — تُجمع ثم تُفك دفعة واحدة، وإلا
     * تحوّل الحروف العربية إلى رموز مشوّهة (بايتاً بايتاً).
     */
    internal fun percentDecode(s: String): String {
        if (!s.contains('%') && !s.contains('+')) return s
        val bytes = ArrayList<Byte>()
        val out = StringBuilder(s.length)
        fun flush() {
            if (bytes.isNotEmpty()) {
                out.append(String(bytes.toByteArray(), Charsets.UTF_8))
                bytes.clear()
            }
        }
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == '+' -> {
                    flush()
                    out.append(' ')
                    i++
                }
                c == '%' && i + 2 < s.length -> {
                    val v = s.substring(i + 1, i + 3).toIntOrNull(16)
                    if (v != null) {
                        bytes.add(v.toByte())
                        i += 3
                    } else {
                        flush()
                        out.append(c)
                        i++
                    }
                }
                else -> {
                    flush()
                    out.append(c)
                    i++
                }
            }
        }
        flush()
        return out.toString()
    }
}
