// «شرح ذكي» (Gemini v1.1) — v1.0.29.
//
// Gemini يشرح أي شيء يسأل عنه علي. الطبقة رقيقة عمداً: بطاقة
// «شرح ذكي» ترسل الموضوع كطلب شرح («اشرح لي: …») عبر مسار
// المحادثة الحواري نفسه (handleConversationalChat)، فيُلحَق
// بالسؤال تعليم شرح ثابت قبل إرساله إلى Gemini. لا مسار
// Gemini ثانٍ، ولا نموذج ثانٍ — نفس العدّاد ونفس البوابات.
//
// ملاحظة: «اشرح» فعل شرح، لا فعل تنفيذ — لا يمر بأي بوابة
// إجراءات حساسة؛ الجواب نص فقط في المحادثة.
package com.example.explain

object AiExplainer {

    /** تعليم الشرح الثابت — يُلحق بسؤال «اشرح» قبل إرساله إلى Gemini. */
    const val EXPLAIN_INSTRUCTION_AR =
        "اشرح هذا ببساطة ووضوح بالعربية، كما يشرح شخص لصديقه: ابدأ بالفكرة الأساسية في جملة أو جملتين، " +
            "وتوسّع فقط بقدر ما يحتاج الموضوع؛ لا تستخدم عناوين عريضة ولا قوائم مرقّمة إلا إذا كان الموضوع نفسه يحتاج تقسيماً. " +
            "لا تُطل، ولا تذكر أنك نموذج ذكاء اصطناعي إلا إن سُئلت."

    /** أي رسالة تبدأ بفعل «اشرح» هي طلب شرح (من البطاقة أو كتابةً). */
    fun isExplainRequest(normalizedText: String): Boolean =
        normalizedText.trim().startsWith("اشرح")

    /** يزيل بادئة «اشرح…» ويعيد الموضوع وحده. */
    fun stripMarker(normalizedText: String): String {
        val t = normalizedText.trim()
        return t.removePrefix("اشرح لي:")
            .removePrefix("اشرح:")
            .removePrefix("اشرح لي")
            .removePrefix("اشرح")
            .trim()
    }

    /** يبني طلب الشرح الذي ترسله البطاقة. */
    fun buildRequest(topic: String): String = "اشرح لي: ${topic.trim()}"
}
