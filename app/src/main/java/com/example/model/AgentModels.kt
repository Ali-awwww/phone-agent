package com.example.model

import android.media.AudioManager
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.ui.graphics.vector.ImageVector

enum class AppFolder(
    val titleAr: String,
    val icon: ImageVector
) {
    COMMUNICATION("تواصل", Icons.Rounded.Chat),
    WORK("عمل", Icons.Rounded.WorkOutline),
    GAMES("ألعاب", Icons.Rounded.SportsEsports),
    SHOPPING("تسوق", Icons.Rounded.ShoppingBag),
    MEDIA("وسائط", Icons.Rounded.PlayCircleOutline),
    TOOLS("أدوات", Icons.Rounded.Build);

    companion object {
        fun fromKey(key: String?): AppFolder {
            return entries.firstOrNull {
                it.name.equals(key, ignoreCase = true) || it.titleAr == key
            } ?: TOOLS
        }
    }
}

enum class StepActionType {
    OPEN_APP,
    SEARCH_IN_APP,
    SET_ALARM,
    SET_REMINDER,
    SEND_MESSAGE,
    CHANGE_SETTING,
    /** v1.0.17: ضبط وضع الرنين مباشرة (صامت / اهتزاز / عادي) عبر AudioManager. */
    SET_RINGER_MODE,
    /**
     * v1.0.18: ضبط سطوع الشاشة مباشرة (نسبة مئوية أو رفع/خفض نسبي) عبر
     * Settings.System — يحتاج إذن «تعديل إعدادات النظام» (WRITE_SETTINGS).
     */
    SET_BRIGHTNESS,
    /**
     * v1.0.18: فتح صفحة معلومات تطبيق في إعدادات النظام
     * (ACTION_APPLICATION_DETAILS_SETTINGS) — الطريق الصادق الوحيد لطلب
     * «امسح ذاكرة التخزين المؤقت لتطبيق X»: لا واجهة عامة لمسح كاش تطبيق
     * آخر، فيفتح الوكيل الصفحة وينقر المستخدم «التخزين» ثم «مسح الكاش» بنفسه.
     */
    OPEN_APP_INFO,
    TAP_ELEMENT,
    INPUT_TEXT,
    SCROLL_SCREEN,
    READ_SCREEN_AND_SUMMARIZE,
    WAIT_AND_VERIFY,
    SPEAK_ANSWER,
    /**
     * v1.0.30 (real tool-calling): the full action set the function
     * calls can issue. LONG_PRESS = long-press one tree element by
     * index; SWIPE = swipe in a direction; OPEN_NOTIFICATIONS =
     * notifications shade; PRESS_HOME / PRESS_BACK = system keys.
     * All five execute through the same gates as the older actions.
     */
    LONG_PRESS,
    SWIPE,
    OPEN_NOTIFICATIONS,
    PRESS_HOME,
    PRESS_BACK,
    /**
     * Slice 1 (update plan): constrained coordinate tap — only issued
     * by the tool loop when a screenshot was sent AND the tree is
     * sparse/empty (Canvas/WebView/icon-only), never as a substitute
     * for tap_element on a labelled screen. Target carries "x,y" in
     * percent of screen (2..98). performTapAt guards still apply.
     */
    TAP_AT,
    /** Slice 1: keyboard Enter / IME action (submit search). */
    PRESS_ENTER,
    /** Slice 1: system Recents screen. */
    OPEN_RECENTS,
    /** Slice 1: scroll-search for a labelled target, tap when found. */
    SCROLL_SEARCH,
    /** Slice 1: drag between two percent points ("x1,y1,x2,y2"). */
    DRAG_AT,
    /**
     * 1.0.79: نداء أداة موصّل MCP خارجي أضافه علي وفعّل
     * أداتها بنفسه. يُصدَر من حلقة القرار فقط (لا المخطط
     * الأعمى)، ويتطلب موافقة علي الصريحة قبل كل نداء بلا
     * تخرّج، ونتيجته بيانات غير موثوقة لا تعليمات.
     */
    CONNECTOR_TOOL;

    companion object {
        fun fromString(value: String?): StepActionType {
            val normalized = value?.trim().orEmpty()
            require(normalized.isNotEmpty()) { "نوع الإجراء مفقود أو فارغ." }
            return entries.firstOrNull { it.name.equals(normalized, ignoreCase = true) }
                ?: throw IllegalArgumentException("نوع إجراء غير معروف: $normalized")
        }
    }
}

enum class StepStatus(val labelAr: String) {
    PENDING("قيد الانتظار"),
    RUNNING("جاري التنفيذ"),
    AWAITING_APPROVAL("بانتظار الموافقة"),
    VERIFYING("جاري التحقق من الشاشة"),
    COMPLETED("نجح"),
    UNVERIFIED("تعذّر التحقق"),
    CANCELLED("أُلغي"),
    FAILED("تعذر التنفيذ")
}

enum class StepVerificationStatus(val labelAr: String) {
    AWAITING_VERIFICATION("بانتظار التحقق"),
    VERIFIED_ON_SCREEN("تم التحقق من الشاشة"),
    NOT_FOUND_ON_SCREEN("غير موجود على الشاشة"),
    UNABLE_TO_VERIFY("تعذّر التحقق"),
    VERIFICATION_FAILED("فشل التحقق")
}

data class AgentPlanStep(
    val stepNumber: Int,
    val titleAr: String,
    val descriptionAr: String,
    val actionType: StepActionType,
    val targetAppName: String = "",
    val targetQueryOrText: String = "",
    val expectedScreenHint: String = "",
    val requiresApproval: Boolean = false,
    val safetyReasonAr: String = "",
    val hour: Int? = null,
    val minute: Int? = null,
    val status: StepStatus = StepStatus.PENDING,
    val verificationStatus: StepVerificationStatus = StepVerificationStatus.AWAITING_VERIFICATION,
    val verificationResultAr: String? = null,
    val verifiedAppPackage: String? = null,
    /**
     * v1.0.30 (141): the message recipient for a SEND_MESSAGE step, as
     * the user named them. Empty for planned (JSON) steps — those keep
     * the 1.0.29 behaviour (open the message UI, the user picks the
     * recipient and sends). Tool-called steps carry the recipient, so
     * the executor can send end-to-end and verify delivery.
     */
    val recipientAr: String = "",
    /**
     * v1.0.30 (R3): the label of the tree element the model saw when it
     * chose an index-based tap/long-press. The executor re-captures the
     * tree fresh and refuses the tap when the label at that index no
     * longer matches — a stale tree never taps the wrong element.
     */
    val targetLabelAr: String = "",
    /**
     * v1.0.30: the text to type for an index-based INPUT_TEXT tool
     * call. (Planned steps keep the old convention: the text lives in
     * `targetQueryOrText`; tool calls carry `index:N` there instead,
     * so the text needs its own field.)
     */
    val inputTextAr: String = "",
    /**
     * 1.0.79: خطوة أداة موصّل MCP — معرّف الموصّل واسم
     * الأداة كما أعلنها الخادم ووسائط النداء JSON مبنية
     * ومحققة من مخطط الأداة. فارغة لغير خطوات الموصّلات.
     * targetQueryOrText يحمل ملخصًا آمنًا منقّى للموافقة
     * والسجل، لا الوسائط الخام.
     */
    val connectorId: String = "",
    val connectorToolName: String = "",
    val connectorArgsJson: String = "",
    /**
     * 1.1.7: تكرار التذكير كما قرره النموذج — «DAILY» أو
     * «WEEKLY:2,4» (1=الأحد … 7=السبت). فارغ = مرة واحدة.
     * صيغة غير مفهومة يرفضها المنفّذ صراحة لا ينزّلها صامتًا.
     */
    val recurrencePattern: String = "",
    /**
     * 1.1.12 حارس رصد حديث: ختم رصد القرار — حزمة التطبيق
     * بالمقدمة ونصوص الشاشة الظاهرة ووقت الرصد (ساعة جدار)
     * حين قرر النموذج هذه الخطوة من شاشة حية. قبل التنفيذ
     * تُقارن بالشاشة الحية؛ تغيّرها أو قدمها يبطل القرار
     * ويعيد الرصد والقرار. فارغة/صفر = خطوة خطة بلا ختم.
     * في الذاكرة فقط، لا تُحفظ ولا تُرسل لأي مكان.
     */
    val decisionPackage: String = "",
    val decisionTexts: List<String> = emptyList(),
    val decisionObservedAtMs: Long = 0L
)

/**
 * 1.0.83: سؤال توضيحي واحد يقرره النموذج عند غموض حقيقي
 * بدل خطة تخمينية — سؤال قصير وخيارات ٢-٤ قابلة للضغط.
 * وجوده في الخطة يعني: لا تنفيذ قبل جواب علي.
 */
data class Clarification(
    val questionAr: String,
    val optionsAr: List<String>
)

data class AgentPlan(
    val originalCommand: String,
    val understandingSummaryAr: String,
    val spokenReplyAr: String,
    val steps: List<AgentPlanStep>,
    val hallucinationWarnings: List<String> = emptyList(),
    val isComplete: Boolean = false,
    val isCancelled: Boolean = false,
    val clarification: Clarification? = null,
    // 1.0.84: مرجع سياق المتابعة الذي صرّح النموذج أنه اعتمد
    // عليه (فارغ = أمر مستقل أو لا سياق) — للشفافية فقط.
    val followUpContextUsedAr: String = "",
    // 1.0.89: وجهة خريطة التطبيق التي اختارها النموذج من
    // الخريطة المحقونة (معرف مدخل حرفي) وعنصر داخلها سمّاه
    // علي (موصّل بعينه مثلًا) — فارغ = لا تنقّل داخلي.
    // التنقّل نفسه بمسارات التطبيق القائمة، لا خطوة تنفيذ.
    val appMapEntryId: String = "",
    val appMapHighlightAr: String = ""
)

data class ScreenSnapshot(
    val packageName: String,
    val visibleTexts: List<String> = emptyList(),
    val clickableLabels: List<String> = emptyList(),
    val editableHints: List<String> = emptyList(),
    val hasSensitiveSecurityField: Boolean = false,
    val capturedAt: Long = System.currentTimeMillis(),
    // v1.0.26 (F1): a purchase word («شراء»/«اشتر»/«ادفع»/«اشترك») appears
    // somewhere on the screen. Unlike hasSensitiveSecurityField this does
    // NOT block the screen read or every tap by itself — the action paths
    // in PhoneAgentAccessibilityService block only the action whose own
    // target label contains a purchase word. Kept last (defaulted) so
    // existing positional constructions keep compiling.
    val hasPurchaseWord: Boolean = false
) {
    fun toCompactPromptText(): String {
        val pkg = packageName.ifBlank { "غير معروف" }
        val scrubbedTexts = visibleTexts.take(35).map { com.example.security.SensitiveDataScrubber.scrub(it) }
        val scrubbedButtons = clickableLabels.take(20).map { com.example.security.SensitiveDataScrubber.scrub(it) }
        val scrubbedInputs = editableHints.take(10).map { com.example.security.SensitiveDataScrubber.scrub(it) }
        val texts = scrubbedTexts.joinToString(" | ")
        val buttons = scrubbedButtons.joinToString(" | ")
        val inputs = scrubbedInputs.joinToString(" | ")
        return buildString {
            appendLine("التطبيق الحالي: $pkg")
            appendLine("النصوص الظاهرة: ${texts.ifBlank { "لا يوجد" }}")
            appendLine("الأزرار القابلة للنقر: ${buttons.ifBlank { "لا يوجد" }}")
            appendLine("حقول الإدخال: ${inputs.ifBlank { "لا يوجد" }}")
            if (hasSensitiveSecurityField) {
                appendLine("تحذير أمان: توجد حقول كلمة مرور أو بصمة أو دفع على الشاشة.")
            }
        }
    }

    /**
     * 1.1.14 حمولة قرار أخف بلا فقد معلومة: قائمة العناصر
     * المرقّمة تحمل التسميات نفسها، فتكرارها في «النصوص
     * الظاهرة/الأزرار» توكنات مدفوعة مرتين وانتظار نموذج
     * أطول. هنا تبقى الحزمة وحقول الإدخال والتحذير، ونصوص
     * ظاهرة ليست في المرقّمة فقط. بلا مرقّمة = النص الكامل.
     */
    fun toDecisionPromptText(indexedLabels: Set<String>): String {
        if (indexedLabels.isEmpty()) return toCompactPromptText()
        val pkg = packageName.ifBlank { "غير معروف" }
        val extraTexts = visibleTexts
            .filter { it.isNotBlank() && it !in indexedLabels }
            .distinct().take(35)
            .map { com.example.security.SensitiveDataScrubber.scrub(it) }
        val inputs = editableHints.take(10)
            .map { com.example.security.SensitiveDataScrubber.scrub(it) }
        return buildString {
            appendLine("التطبيق الحالي: $pkg")
            if (extraTexts.isNotEmpty()) {
                appendLine(
                    "نصوص ظاهرة إضافية: " +
                        extraTexts.joinToString(" | ")
                )
            }
            appendLine(
                "حقول الإدخال: " +
                    inputs.joinToString(" | ").ifBlank { "لا يوجد" }
            )
            if (hasSensitiveSecurityField) {
                appendLine("تحذير أمان: توجد حقول كلمة مرور أو بصمة أو دفع على الشاشة.")
            }
        }
    }

    fun toMinimalPrivacyPromptText(): String {
        val pkg = packageName.ifBlank { "غير معروف" }
        val buttons = clickableLabels.take(6)
            .map { com.example.security.SensitiveDataScrubber.scrub(it) }
            .filter { it.isNotBlank() }
            .joinToString(" | ")
        return buildString {
            appendLine("التطبيق الحالي: $pkg")
            appendLine("عناصر تفاعلية مقتضبة: ${buttons.ifBlank { "لا يوجد" }}")
            if (hasSensitiveSecurityField) {
                appendLine("تحذير أمان: شاشة حساسة.")
            }
        }
    }
}

data class ScreenVerificationResult(
    val verified: Boolean,
    val status: StepVerificationStatus = if (verified) {
        StepVerificationStatus.VERIFIED_ON_SCREEN
    } else {
        StepVerificationStatus.VERIFICATION_FAILED
    },
    val explanationAr: String,
    val suggestedFixAr: String = "",
    val sensitiveUiDetected: Boolean = false
)

/**
 * تحليل وضع الرنين المطلوب من نص الأمر (v1.0.17).
 *
 * دالة واحدة مشتركة بين التنفيذ (`CommandExecutor`) والتحقق
 * (`ScreenVerifier`) والموجّه المحلي (`ChatIntentRouter`) حتى لا تنحرف
 * القواعد بين الأماكن الثلاثة. التطبيع هنا هو نفسه المعتمد في بقية
 * الكود (إزالة التشكيل، توحيد الألف والياء).
 *
 * يعيد أحد ثوابت `AudioManager.RINGER_MODE_*` أو null إن لم يُذكر وضع واضح.
 * ملاحظة: «ارفع/اخفض الصوت» مستوى صوت وسائط وليس وضع رنين — لا يطابق هنا عمداً.
 */
fun parseRingerMode(text: String): Int? {
    val norm = text
        .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        .replace('أ', 'ا')
        .replace('إ', 'ا')
        .replace('آ', 'ا')
        .replace('ى', 'ي')
        .lowercase()
    return when {
        norm.contains("صامت") || norm.contains("كتم") ||
            norm.contains("silent") || norm.contains("mute") -> AudioManager.RINGER_MODE_SILENT
        norm.contains("اهتزاز") || norm.contains("هزاز") ||
            Regex("(?:^|\\s)يهز(?:\\s|$)").containsMatchIn(norm) ||
            norm.contains("vibrate") -> AudioManager.RINGER_MODE_VIBRATE
        norm.contains("عادي") || norm.contains("طبيعي") || norm.contains("رجع الصوت") ||
            norm.contains("normal") || norm.contains("ring") -> AudioManager.RINGER_MODE_NORMAL
        else -> null
    }
}

/** تسمية عربية لوضع رنين من ثوابت `AudioManager.RINGER_MODE_*`. */
fun ringerModeLabelAr(mode: Int): String = when (mode) {
    AudioManager.RINGER_MODE_SILENT -> "صامت"
    AudioManager.RINGER_MODE_VIBRATE -> "اهتزاز"
    AudioManager.RINGER_MODE_NORMAL -> "عادي"
    else -> "غير معروف"
}

/** تطبيع عربي مشترك لتحليل الأوامر (نفس قواعد parseRingerMode + تحويل الأرقام العربية). */
private fun normalizeArabicCommandText(text: String): String {
    val asciiDigits = buildString(text.length) {
        for (ch in text) {
            when (ch) {
                in '٠'..'٩' -> append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> append(('0'.code + (ch.code - '۰'.code)).toChar())
                else -> append(ch)
            }
        }
    }
    return asciiDigits
        .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        .replace('أ', 'ا')
        .replace('إ', 'ا')
        .replace('آ', 'ا')
        .replace('ى', 'ي')
        .lowercase()
}

/**
 * تحليل مستوى سطوع مطلق من نص الأمر (v1.0.18) — يعيد نسبة 0..100 أو null.
 *
 * دالة واحدة مشتركة بين التنفيذ (`CommandExecutor`) والتحقق
 * (`ScreenVerifier`) والموجّه المحلي (`ChatIntentRouter`) والمخطط المحلي
 * (`LocalPlanBuilder`) حتى لا تنحرف القواعد بين الأماكن الأربعة.
 * يقبل: رقماً مع ٪ أو «بالمئة» («سطوع 70%»، «اضبط السطوع على 80 بالمئة»)،
 * رقماً بجانب كلمة «سطوع» («سطوع الشاشة 70»، «السطوع ٧٠»)، وصيغ الكلمات
 * («كامل» → 100، «النصف» → 50، «ربع» → 25). سؤال معلوماتي بلا رقم
 * («ما هو السطوع؟») يعيد null عمداً.
 */
fun parseBrightnessPercent(text: String): Int? {
    val norm = normalizeArabicCommandText(text)
    if (!norm.contains("سطوع") && !norm.contains("اضاءة") && !norm.contains("brightness")) return null
    val percentMatch = Regex("(\\d{1,3})\\s*(?:%|٪|بالمئة|بالمائة|في المئة|في المائة)").find(norm)
    if (percentMatch != null) {
        return percentMatch.groupValues[1].toIntOrNull()?.coerceIn(0, 100)
    }
    val nearBrightness = Regex("(?:سطوع|اضاءة|brightness)[^0-9]{0,12}(\\d{1,3})").find(norm)
        ?: Regex("(\\d{1,3})[^0-9]{0,8}(?:سطوع|اضاءة|brightness)").find(norm)
    if (nearBrightness != null) {
        return nearBrightness.groupValues[1].toIntOrNull()?.coerceIn(0, 100)
    }
    return when {
        norm.contains("كامل") || norm.contains("اقصي") || norm.contains("للاخر") -> 100
        norm.contains("النصف") -> 50
        norm.contains("ربع") -> 25
        else -> null
    }
}

/**
 * تحليل رفع/خفض نسبي للسطوع (v1.0.18) — يعيد +20 أو -20 أو null.
 * «ارفع/زد السطوع» و«اخفض/خفف السطوع» فقط؛ «ارفع مستوى الصوت» لا يطابق
 * (لا كلمة «سطوع» فيه) عمداً.
 */
fun parseBrightnessDelta(text: String): Int? {
    val norm = normalizeArabicCommandText(text)
    if (!norm.contains("سطوع") && !norm.contains("اضاءة") && !norm.contains("brightness")) return null
    val up = listOf("ارفع", "زد", "زود", "علي", "اعلي", "رفع", "زيادة", "increase", "raise", "up")
    val down = listOf("اخفض", "خفف", "قلل", "نقص", "خفض", "وطي", "decrease", "lower", "down")
    return when {
        up.any { norm.contains(it) } -> 20
        down.any { norm.contains(it) } -> -20
        else -> null
    }
}

/**
 * حدّ أمان للسطوع (v1.0.18): 0% تُظلم الشاشة تماماً فلا يرى المستخدم شيئاً
 * ليعيدها — الحد الأدنى 5% (ما زال خافتاً جداً لكن مقروءاً).
 */
fun clampBrightnessPercent(percent: Int): Int = percent.coerceIn(5, 100)

/** تحويل نسبة مئوية (0..100) إلى قيمة نظام Settings.System.SCREEN_BRIGHTNESS (0..255). */
fun brightnessPercentToSystem(percent: Int): Int = (percent.coerceIn(0, 100) * 255) / 100

/** تحويل قيمة نظام (0..255) إلى نسبة مئوية (0..100). */
fun brightnessSystemToPercent(systemValue: Int): Int = (systemValue.coerceIn(0, 255) * 100) / 255

/**
 * استخراج اسم التطبيق المستهدف من طلب معلومات تطبيق / مسح كاش (v1.0.18).
 *
 * دالة واحدة مشتركة بين الموجّه المحلي والمخطط المحلي. تعيد اسم التطبيق
 * كما كتبه المستخدم (يُطابَق لاحقاً مع التطبيقات المثبتة عبر
 * AppNameMatcher / groundPlanAgainstReality) أو null إن لم يُذكر تطبيق
 * محدد («امسح الكاش» وحدها بلا تطبيق → null، فتتولاها إدارة الملفات).
 */
fun extractAppInfoTarget(text: String): String? {
    val norm = normalizeArabicCommandText(text)
    val patterns = listOf(
        // «امسح ذاكرة التخزين المؤقت لواتساب» / «مسح الكاش من فيسبوك»
        // (v1.0.18-fix: كلا الإملاءين «ذاكرة/ذاكره» و«المؤقت/الموقت» —
        // المُدخل الحقيقي بالة والتاء المربوطة، والمُطابِق القديم بالهاء
        // فقط فكان يعيد null لكل صيغة «ذاكرة التخزين المؤقت» الطويلة.)
        Regex("(?:امسحلي|امسح|مسح|نظفلي|نظف|تنظيف)\\s+(?:ذاكر[ةه]\\s*(?:ال)?تخزين\\s*(?:ال)?م[وؤ]قت|الكاش|كاش)\\s+(?:ل|لتطبيق|من|في|عن)?\\s*(.+)$"),
        // «افتح صفحة/معلومات/تفاصيل تطبيق واتساب» / «اعرض معلومات واتساب»
        // (v1.0.18-fix: «صفحة/صفحه» — الإملاء بالتاء المربوطة كان يفشل.)
        Regex("(?:افتح|اعرض|اظهر|افتحي)\\s+(?:صفح[ةه]|معلومات|تفاصيل|اعدادات)\\s+(?:تطبيق|برنامج)?\\s*(.+)$"),
        // بلا فعل: «معلومات تطبيق واتساب» / «تفاصيل تطبيق واتساب»
        Regex("(?:معلومات|تفاصيل)\\s+(?:تطبيق|برنامج)\\s+(.+)$")
    )
    for (pattern in patterns) {
        val raw = pattern.find(norm)?.groupValues?.get(1)?.trim() ?: continue
        val cleaned = raw
            .replace(Regex("^(?:تطبيق|برنامج|لـ|ل)\\s+"), "")
            .replace(Regex("[؟?.!]+$"), "")
            .trim()
        if (cleaned.isBlank()) continue
        if (cleaned.contains(" ثم ") || cleaned.contains(" وافتح") || cleaned.contains(" وابحث")) continue
        // أسماء عامة ليست تطبيقات (v1.0.18-fix: أُضيفت البلوتوث والواي فاي —
        // «افتح إعدادات البلوتوث» كان يُبنى لها خطة معلومات تطبيق خاطئة
        // باسم «البلوتوث» بدل خطة لوحة الإعدادات، وتحجب كاشف الواي فاي).
        // (v1.0.19-fix: أُضيفت الكاميرا — «افتح إعدادات الكاميرا» كان يُبنى
        // لها خطة معلومات تطبيق خاطئة باسم «الكاميرا»؛ لا لوحة إعدادات
        // كاميرا في النظام، فتُترك للمسار المعتاد بدل خطة خاطئة.)
        if (cleaned in listOf("الهاتف", "الجهاز", "النظام", "الشاشة", "البلوتوث", "بلوتوث", "الواي فاي", "واي فاي", "الكاميرا", "كاميرا", "camera")) continue
        // «اعرض معلومات عن X» سؤال عام لا طلب معلومات تطبيق — «عن/حول» أول
        // الهدف تعني أن ما بعدها موضوع لا اسم تطبيق.
        if (cleaned.startsWith("عن ") || cleaned.startsWith("حول ") || cleaned == "عن" || cleaned == "حول") continue
        return cleaned
    }
    return null
}
