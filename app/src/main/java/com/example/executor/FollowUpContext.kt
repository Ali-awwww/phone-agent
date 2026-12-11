package com.example.executor

import com.example.security.SensitiveDataScrubber

/**
 * 1.0.84 «سياق متابعة المحادثة»: أوامر المتابعة القصيرة
 * («ابعتها لفلان»، «افتحه مرة ثانية»، «كمّل»، «والثاني؟»)
 * تُفهم من آخر مهمة بدل البدء من الصفر. السياق ملخص قصير
 * آمن (آخر أمر + آخر نتيجة + الهدف إن وُجد) يُرسل للمخطط،
 * والنموذج نفسه يقرر إن كان الأمر متابعة أم أمرًا جديدًا
 * مستقلًا — لا قواعد كلمات حتمية تحسم هنا. إن استخدمه
 * النموذج صرّح بذلك في usedFollowUpContextAr فيظهر لعلي
 * سطر «اعتمدت على: …» قابل للتجاهل. السياق من المحادثة
 * الحالية فقط، بحد زمني ٣٠ دقيقة، يُمسح مع مسح الدردشة،
 * ولا يغيّر أي بوابة موافقة حساسة.
 */
data class FollowUpContext(
    val lastCommandAr: String,
    val lastResultAr: String,
    val lastTargetAr: String,
    val recordedAtMs: Long
) {
    /** صالح فقط داخل الحد الزمني؛ المنتهي لا يُستخدم أبدًا. */
    fun freshOrNull(nowMs: Long): FollowUpContext? =
        if (nowMs - recordedAtMs in 0..MAX_AGE_MS) this else null

    /** نص الموجّه للمخطط — النموذج يقرر الربط أو الاستقلال. */
    fun promptAr(): String = buildString {
        appendLine("سياق المحادثة الحالية (آخر مهمة قبل قليل):")
        appendLine("- آخر أمر من المستخدم: $lastCommandAr")
        if (lastResultAr.isNotBlank()) appendLine("- آخر نتيجة/رد: $lastResultAr")
        if (lastTargetAr.isNotBlank()) appendLine("- التطبيق/الهدف الأخير: $lastTargetAr")
        append(
            "قرّر أنت: إن كان الطلب الجديد متابعة قصيرة لهذا السياق " +
                "(ضمير أو مرجع مثل «ها/ه/الثاني» أو «كمّل/غيّرها») فاربطه به " +
                "واكتب في usedFollowUpContextAr مرجعًا قصيرًا لما اعتمدت عليه " +
                "(مثال: «آخر أمر: فتح واتساب»). إن كان أمرًا جديدًا مستقلًا " +
                "فتجاهل السياق تمامًا واترك usedFollowUpContextAr فارغًا — " +
                "لا تربط قسرًا. إن بقي المرجع غامضًا فعلًا رغم السياق فاسأل " +
                "السؤال التوضيحي بدل التخمين. السياق لا يلغي موافقة أي " +
                "إجراء حساس."
        )
    }

    companion object {
        const val MAX_AGE_MS = 30L * 60L * 1000L
        const val MAX_COMMAND_CHARS = 240
        const val MAX_RESULT_CHARS = 240
        const val MAX_TARGET_CHARS = 80
        const val MAX_USED_REFERENCE_CHARS = 120

        /**
         * بناء آمن: تنقية بالمطهّر القائم وقصّ صارم — لا سر
         * ولا نص شاشة حساس يصل للموجّه عبر السياق. أمر فارغ
         * بعد التنقية = لا سياق.
         */
        fun build(
            lastCommand: String,
            lastResultAr: String,
            lastTargetAr: String = "",
            nowMs: Long
        ): FollowUpContext? {
            val command = SensitiveDataScrubber.scrub(lastCommand)
                .trim().take(MAX_COMMAND_CHARS)
            if (command.isBlank()) return null
            return FollowUpContext(
                lastCommandAr = command,
                lastResultAr = SensitiveDataScrubber.scrub(lastResultAr)
                    .trim().take(MAX_RESULT_CHARS),
                lastTargetAr = SensitiveDataScrubber.scrub(lastTargetAr)
                    .trim().take(MAX_TARGET_CHARS),
                recordedAtMs = nowMs
            )
        }

        /** مرجع الاستخدام الذي صرّح به النموذج — شكل فقط. */
        fun validateUsedReference(raw: String?): String =
            SensitiveDataScrubber.scrub(raw.orEmpty())
                .trim().take(MAX_USED_REFERENCE_CHARS)
    }
}
