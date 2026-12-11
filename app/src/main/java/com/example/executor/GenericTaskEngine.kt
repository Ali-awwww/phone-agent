package com.example.executor

import com.example.model.AgentPlanStep
import java.text.Normalizer

/**
 * المنفّذ العام — النواة الحتمية (v1.0.23).
 *
 * كود خالص Kotlin تماماً (بلا أي استيراد أندرويد) ليُختبر على JVM مباشرة
 * بـ kotlinc العادي. كل القرارات هنا حتمية: لا تخطيط مستقل، لا قرارات
 * نموذج — خطة ثابتة يعرضها الوكيل ويوافق عليها علي ثم تُنفَّذ خطوة
 * بخطوة مع تحقق بعد كل خطوة (بحث v1.0.23 §3.2 و§7).
 *
 * ما يغطيه هذا الملف:
 * - ثوابت المهمة (حد الخطوات، مهلات التثبيت، مفتاح Q1).
 * - قواعد التوقف (StopRule) مع رسالتها العربية الصادقة لكل قاعدة.
 * - بناء خطة التثبيت الحتمية وخطة مهمة اللعبة (نصاً يعرض على علي).
 * - آلة حالات المهمة العامة (حتمية، الساعة تُمرَّر من الخارج).
 * - فحص نصوص الشاشة بحثاً عن شروط التوقف (دفع / حماية / دخول / تحقق).
 * - استخراج نتائج بحث المتجر، والتحقق من صيغة اسم الحزمة.
 *
 * ما لا يفعله هذا الملف عمداً:
 * - لا يفتح أي تطبيق ولا ينقر أي زر (ذلك في PlayStoreDriver /
 *   GameTaskDriver مع خدمة إمكانية الوصول).
 * - لا يثبّت شيئاً صامتاً (مستحيل لتطبيق عادي — بحث §3.1).
 * - لا يحلّ اسم تطبيق إلى حزمة من تلقاء نفسه (لا API رسمي — بحث §5).
 */

object GenericTaskConfig {
    /** أقصى عدد خطوات لمهمة واحدة قبل أن يتوقف الوكيل ويسأل (بحث §6.3 سؤال 6 — التوصية 10). */
    const val MAX_STEPS: Int = 10

    /** الفاصل بين فحوصات اكتمال التثبيت (نفس إيقاع حلقة الاختبار 500ms مضاعفاً أربع مرات — التنزيل بطيء). */
    const val INSTALL_POLL_MS: Long = 2_000L

    /**
     * مهلة انتظار اكتمال التنزيل والتثبيت لتطبيق صغير على شبكة بطيئة
     * (بحث §3.3: لا يُعتبر «التأخر» فشلاً قبل مهلة واضحة).
     */
    const val INSTALL_TIMEOUT_MS: Long = 10 * 60 * 1000L

    /** مهلة ظهور صفحة تفاصيل التطبيق في المتجر بعد فتح الرابط العميق. */
    const val STORE_PAGE_TIMEOUT_MS: Long = 30_000L

    /** مهلة ظهور اللعبة في المقدمة بعد الإطلاق (نفس مهلة حلقة الاختبار — إقلاع بارد بطيء على Infinix). */
    const val GAME_LAUNCH_TIMEOUT_MS: Long = 10_000L

    /**
     * سؤال Q1 (بحث §6.3): هل يجوز للوكيل أن ينقر زر «تثبيت» في Play Store
     * نيابة عن علي بعد موافقته على التطبيق المحدد؟
     *
     * **قُرّر من علي 2026-12-04 (~15:30): نعم** — الوكيل ينقر «تثبيت»
     * بنفسه بعد موافقة علي على التطبيق المحدد. الموافقة على تطبيق محدد
     * بوابة لا تُتجاوز أبداً: `isInstallTapAllowedFor` أدناه يرفض النقر
     * إن كان التطبيق أمامنا غير التطبيق الموافَق عليه (حزمة مختلفة أو
     * صفحة مختلفة) — موافقة على تطبيق X لا تأذن أبداً بنقر تثبيت Y.
     * حوار الموافقة على التثبيت نفسه يبقى إلزامياً في الحالتين.
     */
    const val AGENTIC_INSTALL_TAP_ENABLED: Boolean = true

    /** حزمة متجر Google Play (للتحقق من أن المقدمة هي المتجر فعلاً). */
    const val PLAY_STORE_PACKAGE: String = "com.android.vending"
}

/**
 * قاعدة توقف — كل ما يوقف المهمة له رسالته العربية الصادقة الخاصة به،
 * فلا يوجد فشل صامت ولا رسالة عامة مبهمة.
 */
enum class StopRule(val messageAr: String) {
    PAYWALL("هذا التطبيق مدفوع — وصلت إلى شاشة الدفع وتوقفت. الوكيل لا يشتري أبداً؛ أكمل الشراء بنفسك إن أردت."),
    PLAY_PROTECT("أظهر Play Protect تحذير أمان أثناء التثبيت فتوقفت فوراً — إليك التحذير كما ظهر، ولن أتجاوزه."),
    LOGIN_WALL("وصلت المهمة إلى شاشة تسجيل دخول فتوقفت — سجّل دخولك بنفسك ثم أعد الأمر."),
    CAPTCHA("وصلت المهمة إلى تحقق بشري فتوقفت — أكمله بنفسك؛ التحقق البشري صُمم لمنع الأتمتة."),
    PERMISSION_DIALOG("ظهر حوار إذن نظام أثناء المهمة فتوقفت — منح الأذونات قرارك أنت، لا ينقر الوكيل «السماح» نيابة عنك."),
    EMPTY_TREE("هذه اللعبة لا تعرض أزراراً يمكنني قراءتها (واجهة رسومية — مستطيل فارغ واحد) — لا أستطيع إكمال المهمة بهذه الطريقة، ولن أنقر أعمى على إحداثيات."),
    SENSITIVE_SCREEN("ظهرت شاشة حساسة (كلمة مرور / دفع / رمز تحقق) أثناء المهمة فتوقفت فوراً."),
    STEP_TIMEOUT("انتهت مهلة الخطوة دون تغيّر الشاشة كما هو متوقع — توقفت بدل الاستمرار أعمى."),
    MAX_STEPS_REACHED("بلغت المهمة حد الخطوات (10) دون اكتمال — توقفت. قل لي كيف أكمل أو أعد الأمر بخطوات أصغر."),
    INSTALL_TIMEOUT("انتهت مهلة التنزيل (10 دقائق) دون اكتمال التثبيت — قد يكون التنزيل ما زال معلقاً على الشبكة البطيئة؛ افتح المتجر لترى حالته."),
    NOT_FOUND("لم أجد التطبيق في المتجر بهذا الاسم — تأكد من الاسم أو أرسل اسم الحزمة (com.…)."),
    NO_NETWORK("لا يوجد اتصال بالشبكة حالياً — المتجر يحتاج حساب Google واتصالاً لتنزيل التطبيقات."),
    USER_CANCELLED("ألغيت المهمة بناءً على طلبك."),
    SERVICE_NOT_ENABLED("خدمة إمكانية الوصول غير مفعّلة — فعّلها من شاشة الإعدادات أولاً قبل أي مهمة تنفيذية."),
    NOT_APPROVED_APP("الموافقة كانت على تطبيق آخر — توقفت دون نقر «تثبيت». موافقة علي على تطبيق لا تأذن أبداً بتثبيت تطبيق غيره.")
}

/** هدف تثبيت واحد: الاسم كما قاله علي، والحزمة إن عُرفت (قد تكون null). */
data class InstallTarget(
    val appName: String,
    val packageName: String? = null
) {
    /** نص العرض في خطة التثبيت وحوار الموافقة — الحزمة «غير معروفة» بصراحة إن لم تُعرف. */
    val displayNameAr: String
        get() = if (!packageName.isNullOrBlank()) "$appName ($packageName)" else "$appName (الحزمة غير معروفة — اخترتها من المتجر)"
}

/** طلب موافقة التثبيت — يُعرض في حوار صريح قبل أي خطوة تثبيت (بحث §7). */
data class InstallConsentRequest(
    val target: InstallTarget,
    val rawCommand: String,
    /** من أين جاء الهدف: «حزمة صريحة» / «صفحة المتجر المفتوحة». */
    val sourceAr: String
) {
    val consentTextAr: String
        get() = "سأثبّت ${target.displayNameAr} من Play Store — موافق؟\n" +
            "الوكيل لا يشتري ولا يثبّت دون موافقتك على التطبيق المحدد."
}

/** خطوة واحدة في خطة حتمية معروضة على علي قبل التنفيذ. */
data class GenericTaskStep(
    val stepNumber: Int,
    val titleAr: String,
    val descriptionAr: String,
    /** هل ينفذها الوكيل بنفسه أم ينتظر أن يفعلها علي بيده؟ */
    val doneByUserAr: String = "الوكيل"
)

/** خطة مهمة حتمية كاملة — تُعرض نصاً في المحادثة قبل أي تنفيذ. */
data class GenericTaskPlan(
    val titleAr: String,
    val steps: List<GenericTaskStep>,
    val safetyNoteAr: String = "الوكيل لا يشتري ولا يثبّت دون موافقتك على التطبيق المحدد، ويتوقف فوراً عند أي شاشة دفع أو تحذير أمان أو تسجيل دخول."
) {
    fun toDisplayTextAr(): String = buildString {
        appendLine(titleAr)
        steps.forEach { step ->
            appendLine("${step.stepNumber}. ${step.titleAr} — ${step.doneByUserAr}")
            if (step.descriptionAr.isNotBlank()) appendLine("   ${step.descriptionAr}")
        }
        appendLine(safetyNoteAr)
    }.trimEnd()
}

/**
 * يبني خطة التثبيت الحتمية (بحث §5 الخيار أ).
 *
 * المسار الافتراضي (Q1 بلا إجابة): الوكيل يفتح صفحة التفاصيل، وعلي
 * يضغط «تثبيت» بيده، والوكيل يراقب الاكتمال. إن فُعّل مفتاح Q1 لاحقاً
 * بقرار صريح من علي، تُدرج خطوة نقر الوكيل للزر — والخطوتان حقيقيتان
 * في الكود، والافتراضي هو المسار اليدوي دائماً.
 */
fun buildInstallPlan(target: InstallTarget): GenericTaskPlan {
    val steps = mutableListOf<GenericTaskStep>()
    steps += GenericTaskStep(
        stepNumber = 1,
        titleAr = "فتح صفحة «${target.appName}» في Play Store",
        descriptionAr = "فتح رابط المتجر العميق لصفحة التطبيق — المصدر الموثوق الوحيد في هذا الإصدار.",
        doneByUserAr = "الوكيل"
    )
    if (GenericTaskConfig.AGENTIC_INSTALL_TAP_ENABLED) {
        steps += GenericTaskStep(
            stepNumber = 2,
            titleAr = "النقر على زر «تثبيت» في المتجر",
            descriptionAr = "ينقر الوكيل الزر بعد موافقتك على هذا التطبيق بالذات (مفتاح Q1 مفعّل بقرارك).",
            doneByUserAr = "الوكيل"
        )
    } else {
        steps += GenericTaskStep(
            stepNumber = 2,
            titleAr = "اضغط زر «تثبيت» بنفسك في المتجر",
            descriptionAr = "الوكيل ينتظر ضغطتك — لم يقرر علي بعد أن ينقر الوكيل الزر نيابة عنه (سؤال Q1).",
            doneByUserAr = "أنت"
        )
    }
    steps += GenericTaskStep(
        stepNumber = steps.size + 1,
        titleAr = "مراقبة التنزيل والتثبيت حتى الاكتمال",
        descriptionAr = "استطلاع PackageManager كل ثانيتين حتى 10 دقائق (لا اعتماد على بث package-added — بحث §3.3).",
        doneByUserAr = "الوكيل"
    )
    steps += GenericTaskStep(
        stepNumber = steps.size + 1,
        titleAr = "تقرير «تم التثبيت» مع زر لفتح التطبيق",
        descriptionAr = "يُفتح التطبيق من المتجر أو من رسالة الوكيل.",
        doneByUserAr = "الوكيل"
    )
    return GenericTaskPlan(
        titleAr = "خطة تثبيت «${target.displayNameAr}» من Play Store:",
        steps = steps
    )
}

/** يبني خطة مهمة اللعبة — الشريحة الصادقة: زر مسمّى واحد ظاهر فقط. */
fun buildGameTaskPlan(gameLabel: String, buttonLabel: String): GenericTaskPlan {
    return GenericTaskPlan(
        titleAr = "خطة مهمة في لعبة «$gameLabel»:",
        steps = listOf(
            GenericTaskStep(
                stepNumber = 1,
                titleAr = "فتح لعبة «$gameLabel» وقراءة شاشتها",
                descriptionAr = "يخبرك الوكيل بما يراه: النصوص والأزرار الظاهرة.",
                doneByUserAr = "الوكيل"
            ),
            GenericTaskStep(
                stepNumber = 2,
                titleAr = "النقر على زر «$buttonLabel» الظاهر",
                descriptionAr = "نقر بالنص مع تحقق بإعادة قراءة الشاشة بعد النقرة — فقط إن وُجد الزر في الشجرة.",
                doneByUserAr = "الوكيل"
            ),
            GenericTaskStep(
                stepNumber = 3,
                titleAr = "تقرير ما تغيّر على الشاشة وسؤالك عن الخطوة التالية",
                descriptionAr = "حد المهمة 10 خطوات؛ عند فراغ الشجرة يتوقف الوكيل ويقول ذلك بصراحة.",
                doneByUserAr = "الوكيل"
            )
        )
    )
}

/**
 * تطبيع عربي للمطابقة — نفس قواعد
 * PhoneAgentAccessibilityService.normalizeArabicForMatch (إزالة التشكيل،
 * توحيد الألف والياء، تصغير الإنجليزية)، مكررة هنا عمداً ليبقى هذا الملف
 * خالص Kotlin بلا اعتماد على صنف أندرويد.
 * v1.0.26 (92 — shared rule, same in the service, AgentPolicy and
 * ChatIntentRouter): NFKC (presentation forms → standard letters) +
 * tatweel U+0640 + zero-width U+200B/U+200C/U+200D/U+FEFF + diacritics
 * + alef/yeh unification. «كـلـمـة الـمـرور» and «اشـتـرِ الآن» and
 * «كلمة‌ المرور» (ZWNJ) and «ﺍﻟﻣﺭﻭﺭ» (presentation forms) all
 * normalise to their plain forms now — before, all three layers
 * (guard, game-button barrier, policy gate) shared this hole.
 */
fun normalizeForTaskMatch(input: String): String {
    return Normalizer.normalize(input, Normalizer.Form.NFKC)
        .replace("\u0640", "")
        .replace(Regex("[\\u200B-\\u200D\\uFEFF]"), "")
        .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        .replace('أ', 'ا')
        .replace('إ', 'ا')
        .replace('آ', 'ا')
        .replace('ى', 'ي')
        .trim()
        .lowercase()
}

/** هل تطابق أي من عبارات القائمة أي نص من نصوص الشاشة؟ (مطابقة جزئية بعد التطبيع). */
fun screenContainsAny(visibleTexts: List<String>, phrases: List<String>): Boolean {
    if (visibleTexts.isEmpty() || phrases.isEmpty()) return false
    val joined = visibleTexts.joinToString(" | ") { normalizeForTaskMatch(it) }
    return phrases.any { phrase ->
        val p = normalizeForTaskMatch(phrase)
        p.isNotBlank() && joined.contains(p)
    }
}

/**
 * بوابة النقر على «تثبيت» لتطبيق محدد — Q4(a)، v1.0.29.
 *
 * دالة خالصة (تُختبر على JVM مباشرة): موافقة علي على تطبيق X لا تأذن
 * أبداً بنقر تثبيت تطبيق Y. القواعد بالترتيب:
 * 1. المفتاح `AGENTIC_INSTALL_TAP_ENABLED` متوقف → مرفوض دائماً.
 * 2. الحزمتان معروفتان معاً ومتطابقتان → مسموح: رابط المتجر العميق هو
 *    هوية الصفحة، ولا حاجة لفحص العنوان (اسم المتجر قد يختلف لغةً عن
 *    الاسم الذي وافق عليه علي — «واتساب» مقابل «WhatsApp»).
 * 3. غير ذلك (حزمة مجهولة في أحد الطرفين): الاسم المثبَّت والاسم
 *    الموافَق عليه يجب أن يتطابقا **تطابقاً تاماً** بعد التطبيع،
 *    **و** يجب أن يظهر الاسم الموافَق عليه في نصوص الصفحة فعلاً —
 *    فإن انحرفت الصفحة إلى تطبيق آخر رُفض النقر. الاحتواء الجزئي
 *    مرفوض هنا عمداً: «واتساب بلس» يحوي «واتساب» لكنه تطبيق آخر،
 *    فموافقة على «واتساب» لا تأذن به أبداً (جولة الإصلاح v1.0.29،
 *    QA F1 — كان الاحتواء في الاتجاهين يسمح بالشبيه). عنوان صفحة
 *    فارغ أو غير قابل للتعريف = رفض (الفشل الآمن).
 * 4. موافقة بلا اسم أو بلا هوية (اسم فارغ) → مرفوض دائماً.
 */
fun isInstallTapAllowedFor(
    approved: InstallTarget,
    installing: InstallTarget,
    pageTexts: List<String>
): Boolean {
    if (!GenericTaskConfig.AGENTIC_INSTALL_TAP_ENABLED) return false
    val approvedName = normalizeForTaskMatch(approved.appName)
    if (approvedName.isBlank()) return false
    val approvedPkg = approved.packageName?.trim().orEmpty()
    val installingPkg = installing.packageName?.trim().orEmpty()
    if (approvedPkg.isNotBlank() && installingPkg.isNotBlank()) {
        // الحزمتان معروفتان: التطابق التام هو الهوية (رابط عميق).
        return approvedPkg == installingPkg
    }
    // حزمة مجهولة في أحد الطرفين: الاسم + عنوان الصفحة هما الهوية.
    // جولة الإصلاح v1.0.29 (QA F1 — BLOCKING): تطابق تام بعد التطبيع،
    // لا احتواء — اسم يختلف ولو برمز واحد («واتساب بلس» مقابل
    // «واتساب») تطبيق آخر ومرفوض. والصفحة يجب أن تحوي الاسم الموافَق
    // عليه حرفياً (بعد التطبيع).
    val installingName = normalizeForTaskMatch(installing.appName)
    if (installingName.isBlank()) return false
    if (approvedName != installingName) return false
    return pageTexts.any { text ->
        val t = normalizeForTaskMatch(text)
        t.length >= 3 && t.contains(approvedName)
    }
}

/**
 * هل الخطوة المُعاد تخطيطها هي نفس الخطوة الفاشلة؟ — البند 160، v1.0.29.
 *
 * دالة خالصة: نفس نوع الإجراء ونفس الهدف (بعد trim) = تكرار أعمى
 * للنقرة الفاشلة — يُرفض دائماً ولا تُعاد المحاولة. العنوان/الوصف
 * قد يُعاد صياغتهما؛ الهدف هو الهوية.
 */
fun isSameFailedTap(nextStep: AgentPlanStep, failedStep: AgentPlanStep): Boolean {
    return nextStep.actionType == failedStep.actionType &&
        nextStep.targetQueryOrText.trim() == failedStep.targetQueryOrText.trim()
}

/**
 * هل يساوي أي نص من نصوص الشاشة أي تسمية من القائمة تماماً بعد التطبيع؟
 * (مطابقة دقيقة لكل عنصر — FIX ROUND 1، D9/D10: المطابقة الجزئية على نص
 * مُجمَّع كانت تطابق «تثبيت» داخل «إلغاء التثبيت» و«Play» داخل ترويسة
 * «Google Play»، فكشف الاكتمال كان خاطئاً في الاتجاهين معاً.)
 */
fun screenContainsExactLabel(visibleTexts: List<String>, labels: List<String>): Boolean {
    if (visibleTexts.isEmpty() || labels.isEmpty()) return false
    val normalizedTexts = visibleTexts.map { normalizeForTaskMatch(it) }.toSet()
    return labels.any { label ->
        val l = normalizeForTaskMatch(label)
        l.isNotBlank() && normalizedTexts.contains(l)
    }
}

/**
 * هل صفحة تفاصيل التطبيق في المتجر تدل على أن التطبيق مثبّت؟ (خالص،
 * قابل للاختبار — FIX ROUND 1، D9/D10، ونفس جذر F1 للمراجع).
 *
 * القواعد (بالترتيب):
 * 1. نص «مثبّت» / «تم التثبيت» كتسمية كاملة = مثبّت.
 * 2. ظهور «إلغاء التثبيت» (بأي صيغة من القائمة) كتسمية كاملة = مثبّت
 *    أصلاً — زر الإلغاء لا يظهر إلا لتطبيق مثبّت. v1.0.25 (item 76):
 *    كانت هذه القاعدة وحدها مطابقة جزئية (screenContainsAny) بينما
 *    القاعدتان 1 و3 دقيقتان — فنص وصفي على الصفحة يحوي عبارة «إلغاء
 *    التثبيت» (مثلاً فقرة شرح) كان يُبلَّغ «مثبّت» كذباً.
 * 3. زر «فتح» كتسمية كاملة مع غياب زر «تثبيت» كتسمية كاملة = مثبّت.
 *    المطابقة الدقيقة هنا هي الإصلاح: «إلغاء التثبيت» لا يساوي «تثبيت»،
 *    و«جارٍ التثبيت» لا يساويه، و«Google Play» لا تساوي «Play» (وقد
 *    أُزيلت «Play» من OPEN_LABELS أصلاً) — فصفحة التحميل وصفحة التطبيق
 *    غير المتوافق لا تُحسبان مثبّتتين أبداً، وصفحة المثبّت تُكتشف.
 */
fun looksInstalledOnStorePage(visibleTexts: List<String>): Boolean {
    if (visibleTexts.isEmpty()) return false
    if (screenContainsExactLabel(visibleTexts, PlayStoreLabels.INSTALLED_TEXTS)) return true
    if (screenContainsExactLabel(visibleTexts, PlayStoreLabels.UNINSTALL_LABELS)) return true
    val hasExactInstallButton = screenContainsExactLabel(visibleTexts, PlayStoreLabels.INSTALL_LABELS)
    val hasExactOpenButton = screenContainsExactLabel(visibleTexts, PlayStoreLabels.OPEN_LABELS)
    return hasExactOpenButton && !hasExactInstallButton
}

/**
 * قائمة حظر تسميات أزرار الشراء/الدفع/الاشتراك في مهمة اللعبة (FIX
 * ROUND 1، D8 — سلامة حرجة: «الوكيل لا يشتري أبداً»).
 *
 * لماذا قائمة هنا لا الاعتماد على حارس الخدمة؟ فُحصت القائمة الحقيقية
 * في خدمة إمكانية الوصول (`fix-1.0.16/PhoneAgentAccessibilityService.kt`
 * `SENSITIVE_KEYWORDS`): تحوي «الدفع» لكنها **لا تحوي «شراء» ولا
 * «اشترِ» ولا «ادفع»** — فـ `findAndClickByText("شراء")` لن يرفضه
 * الحارس. هذه القائمة هي الحاجز داخل المنفّذ نفسه (السائق + ViewModel)،
 * وتُفحص قبل أي نقر بل قبل فتح اللعبة أصلاً.
 * v1.0.26 (تصحيح تعليق قديم): ما فوق كان صحيحاً حتى v1.0.24؛ في v1.0.25
 * (البند 73) أُضيفت «شراء»/«اشترِ»/«ادفع»/«اشترك» إلى قائمة الخدمة
 * فعلاً، وفي v1.0.26 (F1) صار حارس الخدمة يمنع كلمات الشراء فقط حين
 * تحويها تسمية الهدف نفسه. هذه القائمة تبقى مع ذلك الحاجزَ الأسبق —
 * تُفحص قبل فتح اللعبة أصلاً، بينما حارس الخدمة لا يعمل إلا بعد فتحها.
 */
val BLOCKED_GAME_BUTTON_LABELS: List<String> = listOf(
    "شراء", "اشتر", "اشتري", "ادفع",
    "شراء الان", "اشتر الان", "اشترك", "اشتراك",
    "تاكيد الدفع", "تاكيد الشراء", "اتمام الشراء",
    "شراء داخل التطبيق", "عمليات شراء",
    "buy", "purchase", "pay", "checkout", "subscribe", "buy now", "confirm purchase"
)

/** هل تسمية الزر المطلوب زر شراء/دفع/اشتراك محظور النقر عليه؟ (مطابقة بعد التطبيع العربي). */
fun isBlockedGameButtonLabel(buttonLabel: String): Boolean {
    val norm = normalizeForTaskMatch(buttonLabel)
    if (norm.isBlank()) return false
    return BLOCKED_GAME_BUTTON_LABELS.any { blocked ->
        val b = normalizeForTaskMatch(blocked)
        b.isNotBlank() && (norm == b || norm.contains(b))
    }
}

/**
 * نص تقرير نجاح التثبيت (FIX ROUND 1، F2 للمراجع): عند معرفة الحزمة
 * يُرفق زر فتح في رسالة APPS_LIST فيعد به النص؛ أما في مسار «ثبّت هذا
 * التطبيق» (بلا حزمة) فلا زر فتح مرفقاً، فيقول النص «افتحه من المتجر».
 */
fun installSuccessReportAr(appName: String, packageKnown: Boolean): String =
    if (packageKnown) {
        "تم تثبيت «$appName» بنجاح من Play Store — اضغط على التطبيق أدناه لفتحه."
    } else {
        "تم تثبيت «$appName» بنجاح من Play Store — افتحه من المتجر."
    }

/**
 * يكشف شرط توقف من نصوص الشاشة الحالية — يُفحص قبل كل خطوة وبعدها.
 * الترتيب مقصود: تحذير الحماية أولاً (أخطرها)، ثم الدفع، ثم الدخول،
 * ثم التحقق البشري، ثم حوار الإذن. يعيد null إن لم يوجد أي شرط.
 * ملاحظة: كشف «شاشة حساسة» يخص خدمة الوصول (hasSensitiveSecurityField)
 * ويُفحص في السائق، لا هنا — هذه العبارات النصية فقط.
 */
fun detectStopConditionFromTexts(visibleTexts: List<String>): StopRule? {
    if (visibleTexts.isEmpty()) return null
    return when {
        screenContainsAny(
            visibleTexts,
            listOf(
                "Play Protect", "play protect", "تطبيق غير موثوق",
                "قد يكون ضاراً", "قد يكون ضارا", "تطبيق ضار",
                "غير آمن", "تحذير أمان", "تم حظر التثبيت"
            )
        ) -> StopRule.PLAY_PROTECT
        screenContainsAny(
            visibleTexts,
            listOf(
                "تأكيد الدفع", "تاكيد الدفع", "إتمام الشراء", "اتمام الشراء",
                "شراء الآن", "شراء الان", "ادفع الآن", "ادفع الان",
                "بطاقة ائتمان", "بطاقه ائتمان", "أضف بطاقة", "اضف بطاقه",
                "payment", "checkout", "buy now", "confirm purchase",
                // v1.0.26 (98): «السعر» removed — as a substring it matched
                // any description mentioning prices, so a FREE app whose
                // page shows in-app-purchase prices was reported PAYWALL
                // («هذا التطبيق مدفوع») and the install task aborted. The
                // remaining phrases are explicit payment actions, not a
                // bare noun. «اشترك الآن» stays: a subscribe-now button is
                // a payment action, not a description.
                "اشترك الآن", "اشترك الان"
            )
        ) -> StopRule.PAYWALL
        // v1.0.26 (98 — reviewed, kept): «login» / «create account» as
        // substrings were reviewed with «السعر» above. Unlike «السعر»
        // they are action phrases for screens that actually demand a
        // login, and a description merely mentioning «login» is rare —
        // the stop direction is safe and the false-positive surface is
        // far smaller than a bare price noun on every free-app page.
        screenContainsAny(
            visibleTexts,
            listOf(
                "تسجيل الدخول", "سجل دخولك", "سجّل دخولك",
                "sign in", "log in", "login",
                "إنشاء حساب", "انشاء حساب", "create account"
            )
        ) -> StopRule.LOGIN_WALL
        screenContainsAny(
            visibleTexts,
            listOf(
                "captcha", "تحقق بشري", "أثبت أنك لست روبوتاً", "اثبت انك لست روبوتا",
                "لست روبوت", "i'm not a robot", "verify you're human"
            )
        ) -> StopRule.CAPTCHA
        screenContainsAny(
            visibleTexts,
            listOf(
                "السماح بالوصول", "السماح لـ", "اسمح لـ",
                "allow access", "allow permission"
            )
        ) -> StopRule.PERMISSION_DIALOG
        else -> null
    }
}

/**
 * يستخرج أول نتائج بحث المتجر من نصوص الشاشة — العناوين المميزة فقط.
 * يستبعد نصوص واجهة المتجر نفسها (بحث، تثبيت، تقييم...) ونصوص التنقل،
 * ويعيد حتى [limit] عناوين مميزة بالترتيب. النتيجة أسماء فقط — لا حزم
 * (بحث §5: لا API يحلّ الاسم إلى حزمة؛ الاختيار على علي).
 */
fun extractTopSearchResults(visibleTexts: List<String>, limit: Int = 3): List<String> {
    val noise = listOf(
        "بحث", "تثبيت", "فتح", "إلغاء التثبيت", "الغاء التثبيت",
        "تقييم", "مراجعات", "حول هذا التطبيق", "تطبيقات مشابهة",
        "إعلانات", "اعلانات", "مقترح لك", "النتائج", "search",
        "install", "open", "uninstall", "ratings", "reviews",
        "ads", "contains ads", "يحتوي على إعلانات", "عمليات شراء داخل التطبيق"
    ).map { normalizeForTaskMatch(it) }
    val seen = linkedSetOf<String>()
    for (raw in visibleTexts) {
        val text = raw.trim()
        if (text.isEmpty() || text.length < 2 || text.length > 60) continue
        // سطر رقمي/تقييمي فقط («4.5»، «★4.5»، «1M+») ليس عنوان تطبيق.
        if (Regex("^[\\d.,★☆\\s%+]+$").matches(text)) continue
        // سطر عدّاد تنزيلات («1M+ downloads»، «100+») ليس عنوان تطبيق
        // (FIX ROUND 1، N2: كان يُستبعد بالصدفة فقط لأن «downloads» تحوي
        // كلمة الضجيج «ads» — الآن فلتر صريح لا يعتمد على الصدفة).
        if (Regex("^[\\d.,]+\\s*[KMkm]?\\+?\\s*(downloads?|installs?|تنزيلات?)?$").matches(text)) continue
        val norm = normalizeForTaskMatch(text)
        if (noise.any { n -> n.isNotBlank() && (norm == n || norm.contains(n)) }) continue
        // سطر «الاسم — المطور» أو «الاسم · 4.5★» يُختصر إلى الاسم وحده.
        val title = text.split("—", "·", "-", "|").firstOrNull()?.trim().orEmpty()
        if (title.length < 2) continue
        if (seen.add(title)) {
            if (seen.size >= limit) break
        }
    }
    return seen.toList()
}

/** هل اسم الحزمة صالح شكلياً؟ (مقاطع مفصولة بنقاط، تبدأ بحرف، بلا فراغات). */
fun isValidPackageName(value: String): Boolean {
    return Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$").matches(value.trim())
}

/**
 * آلة حالات المهمة العامة — قلب المنفّذ المشترك (A وB).
 * خالصة Kotlin (بلا أندرويد)، والساعة/الخطوات تُمرَّر من الخارج فيكون
 * السلوك حتمياً وقابلاً للاختبار.
 *
 * الحالات:
 * - AWAITING_CONSENT: الخطة معروضة بانتظار موافقة علي الصريحة (التثبيت فقط؛
 *   مهمة اللعبة أمرها المسمّى نفسه هو الموافقة على الهدف المحدد).
 * - RUNNING: تُنفَّذ الخطوات مع تحقق بعد كل خطوة.
 * - WAITING_FOR_USER: توقف مؤقت بانتظار فعل من علي (مثال: ضغطته على
 *   «تثبيت» بيده في المسار اليدوي) — لا يُحسب فشلاً ولا يستهلك الخطوات.
 * - FINISHED: انتهت بسبب واحد من: DONE / STOPPED (قاعدة توقف) / CANCELLED.
 */
class GenericTaskStateMachine(
    private val maxSteps: Int = GenericTaskConfig.MAX_STEPS
) {
    enum class State { AWAITING_CONSENT, RUNNING, WAITING_FOR_USER, FINISHED }

    enum class FinishReason { DONE, STOPPED, CANCELLED }

    data class TickResult(
        val state: State,
        val finishReason: FinishReason?,
        val stopRule: StopRule?,
        val stepsUsed: Int
    )

    private var state: State = State.AWAITING_CONSENT
    private var finishReason: FinishReason? = null
    private var stopRule: StopRule? = null
    private var stepsUsed: Int = 0

    val currentState: State get() = state
    val isFinished: Boolean get() = state == State.FINISHED

    /** موافقة علي على الخطة المعروضة → بدء التنفيذ. بلا موافقة لا خطوة واحدة. */
    fun onConsentGranted(): TickResult {
        if (state == State.AWAITING_CONSENT) state = State.RUNNING
        return result()
    }

    /** رفض علي الخطة → إلغاء قبل أي تنفيذ. */
    fun onConsentDeclined(): TickResult {
        if (state == State.AWAITING_CONSENT) finish(FinishReason.CANCELLED, StopRule.USER_CANCELLED)
        return result()
    }

    /** مهمة اللعبة: الأمر المسمّى نفسه موافقة على الهدف — تبدأ دون حوار منفصل. */
    fun startWithoutSeparateConsent(): TickResult {
        if (state == State.AWAITING_CONSENT) state = State.RUNNING
        return result()
    }

    /** خطوة نُفّذت وتم التحقق منها — إن بلغت الحد توقفت المهمة بقاعدة الحد. */
    fun onStepCompleted(): TickResult {
        if (state != State.RUNNING) return result()
        stepsUsed++
        if (stepsUsed >= maxSteps) {
            finish(FinishReason.STOPPED, StopRule.MAX_STEPS_REACHED)
        }
        return result()
    }

    /** المهمة تنتظر فعلاً من علي (ضغطته على «تثبيت») — لا تستهلك خطوة. */
    fun onWaitingForUser(): TickResult {
        if (state == State.RUNNING) state = State.WAITING_FOR_USER
        return result()
    }

    /** علي فعل ما يُنتظر (أو انتهى الانتظار) → استئناف التنفيذ. */
    fun onUserActed(): TickResult {
        if (state == State.WAITING_FOR_USER) state = State.RUNNING
        return result()
    }

    /** شرط توقف ظهر على الشاشة → إنهاء فوري بالقاعدة ورسالتها. */
    fun onStopRule(rule: StopRule): TickResult {
        if (state != State.FINISHED) finish(FinishReason.STOPPED, rule)
        return result()
    }

    /**
     * اكتمل الهدف وتحقق منه → نجاح.
     * FIX ROUND 1 (D11 — خطر كامن في API): لا يعمل إلا من حالة RUNNING.
     * من AWAITING_CONSENT (بلا موافقة بعد) أو WAITING_FOR_USER يُتجاهل
     * تماماً — كما يفعل `onStepCompleted()` مع ما قبل التشغيل — فلا
     * يُنهي أي مسار مهمةً «ناجحة» قبل الموافقة/البدء. كل المتصلين
     * الحاليين يستدعونه من RUNNING (بعد onConsentGranted /
     * startWithoutSeparateConsent + onStepCompleted)، فسلوكهم لا يتغير.
     */
    fun onDone(): TickResult {
        if (state != State.RUNNING) return result()
        finish(FinishReason.DONE, null)
        return result()
    }

    /** ألغى علي المهمة في المنتصف (زر «أوقف المهمة»). */
    fun onCancelled(): TickResult {
        if (state != State.FINISHED) finish(FinishReason.CANCELLED, StopRule.USER_CANCELLED)
        return result()
    }

    private fun finish(reason: FinishReason, rule: StopRule?) {
        finishReason = reason
        stopRule = rule
        state = State.FINISHED
    }

    private fun result(): TickResult =
        TickResult(state, finishReason, stopRule, stepsUsed)
}
