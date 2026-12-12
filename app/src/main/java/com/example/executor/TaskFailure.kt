package com.example.executor

import com.example.data.local.ActionLogEntity
import com.example.data.local.TaskRunEntity
import com.example.model.StepVerificationStatus
import com.example.providers.FreeProviders
import com.example.providers.ProviderErrorKind
import com.example.security.DisconnectionCategory

/**
 * 1.1.17 «لماذا تفشل المهمة؟» — تصنيف موحّد نقي لأسباب
 * فشل/توقف مهمة بدأ تنفيذها. قبلها: نسبة نجاح وتقرير
 * استرداد نصي، لكن سبب النهاية يضيع في نصوص حرة فلا
 * يُعرف أين تضيع المهام فعلًا (حصة؟ عنصر غائب؟ شاشة
 * تغيّرت؟ موافقة؟ سقف؟). هنا فئة واحدة رئيسية + مرحلة
 * تُسجَّلان مع رأس المهمة — فئات فقط، بلا نص شاشة ولا
 * محتوى مهمة ولا أسرار، وبلا أي إرسال خارجي.
 *
 * لا فئة «أخرى» تتسع لكل شيء: كل نهاية فشل حقيقية في
 * حلقة الخطة والمنفّذ لها فئتها، وUNEXPECTED_ERROR
 * للاستثناء الذي لا يصنّف بوضوح وحده. مهام قبل هذا
 * الإصدار بلا سبب مسجل تظهر «غير مصنّف» بصدق في
 * التجميع، بلا تخمين من نصوصها القديمة.
 */
enum class TaskFailureReason(
    val labelAr: String,
    /** خطوة عملية واحدة لعلاج هذا السبب إن تكرر. */
    val adviceAr: String
) {
    QUOTA_EXHAUSTED(
        "نفدت حصة المزوّدات المجانية",
        "فعّل مزوّدًا احتياطيًا مجانيًا آخر من «المزوّدات " +
            "المجانية» أو انتظر تجدد الحصة — لا دفع هنا."
    ),
    PROVIDER_AUTH(
        "رُفض مفتاح مزوّد أو صلاحيته",
        "راجع مفتاح المزوّد في بطاقته واختبره من هناك."
    ),
    MODEL_BUSY(
        "خوادم النموذج مشغولة",
        "أعد المحاولة بعد لحظات؛ الضغط من الخادم لا من هاتفك."
    ),
    NETWORK_TIMEOUT(
        "شبكة أو مهلة انتظار",
        "تحقق من الاتصال ثم أعد الأمر؛ الشبكة الضعيفة " +
            "تقطع قرار النموذج وسط المهمة."
    ),
    MODEL_NO_NEXT_STEP(
        "النموذج لم يقترح خطوة تالية",
        "صِغ الأمر بخطوات أصغر وأوضح، أو افتح الشاشة " +
            "المستهدفة بنفسك ثم أعد الأمر."
    ),
    ELEMENT_NOT_FOUND(
        "العنصر أو التطبيق غير موجود على الشاشة",
        "افتح الشاشة التي فيها العنصر بنفسك ثم أعد الأمر، " +
            "أو سمِّ العنصر كما يظهر حرفيًا."
    ),
    SCREEN_UNREADABLE(
        "تعذّرت قراءة الشاشة",
        "فعّل خدمة إمكانية الوصول من الإعدادات — بلا " +
            "قراءة شاشة لا تنفيذ آمن."
    ),
    VERIFICATION_FAILED(
        "نُفّذت الخطوة ولم يتحقق أثرها",
        "جرّب صياغة أدق للهدف؛ إن تكرر على التطبيق نفسه " +
            "فشاشته تغيّرت غالبًا عن المتوقع."
    ),
    UNABLE_TO_VERIFY(
        "تعذّر التحقق من أثر الخطوة",
        "تحقق بنفسك من النتيجة على الشاشة قبل إعادة الأمر " +
            "حتى لا يتكرر ما تم فعلًا."
    ),
    SENSITIVE_SCREEN(
        "شاشة حساسة أوقفت التنفيذ",
        "أكمل الشاشة الحساسة (كلمة مرور/دفع/بصمة) بنفسك " +
            "ثم أعد الجزء الباقي وحده."
    ),
    POLICY_BLOCKED(
        "سياسة الأمان منعت الخطوة",
        "هذا منع مقصود لحمايتك؛ صِغ بديلًا آمنًا للهدف نفسه."
    ),
    APPROVAL_REJECTED(
        "رفضتَ الموافقة على خطوة حساسة",
        "لا إجراء مطلوب — الرفض قرارك وسُجّل كما هو."
    ),
    APPROVAL_TIMEOUT(
        "انتهت مهلة الموافقة",
        "عند ظهور بطاقة الموافقة قرّر خلال مهلتها، أو " +
            "امنح سماحًا دائمًا ضيّق النطاق لهذا النوع إن وثقت به."
    ),
    COMPLETION_GUARD(
        "حارس الانتهاء أوقف تكرارًا مدمرًا",
        "إن أردت التكرار فعلًا صرّح بالتعدد في أمرك " +
            "(«احذف الصور الخمس») وإلا فالتوقف حماية لك."
    ),
    STALE_SCREEN(
        "الشاشة تغيّرت قبل التنفيذ",
        "ثبّت الشاشة المستهدفة (أغلق الإشعارات المنبثقة) " +
            "ثم أعد الأمر."
    ),
    LOOP_DETECTED(
        "حلقة بلا تقدّم",
        "صِغ الهدف بخطوات أصغر؛ التوقف بدل الدوران مقصود."
    ),
    STEP_CEILING(
        "بلغت المهمة سقف الخطوات",
        "قسّم الأمر الكبير إلى أوامر أصغر متتابعة."
    ),
    USER_STOPPED(
        "أوقفتَ المهمة بنفسك",
        "لا إجراء مطلوب — الاستئناف من بطاقة الخطة يكمل " +
            "الباقي فقط."
    ),
    USER_CANCELLED(
        "أُلغيت المهمة",
        "لا إجراء مطلوب — أعد إرسال الجزء الباقي إن أردت."
    ),
    UNEXPECTED_ERROR(
        "عطل غير متوقع",
        "أعد المحاولة؛ إن تكرر راجع «صحة الوكيل» وسجل " +
            "الأعطال المحلي."
    );

    companion object {
        fun fromName(name: String?): TaskFailureReason? =
            entries.firstOrNull { it.name == name }
    }
}

/** مرحلة المهمة التي وقع فيها سبب التوقف. */
enum class TaskFailureStage(val labelAr: String) {
    DECISION("قرار النموذج"),
    APPROVAL("الموافقة"),
    GATE("بوابة الأمان"),
    OBSERVATION("رصد الشاشة"),
    EXECUTION("تنفيذ الخطوة"),
    VERIFICATION("التحقق من الأثر"),
    USER("قرارك");

    companion object {
        fun fromName(name: String?): TaskFailureStage? =
            entries.firstOrNull { it.name == name }
    }
}

/** سبب رئيسي واحد + مرحلته — ما يُسجَّل مع رأس المهمة. */
data class TaskFailure(
    val reason: TaskFailureReason,
    val stage: TaskFailureStage
)

object TaskFailurePolicy {

    /** تصنيف استثناء نداء نموذج/مزوّد إلى سبب مهمة. */
    fun fromThrowable(error: Throwable?): TaskFailure {
        val kind = FreeProviders.classifyThrowable(error)
        val reason = when (kind) {
            ProviderErrorKind.QUOTA ->
                TaskFailureReason.QUOTA_EXHAUSTED
            ProviderErrorKind.AUTH ->
                TaskFailureReason.PROVIDER_AUTH
            ProviderErrorKind.TRANSIENT -> {
                // المؤقت يخلط ضغط خادم وشبكة ومهلة؛
                // تصنيف الاتصال القائم يفرّق بينها.
                when (
                    com.example.security.classifyModelError(error)
                        .category
                ) {
                    DisconnectionCategory.MODEL_BUSY ->
                        TaskFailureReason.MODEL_BUSY
                    DisconnectionCategory.NETWORK_ERROR ->
                        TaskFailureReason.NETWORK_TIMEOUT
                    else -> TaskFailureReason.MODEL_BUSY
                }
            }
            ProviderErrorKind.PERMANENT ->
                TaskFailureReason.UNEXPECTED_ERROR
        }
        return TaskFailure(reason, TaskFailureStage.DECISION)
    }

    /**
     * سبب خطوة منفّذ لم تنجح، من وقائع نتيجتها فقط:
     * بوابة/حساسية/تحقق. [screenReadable] من وجود خدمة
     * إمكانية الوصول وقت التنفيذ — غيابها سبب مستقل عن
     * غياب العنصر لأن علاجه مختلف.
     */
    fun fromStepOutcome(
        verificationStatus: StepVerificationStatus,
        sensitiveUiDetected: Boolean,
        unableToVerify: Boolean,
        screenReadable: Boolean
    ): TaskFailure = when {
        sensitiveUiDetected -> TaskFailure(
            TaskFailureReason.SENSITIVE_SCREEN,
            TaskFailureStage.GATE
        )
        !screenReadable -> TaskFailure(
            TaskFailureReason.SCREEN_UNREADABLE,
            TaskFailureStage.OBSERVATION
        )
        unableToVerify ||
            verificationStatus ==
            StepVerificationStatus.UNABLE_TO_VERIFY ->
            TaskFailure(
                TaskFailureReason.UNABLE_TO_VERIFY,
                TaskFailureStage.VERIFICATION
            )
        verificationStatus ==
            StepVerificationStatus.NOT_FOUND_ON_SCREEN ->
            TaskFailure(
                TaskFailureReason.ELEMENT_NOT_FOUND,
                TaskFailureStage.EXECUTION
            )
        else -> TaskFailure(
            TaskFailureReason.VERIFICATION_FAILED,
            TaskFailureStage.VERIFICATION
        )
    }
}

/** صف سبب في بطاقة «لماذا تفشل مهامي؟». */
data class TaskFailureCount(
    /** null = غير مصنّف (مهمة قبل 1.1.17 أو بلا سبب مسجل). */
    val reason: TaskFailureReason?,
    val count: Int,
    /** نسبة من مجموع المهام الفاشلة/المتوقفة المحسوبة. */
    val percent: Int
) {
    val labelAr: String
        get() = reason?.labelAr
            ?: "غير مصنّف (قبل هذا الإصدار)"
}

data class TaskFailureStats(
    val windowDays: Int,
    /** مهام فاشلة/جزئية/ملغاة/غير موثقة أو بسبب مسجل. */
    val totalFailedOrStopped: Int,
    /** مرتبة تنازليًا بالعدد، غير المصنّف أخيرًا عند التساوي. */
    val counts: List<TaskFailureCount>
) {
    /** أكثر سبب مصنّف تكرارًا — أساس خطوة العلاج. */
    val topReason: TaskFailureReason?
        get() = counts.firstOrNull { it.reason != null }?.reason
}

object TaskFailureStatsPolicy {

    /**
     * تجميع آخر [windowDays] يومًا من مهام مجمّعة فعلًا
     * ([TaskHistory.group]) ورؤوسها: تُحسب المهمة إن
     * نتيجتها فشل/جزئي/إلغاء/تعذّر تحقق أو لها سبب مسجل
     * (إيقاف علي بعد خطوات ناجحة نتيجته في السجل نجاح،
     * وسببه المسجل وحده يكشف التوقف). مهمة بلا رأس مسجل
     * (قبل 1.0.57) لا تُحسب — كما إحصاء النجاح. سبب
     * غائب/غير معروف الاسم = غير مصنّف بصدق، لا تخمين.
     */
    fun summarize(
        logs: List<ActionLogEntity>,
        runs: List<TaskRunEntity>,
        nowMs: Long,
        windowDays: Int = 30
    ): TaskFailureStats {
        val windowStart =
            nowMs - windowDays.coerceAtLeast(1) * 86_400_000L
        val runById = runs.associateBy { it.taskId }
        val counted = TaskHistory.group(logs, runs).filter { entry ->
            val run = runById[entry.taskId]
            entry.commandAr != null &&
                entry.startedAtMs in windowStart..nowMs &&
                (entry.outcome == TaskOutcome.FAILED ||
                    entry.outcome == TaskOutcome.PARTIAL ||
                    entry.outcome == TaskOutcome.CANCELLED ||
                    entry.outcome == TaskOutcome.UNVERIFIED ||
                    run?.failureReason != null)
        }
        val byReason = counted.groupingBy { entry ->
            TaskFailureReason.fromName(
                runById[entry.taskId]?.failureReason
            )
        }.eachCount()
        val total = counted.size
        val counts = byReason.entries
            .map { (reason, count) ->
                TaskFailureCount(
                    reason = reason,
                    count = count,
                    percent = if (total == 0) 0
                    else count * 100 / total
                )
            }
            .sortedWith(
                compareByDescending<TaskFailureCount> { it.count }
                    .thenBy { it.reason == null }
                    .thenBy { it.labelAr }
            )
        return TaskFailureStats(
            windowDays = windowDays,
            totalFailedOrStopped = total,
            counts = counts
        )
    }
}
