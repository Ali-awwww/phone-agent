package com.example.executor

/**
 * 1.1.6 «عندما يتعطل التنفيذ: استرداد واضح وصادق» — سياسة
 * نقية لنص تقرير التوقف/الفشل وسط مهمة. قبلها: إيقاف علي
 * كان يلغي التنفيذ برسالة «تم إيقاف المهمة» فقط بلا ما
 * أُنجز وما لم يُنجز، واستثناء وسط التنفيذ كان يمسح الخطة
 * ويعرض إعادة المحاولة بالأمر كاملًا — فيمكن تكرار خطوة
 * مؤكدة (وخاصة حساسة بسماح دائم). هنا: تقرير واحد يقول
 * ما حدث، ما أُنجز فعلًا، ما لم يُنجز، وخطوة تالية واحدة،
 * وإعادة الأمر كاملًا لا تُعرض إن أُنجز شيء.
 */
enum class ExecutionStopKind {
    /** علي ضغط إيقاف — الخطة تبقى قابلة لاستئناف الباقي فقط. */
    USER_STOPPED,

    /** إلغاء صريح أو أمر جديد قاطع — تقرير فقط، لا إحياء خطة. */
    USER_CANCELLED,

    /** استثناء/عطل وسط التنفيذ (شبكة/حصة/غير متوقع). */
    UNEXPECTED_ERROR
}

object ExecutionRecoveryPolicy {

    /**
     * إعادة الأمر كاملًا آمنة فقط إن لم يُنجز ولم يُحاول
     * شيء غير موثّق — غير ذلك قد تتكرر خطوة تمت فعلًا.
     */
    fun canRetryWholeCommand(
        succeededCount: Int,
        unverifiedCount: Int
    ): Boolean = succeededCount == 0 && unverifiedCount == 0

    /** الخطوة التالية الواحدة العملية بحسب ما تم فعلًا. */
    fun nextStepAr(
        kind: ExecutionStopKind,
        succeededCount: Int,
        unverifiedCount: Int,
        sensitiveConfirmedTitlesAr: List<String>,
        hasRemainingSteps: Boolean
    ): String = when {
        sensitiveConfirmedTitlesAr.isNotEmpty() ->
            "لا تعيد الأمر كاملًا حتى لا تتكرر الخطوة الحساسة " +
                "المؤكدة (${sensitiveConfirmedTitlesAr.joinToString("؛ ")}) — " +
                if (hasRemainingSteps) {
                    "اضغط «تنفيذ» في بطاقة الخطة لإكمال الباقي فقط، " +
                        "أو أرسل الجزء المتبقي وحده."
                } else {
                    "أرسل الجزء المتبقي وحده إن بقي شيء."
                }
        kind == ExecutionStopKind.UNEXPECTED_ERROR &&
            !canRetryWholeCommand(succeededCount, unverifiedCount) ->
            "تحقق من الاتصال والمزوّد، ثم اضغط «تنفيذ» في بطاقة " +
                "الخطة لإكمال الباقي فقط — ما نجح لن يُعاد."
        kind == ExecutionStopKind.UNEXPECTED_ERROR ->
            "تحقق من الاتصال والمزوّد ثم أعد إرسال الأمر — " +
                "لم يُنجز شيء بعد فلا تكرار."
        kind == ExecutionStopKind.USER_STOPPED && hasRemainingSteps ->
            "اضغط «تنفيذ» في بطاقة الخطة لإكمال الباقي فقط — " +
                "ما نجح لن يُعاد، وأي خطوة حساسة باقية ستطلب موافقتك."
        hasRemainingSteps ->
            "أعد إرسال الجزء المتبقي وحده إن أردت الإكمال — " +
                "ما نجح لن يحتاج إعادة."
        else -> "لا خطوات متبقية في هذه الخطة."
    }

    /**
     * تقرير الاسترداد الكامل. القوائم عناوين/رسائل خطوات
     * كما سُجلت فعلًا — لا ادعاء إنجاز غير موثّق.
     */
    fun buildRecoveryReportAr(
        kind: ExecutionStopKind,
        reasonAr: String,
        succeededAr: List<String>,
        unverifiedAr: List<String>,
        failedAr: List<String>,
        notDoneTitlesAr: List<String>,
        sensitiveConfirmedTitlesAr: List<String>
    ): String = buildString {
        appendLine(
            when (kind) {
                ExecutionStopKind.USER_STOPPED ->
                    "⏹️ أوقفتَ المهمة — هذا ما حدث بالضبط:"
                ExecutionStopKind.USER_CANCELLED ->
                    "⏹️ أُلغيت المهمة — هذا ما حدث بالضبط:"
                ExecutionStopKind.UNEXPECTED_ERROR ->
                    "⚠️ توقفت المهمة بعطل — هذا ما حدث بالضبط:"
            }
        )
        if (reasonAr.isNotBlank()) appendLine(reasonAr)
        appendLine()
        if (succeededAr.isNotEmpty()) {
            appendLine("✅ ما أُنجز فعلًا:")
            succeededAr.forEach { appendLine("• $it") }
        } else {
            appendLine("✅ ما أُنجز فعلًا: لا شيء بعد.")
        }
        if (unverifiedAr.isNotEmpty()) {
            appendLine()
            appendLine("⚠️ ما حُوّل ولم يُوثَّق (قد يكون تم أو لم يتم):")
            unverifiedAr.forEach { appendLine("• $it") }
        }
        if (failedAr.isNotEmpty()) {
            appendLine()
            appendLine("❌ ما فشل ولماذا:")
            failedAr.forEach { appendLine("• $it") }
        }
        appendLine()
        if (notDoneTitlesAr.isNotEmpty()) {
            appendLine("⏭️ ما لم يُنجز:")
            notDoneTitlesAr.forEach { appendLine("• $it") }
        } else {
            appendLine("⏭️ ما لم يُنجز: لا خطوات متبقية.")
        }
        appendLine()
        append(
            "الخطوة التالية: " + nextStepAr(
                kind = kind,
                succeededCount = succeededAr.size,
                unverifiedCount = unverifiedAr.size,
                sensitiveConfirmedTitlesAr = sensitiveConfirmedTitlesAr,
                hasRemainingSteps = notDoneTitlesAr.isNotEmpty()
            )
        )
    }.trim()

    /**
     * ذيل يُلحق بتقرير الصدق عند انتهاء الخطة بفشل: ما لم
     * يُنجز والخطوة التالية — بلا تغيير تقرير النجاح النظيف.
     */
    fun recoveryTailAr(
        notDoneTitlesAr: List<String>,
        succeededCount: Int,
        unverifiedCount: Int,
        sensitiveConfirmedTitlesAr: List<String>
    ): String? {
        if (notDoneTitlesAr.isEmpty()) return null
        return buildString {
            appendLine("⏭️ ما لم يُنجز:")
            notDoneTitlesAr.forEach { appendLine("• $it") }
            appendLine()
            append(
                "الخطوة التالية: " + nextStepAr(
                    kind = ExecutionStopKind.USER_STOPPED,
                    succeededCount = succeededCount,
                    unverifiedCount = unverifiedCount,
                    sensitiveConfirmedTitlesAr = sensitiveConfirmedTitlesAr,
                    hasRemainingSteps = true
                )
            )
        }.trim()
    }
}
