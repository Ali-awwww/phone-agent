package com.example.providers

import com.example.data.ai.ModelTokenUsage

/**
 * مزوّدات مجانية متعددة (1.0.71) — طلب علي صراحة: «ابنِ
 * مزوّدات مجانية متعددة مع تبديل تلقائي عند نفاد الحصة»،
 * وعلي لا يدفع مالًا للـAPI فالمجاني فقط ولا اقتراح مدفوع.
 *
 * السلسلة: Gemini الحالي عبر Firebase أساسي لأنه يرى صور
 * الشاشة ويستدعي الأدوات؛ عند نفاد حصته (429) أو فشل مؤقت
 * مصنّف يبدّل الوكيل تلقائيًا لمزوّد احتياطي نصي
 * OpenAI-compatible بمفتاح علي نفسه (إعدادات جاهزة Groq
 * وOpenRouter بنماذج :free، وقابل لإضافة أي مزوّد مجاني
 * بـbase URL + نموذج + مفتاح بلا تحديث تطبيق)، مع إخبار
 * علي صراحة بالتبديل وسببه، وعودة للأساسي بعد تهدئة
 * موثقة. مهام الرؤية والصوت لا تُرسل لنموذج نصي أبدًا.
 *
 * هذا الملف منطق نقي بلا Android — قابل للاختبار مباشرة.
 * التخزين المشفّر في [ProviderStore]، والنداء في
 * [OpenAiCompatibleClient]، والتنسيق في [ProviderRouter].
 */

/** إعداد مزوّد احتياطي واحد — بلا مفتاح هنا أبدًا. */
data class FreeProviderConfig(
    val id: String,
    val nameAr: String,
    /** عنوان أساسي OpenAI-compatible، ينتهي عادة بـ/v1. */
    val baseUrl: String,
    val model: String,
    /** جاهز مسبقًا (Groq/OpenRouter) لا يُحذف، يُعطَّل فقط. */
    val preset: Boolean,
    val enabled: Boolean = true,
    /**
     * صفحة الحصول على المفتاح للمخصص (1.0.91، اختيارية):
     * HTTPS فقط وتُحفظ مع الإعداد لا مع المفتاح. الجاهز
     * صفحته الرسمية ثابتة في [FreeProviders.keyPageUrl]
     * فتُتجاهل هذه القيمة له حتى لا تُستبدل الرسمية.
     */
    val keyPageUrl: String = ""
)

/** حالة مزوّد كما تُعرض لعلي — من وقائع مسجلة فقط. */
enum class ProviderStatus(val labelAr: String) {
    READY("جاهز"),
    NO_KEY("بلا مفتاح"),
    QUOTA_COOLDOWN("نفدت حصته — في تهدئة"),
    AUTH_ERROR("خطأ مفتاح"),
    DISABLED("معطّل")
}

/** تصنيف خطأ نداء نموذج — يقرر التبديل من عدمه. */
enum class ProviderErrorKind {
    /** نفاد حصة/خنق (429): بدّل واحترم التهدئة. */
    QUOTA,

    /** مفتاح خاطئ/مرفوض (401/403): لا تبديل صامت — سمِّ المشكلة. */
    AUTH,

    /** فشل مؤقت (5xx/مهلة/شبكة/ضغط): بدّل. */
    TRANSIENT,

    /** خطأ دائم/إعداد (404 نموذج، طلب مرفوض): لا تبديل صامت. */
    PERMANENT
}

/**
 * حالة تشغيل مسجلة لمزوّد: عدّادات حقيقية وآخر وقائع.
 * التوكنات فقط مما أبلغه الخادم؛ غيابها «غير مقاسة» لا صفر مخترع.
 */
data class ProviderRuntimeState(
    val cooldownUntilMs: Long = 0L,
    val authError: Boolean = false,
    val lastSuccessMs: Long = 0L,
    val lastFailureMs: Long = 0L,
    /** آخر سبب فشل بلغة عربية منقّاة — بلا مفاتيح أبدًا. */
    val lastErrorAr: String = "",
    val calls: Int = 0,
    val callsWithTokens: Int = 0,
    val promptTokens: Long = 0L,
    val candidatesTokens: Long = 0L,
    val totalTokens: Long = 0L,
    /**
     * 1.1.13 شفافية الحصص: محاولات اليوم (نجاحًا وفشلًا،
     * واختبار المفتاح منها) بيومها المحلي — يتصفّر العدّ
     * عند تغيّر اليوم، ولا يُرجع بأثر رجعي لما قبل الإصدار.
     */
    val attemptsToday: Int = 0,
    val attemptsDayStartMs: Long = 0L,
    /** آخر نفاد حصة/429 مسجل، أو 0 إن لم يُسجَّل بعد. */
    val lastQuotaMs: Long = 0L
) {
    /** محاولات اليوم الحالي — صفر إن كان العدّ ليوم سابق. */
    fun attemptsOn(nowMs: Long): Int =
        if (attemptsDayStartMs ==
            com.example.data.ai.ModelUsageDaily.dayStartMs(nowMs)
        ) {
            attemptsToday
        } else {
            0
        }

    private fun plusAttempt(nowMs: Long): Pair<Int, Long> {
        val today = com.example.data.ai.ModelUsageDaily
            .dayStartMs(nowMs)
        return if (attemptsDayStartMs == today) {
            attemptsToday + 1 to today
        } else {
            1 to today
        }
    }

    fun recordSuccess(tokens: ModelTokenUsage?, nowMs: Long): ProviderRuntimeState {
        val (attempts, dayStart) = plusAttempt(nowMs)
        return copy(
            cooldownUntilMs = 0L,
            authError = false,
            lastSuccessMs = nowMs,
            lastErrorAr = "",
            attemptsToday = attempts,
            attemptsDayStartMs = dayStart,
            calls = calls + 1,
            callsWithTokens = callsWithTokens + if (tokens != null) 1 else 0,
            promptTokens = promptTokens + (tokens?.promptTokens ?: 0),
            candidatesTokens = candidatesTokens +
                (tokens?.candidatesTokens ?: 0),
            totalTokens = totalTokens + (tokens?.totalTokens ?: 0)
        )
    }

    fun recordFailure(
        kind: ProviderErrorKind,
        errorAr: String,
        nowMs: Long
    ): ProviderRuntimeState {
        val (attempts, dayStart) = plusAttempt(nowMs)
        return copy(
            cooldownUntilMs = if (kind == ProviderErrorKind.QUOTA) {
                nowMs + FreeProviders.PROVIDER_COOLDOWN_MS
            } else {
                cooldownUntilMs
            },
            authError = authError || kind == ProviderErrorKind.AUTH,
            lastFailureMs = nowMs,
            lastErrorAr = errorAr,
            attemptsToday = attempts,
            attemptsDayStartMs = dayStart,
            lastQuotaMs = if (kind == ProviderErrorKind.QUOTA) {
                nowMs
            } else {
                lastQuotaMs
            }
        )
    }
}

/** لقطة عرض مزوّد واحد في الشاشة والاستهلاك. */
data class ProviderUiState(
    val config: FreeProviderConfig,
    val status: ProviderStatus,
    /** مفتاح محجوب «••••abcd» أو فارغ إن لا مفتاح. */
    val maskedKey: String,
    val state: ProviderRuntimeState
)

/**
 * حالة حصة الأساسي Gemini لبطاقة «الاستعمال والحصص»
 * (1.1.13): نداءات منطقية أكملها Gemini اليوم (من عدّاد
 * الاستهلاك نفسه مرة واحدة لكل نداء)، وآخر نفاد حصة
 * مسجل، ونهاية التهدئة إن كان فيها. أعداد وطوابع فقط.
 */
data class GeminiQuotaState(
    val callsToday: Int = 0,
    val lastQuotaMs: Long = 0L,
    val cooldownUntilMs: Long = 0L
) {
    fun inCooldown(nowMs: Long): Boolean = cooldownUntilMs > nowMs
}

/** رد مزوّد احتياطي ناجح. */
data class ProviderReply(
    val providerId: String,
    val providerNameAr: String,
    val model: String,
    val text: String,
    /** توكنات كما أبلغها الخادم، أو null إن غابت. */
    val tokens: ModelTokenUsage?
) {
    /** اسم العرض في عدّاد الاستهلاك: المزوّد والنموذج معًا. */
    val displayModel: String get() = "$providerNameAr · $model"
}

/** فشل نداء مزوّد مصنّف — رسالته عربية منقّاة بلا مفتاح. */
class ProviderCallException(
    val kind: ProviderErrorKind,
    val providerNameAr: String,
    val httpStatus: Int?,
    messageAr: String,
    /** تشخيص دقيق لاختبار المفتاح (1.0.91) إن عُرف. */
    val diagnosisKind: ProviderDiagnosisKind? = null
) : Exception(messageAr)

/**
 * تشخيص اختبار المفتاح/الاتصال (1.0.91): عنوان عربي واضح
 * وخطوة إصلاح لكل حالة، بلا مفتاح وبلا جسم رد خام أبدًا —
 * التصنيف من رمز HTTP وكلمات مفتاحية في الرد فقط، والرد
 * نفسه لا يُعرض ولا يُحفظ.
 */
enum class ProviderDiagnosisKind {
    SUCCESS, KEY_REJECTED, QUOTA, NETWORK,
    MODEL_NOT_FOUND, BAD_URL, UNKNOWN
}

/** تشخيص جاهز للعرض: ماذا حدث وماذا يفعل علي. */
data class ProviderDiagnosis(
    val kind: ProviderDiagnosisKind,
    val titleAr: String,
    val detailAr: String,
    val fixAr: String
) {
    /** نص كامل للرسالة والسجل — منقّى ببنائه، بلا أسرار. */
    fun messageAr(): String =
        titleAr + " — " + detailAr + " الإصلاح: " + fixAr
}

object FreeProviders {

    /**
     * تهدئة Gemini بعد نفاد حصته: خلالها تذهب النداءات
     * النصية للاحتياطي أولًا، وبعدها يُجرَّب الأساسي أولًا
     * من جديد (العودة للأساسي). ربع ساعة توازن بين احترام
     * حصة الدقيقة/الساعة وعدم هجر الأساسي طويلًا.
     */
    const val GEMINI_COOLDOWN_MS = 15 * 60_000L

    /** تهدئة مزوّد احتياطي نفدت حصته قبل إعادة تجربته. */
    const val PROVIDER_COOLDOWN_MS = 15 * 60_000L

    const val GROQ_ID = "groq"
    const val OPENROUTER_ID = "openrouter"

    /**
     * إعدادات جاهزة مجانية — علي يُدخل مفتاحه فقط، والنموذج
     * قابل للتعديل إن تغيّرت عروض المجاني. لا مدفوع هنا.
     */
    val PRESETS: List<FreeProviderConfig> = listOf(
        FreeProviderConfig(
            id = GROQ_ID,
            nameAr = "Groq",
            baseUrl = "https://api.groq.com/openai/v1",
            model = "openai/gpt-oss-120b",
            preset = true
        ),
        FreeProviderConfig(
            id = OPENROUTER_ID,
            nameAr = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1",
            // موجّه النماذج المجانية عند OpenRouter — يختار
            // نموذج :free متاحًا؛ قابل للتعديل لنموذج بعينه.
            model = "openrouter/free",
            preset = true
        )
    )

    /**
     * صفحة إنشاء المفتاح (زر «احصل على مفتاح»): الجاهز
     * بصفحته الرسمية الثابتة المتحقق منها (1.0.86)،
     * والمخصص بصفحته الاختيارية التي أدخلها علي إن اجتازت
     * التحقق الصارم (1.0.91) وإلا null فلا زر. الزر يفتح
     * المتصفح فقط؛ لا يُرسل أي مفتاح لأي مكان.
     */
    fun keyPageUrl(config: FreeProviderConfig): String? =
        when (config.id) {
            GROQ_ID -> "https://console.groq.com/keys"
            OPENROUTER_ID -> "https://openrouter.ai/keys"
            else -> config.keyPageUrl.trim()
                .takeIf { isValidKeyPageUrl(it) }
        }

    /**
     * تحقق صارم لصفحة مفتاح المخصص: HTTPS فقط، مضيف
     * حقيقي بنقطة، بلا بيانات دخول في الرابط وبلا منفذ
     * وبلا استعلام/جزء أخير — حتى لا يُحفظ سر لصقه علي
     * سهوًا في رابط، ولا يفتح الزر وجهة ملتبسة.
     */
    fun isValidKeyPageUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) {
            return false
        }
        val uri = runCatching { java.net.URI(trimmed) }
            .getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return false
        }
        if (uri.userInfo != null || uri.port != -1 ||
            uri.query != null || uri.fragment != null
        ) {
            return false
        }
        val host = uri.host ?: return false
        return host.contains('.') &&
            host.split('.').all { label ->
                label.isNotEmpty() &&
                    label.all { it.isLetterOrDigit() || it == '-' } &&
                    !label.startsWith('-') && !label.endsWith('-')
            }
    }

    /** حدود صادقة تُعرض في الشاشة والدليل كما هي. */
    const val LIMITS_AR =
        "حصص المجاني تتغير وتُخنق بلا إشعار (Groq نحو 30 طلبًا " +
            "بالدقيقة و1000 باليوم و200 ألف توكن يوميًا للنموذج " +
            "الكبير؛ OpenRouter المجاني نحو 50 طلبًا باليوم). " +
            "المزوّدات الاحتياطية نصية: لا ترى صور الشاشة، فمهام " +
            "الرؤية والصوت تبقى على Gemini وتنتظره أو تُصرَّح " +
            "بحدّها. والطبقات المجانية قد تسجّل الطلبات أو " +
            "تدرّب عليها — طبقات منع الأسرار في الوكيل تعمل على " +
            "أي مزوّد كما هي، ومفاتيحك مشفرة على هاتفك ولا " +
            "تخرج في نسخة احتياطية أو تقرير أو تصدير."

    /**
     * حجب مفتاح للعرض: آخر 4 أحرف كحد أقصى، والمفتاح
     * القصير (٨ فأقل) يُحجب كاملًا حتى لا ينكشف أغلبه.
     */
    fun maskKey(key: String): String {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.length <= 8) return "••••"
        // عزل اتجاه حتى لا ينعكس ترتيب النقاط والأرقام في RTL.
        return "\u2066••••" + trimmed.takeLast(4) + "\u2069"
    }

    /**
     * تحقق إعداد مزوّد قبل الحفظ — رسالة عربية عند الرفض،
     * أو null إن صالح. HTTPS فقط: مفتاح علي لا يسافر مكشوفًا.
     */
    fun validateConfig(
        nameAr: String,
        baseUrl: String,
        model: String,
        keyPageUrl: String = ""
    ): String? {
        if (nameAr.isBlank()) return "اسم المزوّد فارغ."
        val url = baseUrl.trim()
        if (!url.startsWith("https://", ignoreCase = true)) {
            return "العنوان يجب أن يبدأ بـhttps:// حتى لا يسافر مفتاحك مكشوفًا."
        }
        val host = url.removePrefix("https://")
            .removePrefix("HTTPS://")
            .substringBefore('/')
        if (host.isBlank() || !host.contains('.')) {
            return "عنوان المزوّد غير مكتمل — مثال: https://api.groq.com/openai/v1"
        }
        if (model.isBlank()) return "اسم النموذج فارغ."
        if (model.any { it.isWhitespace() }) {
            return "اسم النموذج لا يحتوي مسافات."
        }
        if (keyPageUrl.isNotBlank() &&
            !isValidKeyPageUrl(keyPageUrl)
        ) {
            return "صفحة الحصول على المفتاح يجب أن تكون رابط " +
                "https كاملًا بلا بيانات دخول أو استعلام — " +
                "مثال: https://example.com/keys"
        }
        return null
    }

    /** تطبيع عنوان أساسي: بلا شرطة أخيرة وبلا مسار الإكمال. */
    fun normalizeBaseUrl(baseUrl: String): String =
        baseUrl.trim().trimEnd('/')
            .removeSuffix("/chat/completions")
            .trimEnd('/')

    /** حالة مزوّد للعرض من وقائع مسجلة وساعة الآن. */
    fun statusOf(
        config: FreeProviderConfig,
        hasKey: Boolean,
        state: ProviderRuntimeState,
        nowMs: Long
    ): ProviderStatus = when {
        !config.enabled -> ProviderStatus.DISABLED
        !hasKey -> ProviderStatus.NO_KEY
        state.authError -> ProviderStatus.AUTH_ERROR
        state.cooldownUntilMs > nowMs -> ProviderStatus.QUOTA_COOLDOWN
        else -> ProviderStatus.READY
    }

    /**
     * ترتيب سلسلة الاحتياطي القابلة للتجربة الآن: مفعّل +
     * بمفتاح + بلا خطأ مفتاح + خارج التهدئة، بترتيب القائمة
     * كما رتّبها علي/الإعدادات الجاهزة.
     */
    fun readyChain(
        configs: List<FreeProviderConfig>,
        hasKey: (String) -> Boolean,
        stateOf: (String) -> ProviderRuntimeState,
        nowMs: Long
    ): List<FreeProviderConfig> = configs.filter { config ->
        statusOf(config, hasKey(config.id), stateOf(config.id), nowMs) ==
            ProviderStatus.READY
    }

    /** هل يستحق هذا الخطأ التبديل لمزوّد آخر؟ */
    fun isSwitchable(kind: ProviderErrorKind): Boolean =
        kind == ProviderErrorKind.QUOTA ||
            kind == ProviderErrorKind.TRANSIENT

    /** تصنيف رد HTTP من مزوّد احتياطي. */
    fun classifyHttp(status: Int, body: String): ProviderErrorKind {
        val lower = body.lowercase()
        return when {
            status == 429 ||
                lower.contains("rate limit") ||
                lower.contains("quota") ||
                lower.contains("resource_exhausted") ->
                ProviderErrorKind.QUOTA
            status == 401 || status == 403 ||
                lower.contains("invalid api key") ||
                lower.contains("incorrect api key") ||
                lower.contains("unauthorized") ->
                ProviderErrorKind.AUTH
            status in 500..599 || status == 408 ->
                ProviderErrorKind.TRANSIENT
            else -> ProviderErrorKind.PERMANENT
        }
    }

    /**
     * تشخيص دقيق لرد HTTP عند اختبار المفتاح (1.0.91) —
     * الجسم يُفحص بكلمات مفتاحية فقط ولا يُعرض ولا يُحفظ.
     * 404 بكلمة نموذج = نموذج غير موجود، و404 وحده غالبًا
     * عنوان/مسار خاطئ؛ والتمييز مصرّح في نص التشخيص.
     */
    fun diagnoseHttpKind(
        status: Int,
        body: String
    ): ProviderDiagnosisKind {
        val lower = body.lowercase()
        val modelMention = lower.contains("model")
        return when {
            status == 429 || lower.contains("rate limit") ||
                lower.contains("quota") ||
                lower.contains("resource_exhausted") ||
                lower.contains("insufficient_quota") ->
                ProviderDiagnosisKind.QUOTA
            status == 401 || status == 403 ||
                lower.contains("invalid api key") ||
                lower.contains("incorrect api key") ||
                lower.contains("unauthorized") ||
                lower.contains("invalid_api_key") ->
                ProviderDiagnosisKind.KEY_REJECTED
            (status == 404 || status == 400) && modelMention &&
                (lower.contains("not found") ||
                    lower.contains("does not exist") ||
                    lower.contains("unknown") ||
                    lower.contains("invalid") ||
                    lower.contains("no such")) ->
                ProviderDiagnosisKind.MODEL_NOT_FOUND
            status == 404 ->
                ProviderDiagnosisKind.BAD_URL
            status in 500..599 || status == 408 ->
                ProviderDiagnosisKind.NETWORK
            else -> ProviderDiagnosisKind.UNKNOWN
        }
    }

    /** تشخيص جاهز للعرض لكل حالة — خطوة إصلاح واحدة واضحة. */
    fun diagnosis(
        kind: ProviderDiagnosisKind,
        providerNameAr: String,
        model: String = ""
    ): ProviderDiagnosis = when (kind) {
        ProviderDiagnosisKind.SUCCESS -> ProviderDiagnosis(
            kind,
            "نجح اختبار $providerNameAr",
            "المفتاح مقبول والاتصال والنموذج يعملان" +
                if (model.isNotBlank()) " (\u2066$model\u2069)." else ".",
            "لا شيء — المزوّد جاهز في السلسلة."
        )
        ProviderDiagnosisKind.KEY_REJECTED -> ProviderDiagnosis(
            kind,
            "مفتاح $providerNameAr مرفوض",
            "المزوّد ردّ بأن المفتاح غير صالح أو بلا صلاحية.",
            "أنشئ مفتاحًا جديدًا من صفحة المزوّد والصقه هنا " +
                "من جديد، وتأكد أنه مفتاح هذا المزوّد لا غيره."
        )
        ProviderDiagnosisKind.QUOTA -> ProviderDiagnosis(
            kind,
            "حصة $providerNameAr منتهية مؤقتًا",
            "المفتاح مقبول لكن الحصة المجانية نفدت أو خُنقت.",
            "انتظر تجدد الحصة أو فعّل مزوّدًا مجانيًا آخر " +
                "في السلسلة — لا حاجة لتبديل المفتاح."
        )
        ProviderDiagnosisKind.NETWORK -> ProviderDiagnosis(
            kind,
            "تعذّر الوصول إلى $providerNameAr",
            "انقطع الاتصال أو تأخر الرد أو تعطل خادم المزوّد مؤقتًا.",
            "تحقق من اتصال هاتفك بالإنترنت ثم أعد الاختبار " +
                "بعد قليل."
        )
        ProviderDiagnosisKind.MODEL_NOT_FOUND -> ProviderDiagnosis(
            kind,
            "نموذج $providerNameAr غير موجود",
            "المزوّد لا يعرف اسم النموذج المضبوط" +
                if (model.isNotBlank()) " (\u2066$model\u2069)." else ".",
            "صحّح اسم النموذج المجاني من صفحة نماذج المزوّد " +
                "في «تعديل الإعداد» ثم أعد الاختبار."
        )
        ProviderDiagnosisKind.BAD_URL -> ProviderDiagnosis(
            kind,
            "عنوان $providerNameAr يبدو خاطئًا",
            "العنوان الأساسي لم يصل لخدمة المحادثة عند المزوّد.",
            "تحقق من العنوان الأساسي في «تعديل الإعداد» — " +
                "عادة ينتهي بـ/v1 — ثم أعد الاختبار."
        )
        ProviderDiagnosisKind.UNKNOWN -> ProviderDiagnosis(
            kind,
            "فشل اختبار $providerNameAr",
            "رفض المزوّد الطلب لسبب لا يصنّف بوضوح.",
            "راجع الاسم والعنوان والنموذج والمفتاح في بطاقته " +
                "ثم أعد الاختبار."
        )
    }

    /**
     * تصنيف استثناء نداء الأساسي (Gemini/Firebase) أو شبكة.
     * نفاد الحصة عند Gemini يصل عادة 429/RESOURCE_EXHAUSTED
     * في رسالة الاستثناء — قبل 1.0.71 كان يوقف النداء كله.
     */
    fun classifyThrowable(error: Throwable?): ProviderErrorKind {
        if (error == null) return ProviderErrorKind.PERMANENT
        if (error is ProviderCallException) return error.kind
        var current: Throwable? = error
        val visited = HashSet<Throwable>()
        var sawTransient = false
        while (current != null && visited.add(current)) {
            val msg = current.message.orEmpty().lowercase()
            val name = current::class.java.name
            when {
                msg.contains("429") ||
                    msg.contains("resource_exhausted") ||
                    msg.contains("quota") ||
                    msg.contains("rate limit") ||
                    msg.contains("too many requests") ->
                    return ProviderErrorKind.QUOTA
                msg.contains("401") || msg.contains("403") ||
                    msg.contains("api key not valid") ||
                    msg.contains("invalid api key") ||
                    msg.contains("permission denied") ->
                    return ProviderErrorKind.AUTH
                msg.contains("503") || msg.contains("502") ||
                    msg.contains("504") || msg.contains("500") ||
                    msg.contains("unavailable") ||
                    msg.contains("overloaded") ||
                    msg.contains("high demand") ||
                    msg.contains("timed out") ||
                    msg.contains("timeout") ||
                    msg.contains("unable to resolve host") ||
                    msg.contains("network") ||
                    name.contains("AppCheck") ||
                    msg.contains("app check") ||
                    msg.contains("app-check") ||
                    current is java.io.IOException ->
                    sawTransient = true
            }
            current = current.cause
        }
        return if (sawTransient) {
            ProviderErrorKind.TRANSIENT
        } else {
            ProviderErrorKind.PERMANENT
        }
    }

    /**
     * النص الصريح لبطاقة الحصص (1.1.13): لا جدار دفع ولا
     * حد إجراءات مدفوع أبدًا — الحدود الوحيدة حصص
     * المزوّدين المجانية نفسها.
     */
    const val NO_PAID_LIMIT_AR =
        "لا حد مدفوع هنا — الحدود الوحيدة حصص مزوّديك " +
            "المجانية، وعند نفاد واحد أبدّل للتالي تلقائيًا " +
            "وأقول لك من نفد ومن تولّى."

    /** وقت قصير معزول الاتجاه: ساعة اليوم أو تاريخ وساعة. */
    fun quotaTimeAr(
        atMs: Long,
        nowMs: Long,
        timeZone: java.util.TimeZone =
            java.util.TimeZone.getDefault()
    ): String {
        val sameDay = com.example.data.ai.ModelUsageDaily
            .dayStartMs(atMs, timeZone) ==
            com.example.data.ai.ModelUsageDaily
                .dayStartMs(nowMs, timeZone)
        val pattern = if (sameDay) "HH:mm" else "dd/MM HH:mm"
        val format = java.text.SimpleDateFormat(
            pattern, java.util.Locale.US
        )
        format.timeZone = timeZone
        return "\u2066" + format.format(java.util.Date(atMs)) +
            "\u2069"
    }

    /**
     * رسالة نفاد الجميع الصادقة (1.1.13): من فشل ولماذا،
     * وأقرب موعد إعادة تجربة معروف من التهدئات المسجلة
     * إن وُجد (لا تخمين لتجدد حصة المزوّد نفسه)، والخطوة
     * التالية — انتظار أو مزوّد مجاني آخر، لا دفع أبدًا.
     */
    fun allExhaustedMessageAr(
        switchReasonAr: String,
        failuresAr: List<String>,
        earliestRetryMs: Long?,
        nowMs: Long
    ): String = buildString {
        append("تعذّر إكمال النداء: ")
        append(switchReasonAr)
        append("، والاحتياطي لم ينجح")
        if (failuresAr.isNotEmpty()) {
            append(" — ")
            append(failuresAr.joinToString("؛ "))
        }
        append(". ")
        if (earliestRetryMs != null && earliestRetryMs > nowMs) {
            append(
                "أقرب إعادة تجربة معروفة عند " +
                    quotaTimeAr(earliestRetryMs, nowMs) +
                    " (نهاية تهدئة مسجلة؛ تجدد حصة المزوّد " +
                    "نفسه عنده لا عندي). "
            )
        } else {
            append("لا موعد تجدد معروف عندي. ")
        }
        append(
            "الخطوة التالية: انتظر قليلًا وأعد المحاولة، أو " +
                "فعّل/أضف مزوّدًا مجانيًا آخر من " +
                "«المزوّدات المجانية» — لا حد مدفوع هنا."
        )
    }

    /**
     * سبب غياب أي احتياطي جاهز بلغة صادقة (1.1.13):
     * التهدئة لا تُسمّى مشكلة مفاتيح، وخطأ المفتاح
     * يُسمّى، وغياب المفتاح يُسمّى.
     */
    fun noReadyProviderMessageAr(
        statuses: List<ProviderStatus>,
        earliestRetryMs: Long?,
        nowMs: Long
    ): String = when {
        statuses.any { it == ProviderStatus.QUOTA_COOLDOWN } ->
            "لا مزوّد احتياطي جاهز الآن: الاحتياطي في " +
                "تهدئة نفاد حصة" +
                if (earliestRetryMs != null &&
                    earliestRetryMs > nowMs
                ) {
                    " حتى " + quotaTimeAr(earliestRetryMs, nowMs)
                } else {
                    ""
                } +
                " — انتظر أو أضف مزوّدًا مجانيًا آخر من " +
                "«المزوّدات المجانية»."
        statuses.any { it == ProviderStatus.AUTH_ERROR } ->
            "لا مزوّد احتياطي جاهز: مفتاح احتياطي مرفوض — " +
                "راجعه في «المزوّدات المجانية»."
        else ->
            "لا مزوّد احتياطي جاهز — تحقق من المفاتيح في " +
                "«المزوّدات المجانية»."
    }

    /** سبب تبديل بلغة علي — يُقال صراحة لا يُخفى. */
    fun switchReasonAr(kind: ProviderErrorKind): String = when (kind) {
        ProviderErrorKind.QUOTA -> "نفدت حصة Gemini المجانية مؤقتًا"
        ProviderErrorKind.TRANSIENT -> "تعذّر الوصول إلى Gemini مؤقتًا"
        ProviderErrorKind.AUTH -> "رُفض مفتاح/تحقق Gemini"
        ProviderErrorKind.PERMANENT -> "فشل نداء Gemini"
    }

    /**
     * نزع أسوار Markdown عن رد نموذج نصي طلبنا منه JSON —
     * نماذج مجانية كثيرة تردّ ```json رغم التعليمات.
     */
    fun stripJsonFences(text: String): String {
        var result = text.trim()
        if (result.startsWith("```")) {
            result = result.removePrefix("```json")
                .removePrefix("```JSON")
                .removePrefix("```")
                .trim()
            if (result.endsWith("```")) {
                result = result.removeSuffix("```").trim()
            }
        }
        return result
    }
}
