package com.example.reports

import com.example.executor.detectStopConditionFromTexts
import com.example.executor.normalizeForTaskMatch
import com.example.game.GameAccessGate
import com.example.service.GameScreenObservation
import com.example.service.PhoneAgentAccessibilityService
import kotlinx.coroutines.delay

/**
 * زاحف تقرير التطبيق — البند 159، v1.0.29 (Q4b).
 *
 * يمشي شاشات التطبيق حياً عبر شجرة إمكانية الوصول (DFS) ويبني
 * `AppReport`: بصمة بنية لكل شاشة + عناصرها القابلة للنقر +
 * الانتقالات بين الشاشات. **لا لقطات شاشة ولا إحداثيات مطلقة
 * تُسجَّل أبداً** — هوية العقدة نصها/وصفها/موردها/صنفها وموضعها
 * النسبي، والنقر عبر `findAndClickByText` القائم (لا `dispatchGesture`
 * إلا احتياطياً أخيراً — والزاحف لا يستخدمه أصلاً).
 *
 * قواعد السلامة (بحث §1):
 * - لا نقر على زر شراء/اشتراك/دفع/حجز/شحن أبداً (قائمة محظورة أدناه
 *   — مرآة PURCHASE_KEYWORDS في الخدمة).
 * - التوقف عند قواعد التوقف القائمة (دفع/دخول/تحقق/إذن/حساسة/شاشة
 *   فارغة): تُسجَّل الشاشة طرفية ولا يُنقر فيها أبداً.
 * - لا نص حساس يُسجَّل: الشاشة الحساسة طرفية، وعناصرها لا تُحفظ،
 *   وعنوانها يُفرَّغ وغرضها بلا تسميات (جولة الإصلاح v1.0.29).
 * - السقفان 20 شاشة / 5 دقائق + سقف تكرارات صلب — الزحف جزئي
 *   بصراحة إن بلغهما (`partial = true`).
 * - الزاحف يفترض أن التطبيق في المقدمة أصلاً (المتصل فتحه)؛ فإن غادر
 *   التطبيق أثناء الزحف توقف فوراً.
 *
 * هذا الملف أندرويد (يحتاج الخدمة) — لا يُترجم محلياً بـ kotlinc؛
 * دليله في Release workflow. المنطق الخالص (البصمة + JSON + نص
 * الموجّه) في AppReport.kt ويُختبر في الـ harness.
 */
class AppReportCrawler {

    /**
     * تسميات لا يُنقر عليها في الزحف أبداً — مرآة PURCHASE_KEYWORDS
     * في الخدمة + «اشتراك» (البند 154). المطابقة بعد التطبيع.
     */
    private val forbiddenSubstrings = listOf(
        "شراء", "اشتر", "ادفع", "اشترك", "اشتراك", "احجز", "اشحن",
        "buy", "pay", "purchase", "subscribe"
    )

    private fun isForbiddenLabel(label: String): Boolean {
        val n = normalizeForTaskMatch(label)
        return n.isNotBlank() && forbiddenSubstrings.any { n.contains(it) }
    }

    suspend fun crawl(
        packageName: String,
        versionCode: Long,
        versionName: String,
        service: PhoneAgentAccessibilityService,
        onProgress: ((String) -> Unit)? = null
    ): AppReport {
        val screens = linkedMapOf<String, ReportScreen>()
        val edges = mutableListOf<ReportEdge>()
        val tried = mutableSetOf<Pair<String, String>>()
        val startedAtMs = System.currentTimeMillis()
        var iterations = 0
        var partial = false
        // v1.0.31 (P0-6): هل الهدف لعبة؟ يُضبط في التقرير ويوقف الزحف
        // مبكراً على أول شاشة EMPTY_TREE (شاشات اللعبة الرسومية لن
        // تنبت عقداً أبداً — لا تحرق 20 شاشة × 850ms استقراراً عليها).
        val isGame = runCatching {
            GameAccessGate.isGameApp(service.applicationContext, packageName)
        }.getOrDefault(false)

        onProgress?.invoke("أستكشف «$packageName» لبناء تقريره…")
        while (iterations < MAX_CRAWL_ITERATIONS) {
            iterations++
            if (screens.size >= AppReportLimits.MAX_SCREENS) {
                partial = true
                break
            }
            if (System.currentTimeMillis() - startedAtMs >= AppReportLimits.MAX_CRAWL_MS) {
                partial = true
                break
            }
            val obs: GameScreenObservation = service.captureDetailedScreenForGame() ?: break
            if (obs.snapshot.packageName != packageName) break
            val hash = structureHash(obs.elements)
            val stopRule = detectStopConditionFromTexts(obs.snapshot.visibleTexts)
            val terminalRule: String? = when {
                stopRule != null -> stopRule.name
                obs.snapshot.hasSensitiveSecurityField -> "SENSITIVE_SCREEN"
                obs.isNearEmptyTree() -> "EMPTY_TREE"
                else -> null
            }
            if (hash !in screens) {
                // جولة الإصلاح v1.0.29 (REVIEW §A بند 4): الشاشة
                // الطرفية/الحساسة كانت تسرّب نصاً حساساً رغم ادعاء
                // «لا نص حساس يُسجَّل» — العنوان (أول نص مرئي، قد
                // يكون اسم حساب أو مبلغاً) وتسميات أزرارها كانت
                // تُحفظ في `title` و`purposeAr` وتُرسل إلى Gemini
                // حتى مع حجب `elements`. فعند شاشة طرفية: لا
                // تسميات قابلة للنقر في الغرض أبداً، وعنوان شاشة
                // SENSITIVE_SCREEN يُفرَّغ كاملاً.
                val title = if (terminalRule == "SENSITIVE_SCREEN") {
                    ""
                } else {
                    obs.snapshot.visibleTexts.firstOrNull { it.isNotBlank() }.orEmpty()
                }
                val clickables = obs.elements.filter { it.isClickable && it.label.isNotBlank() }
                val reportElements = if (terminalRule != null) {
                    // شاشة طرفية/حساسة: لا تُحفظ عناصرها (لا نص حساس).
                    emptyList()
                } else {
                    obs.elements.take(AppReportLimits.MAX_ELEMENTS_PER_SCREEN).map { el ->
                        ReportElement(
                            label = el.label,
                            resourceId = el.resourceId,
                            className = el.className,
                            clickable = el.isClickable,
                            editable = obs.snapshot.editableHints.any { it == el.label },
                            relX = el.centerXRatio,
                            relY = el.centerYRatio
                        )
                    }
                }
                screens[hash] = ReportScreen(
                    structureHash = hash,
                    title = title,
                    purposeAr = localPurposeAr(
                        title,
                        if (terminalRule != null) emptyList() else clickables.map { it.label }
                    ),
                    elements = reportElements,
                    terminalRule = terminalRule
                )
            }
            if (terminalRule != null) {
                // v1.0.31 (P0-6): أول شاشة في لعبة فارغة رسومياً — توقف
                // مبكراً وسجّل التقرير جزئياً مع ملاحظة اللعبة، بدل حرق
                // سقف الشاشات/الوقت على شجيرات لن تنبت عقداً.
                if (isGame && terminalRule == "EMPTY_TREE" && screens.size == 1) {
                    partial = true
                    break
                }
                // شاشة طرفية: لا نقر فيها — رجوع ومحاولة مسار آخر.
                if (!service.navigateBack()) break
                delay(AppReportLimits.SETTLE_MS)
                continue
            }
            val next = obs.elements.firstOrNull { el ->
                el.isClickable && el.label.isNotBlank() && el.label != "عنصر تفاعلي" &&
                    !isForbiddenLabel(el.label) &&
                    (hash to el.label) !in tried
            }
            if (next == null) {
                // طريق مسدود: رجوع؛ فإن تعذّر الرجوع انتهى الزحف.
                if (!service.navigateBack()) break
                delay(AppReportLimits.SETTLE_MS)
                continue
            }
            tried += (hash to next.label)
            val clicked = runCatching { service.findAndClickByText(next.label) }.getOrDefault(false)
            if (!clicked) continue
            delay(AppReportLimits.SETTLE_MS)
            val after: GameScreenObservation? = service.captureDetailedScreenForGame()
            if (after == null || after.snapshot.packageName != packageName) {
                // غادرنا التطبيق (أو ضاعت اللقطة) — رجوع ومحاولة أخرى.
                service.navigateBack()
                delay(AppReportLimits.SETTLE_MS)
                continue
            }
            val toHash = structureHash(after.elements)
            if (toHash != hash) {
                edges += ReportEdge(fromHash = hash, byLabel = next.label, toHash = toHash)
            } else {
                // النقر لم يغيّر الشاشة — رجوع حتى لا ندور في حلقة.
                service.navigateBack()
                delay(AppReportLimits.SETTLE_MS)
            }
        }
        return AppReport(
            packageName = packageName,
            versionCode = versionCode,
            versionName = versionName,
            screens = screens.values.toList(),
            edges = edges,
            builtAtMs = System.currentTimeMillis(),
            partial = partial,
            isGame = isGame
        )
    }

    companion object {
        /** سقف تكرارات صلب — يضمن انتهاء الزحف حتى مع رجوع متكرر. */
        const val MAX_CRAWL_ITERATIONS: Int = 60
    }
}
