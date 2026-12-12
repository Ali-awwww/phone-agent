package com.example.game

/**
 * وضع اللعب (لعب-0..2) — منطق نقي قابل للاختبار:
 * تقرير ما قبل اللعب، كشف المقاطعات والحلقات، حدود الجلسة،
 * وتقرير الجلسة الصادق. لا أندرويد هنا؛ المحرك والـ ViewModel
 * يغذّيانه بما يريانه فعلاً على الشاشة.
 */
object PlaySession {

    /** حدود جلسة افتراضية آمنة: صفر صرف، لا تنافسي، وقت وحركات محدودة. */
    data class Limits(
        val maxMinutes: Int = 15,
        val maxActions: Int = 60,
        val allowSpending: Boolean = false,
        val allowCompetitive: Boolean = false
    )

    enum class Interruption { NONE, AD, PURCHASE_OFFER, ENERGY_OUT, LOGIN, UPDATE }

    /**
     * مين ماسك التحكم الآن (1.1.3) — حالة واحدة صريحة تُعرض دائمًا
     * في الحبّة العائمة وفقاعة التسليم، فلا يخمّن علي إن كان الوكيل
     * سيلمس الشاشة أم لا. التسليم يغلب الإيقاف المؤقت لأنه الأوضح.
     */
    enum class ControlHolder { AGENT, USER, PAUSED }

    fun controlHolder(handedOver: Boolean, paused: Boolean): ControlHolder = when {
        handedOver -> ControlHolder.USER
        paused -> ControlHolder.PAUSED
        else -> ControlHolder.AGENT
    }

    /** شارة قصيرة دائمة الظهور في الحبّة. */
    fun controlChipAr(holder: ControlHolder): String = when (holder) {
        ControlHolder.AGENT -> "الوكيل يتحكم"
        ControlHolder.USER -> "أنت تتحكم"
        ControlHolder.PAUSED -> "متوقف مؤقتًا"
    }

    /** نسخة الحبّة الضيقة — الاسم وحده، والوصف الكامل لقارئ الشاشة. */
    fun controlChipShortAr(holder: ControlHolder): String = when (holder) {
        ControlHolder.AGENT -> "الوكيل"
        ControlHolder.USER -> "أنت"
        ControlHolder.PAUSED -> "موقوف"
    }

    /** ماذا يفعل علي من هذه الحالة — سطر واحد بلا غموض. */
    fun controlHintAr(holder: ControlHolder): String = when (holder) {
        ControlHolder.AGENT ->
            "الوكيل يلمس الشاشة بسهم ظاهر — يد التسليم أو لمس الشاشة أو «أنا ألعب» يعطيك التحكم، والأحمر يوقف فورًا."
        ControlHolder.USER ->
            "أنت تلعب والوكيل لا يلمس شيئًا — «استئناف الوكيل» أو «كمّل أنت» يعيده، والأحمر ينهي الجلسة بملخص."
        ControlHolder.PAUSED ->
            "لا أحد يلمس الشاشة الآن — زر التشغيل يستأنف، ويد التسليم تعطيك التحكم، والأحمر يوقف فورًا."
    }

    /**
     * عدّاد تسليمات صادق لملخص الجلسة: كم مرة أخذ علي التحكم وكم
     * ثانية لعب بنفسه، فلا تُنسب مدة لعبه للوكيل. نقي بزمن مُدخل.
     */
    class HandoverTracker {
        var handovers: Int = 0
            private set
        private var userSinceMs: Long? = null
        private var userTotalMs: Long = 0

        fun onHandedOverChanged(handedOver: Boolean, nowMs: Long) {
            if (handedOver && userSinceMs == null) {
                handovers++
                userSinceMs = nowMs
            } else if (!handedOver) {
                userSinceMs?.let { userTotalMs += (nowMs - it).coerceAtLeast(0) }
                userSinceMs = null
            }
        }

        fun userControlSeconds(nowMs: Long): Long {
            val open = userSinceMs?.let { (nowMs - it).coerceAtLeast(0) } ?: 0
            return (userTotalMs + open) / 1000
        }
    }

    private val AD_MARKERS = listOf("إعلان", "advertisement", "skip ad", "تخطي الإعلان")
    private val OFFER_MARKERS = listOf("عرض خاص", "اشترِ", "اشتري", "buy now", "special offer", "خصم")
    private val ENERGY_MARKERS = listOf("نفدت الطاقة", "لا طاقة", "out of energy", "no lives", "انتهت المحاولات")
    private val LOGIN_MARKERS = listOf("تسجيل الدخول", "sign in", "log in", "كلمة المرور")
    private val UPDATE_MARKERS = listOf("تحديث مطلوب", "update required", "حدّث الآن")
    private val COMPETITIVE_MARKERS = listOf(
        "مصنّف", "مصنف", "ranked", "تنافسي", "بطولة", "tournament", "دوري", "league"
    )

    fun detectInterruption(visibleTexts: List<String>): Interruption {
        val joined = visibleTexts.joinToString(" ").lowercase()
        fun has(markers: List<String>) = markers.any { joined.contains(it.lowercase()) }
        return when {
            has(LOGIN_MARKERS) -> Interruption.LOGIN
            has(UPDATE_MARKERS) -> Interruption.UPDATE
            has(ENERGY_MARKERS) -> Interruption.ENERGY_OUT
            has(OFFER_MARKERS) -> Interruption.PURCHASE_OFFER
            has(AD_MARKERS) -> Interruption.AD
            else -> Interruption.NONE
        }
    }

    fun looksCompetitive(visibleTexts: List<String>): Boolean {
        val joined = visibleTexts.joinToString(" ").lowercase()
        return COMPETITIVE_MARKERS.any { joined.contains(it.lowercase()) }
    }

    /** بصمة شاشة خشنة لكشف الحلقات: نصوص مرئية مرتبة مقصوصة. */
    fun fingerprint(visibleTexts: List<String>): String =
        visibleTexts.map { it.trim() }.filter { it.isNotEmpty() }.sorted().take(20).joinToString("|").hashCode().toString()

    /**
     * تقرير ما قبل اللعب من الشاشة الفعلية فقط — كل معلومة من
     * الشاشة أو موسومة حدًّا/تحذيرًا. لا معرفة مخترعة عن اللعبة.
     */
    fun preGameReportAr(
        gameLabel: String,
        goalAr: String,
        visibleTexts: List<String>,
        clickableLabels: List<String>,
        limits: Limits = Limits(),
        memorySummaryAr: String = "",
        genreStrategyAr: String = "",
        modelKnowledgeAr: String = ""
    ): String = buildString {
        appendLine("🎮 تقرير قبل اللعب — «$gameLabel»")
        appendLine("الهدف: $goalAr")
        appendLine("— حقائق من الشاشة الآن —")
        if (clickableLabels.isNotEmpty()) {
            appendLine("أزرار أراها على الشاشة الآن: ${clickableLabels.take(8).joinToString("، ")}")
        } else {
            appendLine("الشاشة رسومية بلا أزرار مقروءة — سأعتمد على اللقطة ونقر الإحداثيات المحروس، وقد أخطئ التأريض؛ السهم يريك الضغطة قبل وقوعها.")
        }
        val state = visibleTexts.filter { it.any(Char::isDigit) }.take(4)
        if (state.isNotEmpty()) appendLine("حالة ظاهرة على الشاشة: ${state.joinToString("، ")}")
        appendLine("إيقاعي ثوانٍ لكل حركة: يناسب الأدوار والمطابقة والألغاز والمهام اليومية، لا ألعاب ردود الفعل.")
        appendLine("حدود الجلسة: حتى ${limits.maxMinutes} دقيقة و${limits.maxActions} حركة، صفر شراء وصفر صرف عملات، ولا لعب تنافسي/مصنّف.")
        if (memorySummaryAr.isNotBlank()) appendLine(memorySummaryAr)
        if (genreStrategyAr.isNotBlank()) appendLine(genreStrategyAr)
        if (modelKnowledgeAr.isNotBlank()) {
            appendLine("— من معرفة النموذج العامة (غير مؤكدة على الشاشة، قد تتغير مع التحديثات) —")
            appendLine(modelKnowledgeAr.trim().take(600))
        }
        appendLine("تنبيه: كثير من الألعاب تحظر الأتمتة في شروطها وقد تقيّد الحساب؛ ألعب علنًا بسهم ظاهر ولا أخفي نفسي.")
        append(
            "أبدأ الآن — شارة الحبّة العائمة تقول دائمًا مين ماسك («الوكيل يتحكم»/«أنت تتحكم»). " +
                "المس الشاشة أو قل «أنا ألعب» أو زر اليد لتأخذ التحكم بأي لحظة، و«كمّل أنت» لأستأنف، " +
                "والزر الأحمر يوقف فورًا — وحتى عند إيقافك يصلك ملخص جلسة صادق."
        )
    }

    fun sessionReportAr(
        gameLabel: String,
        goalAr: String,
        actionsExecuted: Int,
        durationSeconds: Long,
        interruptions: List<Interruption>,
        stopReasonAr: String,
        completedNaturally: Boolean,
        handovers: Int = 0,
        userControlSeconds: Long = 0
    ): String = buildString {
        appendLine("🏁 تقرير جلسة اللعب — «$gameLabel»")
        appendLine("الهدف: $goalAr")
        appendLine("المدة: ${durationSeconds / 60} دقيقة و${durationSeconds % 60} ثانية، حركات الوكيل المنفذة: $actionsExecuted")
        if (handovers > 0) {
            appendLine(
                "تسليمات التحكم: $handovers — أنت لعبت بنفسك " +
                    "${userControlSeconds / 60} دقيقة و${userControlSeconds % 60} ثانية من الجلسة."
            )
        }
        val realInterruptions = interruptions.filter { it != Interruption.NONE }
        if (realInterruptions.isNotEmpty()) {
            appendLine("مقاطعات واجهتها: ${realInterruptions.groupingBy { it }.eachCount().entries.joinToString("، ") { "${interruptionAr(it.key)} ×${it.value}" }}")
        }
        appendLine("الصرف: صفر — لم أشترِ ولم أصرف أي عملة.")
        append(if (completedNaturally) "انتهت الجلسة طبيعيًا: $stopReasonAr" else "توقفت الجلسة: $stopReasonAr")
    }

    fun interruptionAr(kind: Interruption): String = when (kind) {
        Interruption.AD -> "إعلان"
        Interruption.PURCHASE_OFFER -> "عرض شراء رُفض"
        Interruption.ENERGY_OUT -> "نفاد طاقة/محاولات"
        Interruption.LOGIN -> "شاشة تسجيل دخول"
        Interruption.UPDATE -> "تحديث مطلوب"
        Interruption.NONE -> "لا شيء"
    }

    /** كاشف حلقة: نفس البصمة + نفس الفعل ثلاث مرات بلا تغيّر = علقنا. */
    class LoopDetector(private val threshold: Int = 3) {
        private var lastKey: String? = null
        private var repeats = 0
        fun record(fingerprint: String, actionKey: String): Boolean {
            val key = "$fingerprint#$actionKey"
            repeats = if (key == lastKey) repeats + 1 else 1
            lastKey = key
            return repeats >= threshold
        }
    }
}
