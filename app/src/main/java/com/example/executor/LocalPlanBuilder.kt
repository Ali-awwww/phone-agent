package com.example.executor

import com.example.model.AgentPlan
import com.example.model.AgentPlanStep
import com.example.model.StepActionType
import com.example.model.extractAppInfoTarget
import com.example.model.parseBrightnessDelta
import com.example.model.parseBrightnessPercent

/**
 * المخطط المحلي (v1.0.18) — النواة دون إنترنت.
 *
 * يبني `AgentPlan` كاملاً (خطوات قابلة للعرض والتنفيذ والتحقق) من نص الأمر
 * دون أي اتصال بـ Gemini — فيعمل مسار الخطة كاملاً (عرض + تأكيد + تنفيذ +
 * تحقق) دون شبكة. يُستدعى من `CommandsViewModel` عندما يكون الجهاز دون
 * إنترنت، قبل الموجّه المحلي: أي أمر يبنيه هنا يظهر كخطة محلية، وما لا
 * يبنيه يسلك مساره المعتاد (أمر محلي مباشر، أو طابور انتظار الشبكة).
 *
 * النطاق عمداً ضيق — الأوامر المفردة القابلة للتنفيذ محلياً فقط:
 * - السطوع (نسبة أو رفع/خفض) → `SET_BRIGHTNESS`
 * - معلومات تطبيق / مسح كاش → `OPEN_APP_INFO`
 * - لوحات إعدادات محددة (بلوتوث، الشاشة) → `CHANGE_SETTING`
 *   (اللوحة تُفتح والمستخدم يبدّل بنفسه — التصميم الصادق الحالي للإعدادات؛
 *   وخطوة CHANGE_SETTING تتطلب موافقة المستخدم عند التنفيذ كباقي الإعدادات)
 *
 * خارج النطاق عمداً (يعيد null فتُحفظ في الطابور أو تذهب إلى Gemini):
 * الأوامر المركبة («... ثم ...»)، الأسئلة المعلوماتية، وكل ما يحتاج
 * نموذجاً (بحث داخل تطبيق، قراءة وتلخيص، أوامر متعددة الخطوات).
 * لا تعرّف صوتي على الجهاز هنا (Vosk يحتاج تقييماً مستقلاً أولاً).
 */
object LocalPlanBuilder {

    /** يبني خطة محلية للأمر، أو null إن لم يكن الأمر قابلاً للتخطيط محلياً. */
    fun buildLocalPlan(command: String): AgentPlan? {
        val norm = ChatIntentRouter.normalizeDigitsAndArabic(command).lowercase()

        if (isInformationalQuestion(norm)) return null
        if (isCompoundCommand(norm)) return null

        buildBrightnessPlan(command, norm)?.let { return it }
        buildAppInfoPlan(command, norm)?.let { return it }
        buildSettingsPanelPlan(command, norm)?.let { return it }

        return null
    }

    private fun isInformationalQuestion(norm: String): Boolean {
        val cleaned = norm.replace("؟", "").replace("?", "").trim()
        return Regex("^(?:ما\\s*(?:هو|هي|معني|فائدة)|كيف\\s+يعمل|اشرح|معلومات\\s+عن|what\\s+is)(?:\\s|$)")
            .containsMatchIn(cleaned)
    }

    private fun isCompoundCommand(norm: String): Boolean {
        val markers = listOf(" ثم ", " وبعد", " وافتح", " وابحث", " وارسل", " واضغط", " واكتب")
        return markers.any { norm.contains(it) }
    }

    private fun buildBrightnessPlan(command: String, norm: String): AgentPlan? {
        val percent = parseBrightnessPercent(norm)
        if (percent != null) {
            val step = AgentPlanStep(
                stepNumber = 1,
                titleAr = "ضبط سطوع الشاشة على $percent%",
                descriptionAr = "ضبط السطوع مباشرة دون فتح الإعدادات (خطة محلية دون إنترنت).",
                actionType = StepActionType.SET_BRIGHTNESS,
                targetQueryOrText = "سطوع $percent%",
                expectedScreenHint = "سطوع الشاشة عند $percent%"
            )
            return AgentPlan(
                originalCommand = command,
                understandingSummaryAr = "ضبط سطوع الشاشة على $percent% مباشرة.",
                spokenReplyAr = "جهّزت خطة محلية من خطوة واحدة لضبط السطوع على $percent% دون الحاجة إلى الشبكة — راجعها ثم نفّذها.",
                steps = listOf(step)
            )
        }
        val delta = parseBrightnessDelta(norm) ?: return null
        val direction = if (delta > 0) "رفع" else "خفض"
        val step = AgentPlanStep(
            stepNumber = 1,
            titleAr = "$direction سطوع الشاشة",
            descriptionAr = "$direction السطوع ${kotlin.math.abs(delta)}% من مستواه الحالي مباشرة (خطة محلية دون إنترنت).",
            actionType = StepActionType.SET_BRIGHTNESS,
            targetQueryOrText = if (delta > 0) "ارفع السطوع" else "اخفض السطوع",
            expectedScreenHint = "سطوع الشاشة بعد $direction"
        )
        return AgentPlan(
            originalCommand = command,
            understandingSummaryAr = "$direction سطوع الشاشة ${kotlin.math.abs(delta)}%.",
            spokenReplyAr = "جهّزت خطة محلية من خطوة واحدة لـ$direction السطوع دون الحاجة إلى الشبكة — راجعها ثم نفّذها.",
            steps = listOf(step)
        )
    }

    private fun buildAppInfoPlan(command: String, norm: String): AgentPlan? {
        val target = extractAppInfoTarget(norm) ?: return null
        val step = AgentPlanStep(
            stepNumber = 1,
            titleAr = "فتح صفحة معلومات تطبيق «$target»",
            descriptionAr = "فتح صفحة التطبيق في إعدادات النظام — انقر «التخزين» ثم «مسح ذاكرة التخزين المؤقت» لمسح الكاش (لا واجهة عامة لمسح كاش تطبيق آخر).",
            actionType = StepActionType.OPEN_APP_INFO,
            targetAppName = target,
            targetQueryOrText = target,
            expectedScreenHint = "صفحة معلومات «$target» في الإعدادات"
        )
        return AgentPlan(
            originalCommand = command,
            understandingSummaryAr = "فتح صفحة معلومات تطبيق «$target» لمسح الكاش.",
            spokenReplyAr = "جهّزت خطة محلية من خطوة واحدة لفتح صفحة معلومات «$target» دون الحاجة إلى الشبكة — راجعها ثم نفّذها.",
            steps = listOf(step)
        )
    }

    private fun buildSettingsPanelPlan(command: String, norm: String): AgentPlan? {
        // «افتح إعدادات البلوتوث» اليوم يفتح الإعدادات العامة (مسار فتح التطبيق
        // لا يعرف اللوحة)؛ الخطة المحلية تفتح اللوحة الصحيحة. «افتح الإعدادات»
        // وحدها بلا لوحة محددة لا يبنيها المخطط — يفتحها المسار المباشر فوراً.
        // الواي فاي مستثناة عمداً: كاشفها المحلي يفتح لوحتها مباشرة دون خطة.
        val panel = when {
            norm.contains("بلوتوث") || norm.contains("bluetooth") ->
                "بلوتوث" to "فتح إعدادات البلوتوث"
            norm.contains("اعدادات الشاشة") || norm.contains("اعدادات العرض") ||
                norm.contains("اعدادات السطوع") ->
                "شاشة" to "فتح إعدادات الشاشة"
            else -> null
        } ?: return null
        val step = AgentPlanStep(
            stepNumber = 1,
            titleAr = panel.second,
            descriptionAr = "فتح لوحة الإعدادات المطلوبة — أكمل التعديل والتأكيد بنفسك.",
            actionType = StepActionType.CHANGE_SETTING,
            targetQueryOrText = panel.first,
            expectedScreenHint = "صفحة ${panel.second}"
        )
        return AgentPlan(
            originalCommand = command,
            understandingSummaryAr = "${panel.second} مباشرة.",
            spokenReplyAr = "جهّزت خطة محلية من خطوة واحدة لـ${panel.second} دون الحاجة إلى الشبكة — راجعها ثم نفّذها.",
            steps = listOf(step)
        )
    }
}
