package com.example.providers

/**
 * جلب مفتاح المزوّد بمساعدة الوكيل (1.0.88) — طلب علي:
 * «اذهب واجلب مفتاح Groq» وهو يرى الضغطات، على أي مفتاح.
 *
 * التصميم الآمن موجَّه لا ذاتي كامل، وبأقل بناء (مهارة
 * lean-reviewed-build): الوكيل يفتح صفحة مفاتيح المزوّد
 * الرسمية مباشرة (رابط عميق رسمي بدل تنقّل داخل الصفحة)
 * ويعرض خطوات الإرشاد في بطاقة وشريط عائم، وعلي بنفسه
 * يسجّل الدخول وينشئ المفتاح وينسخه ويلصقه في الحقل
 * المشفر القائم.
 *
 * الضمانة الأقوى: هذا المسار لا يقرأ شاشة المتصفح أصلًا —
 * لا لقطة، لا شجرة وصول، لا حافظة، لا سجل — فالمفتاح لا
 * يمر بالوكيل بأي صورة. [classifyLabels] سياسة توقف نقية
 * لأي تنقّل مستقبلي: عند الدخول/كلمة المرور/الرمز/CAPTCHA/
 * إنشاء الحساب/إنشاء المفتاح/ظهور مفتاح يتوقف الوكيل
 * فورًا ولا يلتقط ولا يقرأ، ونتيجتها تصنيف فقط بلا نص
 * الشاشة وبلا أي سر.
 */
object GuidedKeyFetch {

    /** مرحلة إرشاد واحدة كما تظهر لعلي بالترتيب. */
    data class Step(val titleAr: String, val detailAr: String)

    /** خطوات الجلب الموجَّه لأي مزوّد بصفحة مفتاح صالحة. */
    fun steps(providerNameAr: String): List<Step> = listOf(
        Step(
            "افتح صفحة مفاتيح $providerNameAr الرسمية",
            "الوكيل يفتحها في متصفحك ويرافقك بشريط عائم — " +
                "لا يقرأ شاشتك ولا يلتقطها في هذا المسار أصلًا."
        ),
        Step(
            "سجّل الدخول بنفسك",
            "عند تسجيل الدخول أو كلمة المرور أو رمز التحقق أو " +
                "CAPTCHA يتوقف الوكيل تمامًا — هذه خطوتك وحدك، " +
                "ولا تُكتب أي بيانات دخول نيابة عنك أبدًا."
        ),
        Step(
            "أنشئ المفتاح بنفسك",
            "اضغط «إنشاء مفتاح» بيدك في صفحة المزوّد. الوكيل " +
                "لا يضغطها ولا ينشئ حسابًا ولا يتجاوز حصة."
        ),
        Step(
            "انسخه بنفسك وارجع",
            "انسخ المفتاح بيدك — الوكيل لا يقرأه ولا ينسخه ولا " +
                "يسجّله — ثم ارجع هنا والصقه في حقل المفتاح " +
                "المشفر واضغط «اختبار المفتاح» للتأكد."
        )
    )

    /** نص الشريط العائم أثناء مرافقة علي في المتصفح. */
    fun floatingStatusAr(providerNameAr: String): String =
        "جلب مفتاح $providerNameAr: سجّل وأنشئ وانسخ بنفسك — " +
            "الوكيل لا يقرأ شاشتك. أوقفني متى شئت."

    /**
     * هل لهذا المزوّد جلب موجَّه؟ الجاهز بصفحته الرسمية،
     * والمخصص بصفحته الاختيارية الصالحة (1.0.91) — وبلا
     * صفحة صالحة لا زر. حدود عدم قراءة الشاشة نفسها.
     */
    fun isAvailable(config: FreeProviderConfig): Boolean =
        FreeProviders.keyPageUrl(config) != null

    /** رابط الجلب: صفحة المفتاح الصالحة نفسها لا غيرها أبدًا. */
    fun officialUrl(config: FreeProviderConfig): String? =
        FreeProviders.keyPageUrl(config)
            ?.takeIf { it.startsWith("https://") }

    /** سبب توقف إلزامي عند خطوة حساسة. */
    enum class StopReason(val messageAr: String) {
        LOGIN("ظهر تسجيل دخول — أكمله بنفسك، الوكيل متوقف."),
        PASSWORD("ظهر حقل كلمة مرور — اكتبها بنفسك، الوكيل متوقف ولا يقرأ."),
        OTP("ظهر رمز تحقق — أدخله بنفسك، الوكيل متوقف."),
        CAPTCHA("ظهر CAPTCHA — حلّه بنفسك، الوكيل متوقف."),
        SIGN_UP("ظهر إنشاء حساب — أنشئه بنفسك إن أردت، الوكيل متوقف."),
        CREATE_KEY("زر إنشاء المفتاح أمامك — اضغطه بنفسك، الوكيل متوقف."),
        KEY_VISIBLE("يبدو أن مفتاحًا ظاهر — انسخه بنفسك ثم ارجع، الوكيل لا يقرأ ولا يلتقط.")
    }

    // أنماط مفتاح ظاهرة شائعة — للكشف فقط، لا تُحفظ ولا تُسجَّل.
    private val keyPatterns = listOf(
        Regex("""gsk_[A-Za-z0-9]{16,}"""),
        Regex("""sk-or-v1-[A-Za-z0-9]{16,}"""),
        Regex("""sk-[A-Za-z0-9]{20,}""")
    )

    /**
     * تصنيف عناوين ظاهرة لسبب توقف، أو null إن لا حساسية.
     * النتيجة تصنيف فقط: لا يُعاد نص الشاشة ولا أي سر،
     * والمفتاح الظاهر يُكشف وجوده لا قيمته.
     */
    fun classifyLabels(labels: List<String>): StopReason? {
        val joined = labels.joinToString(" ").lowercase()
        if (keyPatterns.any { it.containsMatchIn(joined) }) {
            return StopReason.KEY_VISIBLE
        }
        return when {
            listOf("captcha", "i'm not a robot", "لست روبوت")
                .any { joined.contains(it) } -> StopReason.CAPTCHA
            listOf(
                "verification code", "one-time code", "otp",
                "رمز التحقق", "رمز التأكيد"
            ).any { joined.contains(it) } -> StopReason.OTP
            listOf("password", "كلمة المرور", "كلمه المرور")
                .any { joined.contains(it) } -> StopReason.PASSWORD
            listOf(
                "create api key", "create key", "new api key",
                "إنشاء مفتاح", "انشاء مفتاح"
            ).any { joined.contains(it) } -> StopReason.CREATE_KEY
            listOf(
                "sign up", "create account", "إنشاء حساب",
                "انشاء حساب"
            ).any { joined.contains(it) } -> StopReason.SIGN_UP
            listOf(
                "sign in", "log in", "login", "تسجيل الدخول"
            ).any { joined.contains(it) } -> StopReason.LOGIN
            else -> null
        }
    }

    /** حالة جلسة إرشاد واحدة — إلغاء ممكن في أي لحظة. */
    class Session(val providerId: String) {
        var cancelled: Boolean = false
            private set
        var stopReason: StopReason? = null
            private set

        /** هل ما زال الإرشاد جاريًا بلا إلغاء ولا توقف؟ */
        val active: Boolean get() = !cancelled && stopReason == null

        /** إلغاء علي في أي لحظة — نهائي لهذه الجلسة. */
        fun cancel() {
            cancelled = true
        }

        /**
         * فحص عناوين ظاهرة (لأي تنقّل مستقبلي): عند سبب
         * توقف تُقفل الجلسة عليه ولا تُستأنف تلقائيًا.
         */
        fun observe(labels: List<String>): StopReason? {
            if (!active) return stopReason
            stopReason = classifyLabels(labels)
            return stopReason
        }
    }
}
