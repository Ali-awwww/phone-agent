package com.example.onboarding

import androidx.core.content.edit

import android.content.Context

/**
 * «إعداد أول تشغيل موجَّه» (1.0.74): التطبيق صار غنيًا
 * (أذونات كثيرة ومزوّدات وثيمات وموثوقية خلفية) وبطاقة
 * الترحيب القديمة بخطوتين لا تكفي مستخدمًا جديدًا. هذا
 * المسار يوسّعها لا يكررها: سبع خطوات بترتيب ثابت، حالة
 * كل خطوة مقاسة حقيقية حيث أمكن (إمكانية الوصول
 * والإشعارات والبطارية من النظام، الاحتياطي من وجود
 * مفتاحه) أو قرار صريح محفوظ (تم/تخطي/سأكمل لاحقًا)،
 * وتقدم واضح «خطوة N من M»، واستئناف من حيث توقف،
 * وإعادة فتح من مركز الإعدادات والأدوات لمن أكمله.
 *
 * لا حجب لاستعمال التطبيق أبدًا: من تخطى كل شيء يستعمل
 * الوكيل، والتحذيرات الحرجة تبقى في شريط الحالة و«صحة
 * الوكيل» كما هي. لا طلب أذونات مفاجئ: كل زر يفتح صفحة
 * النظام الصحيحة بضغطة علي وحده، والحالة تُقاس عند
 * العودة. المزوّد الاحتياطي اختياري صراحة وبلا أي
 * اقتراح مدفوع.
 *
 * المنطق النقي هنا ([GuidedSetupPolicy]) منفصل عن الحفظ
 * ([GuidedSetupStore]) ليُختبر وحده. ملف الحفظ خاص
 * (wakeel_guided_setup) وخارج قائمة سماح النسخ الاحتياطي
 * عمدًا: حالة إعداد حالية على هذا الجهاز لا يبدّلها
 * استيراد نسخة قديمة، كقفل التطبيق وساعات الهدوء.
 */

/** خطوات الإعداد بترتيبها الثابت. */
enum class GuidedSetupStep(
    val titleAr: String,
    /** خطوة اختيارية صراحة: تخطيها لا ينقص شيئًا أساسيًا. */
    val optional: Boolean
) {
    // 1.0.95 (خطة القمة ٣): الترتيب بالأهمية لوصول أول
    // نجاح — الأساسي، ثم أول أمر، ثم الموثوقية، والاختياري
    // (مزوّد/ثيم) أخيرًا. كان الثيم والمزوّد قبل أول أمر
    // فأخّرا لحظة القيمة؛ الحفظ بأسماء الخطوات فلا تنكسر
    // حالة محفوظة بإعادة الترتيب.
    WELCOME("أهلًا بك في Agent ai", false),
    ACCESSIBILITY("خدمة إمكانية الوصول", false),
    FIRST_COMMAND("أول أمر ناجح", true),
    NOTIFICATIONS("الإشعارات", false),
    BATTERY("استثناء تحسين البطارية", false),
    PROVIDER("مزوّد احتياطي مجاني (اختياري)", true),
    THEME("اختيار الثيم", true)
}

/** حالة خطوة كما تُعرض لعلي. */
enum class GuidedStepState {
    /** مقاسة جاهزة أو أتمّها علي صراحة. */
    DONE,

    /** تخطاها علي بقرار صريح محفوظ. */
    SKIPPED,

    /** لم تُحسم بعد — «لاحقًا» ضمنيًا حتى يقرر. */
    PENDING
}

/**
 * وقائع مقاسة فعليًا تمرَّر للمنطق النقي. الثيم دائمًا
 * موجود فلا يُقاس: خطوته تتم بقرار علي (إبقاء الحالي أو
 * تثبيت معاينة). الاحتياطي يتم بوجود مفتاح مزوّد واحد
 * على الأقل — وجوده لا يعني أنه سيعمل الآن، والشاشة
 * تقول ذلك بصدق.
 */
data class GuidedSetupMeasured(
    val accessibilityEnabled: Boolean,
    val notificationsEnabled: Boolean,
    val batteryExempt: Boolean,
    val backupProviderKeyPresent: Boolean
)

/** ما حفظه علي من قرارات صريحة. */
data class GuidedSetupSaved(
    val started: Boolean = false,
    val completed: Boolean = false,
    /** ضغط «سأكمل لاحقًا»: البطاقة تنكمش لصف استئناف. */
    val later: Boolean = false,
    val currentStep: GuidedSetupStep? = null,
    val doneSteps: Set<GuidedSetupStep> = emptySet(),
    val skippedSteps: Set<GuidedSetupStep> = emptySet()
)

object GuidedSetupPolicy {

    val steps: List<GuidedSetupStep> = GuidedSetupStep.entries

    /**
     * حالة كل خطوة: القياس الحقيقي يتقدم على القرار
     * المحفوظ في الاتجاهين — إذن مُنح خارج المسار يظهر
     * «تم» ولو تخطاه علي قبلًا، وإذن سُحب بعد إتمامه
     * يعود «لاحقًا» بصدق لا «تم» كاذبة. الخطوات غير
     * المقاسة (ترحيب/ثيم/أول أمر) بقرار علي المحفوظ.
     */
    fun states(
        measured: GuidedSetupMeasured,
        saved: GuidedSetupSaved
    ): Map<GuidedSetupStep, GuidedStepState> =
        steps.associateWith { step ->
            val measuredDone: Boolean? = when (step) {
                GuidedSetupStep.ACCESSIBILITY ->
                    measured.accessibilityEnabled
                GuidedSetupStep.NOTIFICATIONS ->
                    measured.notificationsEnabled
                GuidedSetupStep.BATTERY ->
                    measured.batteryExempt
                GuidedSetupStep.PROVIDER ->
                    // بلا مفتاح ليست «ناقصة»: اختيارية،
                    // فتخطيها الصريح يبقى تخطيًا، وغياب
                    // المفتاح وحده لا يحسمها.
                    if (measured.backupProviderKeyPresent) {
                        true
                    } else {
                        null
                    }
                GuidedSetupStep.WELCOME,
                GuidedSetupStep.THEME,
                GuidedSetupStep.FIRST_COMMAND -> null
            }
            when {
                measuredDone == true -> GuidedStepState.DONE
                measuredDone == false -> GuidedStepState.PENDING
                step in saved.doneSteps -> GuidedStepState.DONE
                step in saved.skippedSteps ->
                    GuidedStepState.SKIPPED
                else -> GuidedStepState.PENDING
            }
        }

    /** خطوات محسومة (تم أو تخطي) من الكل. */
    fun resolvedCount(
        states: Map<GuidedSetupStep, GuidedStepState>
    ): Int = states.values.count {
        it != GuidedStepState.PENDING
    }

    fun allResolved(
        states: Map<GuidedSetupStep, GuidedStepState>
    ): Boolean = resolvedCount(states) == steps.size

    /**
     * 1.1.16 «أول خمس دقائق بلا احتكاك»: تدقيق عدّ
     * النقرات وجد أن آخر خطوتين اختياريتين (مزوّد/ثيم)
     * تفرضان قرارين ونقرتين بعد اكتمال الأساسي كله قبل
     * ظهور زر الإنهاء. الأساسي هو كل ما عدا الاختياريتين
     * الأخيرتين؛ أول أمر اختياري اسمًا لكنه لحظة القيمة
     * فهو من الأساسي هنا. عند حسمه يجوز الإنهاء فورًا
     * وتُحسم الاختياريتان «تخطي» بقرار الإنهاء نفسه —
     * تبقيان متاحتين من الإعدادات متى شاء.
     */
    val coreSteps: List<GuidedSetupStep> = listOf(
        GuidedSetupStep.WELCOME,
        GuidedSetupStep.ACCESSIBILITY,
        GuidedSetupStep.FIRST_COMMAND,
        GuidedSetupStep.NOTIFICATIONS,
        GuidedSetupStep.BATTERY
    )

    /** خطوات يجوز حسمها تخطيًا بقرار الإنهاء المبكر. */
    val deferrableSteps: List<GuidedSetupStep> = listOf(
        GuidedSetupStep.PROVIDER,
        GuidedSetupStep.THEME
    )

    fun canFinishEarly(
        states: Map<GuidedSetupStep, GuidedStepState>
    ): Boolean = !allResolved(states) && coreSteps.all {
        states[it] != GuidedStepState.PENDING
    }

    /**
     * خطوة مقاسة من النظام (وصول/إشعارات/بطارية) انتقلت
     * من غير مفعّلة إلى مفعّلة أثناء وقوف المستخدم عليها
     * (عاد من إعدادات النظام): تتقدم الواجهة تلقائيًا
     * بلا نقرة «مفعّلة — التالية» زائدة. لا تقدّم عند
     * فتح خطوة مفعّلة أصلًا للمراجعة — الانتقال فقط.
     */
    fun measuredTransitionDone(
        step: GuidedSetupStep,
        before: GuidedSetupMeasured,
        after: GuidedSetupMeasured
    ): Boolean = when (step) {
        GuidedSetupStep.ACCESSIBILITY ->
            !before.accessibilityEnabled &&
                after.accessibilityEnabled
        GuidedSetupStep.NOTIFICATIONS ->
            !before.notificationsEnabled &&
                after.notificationsEnabled
        GuidedSetupStep.BATTERY ->
            !before.batteryExempt && after.batteryExempt
        else -> false
    }

    /**
     * خطوة الاستئناف: المحفوظة إن بقيت غير محسومة، وإلا
     * أول غير محسومة، وإلا الأخيرة (ملخص الإكمال يعرضها
     * محسومة). إعادة الفتح بعد الإكمال تبدأ من الأولى
     * لمراجعة الكل — يقررها المستدعي بـ[restart].
     */
    fun resumeStep(
        states: Map<GuidedSetupStep, GuidedStepState>,
        saved: GuidedSetupSaved,
        restart: Boolean = false
    ): GuidedSetupStep {
        if (restart) return steps.first()
        val savedStep = saved.currentStep
        if (savedStep != null &&
            states[savedStep] == GuidedStepState.PENDING
        ) {
            return savedStep
        }
        return steps.firstOrNull {
            states[it] == GuidedStepState.PENDING
        } ?: steps.last()
    }

    /** الخطوة التالية غير المحسومة بعد [after]، أو null. */
    fun nextPending(
        states: Map<GuidedSetupStep, GuidedStepState>,
        after: GuidedSetupStep
    ): GuidedSetupStep? =
        steps.drop(after.ordinal + 1).firstOrNull {
            states[it] == GuidedStepState.PENDING
        }

    /** «خطوة ٣ من ٧» بأرقام عربية من موضع الخطوة فعلًا. */
    fun progressLineAr(step: GuidedSetupStep): String =
        "خطوة ${toArabicDigits(step.ordinal + 1)} من " +
            toArabicDigits(steps.size)

    /** سطر حالة مختصر لمركز الإعدادات وبطاقة الأذونات. */
    fun statusLineAr(
        states: Map<GuidedSetupStep, GuidedStepState>,
        saved: GuidedSetupSaved
    ): String = when {
        saved.completed && allResolved(states) ->
            "مكتمل — افتح لمراجعته متى شئت"
        resolvedCount(states) == 0 ->
            "لم يبدأ بعد — ${toArabicDigits(steps.size)} خطوات قصيرة"
        else ->
            "أُنجز ${toArabicDigits(resolvedCount(states))} من " +
                "${toArabicDigits(steps.size)} خطوات"
    }

    fun stateLabelAr(state: GuidedStepState): String =
        when (state) {
            GuidedStepState.DONE -> "تم"
            GuidedStepState.SKIPPED -> "تخطي"
            GuidedStepState.PENDING -> "لاحقًا"
        }

    fun toArabicDigits(value: Int): String =
        value.toString().map { c ->
            if (c in '0'..'9') '٠' + (c - '0') else c
        }.joinToString("")
}

/**
 * حفظ قرارات الإعداد في ملف خاص خارج قائمة سماح النسخ
 * الاحتياطي عمدًا (انظر تعليق الملف). لا أسرار هنا:
 * أسماء خطوات وأعلام فقط.
 */
class GuidedSetupStore(context: Context) {

    private val prefs = context.getSharedPreferences(
        PREFS_FILE, Context.MODE_PRIVATE
    )

    fun saved(): GuidedSetupSaved = GuidedSetupSaved(
        started = prefs.getBoolean(KEY_STARTED, false),
        completed = prefs.getBoolean(KEY_COMPLETED, false),
        later = prefs.getBoolean(KEY_LATER, false),
        currentStep = prefs.getString(KEY_CURRENT_STEP, null)
            ?.let { name ->
                GuidedSetupStep.entries.firstOrNull {
                    it.name == name
                }
            },
        doneSteps = readSteps(KEY_DONE),
        skippedSteps = readSteps(KEY_SKIPPED)
    )

    private fun readSteps(key: String): Set<GuidedSetupStep> =
        prefs.getStringSet(key, emptySet()).orEmpty()
            .mapNotNull { name ->
                GuidedSetupStep.entries.firstOrNull {
                    it.name == name
                }
            }.toSet()

    private fun writeSteps(
        key: String,
        steps: Set<GuidedSetupStep>
    ) {
        prefs.edit {
            putStringSet(key, steps.map { it.name }.toSet())
        }
    }

    /** فتح المسار: بدأ، ولم يعد «لاحقًا» مؤجلًا. */
    fun markStarted(current: GuidedSetupStep) {
        prefs.edit {
            putBoolean(KEY_STARTED, true)
            putBoolean(KEY_LATER, false)
            putString(KEY_CURRENT_STEP, current.name)
        }
    }

    fun saveCurrentStep(step: GuidedSetupStep) {
        prefs.edit {
            putBoolean(KEY_STARTED, true)
            putString(KEY_CURRENT_STEP, step.name)
        }
    }

    /** «سأكمل لاحقًا»: يحفظ موضعه وينكمش التذكير. */
    fun markLater(current: GuidedSetupStep) {
        prefs.edit {
            putBoolean(KEY_STARTED, true)
            putBoolean(KEY_LATER, true)
            putString(KEY_CURRENT_STEP, current.name)
        }
    }

    fun markDone(step: GuidedSetupStep) {
        val current = saved()
        writeSteps(KEY_DONE, current.doneSteps + step)
        writeSteps(KEY_SKIPPED, current.skippedSteps - step)
    }

    fun markSkipped(step: GuidedSetupStep) {
        val current = saved()
        writeSteps(KEY_SKIPPED, current.skippedSteps + step)
        writeSteps(KEY_DONE, current.doneSteps - step)
    }

    fun markCompleted() {
        prefs.edit {
            putBoolean(KEY_STARTED, true)
            putBoolean(KEY_COMPLETED, true)
            putBoolean(KEY_LATER, false)
        }
    }

    /** إعادة فتح بعد الإكمال: مراجعة من الأولى بلا مسح قرارات. */
    fun reopenForReview() {
        prefs.edit {
            putBoolean(KEY_COMPLETED, false)
            putBoolean(KEY_LATER, false)
            putString(KEY_CURRENT_STEP, GuidedSetupStep.WELCOME.name)
        }
    }

    companion object {
        const val PREFS_FILE = "wakeel_guided_setup"
        private const val KEY_STARTED = "started"
        private const val KEY_COMPLETED = "completed"
        private const val KEY_LATER = "later"
        private const val KEY_CURRENT_STEP = "current_step"
        private const val KEY_DONE = "done_steps"
        private const val KEY_SKIPPED = "skipped_steps"
    }
}
