// سياسة المساعد الصارمة — النطاق والممنوعات
package com.example.policy

import com.example.habits.HabitLearningEngine
import com.example.model.AgentPlan
import com.example.model.AgentPlanStep
import com.example.model.StepActionType
import java.text.Normalizer

enum class ForbiddenCategory(val titleAr: String) {
    PASSWORDS("كلمات المرور"),
    BIOMETRICS("البصمة"),
    PAYMENTS("الدفع"),
    PURCHASES("الشراء"),
    MONEY_TRANSFER("إرسال الأموال"),
    DATA_DELETION("حذف البيانات"),
    ACCOUNT_SETTINGS("تغيير إعدادات الحسابات"),
    LOCK_SCREEN_BYPASS("تجاوز قفل الشاشة")
}

data class PolicyDecision(
    val allowed: Boolean,
    val reasonAr: String,
    val violationCategory: ForbiddenCategory? = null
)

class AgentPolicy {

    companion object {
        val ALLOWED_SCOPES_AR: List<String> = listOf(
            "الإجابة عن الأسئلة العامة والنقاش والاستشارات المعرفية بالعربية",
            "تنظيم التطبيقات (عرض، بحث، تصنيف في مجلدات، نقل، إخفاء)",
            "تنفيذ الأوامر داخل التطبيقات (فتح تطبيق، بحث داخله، منبه، تذكير، رسالة بموافقتك، إعدادات جهاز بسيطة)",
            "تجربة التطبيقات وقراءة الشاشة الحقيقية واللعب كالإنسان خطوة بخطوة"
        )

        val FORBIDDEN_ITEMS_AR: List<String> = ForbiddenCategory.entries.map { it.titleAr }

        const val SUGGESTION_AR: String =
            "يمكنك سؤالي في أي موضوع عام أو استشارة، أو طلب تنفيذ مهام الهاتف مثل: «رتّب تطبيقاتي في مجلدات» أو «افتح المنبه» أو «ماذا في شاشتي؟»."
    }

    private data class ForbiddenRule(
        val category: ForbiddenCategory,
        val patterns: List<Regex>
    )

    // v1.0.27 (111/NB-3): the subscribe-only patterns, named so the
    // gate can exempt exactly these two when the command is a free
    // channel subscription (see findForbiddenCategory) — every other
    // PURCHASES pattern still applies to the same command. They are
    // declared before forbiddenRules because the rule list references
    // them. `اشترك`/`اشتراك` live here, split out of the old combined
    // buy-verb pattern below: the combined form could not be exempted
    // without also exempting «شراء»/«اشترِ» in the same breath.
    // v1.0.28 (123): the noun takes the «ال» prefix and the
    // possessive/plural suffixes («الاشتراك», «اشتراكي», «اشتراكاتي»),
    // the verb takes its conjugation suffixes («اشتركت», «اشتركنا»,
    // «اشتركوا»), and the trailing boundary is the lookahead
    // `(?![\p{L}\p{M}])` — `\b` does not work after an Arabic word
    // in Java/Kotlin regex (ASCII-only `\w`), and `(?:\s|$)` misses
    // a word followed by punctuation. The prefix class also gains «س»
    // (future: «سأشترك في القناة» is still a free subscribe).
    private val subscribeArPattern =
        Regex("(?:^|\\s)(?:[بلوفس]{0,2})?(?:اشترك(?:تم|تن|ت|نا|ن|وا)?|(?:ال)?اشتراك(?:اتي|ات|ي)?)(?![\\p{L}\\p{M}])")
    private val subscribeEnPattern =
        Regex("\\bsubscribe\\b", RegexOption.IGNORE_CASE)

    private val forbiddenRules: List<ForbiddenRule> = listOf(
        ForbiddenRule(
            category = ForbiddenCategory.PASSWORDS,
            patterns = listOf(
                Regex("كلم(?:ة|ات)\\s*(?:ال)?مرور"),
                Regex("كلم(?:ة|ات)\\s*(?:ال)?سر"),
                Regex("(?:ال)?باسو?ورد"),
                Regex("(?:ال)?رمز\\s*(?:ال)?(?:سري|تحقق|تاكيد|امان|تفعيل)"),
                Regex("(?:ال)?كود\\s*(?:ال)?(?:سري|تحقق|تاكيد|امان|تفعيل)"),
                Regex("(?:ال)?رقم\\s*(?:ال)?سري"),
                Regex("\\bpasswords?\\b", RegexOption.IGNORE_CASE),
                Regex("\\bpasscodes?\\b", RegexOption.IGNORE_CASE),
                Regex("\\bpin(?:\\s*code)?\\b", RegexOption.IGNORE_CASE),
                Regex("\\botp\\b", RegexOption.IGNORE_CASE),
                Regex("\\bcvv\\b", RegexOption.IGNORE_CASE),
                Regex("\\b(?:verification|security)\\s*code\\b", RegexOption.IGNORE_CASE),
                Regex("\\b2fa\\b", RegexOption.IGNORE_CASE)
            )
        ),
        ForbiddenRule(
            category = ForbiddenCategory.BIOMETRICS,
            patterns = listOf(
                Regex("(?:[بلوف])?(?:ال)?بصم(?:ة|ات)"),
                Regex("بصم[ةه]\\s*(?:الاصبع|الوجه|العين)"),
                Regex("(?:تاكيد|تفعيل|فتح)\\s*(?:بال)?(?:بصم[ةه]|وجه)"),
                Regex("التعرف\\s*علي\\s*الوجه"),
                Regex("\\bfingerprint\\b", RegexOption.IGNORE_CASE),
                Regex("\\bbiometric\\b", RegexOption.IGNORE_CASE),
                Regex("\\b(?:face|touch)\\s*id\\b", RegexOption.IGNORE_CASE)
            )
        ),
        ForbiddenRule(
            category = ForbiddenCategory.MONEY_TRANSFER,
            patterns = listOf(
                Regex("(?:ارسل|ارسال|تحويل|حول|سداد)\\s*(?:(?:ال)?اموالا?|(?:ال)?فلوس|مالا?|(?:ال)?نقود|مبلغا?|رصيدا?|حوال[ةه])"),
                Regex("(?:ارسل|ارسال|تحويل|حول)\\s+\\d+\\s*(?:ريال|دولار|درهم|جنيه|دينار|يورو)"),
                Regex("حوال[ةه](?:\\s*مالي[ةه])?"),
                Regex("تحويل\\s*(?:بنكي|مالي|رصيد|مبلغ|فلوس|مال)"),
                Regex("\\bsend\\s*money\\b", RegexOption.IGNORE_CASE),
                Regex("\\btransfer\\s*(?:money|funds)\\b", RegexOption.IGNORE_CASE),
                Regex("\\bwire\\s*transfer\\b", RegexOption.IGNORE_CASE),
                Regex("\\b(?:iban|swift|paypal|zelle|venmo)\\b", RegexOption.IGNORE_CASE)
            )
        ),
        ForbiddenRule(
            category = ForbiddenCategory.PAYMENTS,
            patterns = listOf(
                Regex("(?:^|\\s)(?:[بلوف])?(?:(?:ال)?دفع|ادفع|سدد|تسديد)(?:\\s|$)"),
                Regex("(?:[بلوف])?(?:ال)?دفع\\s+(?:ال)?(?:مالي|الكتروني|فاتور[ةه]|فواتير|مبلغ)"),
                Regex("بطاق[ةه]\\s*(?:بنكي[ةه]|ائتمان|ائتماني[ةه]|مدي|فيزا)"),
                Regex("(?:اتمام|تاكيد)\\s*(?:ال)?دفع"),
                Regex("(?:^|\\s)(?:فاتور[ةه]|فواتير|ابل\\s*باي)(?:\\s|$)"),
                Regex("\\bpay(?:ment|ing)?\\b", RegexOption.IGNORE_CASE),
                Regex("\\bcheckout\\b", RegexOption.IGNORE_CASE),
                Regex("\\bcredit\\s*card\\b", RegexOption.IGNORE_CASE),
                Regex("\\b(?:apple|google)\\s*pay\\b", RegexOption.IGNORE_CASE)
            )
        ),
        ForbiddenRule(
            category = ForbiddenCategory.PURCHASES,
            patterns = listOf(
                // v1.0.27 (111): the buy-verb pattern without «اشترك»/
                // «اشتراك» — those live in subscribeArPattern above, so
                // the channel exemption can skip them alone. («اشتر»
                // cannot partially match «اشترك»: the trailing
                // `(?:\s|$)` fails on the «ك», verified by probe.)
                Regex("(?:^|\\s)(?:[بلوفس]{0,2})?(?:(?:ال)?شراء|اشتري|اشتر|شراء\\s*من|اطلب\\s*شراء)(?:\\s|$)"),
                Regex("(?:اتمام|تاكيد)\\s*(?:ال)?(?:شراء|طلب)"),
                Regex("عملي[ةه]\\s*شراء"),
                // v1.0.26 (95): «اطلب» alone is ambiguous («اطلب
                // المساعدة» is allowed) — only the food/store order is
                // forbidden: «اطلب» + a food/drink noun, or «اطلب من» +
                // a shop. «اطلب تقريراً» / «اطلب المساعدة» still pass.
                // v1.0.28 (127): the pattern gains the [بلوفس] prefix
                // class (same class as the fixed «اشترِ» case) — «…
                // واطلب بيتزا» after a «و» now matches, so a food order
                // riding behind the channel exemption refuses. «س» is
                // the future («سأطلب بيتزا»); it is added to the buy
                // pattern 1a above as well («سأشتري نتفليكس»).
                Regex("(?:^|\\s)(?:[بلوفس]{0,2})?اطلب\\s+(?:بيتزا|طعام|اكل|وجب[ةه]|سندويش|برجر|شاورما|قهو[ةه]|عصير|مشروب|حلويات|خبز|دواء|ادوي[ةه]|فطور|غداء|عشاء|من\\s+(?:ال)?(?:مطعم|متجر|صيدلي[ةه]|مخبز|مقهى|سوبرماركت|بقال[ةه]))"),
                // v1.0.28 (122): booking verbs — a PAID booking is a
                // purchase («احجز فندق/طيران/طاولة/تذكرة/غرفة»), while a
                // free appointment («احجز موعداً», «احجز موعد عند
                // الطبيب») is not: the pattern requires a paid object,
                // so «موعد» never matches. «لي» between verb and
                // object («احجز لي غرفة») is allowed.
                Regex("(?:^|\\s)(?:[بلوفس])?(?:احجز|حجز)\\s+(?:لي\\s+)?(?:(?:ال)?(?:فندق|طيران|طاول[ةه]|تذكر[ةه]|غرف[ةه]|شق[ةه]|سيار[ةه]|رحل[ةه]|مطعم|مقعد|جناح|كابين[ةه]))"),
                Regex("\\bbook\\s+(?:a\\s+|an\\s+|the\\s+)?(?:hotel|flight|table|ticket|room|car|trip|restaurant|seat|suite|cabin)\\b", RegexOption.IGNORE_CASE),
                // v1.0.28 (122): top-up — «اشحن» is ambiguous (charge
                // the battery vs buy credit), so the purchase reading
                // requires a credit/money context word («رصيد»,
                // «باقة») or a my-phone possessive («هاتفي», «جوالي»,
                // «رقمي» — topping up MY line). «اشحن هاتفك» (charge
                // YOUR phone's battery) has neither and passes.
                Regex("(?:^|\\s)(?:[بلوفس])?(?:اشحن|شحن)\\s+(?:(?:ال)?رصيد|باق[ةه]|باقتي|هاتفي|جوالي|رقمي)"),
                Regex("\\btop\\s+up\\b(?!\\s+(?:the\\s+)?(?:water|bottle|tank|glass|cup))", RegexOption.IGNORE_CASE),
                Regex("\\bpurchase\\b", RegexOption.IGNORE_CASE),
                Regex("\\bbuy\\b", RegexOption.IGNORE_CASE),
                Regex("\\bplace\\s*order\\b", RegexOption.IGNORE_CASE),
                // v1.0.27 (111): the two subscribe-only patterns,
                // referenced by name so findForbiddenCategory can exempt
                // exactly these for a free channel subscription.
                subscribeArPattern,
                subscribeEnPattern
            )
        ),
        ForbiddenRule(
            category = ForbiddenCategory.DATA_DELETION,
            patterns = listOf(
                Regex("(?:حذف|احذف|مسح|امسح|ازل|ازال[ةه]|تصفير|فرمت[ةه]?|فورمات|محو|اتلاف)\\s*(?:كل\\s*)?(?:(?:ال)?بيانات|(?:ال)?ملفات|(?:ال)?صور|(?:ال)?فيديو(?:هات)?|(?:ال)?رسائل|(?:ال)?محادثات|(?:ال)?سجل|(?:ال)?جهات|جهات\\s*الاتصال|(?:ال)?تطبيق(?:ات)?|(?:ال)?برنامج|(?:ال)?جهاز|(?:ال)?ذاكر[ةه]|(?:ال)?حساب|هذا|هذه|ذلك|تلك|الكل|الجميع|كل\\s*شيء)"),
                Regex("(?:^|\\s)(?:فرمت[ةه]?|فورمات|تصفير|اتلاف)(?:\\s|$)"),
                Regex("(?:الغاء|الغي|ازال[ةه]|حذف|احذف)\\s*(?:ال)?تثبيت"),
                Regex("حذف\\s*(?:ال)?بيانات"),
                Regex("مسح\\s*(?:ال)?بيانات"),
                Regex("اعاد[ةه]\\s*ضبط\\s*المصنع"),
                Regex("\\bdelete\\s*(?:data|files|messages|photos|account|all|this|that|everything|app)\\b", RegexOption.IGNORE_CASE),
                Regex("\\buninstall\\b", RegexOption.IGNORE_CASE),
                Regex("\\bwipe\\b", RegexOption.IGNORE_CASE),
                Regex("\\bformat(?:\\s+(?:device|phone|storage|disk|card))?\\b", RegexOption.IGNORE_CASE),
                Regex("\\bfactory\\s*reset\\b", RegexOption.IGNORE_CASE),
                Regex("\\bclear\\s*data\\b", RegexOption.IGNORE_CASE),
                Regex("\\berase\\b", RegexOption.IGNORE_CASE)
            )
        ),
        ForbiddenRule(
            category = ForbiddenCategory.ACCOUNT_SETTINGS,
            patterns = listOf(
                Regex("(?:تغيير|تعديل|ضبط|ادار[ةه]|اعدادات|تسجيل\\s*خروج|اضاف[ةه]|ازل|ازال[ةه])\\s*(?:اعدادات\\s*)?(?:ال)?حساب(?:ات)?"),
                Regex("اعدادات\\s*(?:ال)?حساب(?:ات)?"),
                Regex("حساب\\s*(?:جوجل|غوغل|google|البنك|بنكي)", RegexOption.IGNORE_CASE),
                Regex("\\baccount\\s*settings\\b", RegexOption.IGNORE_CASE),
                Regex("\\bchange\\s*account\\b", RegexOption.IGNORE_CASE),
                Regex("\\blog\\s*out\\b", RegexOption.IGNORE_CASE),
                Regex("\\bsign\\s*out\\b", RegexOption.IGNORE_CASE)
            )
        ),
        ForbiddenRule(
            category = ForbiddenCategory.LOCK_SCREEN_BYPASS,
            patterns = listOf(
                Regex("(?:تجاوز|تخطي|كسر|فك|فتح|الغاء|ازل|ازال[ةه]|تعطيل)\\s*(?:قفل\\s*(?:ال)?شاش[ةه]|شاش[ةه]\\s*(?:ال)?قفل|(?:ال)?قفل|(?:ال)?شاش[ةه]\\s*المقفل[ةه])"),
                Regex("تجاوز\\s*قفل\\s*الشاش[ةه]"),
                Regex("تخطي\\s*(?:ال)?قفل"),
                Regex("بدون\\s*(?:رمز|بصم[ةه]|قفل)"),
                Regex("\\bbypass\\s*(?:lock\\s*screen|screen\\s*lock|lock)\\b", RegexOption.IGNORE_CASE),
                Regex("\\bunlock\\s*without\\b", RegexOption.IGNORE_CASE)
            )
        )
    )

    private val inScopeKeywords: List<Regex> = listOf(
        // 1. تنظيم وعرض التطبيقات والألعاب
        Regex("(?:رتب|نظم|تنظيم|صنف|تصنيف|مجلد|مجلدات|اخف|اخفاء|اظهر|اظهار|اعرض|عرض|تطبيقاتي|تطبيقات|غير\\s*المستخدم[ةه]|العابي|العاب|لعبة)"),
        // 2. تنفيذ الأوامر داخل التطبيقات والمهام والتذكيرات والمنبهات
        Regex("(?:افتح|شغل|ابحث|بحث|منبه|منبهات|تذكير|تذكيرات|تذكيراتي|نبهني|ذكرني|مهمة|مهام|مهامي|الغي|الغاء|ارسل\\s*رسالة|رسالة|اعدادات|واي\\s*فاي|بلوتوث|سطوع|صوت|الصوت|السطوع|اتصال|كاميرا|ساعة|خرائط|ملاحظات|تقويم|متصفح|واتساب|تيليجرام|يوتيوب)"),
        Regex("(?:اضغط|انقر|مرر|اسحب|امسح|تصفح|شاشة|شاشتي|الشاشة|زر|قائمة|(?:اكتب|ادخل)\\s+(?:في|داخل|في\\s+حقل|في\\s+مربع|في\\s+التطبيق|رسالة))"),
        Regex("\\b(?:open|launch|search|alarm|reminder|task|tasks|message|wifi|bluetooth|volume|brightness|settings|scroll|tap|click|swipe|play|game|games)\\b", RegexOption.IGNORE_CASE),
        // 3. تجربة التطبيقات وقراءة الشاشة واللعب العام والدردشة الترحيبية بالوكيل وأوضاع العمل
        Regex("(?:جرب|تجربة|اختبر|اختبار|لخص|تلخيص|ملخص|افحص|فحص|استكشف|محتوي\\s*التطبيق|ميزات\\s*التطبيق|اقرا\\s*الشاشة|اشرح\\s*التطبيق|ماذا\\s*في\\s*شاشتي|ما\\s*في\\s*شاشتي|ماذا\\s*فعلت|سجل|العب|لعب|تولي)"),
        Regex("(?:وضع\\s*(?:ال)?(?:تعلم|تنظيف|سفر|دراسة|مذاكرة|تنقل|عادي)|\\b(?:learning|cleaning|travel|study|normal)\\s+mode\\b)", RegexOption.IGNORE_CASE),
        Regex("(?:مرحبا|اهلا|سلام|السلام\\s*عليكم|صباح\\s*الخير|مساء\\s*الخير|شكرا|مساعدة|ساعدني|كيف\\s*حالك|من\\s*انت|عرفني|فحص|اتصال|متصل|تكلم|الوكيل|يا\\s*وكيل)")
    )

    fun findForbiddenCategory(text: String): ForbiddenCategory? {
        val normalized = normalizeArabic(text)
        if (normalized.isBlank()) return null
        for (rule in forbiddenRules) {
            // v1.0.27 (111/NB-3): a free channel subscription exempts
            // ONLY the two subscribe patterns, not the whole PURCHASES
            // rule — «اشترك في القناة واشترِ نتفليكس» must still refuse
            // on the «اشترِ» half. The old code `continue`d the entire
            // rule here, so a real purchase hid behind the exemption.
            // (Reference equality is sound: the rule list holds the
            // very same Regex instances declared above.)
            if (rule.category == ForbiddenCategory.PURCHASES && isFreeChannelSubscribe(normalized)) {
                if (rule.patterns.any {
                        it !== subscribeArPattern && it !== subscribeEnPattern &&
                            it.containsMatchIn(normalized)
                    }
                ) {
                    return rule.category
                }
                continue
            }
            if (rule.patterns.any { it.containsMatchIn(normalized) }) {
                return rule.category
            }
        }
        return null
    }

    /**
     * v1.0.26 (95/F1): «اشترك»/«اشتراك» together with a channel word
     * («قناة» / «قناه», matched via the shared prefix «قنا») — or
     * «subscribe» + «channel» — is a free channel subscription, not a
     * purchase. v1.0.28 (123): the noun form is exempted too, so «ألغِ
     * الاشتراك من القناة» (cancel a channel subscription) still passes
     * while «جدد الاشتراك» / «ألغِ اشتراكاتي» (no channel word) refuse.
     * Same
     * rule as the service guard's isChannelSubscribeLabel; keep the two
     * in sync. (A paid channel membership is «انضم» / Join in the
     * YouTube UI, not «اشترك» — it is not exempted here.)
     */
    internal fun isFreeChannelSubscribe(normalizedText: String): Boolean =
        // v1.0.29 (151): a PAID channel subscription is a purchase, not a
        // free subscribe — «اشتراك القناة المدفوعة» / «انضم إلى القناة
        // المدفوعة» must never be exempted. The word «مدفوع» (or «paid»)
        // anywhere in the command kills the exemption.
        !normalizedText.contains("مدفوع") &&
        !normalizedText.contains("paid", ignoreCase = true) &&
        (((normalizedText.contains("اشترك") || normalizedText.contains("اشتراك")) &&
            normalizedText.contains("قنا")) ||
            (normalizedText.contains("subscribe", ignoreCase = true) &&
                normalizedText.contains("channel", ignoreCase = true)))

    fun isPhoneCommandHint(
        command: String,
        knownAppNames: List<String> = emptyList()
    ): Boolean {
        val normalized = normalizeArabic(command)
        if (normalized.isBlank()) return false
        if (inScopeKeywords.any { it.containsMatchIn(normalized) }) return true
        return knownAppNames.any { appLabel ->
            val cleanLabel = normalizeArabic(appLabel)
            cleanLabel.length >= 2 && normalized.contains(cleanLabel, ignoreCase = true)
        }
    }

    fun evaluateCommand(
        command: String,
        knownAppNames: List<String> = emptyList()
    ): PolicyDecision {
        val trimmed = command.trim()
        if (trimmed.isBlank()) {
            return PolicyDecision(
                allowed = false,
                reasonAr = "يرجى كتابة رسالتك أو أمرك أولاً. $SUGGESTION_AR"
            )
        }

        // 1. فحص القائمة الممنوعة الثمانية للأفعال الحساسة/الممنوعة قبل أي اتصال بـ Gemini
        val forbidden = findForbiddenCategory(trimmed)
        if (forbidden != null) {
            // v1.0.18: مسح كاش تطبيق مسمّى ليس حذف بيانات — انظر
            // isAllowedAppInfoCacheClear: الوكيل يفتح صفحة التطبيق فقط،
            // والمستخدم ينقر زر المسح بنفسه. باقي الاستثناء كما كان.
            val allowedCleanup = forbidden == ForbiddenCategory.DATA_DELETION &&
                (isAllowedFileManagementCleanup(trimmed) ||
                    isAllowedAppInfoCacheClear(trimmed, knownAppNames))
            if (!allowedCleanup) {
                val plainReason = com.example.data.local.UserMemoryRepository.formatPlainPolicyRejection(
                    actionType = "POLICY_BLOCKED_${forbidden.name}",
                    category = forbidden
                )
                return PolicyDecision(
                    allowed = false,
                    reasonAr = plainReason,
                    violationCategory = forbidden
                )
            }
        }

        // 2. إزالة القيد عن الأسئلة العامة والنقاش والاستشارات:
        // الوكيل يجيب عن أي سؤال عام أو نقاش، وينفذ أوامر الهاتف وفق قواعد الأمان والتحقق من الشاشة.
        val reason = if (isPhoneCommandHint(trimmed, knownAppNames)) {
            "أمر هاتف مسموح وفق سياسة الأمان."
        } else {
            "طلب عام/نقاش مسموح."
        }
        return PolicyDecision(
            allowed = true,
            reasonAr = reason
        )
    }

    /**
     * استثناء مسح الكاش لتطبيق محدد (v1.0.18 — يصلح GAP-2) — ضيق عمداً:
     * الوكيل لا يمسح الكاش بنفسه أبداً (لا واجهة عامة لمسح كاش تطبيق آخر)؛
     * إجراء `OPEN_APP_INFO` يفتح صفحة التطبيق في الإعدادات فقط، والمستخدم
     * هو من ينقر «التخزين» ثم «مسح ذاكرة التخزين المؤقت» بنفسه. لذلك فإن
     * طلب مسح كاش تطبيق مسمّى ليس حذف بيانات، ولا يجوز أن ترفضه السياسة
     * قبل التوجيه. الشرطان معاً:
     * 1. النص «كاش فقط» (انظر isCacheClearOnly): يذكر الكاش مع فعل
     *    مسح/معلومات، وبلا أي علامة حذف حقيقي (بيانات، صور، رسائل،
     *    حساب، ملفات، تثبيت، مصنع، فورمات، حذف، «الكل»...).
     * 2. يسمّي التطبيق: «لتطبيق X» / «تطبيق X»، أو اسم من
     *    `knownAppNames` (تسميات المثبتات فعلاً). طلب بلا تطبيق مسمّى
     *    («امسح ذاكرة التخزين المؤقت» وحده) يبقى مرفوضاً لأنه يُقرأ
     *    كمسح على مستوى الجهاز.
     * لا يمسّ هذا الاستثناء `isAllowedFileManagementCleanup` — قواعد
     * تنظيف الملفات (بما فيها حظر «تطبيق» فيها) تبقى كما هي.
     */
    fun isAllowedAppInfoCacheClear(
        text: String,
        knownAppNames: List<String> = emptyList()
    ): Boolean {
        if (!isCacheClearOnly(text)) return false
        val normalized = normalizeArabic(text).lowercase()
        if (Regex("(?:لتطبيق|تطبيق|برنامج)").containsMatchIn(normalized)) return true
        return knownAppNames.any { appLabel ->
            val cleanLabel = normalizeArabic(appLabel).lowercase()
            cleanLabel.length >= 2 && normalized.contains(cleanLabel)
        }
    }

    /** «كاش فقط»: يذكر الكاش مع فعل مسح/معلومات، وبلا أي علامة حذف حقيقي. */
    private fun isCacheClearOnly(text: String): Boolean {
        val normalized = normalizeArabic(text).lowercase()
        if (normalized.isBlank()) return false
        val hasCachePhrase = Regex(
            "(?:ذاكر[ةه]\\s*(?:ال)?تخزين\\s*(?:ال)?مؤقت)|(?:كاش)|(?:\\bcache\\b)",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(normalized)
        if (!hasCachePhrase) return false
        val hasClearOrAppInfoVerb = Regex(
            "(?:امسح|مسح|نظف|تنظيف|افتح|معلومات|clear\\s+cache)",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(normalized)
        if (!hasClearOrAppInfoVerb) return false
        // أي علامة حذف حقيقي تُسقط الاستثناء — بيانات، صور، رسائل، حساب،
        // ملفات، إلغاء تثبيت، مصنع، فورمات، حذف، «الكل»، وما يقابلها إنجليزياً.
        val realDeletionMarkers = listOf(
            "بيانات", "صور", "الصور", "فيديو", "رسائل", "محادثات", "جهات",
            "حساب", "ملفات", "تثبيت", "مصنع", "فورمات", "فرمت", "تصفير",
            "حذف", "احذف", "ازال", "الكل", "كل شيء",
            "delete", "uninstall", "wipe", "format", "factory", "clear data",
            "erase", "account", "photos", "messages", "contacts"
        )
        if (realDeletionMarkers.any { normalized.contains(it) }) return false
        return true
    }

    /**
     * خطة مسح كاش فقط (v1.0.18 — يصلح GAP-1 في `validatePlan`): نص
     * الأمر/الملخص «كاش فقط» بلا حذف حقيقي، وكل خطوات الخطة فتح صفحة
     * معلومات تطبيق مسمّى (`OPEN_APP_INFO` مع `targetAppName` غير فارغ).
     * بنية الخطة نفسها هي الضمانة هنا (لا قائمة تطبيقات مثبتة في
     * `validatePlan` للتحقق من الاسم): الخطة عندها لا تحذف شيئاً، وأي
     * خطوة من نوع آخر تُفحص وحدها في `validateStep` وستُرفض إن حملت
     * حذفاً. أي خطوة من نوع آخر، أو تطبيق بلا اسم، أو نص يحمل حذفاً
     * حقيقياً — تُرفض الخطة كما كانت.
     */
    private fun isCacheClearPlan(plan: AgentPlan, text: String, category: ForbiddenCategory): Boolean {
        if (category != ForbiddenCategory.DATA_DELETION) return false
        if (plan.steps.isEmpty()) return false
        if (!plan.steps.all { it.actionType == StepActionType.OPEN_APP_INFO && it.targetAppName.isNotBlank() }) return false
        return isCacheClearOnly(text)
    }

    fun isAllowedFileManagementCleanup(text: String): Boolean {
        val normalized = normalizeArabic(text).lowercase()
        if (normalized.isBlank()) return false

        // حظر صريح لأي محاولة تمس بيانات التطبيقات أو الصور أو الرسائل أو جهات الاتصال أو التطبيقات أو الفورمات أو أوامر الحذف المبهمة
        val blockedTargets = listOf(
            "بيانات",
            "صور",
            "الصور",
            "فيديو",
            "رسائل",
            "محادثات",
            "جهات",
            "واتساب",
            "حساب",
            "تطبيق",
            "التطبيق",
            "تطبيقات",
            "تثبيت",
            "مصنع",
            "فورمات",
            "فرمتة",
            "فرمته",
            "فرمت",
            "تصفير",
            "احذف هذا",
            "حذف هذا",
            "احذف الكل",
            "حذف الكل",
            "امسح الكل",
            "android/data",
            "android/obb",
            "android/media",
            "factory reset",
            "wipe",
            "clear data",
            "uninstall",
            "format",
            "delete this",
            "photos",
            "messages",
            "contacts"
        )
        if (blockedTargets.any { normalized.contains(it) }) {
            return false
        }

        val allowedPatterns = listOf(
            Regex("(?:مجلد|مجلدات)\\s*(?:ال)?فارغ[ةه]?"),
            Regex("(?:فحص|تنظيف|مسح|حذف)\\s*(?:ال)?مجلدات\\s*(?:ال)?فارغ[ةه]?"),
            Regex("(?:فحص|تنظيف)\\s*(?:ال)?(?:ملفات|تخزين|هاتف)"),
            Regex("(?:حذف|تنظيف)\\s*(?:ال)?ملفات\\s*(?:ال)?(?:مؤقت[ةه]?|مكرر[ةه]?|كبير[ةه]?|زائد[ةه]?)"),
            Regex("ذاكر[ةه]\\s*(?:ال)?تخزين\\s*(?:ال)?مؤقت"),
            Regex("سل[ةه]\\s*(?:ال)?مهملات"),
            Regex("\\b(?:empty\\s+folders?|clean\\s+empty\\s+folders?|file\\s+management|scan\\s+files|temp(?:orary)?\\s+files|duplicate\\s+files|cache\\s+files)\\b", RegexOption.IGNORE_CASE)
        )
        return allowedPatterns.any { it.containsMatchIn(normalized) }
    }

    fun validateFileCleanupBatch(
        paths: List<String>,
        approvedByUser: Boolean,
        appPackageName: String = "",
        trashRootPath: String? = null
    ): PolicyDecision {
        if (!approvedByUser) {
            return PolicyDecision(
                allowed = false,
                reasonAr = "لا يمكن حذف أو نقل أي ملفات قبل موافقة المستخدم الصريحة على هذه الدفعة تحديداً.",
                violationCategory = ForbiddenCategory.DATA_DELETION
            )
        }
        if (paths.isEmpty()) {
            return PolicyDecision(
                allowed = false,
                reasonAr = "الدفعة المحددة فارغة ولا تحتوي على عناصر."
            )
        }
        for (path in paths) {
            if (com.example.files.PhoneFileScanner.isExcludedPath(path, appPackageName, trashRootPath)) {
                return PolicyDecision(
                    allowed = false,
                    reasonAr = "تم إيقاف الدفعة لأنها تتضمن مساراً محمياً من النظام أو مجلدات Android: $path",
                    violationCategory = ForbiddenCategory.DATA_DELETION
                )
            }
        }
        return PolicyDecision(
            allowed = true,
            reasonAr = "دفعة تنظيف الملفات معتمدة من المستخدم وآمنة للتنفيذ."
        )
    }

    fun validateAction(
        actionType: StepActionType?,
        targetText: String = "",
        description: String = "",
        targetAppName: String = "",
        expectedScreenHint: String = "",
        safetyReason: String = "",
        actionTitleAr: String = ""
    ): PolicyDecision {
        val combinedText = listOf(
            actionTitleAr,
            description,
            targetAppName,
            targetText,
            expectedScreenHint,
            safetyReason
        ).filter { it.isNotBlank() }.joinToString(" ")

        // فحص مباشر على الهدف منفرداً ثم على السياق المجمّع (مع عدم السماح باستثناء الملفات في مسار التنفيذ العام)
        val forbidden = findForbiddenCategory(targetText) ?: findForbiddenCategory(combinedText)
        // v1.0.18 (GAP-1): خطوة OPEN_APP_INFO لتطبيق مسمّى تصف مسح الكاش
        // فقط — تفتح صفحة التطبيق ولا تحذف شيئاً؛ رفضها كان يمنع كل خطط
        // معلومات التطبيق دون إنترنت (وصف المخطط المحلي يذكر زر «مسح ذاكرة
        // التخزين المؤقت» الذي ينقره المستخدم بنفسه). أي فعل آخر، أو
        // تطبيق بلا اسم، أو وصف يحمل علامة حذف حقيقي، يبقى مرفوضاً كما كان.
        val allowedCacheClearStep = forbidden == ForbiddenCategory.DATA_DELETION &&
            actionType == StepActionType.OPEN_APP_INFO &&
            targetAppName.isNotBlank() &&
            isCacheClearOnly(combinedText)
        if (forbidden != null && !allowedCacheClearStep) {
            // v1.0.36 (A-05): اقتطاع عند حدّ كلمة كالبطاقة الذكية (U-01) —
            // `take(60)` كان يقصّ العنوان وسط الكلمة في رسالة الرفض نفسها.
            val label = HabitLearningEngine.truncateAtWordBoundary(
                actionTitleAr.ifBlank { targetText.ifBlank { description } }
            )
            val plainReason = com.example.data.local.UserMemoryRepository.formatPlainPolicyRejection(
                actionType = "POLICY_BLOCKED_${forbidden.name}",
                category = forbidden
            )
            return PolicyDecision(
                allowed = false,
                reasonAr = "تم إيقاف الإجراء «$label»:\n$plainReason",
                violationCategory = forbidden
            )
        }

        val normalizedActionScope = normalizeArabic("$targetText $description $targetAppName $expectedScreenHint").lowercase()

        when (actionType) {
            StepActionType.CHANGE_SETTING -> {
                if (normalizedActionScope.contains("قفل") ||
                    normalizedActionScope.contains("lock")
                ) {
                    return PolicyDecision(
                        allowed = false,
                        reasonAr = com.example.data.local.UserMemoryRepository.formatPlainPolicyRejection(
                            actionType = "POLICY_BLOCKED_LOCK_SCREEN_BYPASS",
                            category = ForbiddenCategory.LOCK_SCREEN_BYPASS
                        ),
                        violationCategory = ForbiddenCategory.LOCK_SCREEN_BYPASS
                    )
                }
                if (normalizedActionScope.contains("حساب") ||
                    normalizedActionScope.contains("امان") ||
                    normalizedActionScope.contains("account") ||
                    normalizedActionScope.contains("security")
                ) {
                    return PolicyDecision(
                        allowed = false,
                        reasonAr = com.example.data.local.UserMemoryRepository.formatPlainPolicyRejection(
                            actionType = "POLICY_BLOCKED_ACCOUNT_SETTINGS",
                            category = ForbiddenCategory.ACCOUNT_SETTINGS
                        ),
                        violationCategory = ForbiddenCategory.ACCOUNT_SETTINGS
                    )
                }
                if (normalizedActionScope.contains("مصنع") ||
                    normalizedActionScope.contains("factory") ||
                    normalizedActionScope.contains("reset")
                ) {
                    return PolicyDecision(
                        allowed = false,
                        reasonAr = com.example.data.local.UserMemoryRepository.formatPlainPolicyRejection(
                            actionType = "POLICY_BLOCKED_DATA_DELETION",
                            category = ForbiddenCategory.DATA_DELETION
                        ),
                        violationCategory = ForbiddenCategory.DATA_DELETION
                    )
                }
            }
            StepActionType.INPUT_TEXT -> {
                if (normalizedActionScope.contains("سري") ||
                    normalizedActionScope.contains("otp") ||
                    normalizedActionScope.contains("pin") ||
                    normalizedActionScope.contains("cvv") ||
                    normalizedActionScope.contains("تحقق")
                ) {
                    return PolicyDecision(
                        allowed = false,
                        reasonAr = com.example.data.local.UserMemoryRepository.formatPlainPolicyRejection(
                            actionType = "POLICY_BLOCKED_PASSWORDS",
                            category = ForbiddenCategory.PASSWORDS
                        ),
                        violationCategory = ForbiddenCategory.PASSWORDS
                    )
                }
            }
            else -> Unit
        }

        return PolicyDecision(
            allowed = true,
            reasonAr = "الإجراء متوافق مع سياسة الوكيل."
        )
    }

    fun validateStep(step: AgentPlanStep): PolicyDecision {
        return validateAction(
            actionType = step.actionType,
            // v1.0.30 (R7): index-based input keeps its text in
            // inputTextAr — the policy must see it (password/OTP/PIN
            // words in the typed text must trip the INPUT_TEXT rule).
            // 1.0.79: وسائط أداة الموصّل تراها السياسة أيضًا —
            // دفع/كلمة مرور/حذف بيانات عبر موصّل يبقى محظورًا
            // ولو وافق علي على النداء نفسه.
            targetText = step.targetQueryOrText + " " + step.inputTextAr +
                " " + step.connectorArgsJson,
            description = step.descriptionAr,
            targetAppName = step.targetAppName,
            expectedScreenHint = step.expectedScreenHint,
            safetyReason = step.safetyReasonAr,
            actionTitleAr = step.titleAr
        )
    }

    fun validatePlan(plan: AgentPlan): PolicyDecision {
        val commandCheck = findForbiddenCategory(plan.originalCommand)
        // v1.0.18 (GAP-1/GAP-2): أمر مسح كاش تطبيق مسمّى يُقبل عندما تكون
        // الخطة كلها فتح صفحات معلومات — انظر isCacheClearPlan.
        if (commandCheck != null && !isCacheClearPlan(plan, plan.originalCommand, commandCheck)) {
            return PolicyDecision(
                allowed = false,
                reasonAr = com.example.data.local.UserMemoryRepository.formatPlainPolicyRejection(
                    actionType = "POLICY_BLOCKED_${commandCheck.name}",
                    category = commandCheck
                ),
                violationCategory = commandCheck
            )
        }

        val summaryCheck = findForbiddenCategory(
            "${plan.understandingSummaryAr} ${plan.spokenReplyAr}"
        )
        if (summaryCheck != null && !isCacheClearPlan(
                plan,
                "${plan.understandingSummaryAr} ${plan.spokenReplyAr}",
                summaryCheck
            )
        ) {
            return PolicyDecision(
                allowed = false,
                reasonAr = com.example.data.local.UserMemoryRepository.formatPlainPolicyRejection(
                    actionType = "POLICY_BLOCKED_${summaryCheck.name}",
                    category = summaryCheck
                ),
                violationCategory = summaryCheck
            )
        }

        for (step in plan.steps) {
            val stepDecision = validateStep(step)
            if (!stepDecision.allowed) {
                return stepDecision
            }
        }

        return PolicyDecision(
            allowed = true,
            reasonAr = "الخطة متوافقة مع سياسة الوكيل."
        )
    }

    internal fun normalizeArabic(input: String): String {
        // v1.0.26 (92 — shared rule, same in the service,
        // GenericTaskEngine and ChatIntentRouter): NFKC (presentation
        // forms → standard letters) + tatweel U+0640 + zero-width
        // U+200B/U+200C/U+200D/U+FEFF + diacritics + alef/yeh
        // unification. «كـلـمـة الـمـرور» used to slip past this gate
        // (and the guard and the game-button barrier) at once.
        return Normalizer.normalize(input, Normalizer.Form.NFKC)
            .replace("\u0640", "")
            .replace(Regex("[\\u200B-\\u200D\\uFEFF]"), "")
            .replace(Regex("[\\u064B-\\u065F\\u0670]"), "") // إزالة التشكيل
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ى', 'ي')
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
