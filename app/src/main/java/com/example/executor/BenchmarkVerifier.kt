package com.example.executor

/**
 * تحقق آلي حتمي من شاشة نهاية مهمة قياس — كود خالص بلا أندرويد.
 *
 * لا ادعاءات: الحكم الآلي واحد من ثلاثة فقط، ويُبنى على ما التُقط فعلًا
 * من شجرة إمكانية الوصول (حزمة التطبيق الأمامي + النصوص الظاهرة):
 * - PASS: كل المعايير الحتمية المعلنة للمهمة تحققت، وهي كافية لإثبات
 *   حالة النهاية المطلوبة (لا مجرد الوصول إلى شاشة).
 * - FAIL: معيار حتمي معلن لم يتحقق في شاشة ملتقطة فعلًا (حزمة أخرى،
 *   أو نص مطلوب غائب عن نصوص ظاهرة ملتقطة).
 * - UNKNOWN: لا معيار حتميًا للمهمة أصلًا، أو تعذّر الالتقاط، أو
 *   الشاشة الملتقطة هي تطبيق الوكيل نفسه (عاد علي إليه للحكم، ونصوص
 *   شاشة القياس نفسها تحوي كلمات المعايير فلا تصلح دليلًا)، أو تحققت
 *   شروط ضرورية لكنها غير كافية وحدها لإثبات النجاح.
 *
 * الحكم الآلي يعبّئ حكم علي مسبقًا فقط؛ حكمه اليدوي النهائي يبقى له
 * ويستطيع تجاوز الآلي دائمًا، ويُحفظ الاثنان في السجل.
 */
enum class BenchmarkAutoVerdict(val labelAr: String) {
    PASS("ناجح"),
    FAIL("فاشل"),
    UNKNOWN("غير حاسم")
}

/**
 * معيار حتمي اختياري لمهمة قياس.
 *
 * @param expectedPackages حزم مقبولة للتطبيق الأمامي عند النهاية
 *   (فارغة = لا فحص حزمة). تعدد الحزم لأن المتصفح/الساعة/الإعدادات
 *   تختلف بين الشركات.
 * @param expectedTextGroups مجموعات نصوص ظاهرة مطلوبة: كل مجموعة
 *   بدائل عربية/إنجليزية لنفس المعنى (يكفي ظهور بديل واحد منها)،
 *   وكل المجموعات مطلوبة معًا.
 * @param sufficientForPass هل تحقق المعايير يثبت النجاح فعلًا؟ إن كان
 *   false فالمعايير ضرورية فقط (غيابها فشل حتمي، وحضورها لا يثبت
 *   النجاح — كظهور اسم «الوضع الليلي» الذي لا يثبت أنه مفعَّل).
 * @param insufficientReasonAr سبب عدم الكفاية، يُعرض لعلي عند UNKNOWN.
 */
data class BenchmarkExpectation(
    val expectedPackages: Set<String> = emptySet(),
    val expectedTextGroups: List<List<String>> = emptyList(),
    val sufficientForPass: Boolean = true,
    val insufficientReasonAr: String = ""
) {
    val hasCriterion: Boolean
        get() = expectedPackages.isNotEmpty() || expectedTextGroups.isNotEmpty()
}

/** ما التُقط من الشاشة بعد التشغيل: الحزمة الأمامية ونصوصها الظاهرة. */
data class BenchmarkObservation(
    val packageName: String,
    val visibleTexts: List<String>,
    val capturedAtMs: Long = 0L
)

/** نتيجة التحقق الآلي مع الدليل الذي بُنيت عليه، بلا أي نص شاشة خام. */
data class BenchmarkVerification(
    val verdict: BenchmarkAutoVerdict,
    val evidenceAr: String,
    val observedPackage: String = "",
    val matchedTexts: List<String> = emptyList(),
    val missingTextGroups: List<List<String>> = emptyList(),
    val capturedAtMs: Long = 0L
)

/** وصف عربي قصير لنوع التحقق الآلي المتاح للمهمة، يُعرض قبل تشغيلها. */
fun benchmarkExpectationSummaryAr(task: BenchmarkTask): String {
    val e = task.expectation
    if (!e.hasCriterion) {
        return "التحقق الآلي: لا معيار حتميًا (حزمة/نص) لهذه المهمة — الحكم يدوي."
    }
    val parts = mutableListOf<String>()
    if (e.expectedPackages.isNotEmpty()) parts += "حزمة التطبيق الأمامي"
    if (e.expectedTextGroups.isNotEmpty()) parts += "نص ظاهر مطلوب"
    return if (e.sufficientForPass) {
        "التحقق الآلي: ${parts.joinToString(" + ")} — يعبّئ الحكم مسبقًا وتستطيع تجاوزه."
    } else {
        "التحقق الآلي: ${parts.joinToString(" + ")} شرط ضروري فقط " +
            "(${e.insufficientReasonAr.ifBlank { "لا يثبت النجاح وحده" }}) — " +
            "غيابه فشل، وحضوره يبقي الحكم يدويًا."
    }
}

/** تسمية عربية لحكم آلي محفوظ في السجل، أو null إن لم يُسجَّل (سجلات قديمة). */
fun benchmarkAutoVerdictLabelAr(raw: String): String? =
    BenchmarkAutoVerdict.entries.firstOrNull { it.name == raw.trim() }?.labelAr

/**
 * اختيار الالتقاط الذي يُبنى عليه التحقق.
 *
 * عند فتح حكم علي يكون عادة قد عاد إلى تطبيق الوكيل، فالالتقاط الطازج
 * يرى شاشة القياس نفسها. لذلك يُفضَّل آخر التقاط محفوظ من أثناء
 * التشغيل لتطبيق آخر، بشرط أن يكون بعد بدء هذا التشغيل (لا لقطة
 * قديمة من تشغيل سابق). الالتقاط الطازج لتطبيق آخر (شاشة مقسومة
 * مثلًا) أحدث فيُقدَّم. إن لم يوجد إلا التقاط تطبيق الوكيل نفسه
 * أُعيد كما هو ليحكم عليه [verifyBenchmark] بـ UNKNOWN صراحة.
 */
fun selectBenchmarkObservation(
    fresh: BenchmarkObservation?,
    retained: BenchmarkObservation?,
    pendingStartedAtMs: Long,
    ownPackage: String
): BenchmarkObservation? {
    val own = ownPackage.trim()
    fun isOtherApp(obs: BenchmarkObservation?): Boolean =
        obs != null && obs.packageName.isNotBlank() && obs.packageName.trim() != own
    if (isOtherApp(fresh)) return fresh
    if (isOtherApp(retained) && retained!!.capturedAtMs >= pendingStartedAtMs) {
        return retained
    }
    return fresh
}

/** تطبيع نص للمطابقة: عربي/إنجليزي وأرقام عربية مشرقية إلى غربية. */
fun normalizeBenchmarkText(input: String): String =
    normalizeForTaskMatch(input)
        .map { ch ->
            when (ch) {
                in '٠'..'٩' -> '0' + (ch - '٠')
                in '۰'..'۹' -> '0' + (ch - '۰')
                else -> ch
            }
        }
        .joinToString("")
        .replace(Regex("\\s+"), " ")
        .trim()

/**
 * تقييم حتمي لالتقاط شاشة مقابل معيار المهمة. [ownPackage] حزمة
 * تطبيق الوكيل نفسه: التقاطها يعني أن علي عاد إلينا، فلا دليل فيه
 * على شاشة الهدف مهما احتوت نصوصه.
 */
fun verifyBenchmark(
    task: BenchmarkTask,
    observation: BenchmarkObservation?,
    ownPackage: String = ""
): BenchmarkVerification {
    val expectation = task.expectation
    val observedPackage = observation?.packageName?.trim().orEmpty()
    val capturedAtMs = observation?.capturedAtMs ?: 0L

    if (!expectation.hasCriterion) {
        return BenchmarkVerification(
            verdict = BenchmarkAutoVerdict.UNKNOWN,
            evidenceAr = "لا معيار حتميًا (حزمة/نص ظاهر) لهذه المهمة — الحكم يدوي.",
            observedPackage = observedPackage,
            capturedAtMs = capturedAtMs
        )
    }
    if (observation == null) {
        return BenchmarkVerification(
            verdict = BenchmarkAutoVerdict.UNKNOWN,
            evidenceAr = "تعذّر التقاط الشاشة بعد التشغيل " +
                "(خدمة إمكانية الوصول غير متصلة أو لا نافذة أمامية) — الحكم يدوي."
        )
    }
    if (ownPackage.isNotBlank() && observedPackage == ownPackage.trim()) {
        return BenchmarkVerification(
            verdict = BenchmarkAutoVerdict.UNKNOWN,
            evidenceAr = "الشاشة الملتقطة هي تطبيق الوكيل نفسه، لا شاشة الهدف — " +
                "لا دليل آليًا، والحكم يدوي.",
            observedPackage = observedPackage,
            capturedAtMs = capturedAtMs
        )
    }
    val visibleTexts = observation.visibleTexts.filter { it.isNotBlank() }
    if (observedPackage.isBlank() && visibleTexts.isEmpty()) {
        return BenchmarkVerification(
            verdict = BenchmarkAutoVerdict.UNKNOWN,
            evidenceAr = "التقاط فارغ: لا حزمة أمامية ولا نصوص ظاهرة — الحكم يدوي.",
            capturedAtMs = capturedAtMs
        )
    }

    // فحص الحزمة: غيابها من الالتقاط ليس فشلًا (لا نعرف)، وحضور حزمة
    // أخرى غير متوقعة فشل حتمي بالنسبة للمعيار المعلن.
    if (expectation.expectedPackages.isNotEmpty()) {
        if (observedPackage.isBlank()) {
            return BenchmarkVerification(
                verdict = BenchmarkAutoVerdict.UNKNOWN,
                evidenceAr = "لم تُعرف حزمة التطبيق الأمامي من الالتقاط — الحكم يدوي.",
                capturedAtMs = capturedAtMs
            )
        }
        val expected = expectation.expectedPackages.map { it.trim().lowercase() }.toSet()
        if (observedPackage.lowercase() !in expected) {
            return BenchmarkVerification(
                verdict = BenchmarkAutoVerdict.FAIL,
                evidenceAr = "التطبيق الأمامي الملتقط ($observedPackage) " +
                    "ليس من الحزم المتوقعة لهذه المهمة.",
                observedPackage = observedPackage,
                capturedAtMs = capturedAtMs
            )
        }
    }

    // فحص النصوص: لا نصوص ملتقطة أصلًا (صفحة رسم/ويب بلا شجرة نصية)
    // يعني لا دليل، لا فشل. نصوص ملتقطة والمطلوب غائب عنها = فشل.
    val matched = mutableListOf<String>()
    val missing = mutableListOf<List<String>>()
    if (expectation.expectedTextGroups.isNotEmpty()) {
        if (visibleTexts.isEmpty()) {
            return BenchmarkVerification(
                verdict = BenchmarkAutoVerdict.UNKNOWN,
                evidenceAr = "الحزمة الأمامية ($observedPackage) مطابقة، لكن لا نصوص " +
                    "ظاهرة ملتقطة لفحص النص المطلوب — الحكم يدوي.",
                observedPackage = observedPackage,
                capturedAtMs = capturedAtMs
            )
        }
        val normalizedVisible = visibleTexts.map { normalizeBenchmarkText(it) }
        for (group in expectation.expectedTextGroups) {
            val hit = group.firstOrNull { variant ->
                val needle = normalizeBenchmarkText(variant)
                needle.isNotBlank() && normalizedVisible.any { it.contains(needle) }
            }
            if (hit != null) matched += hit else missing += group
        }
        if (missing.isNotEmpty()) {
            val missingAr = missing.joinToString("، ") { group ->
                "«${group.firstOrNull().orEmpty()}»"
            }
            return BenchmarkVerification(
                verdict = BenchmarkAutoVerdict.FAIL,
                evidenceAr = "في التطبيق الأمامي ($observedPackage) لم يظهر النص " +
                    "المطلوب: $missingAr" +
                    if (matched.isNotEmpty()) {
                        " (ظهر: ${matched.joinToString("، ") { "«$it»" }})."
                    } else {
                        "."
                    },
                observedPackage = observedPackage,
                matchedTexts = matched,
                missingTextGroups = missing,
                capturedAtMs = capturedAtMs
            )
        }
    }

    // كل المعايير المعلنة تحققت.
    val evidenceParts = mutableListOf<String>()
    if (expectation.expectedPackages.isNotEmpty()) {
        evidenceParts += "الحزمة الأمامية ($observedPackage) من المتوقعة"
    }
    if (matched.isNotEmpty()) {
        evidenceParts += "ظهر النص المطلوب " +
            matched.joinToString("، ") { "«$it»" }
    }
    val evidence = evidenceParts.joinToString("، ") + "."
    return if (expectation.sufficientForPass) {
        BenchmarkVerification(
            verdict = BenchmarkAutoVerdict.PASS,
            evidenceAr = evidence,
            observedPackage = observedPackage,
            matchedTexts = matched,
            capturedAtMs = capturedAtMs
        )
    } else {
        BenchmarkVerification(
            verdict = BenchmarkAutoVerdict.UNKNOWN,
            evidenceAr = "تحقق الشرط الضروري: $evidence لكن " +
                expectation.insufficientReasonAr.ifBlank {
                    "ذلك وحده لا يثبت نجاح المهمة"
                } + " — الحكم يدوي.",
            observedPackage = observedPackage,
            matchedTexts = matched,
            capturedAtMs = capturedAtMs
        )
    }
}
