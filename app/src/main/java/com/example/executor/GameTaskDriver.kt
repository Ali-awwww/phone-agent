package com.example.executor

import android.content.Context
import com.example.game.GameAccessGate
import com.example.organizer.AppOrganizer
import com.example.service.PhoneAgentAccessibilityService
import kotlinx.coroutines.delay

/**
 * سائق مهمة اللعبة — الشريحة الصادقة (v1.0.23، بحث §4).
 *
 * يفتح اللعبة، يقرأ شاشتها ويبلّغ ما يراه، ثم ينقر زراً مسمّى واحداً
 * ظاهراً مع تحقق بإعادة قراءة الشاشة — بحد 10 خطوات.
 *
 * يعيد استخدام ما هو مثبَت أصلاً ولا يعيد اختراعه:
 * - الإطلاق عبر AppOrganizer.createLaunchIntent (نفس ما يستخدمه التلخيص
 *   وحلقة الاختبار) وبوابة الألعاب GameAccessGate قبل الفتح.
 * - قراءة الشاشة captureDetailedScreenForGame() + كاشف الشجرة الفارغة
 *   isNearEmptyTree() من خدمة إمكانية الوصول.
 * - النقر بالنص findAndClickByText() مع التطبيع العربي.
 * - مراقبة المقدمة getActivePackageName() كل 500ms (نمط حلقة الاختبار).
 *
 * ما لا يفعله أبداً:
 * - لا نقر أعمى على إحداثيات (لا Vision ولا لقطات تُرفع — مؤجلة بقرار علي،
 *   بحث §4.3)؛ إن كانت الشجرة شبه فارغة يتوقف ويقول ذلك بصراحة.
 * - لا يكمل «مهمة Y» كاملة في لعبة Canvas — الشريحة زر مسمّى واحد فقط.
 */
class GameTaskDriver(
    private val context: Context
) {
    /** نتيجة مهمة اللعبة — تقرير واحد واضح يعرض على علي. */
    data class GameTaskResult(
        /** هل نُقر الزر وتغيّرت الشاشة بعده كما هو متوقع؟ */
        val success: Boolean,
        /** الأزرار الظاهرة التي رآها الوكيل على شاشة اللعبة (حتى 8). */
        val visibleButtons: List<String>,
        /** نصوص الشاشة بعد النقرة (حتى 10) — دليل التحقق. */
        val screenAfterAr: List<String>,
        /** قاعدة التوقف إن توقف (null عند النجاح). */
        val stopRule: StopRule? = null,
        /** تقرير عربي واحد جاهز للعرض في المحادثة. */
        val reportAr: String
    )

    /**
     * ينفّذ مهمة زر مسمّى واحد في لعبة.
     *
     * @param packageName حزمة اللعبة (من مطابقة الاسم ضد المثبتات في
     *   ViewModel — لا يخمّن السائق الحزمة من الاسم أبداً).
     * @param gameLabel اسم اللعبة للعرض.
     * @param buttonLabel الزر المطلوب («ابدأ»، «العب»، «اجمع»...).
     * @param onProgress تقدّم عربي قصير (فتح اللعبة / قراءة الشاشة / النقر).
     */
    suspend fun runGameTask(
        service: PhoneAgentAccessibilityService,
        packageName: String,
        gameLabel: String,
        buttonLabel: String,
        onProgress: ((String) -> Unit)? = null,
        // v1.0.31 (A4): يُستدعى بتسمية الزر قبل النقر مباشرة —
        // ليشير السهم إلى الهدف أولاً (نمط onBeforeInstallTap).
        onBeforeTap: (suspend (String) -> Unit)? = null
    ): GameTaskResult {
        val machine = GenericTaskStateMachine().apply { startWithoutSeparateConsent() }

        // FIX ROUND 1 (D8 — سلامة حرجة): زر شراء/دفع/اشتراك لا يُنقر أبداً.
        // يُفحص قبل فتح اللعبة أصلاً — لا إطلاق ولا قراءة ولا نقر. القائمة
        // في isBlockedGameButtonLabel (النواة)؛ حارس الخدمة وحده لا يكفي
        // (قائمته الحساسة لا تحوي «شراء»/«اشترِ»/«ادفع» — انظر النواة).
        if (isBlockedGameButtonLabel(buttonLabel)) {
            val stopped = machine.onStopRule(StopRule.PAYWALL)
            return fail(
                machine, emptyList(), emptyList(), stopped.stopRule,
                "زر «$buttonLabel» زر شراء أو دفع — الوكيل لا يشتري أبداً، فتوقفت قبل أي نقر ولم أفتح اللعبة."
            )
        }

        // 1. بوابة الألعاب قبل الفتح (نفس حلقة الاختبار).
        val gate = GameAccessGate.checkBeforeOpeningApp(
            context = context,
            packageName = packageName,
            label = gameLabel
        )
        if (!gate.allowed) {
            return fail(
                machine, emptyList(), emptyList(), null,
                "تعذّر فتح لعبة «$gameLabel»: ${gate.explanationAr}"
            )
        }
        val launchIntent = AppOrganizer.createLaunchIntent(context, packageName)
        if (launchIntent == null) {
            return fail(
                machine, emptyList(), emptyList(), null,
                "لعبة «$gameLabel» مثبّتة لكن لا تملك واجهة تشغيل مباشرة."
            )
        }

        // 2. الإطلاق + انتظار ظهورها في المقدمة (مهلة 10 ثوانٍ).
        onProgress?.invoke("جارٍ فتح لعبة «$gameLabel»…")
        runCatching { context.startActivity(launchIntent) }.onFailure {
            return fail(
                machine, emptyList(), emptyList(), null,
                "تعذّر فتح لعبة «$gameLabel» من النظام حالياً."
            )
        }
        val launched = waitForForeground(service, packageName, GenericTaskConfig.GAME_LAUNCH_TIMEOUT_MS)
        if (!launched) {
            val stopped = machine.onStopRule(StopRule.STEP_TIMEOUT)
            return fail(
                machine, emptyList(), emptyList(), stopped.stopRule,
                "فتحت لعبة «$gameLabel» لكنها لم تظهر في المقدمة خلال 10 ثوانٍ — توقفت بدل الاستمرار أعمى."
            )
        }

        // 3. قراءة الشاشة: ماذا يرى الوكيل؟ (التقرير الصادق أولاً).
        onProgress?.invoke("فتحت اللعبة — أقرأ شاشتها…")
        delay(1200L)
        val observation = runCatching { service.captureDetailedScreenForGame() }.getOrNull()
        if (observation == null) {
            val stopped = machine.onStopRule(StopRule.STEP_TIMEOUT)
            return fail(
                machine, emptyList(), emptyList(), stopped.stopRule,
                "تعذّرت قراءة شاشة لعبة «$gameLabel» — توقفت."
            )
        }
        if (observation.snapshot.hasSensitiveSecurityField) {
            val stopped = machine.onStopRule(StopRule.SENSITIVE_SCREEN)
            return fail(
                machine,
                observation.snapshot.clickableLabels.take(8),
                emptyList(),
                stopped.stopRule,
                "ظهرت شاشة حساسة في لعبة «$gameLabel» فتوقفت فوراً."
            )
        }
        // كاشف اللعبة الرسومية: شجرة شبه فارغة = لا أزرار مقروءة إطلاقاً.
        if (observation.isNearEmptyTree()) {
            val stopped = machine.onStopRule(StopRule.EMPTY_TREE)
            return fail(
                machine, emptyList(), emptyList(), stopped.stopRule,
                "فتحت لعبة «$gameLabel» وقرأت شاشتها: ${StopRule.EMPTY_TREE.messageAr}"
            )
        }
        val visibleButtons = observation.snapshot.clickableLabels.take(8)
        val stopFromScreen = detectStopConditionFromTexts(observation.snapshot.visibleTexts)
        if (stopFromScreen != null) {
            val stopped = machine.onStopRule(stopFromScreen)
            return fail(
                machine, visibleButtons, emptyList(), stopped.stopRule,
                "في لعبة «$gameLabel» ظهر ما يوقف المهمة: ${stopFromScreen.messageAr}"
            )
        }
        machine.onStepCompleted()

        // 4. الزر المطلوب: هل هو ظاهر أصلاً؟ بلا ظهور لا نقر.
        // (F5 — v1.0.24: مطابقة دقيقة بعد التطبيع عبر screenContainsExactLabel،
        // نفس تحصين اكتمال التثبيت D9/D10 — المطابقة الجزئية كانت تطابق
        // «ابدأ» داخل «ابدأ اللعب» مثلاً، فينقر زراً غير المطلوب.)
        val buttonVisible = screenContainsExactLabel(visibleButtons, listOf(buttonLabel)) ||
            screenContainsExactLabel(observation.snapshot.visibleTexts, listOf(buttonLabel))
        if (!buttonVisible) {
            return fail(
                machine, visibleButtons, observation.snapshot.visibleTexts.take(10), null,
                "فتحت لعبة «$gameLabel» وقرأت شاشتها — أرى هذه الأزرار: " +
                    (visibleButtons.ifEmpty { listOf("لا أزرار ظاهرة") }.joinToString("، ")) +
                    ". لكن زر «$buttonLabel» ليس ظاهراً، فلم أنقر شيئاً — قل لي زراً ظاهراً أو انتظر ظهوره."
            )
        }

        // 5. النقر بالنص + التحقق بإعادة قراءة الشاشة.
        onProgress?.invoke("أنقر زر «$buttonLabel» في لعبة «$gameLabel»…")
        onBeforeTap?.invoke(buttonLabel)
        val beforeTexts = observation.snapshot.visibleTexts.toSet()
        val clicked = runCatching { service.findAndClickByText(buttonLabel) }.getOrDefault(false)
        if (!clicked) {
            return fail(
                machine, visibleButtons, observation.snapshot.visibleTexts.take(10), null,
                "زر «$buttonLabel» ظاهر في لعبة «$gameLabel» لكن النقر عليه فشل — توقفت بدل المحاولة أعمى."
            )
        }
        machine.onStepCompleted()
        delay(1200L)
        val after = runCatching { service.captureDetailedScreenForGame() }.getOrNull()
        val afterTexts = after?.snapshot?.visibleTexts.orEmpty()
        val afterButtons = after?.snapshot?.clickableLabels.orEmpty().take(8)
        if (after != null && after.snapshot.hasSensitiveSecurityField) {
            val stopped = machine.onStopRule(StopRule.SENSITIVE_SCREEN)
            return fail(
                machine, afterButtons, afterTexts.take(10), stopped.stopRule,
                "نقرت زر «$buttonLabel» في لعبة «$gameLabel» لكن الشاشة التالية حساسة (كلمة مرور / دفع) فتوقفت فوراً."
            )
        }
        val screenChanged = afterTexts.toSet() != beforeTexts
        machine.onDone()
        val report = if (screenChanged) {
            "نقرت زر «$buttonLabel» في لعبة «$gameLabel» وتغيّرت الشاشة بعده — الآن أرى: " +
                (afterTexts.take(10).ifEmpty { listOf("شاشة بلا نصوص ظاهرة") }.joinToString(" | ")) +
                ". ماذا تريد بعد ذلك؟"
        } else {
            "نقرت زر «$buttonLabel» في لعبة «$gameLabel» لكن الشاشة لم تتغير بعده كما هو متوقع — " +
                "قد يكون الزر لا يفعل شيئاً بعد، أو أن التغيير بصري لا أقرأه. أرى الآن: " +
                (afterTexts.take(10).ifEmpty { listOf("شاشة بلا نصوص ظاهرة") }.joinToString(" | "))
        }
        return GameTaskResult(
            success = screenChanged,
            visibleButtons = afterButtons,
            screenAfterAr = afterTexts.take(10),
            reportAr = report
        )
    }

    private fun fail(
        machine: GenericTaskStateMachine,
        buttons: List<String>,
        after: List<String>,
        rule: StopRule?,
        reportAr: String
    ): GameTaskResult {
        return GameTaskResult(
            success = false,
            visibleButtons = buttons,
            screenAfterAr = after,
            stopRule = rule,
            reportAr = reportAr
        )
    }

    private suspend fun waitForForeground(
        service: PhoneAgentAccessibilityService,
        packageName: String,
        timeoutMs: Long
    ): Boolean {
        val observed = waitForForegroundPackage(
            foregroundProvider = { runCatching { service.getActivePackageName() }.getOrDefault("") },
            packageName = packageName,
            timeoutMs = timeoutMs
        )
        return observed == packageName
    }
}

/**
 * v1.0.33: انتظار ظهور حزمة في المقدمة — دالة مشتركة يعيد استخدامها
 * GameTaskDriver ومسار اللعب الجديد (SPEC-1.0.33 §7.4؛ النسخ الحرفي
 * مرفوض). تحلّق على مزوّد المقدمة كل 500ms حتى تطابق الحزمة أو تنتهي
 * المهلة، وتعيد الحزمة المرصودة عند انتهاء الانتظار: حزمة اللعبة عند
 * النجاح، أو آخر حزمة مرصودة (مثلاً حزمة المتجر «com.android.vending»
 * حين يفتح المتجر بدل اللعبة) عند الفشل — ليميز المتصل «المتجر ظهر
 * بدل اللعبة» عن «لا شيء ظهر».
 */
suspend fun waitForForegroundPackage(
    foregroundProvider: () -> String,
    packageName: String,
    timeoutMs: Long
): String {
    val deadline = System.currentTimeMillis() + timeoutMs
    var observed = ""
    while (System.currentTimeMillis() < deadline) {
        observed = runCatching { foregroundProvider() }.getOrDefault("")
        if (observed == packageName) return observed
        delay(500L)
    }
    return observed
}
