package com.example.reports

import com.example.service.GameElementBound
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * تقرير كل تطبيق — البند 159، v1.0.29 (Q4b).
 *
 * قبل أن يدخل Gemini أي تطبيق يجب أن يكون لديه تقرير كامل عنه
 * (شاشاته وأزراره وتدفقاته)؛ والتقرير يُبنى ويُحدَّث تلقائياً.
 * هذا الملف كود خالص (بلا أندرويد) — يُختبر على JVM مباشرة.
 *
 * التصميم (بحث v1.0.29 §1):
 * - هوية الشاشة = بصمة بنية (structure hash) على نمط DroidBot
 *   `structure_str`: تجزئة مرتّبة من (صنف العقدة + معرّف موردها +
 *   قابليتها للنقر + موضعها النسبي المُخشن) — التسمية ليست جزءاً
 *   منها (المحتوى يتغير، البنية تثبت).
 * - لا لقطات شاشة تُخزَّن أبداً — نصوص وعناصر فقط.
 * - التقرير كله عمود JSON واحد في Room (`app_reports`) بمفتاح
 *   (packageName, versionCode) — فإن تغيّر إصدار التطبيق صار التقرير
 *   قديماً (يُحتفظ به احتياطاً) ويُبنى تقرير جديد كسولاً عند أول دخول.
 * - لا تلخيص Gemini لكل شاشة على 2G: الغرض سطر محلي (عنوان + أبرز
 *   الأزرار)، ويُلخَّص مرة واحدة عند الحاجة فقط.
 */

data class ReportElement(
    val label: String,
    val resourceId: String = "",
    val className: String = "",
    val clickable: Boolean = false,
    val editable: Boolean = false,
    /** موضع نسبي 0..1 (مركز العنصر) — لا إحداثيات مطلقة أبداً. */
    val relX: Float = 0f,
    val relY: Float = 0f
)

data class ReportScreen(
    val structureHash: String,
    val title: String = "",
    /** سطر غرض محلي (عنوان + أبرز الأزرار) — لا تلخيص نموذج. */
    val purposeAr: String = "",
    val elements: List<ReportElement> = emptyList(),
    /** قاعدة توقف إن كانت الشاشة طرفية/ممنوعة (PAYWALL/LOGIN/…)، وإلا null. */
    val terminalRule: String? = null
)

data class ReportEdge(
    val fromHash: String,
    val byLabel: String,
    val toHash: String
)

data class AppReport(
    val packageName: String,
    val versionCode: Long,
    val versionName: String = "",
    val screens: List<ReportScreen> = emptyList(),
    val edges: List<ReportEdge> = emptyList(),
    val builtAtMs: Long = System.currentTimeMillis(),
    /** قديم (تغيّر الإصدار أو رُصد تناقض بنيوي أثناء مهمة) — يُعاد بناؤه. */
    val isStale: Boolean = false,
    /** بُني جزئياً (بلغ سقف الشاشات/الوقت أثناء الزحف) — يُقال بصراحة. */
    val partial: Boolean = false,
    /** v1.0.31 (P0-6): لعبة — شاشاتها رسومية بلا عناصر نصية. افتراضي
     * فتبقى كل الإنشاءات القائمة صالحة؛ يُضبط وقت الزحف. */
    val isGame: Boolean = false
) {
    fun toJson(): String = AppReportJson.encode(this)

    companion object {
        fun fromJson(json: String): AppReport? = AppReportJson.decode(json)
    }
}

/** سقفا الزحف (بحث §1): 20 شاشة / 5 دقائق — بلا زحف دائم في الخلفية. */
object AppReportLimits {
    const val MAX_SCREENS: Int = 20
    const val MAX_CRAWL_MS: Long = 5 * 60 * 1000L
    /** مهلة استقرار الشاشة بعد كل نقرة أثناء الزحف (كمنفّذ الخطوات). */
    const val SETTLE_MS: Long = 850L
    const val MAX_ELEMENTS_PER_SCREEN: Int = 80
}

/**
 * بصمة بنية لشاشة — هوية الشاشة في التقرير وفي إعادة التعليم (§10).
 * عناصر مرتبة حتمياً (شبكة 10×10 ثم الصنف ثم المورد)، والتسمية خارج
 * الهوية. بصمتان متطابقتان = الشاشة نفسها بنيوياً ولو تغيّر نصها.
 */
fun structureHash(elements: List<GameElementBound>): String {
    val sorted = elements
        .take(AppReportLimits.MAX_ELEMENTS_PER_SCREEN)
        .sortedWith(
            compareBy(
                { (it.centerYRatio * 10).toInt() },
                { (it.centerXRatio * 10).toInt() },
                { it.className },
                { it.resourceId }
            )
        )
    val digest = MessageDigest.getInstance("SHA-256")
    for (el in sorted) {
        val line = "${el.className}|${el.resourceId}|${el.isClickable}|" +
            "${(el.centerXRatio * 10).toInt()},${(el.centerYRatio * 10).toInt()}\n"
        digest.update(line.toByteArray(Charsets.UTF_8))
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

/** سطر الغرض المحلي لشاشة: عنوانها + أبرز أزرارها القابلة للنقر. */
fun localPurposeAr(title: String, clickableLabels: List<String>): String {
    val cleanTitle = title.trim().ifBlank { "شاشة بلا عنوان" }
    val tops = clickableLabels.filter { it.isNotBlank() }.take(3)
    return if (tops.isEmpty()) cleanTitle else "$cleanTitle — أزرار: ${tops.joinToString("، ")}"
}

/** نص التقرير المدمج في موجّه Gemini — مضغوط (شاشات + أزرار + انتقالات). */
fun AppReport.toPromptText(appLabel: String): String {
    if (screens.isEmpty()) return ""
    return buildString {
        appendLine("تقرير التطبيق «$appLabel» ($packageName، إصدار $versionName) — بُني ${if (partial) "جزئياً " else ""}تلقائياً من شاشاته:")
        if (isGame) appendLine("هذه لعبة — شاشاتها رسومية بلا عناصر نصية، اعتمد على لقطة الشاشة.")
        for (screen in screens) {
            val terminal = screen.terminalRule?.let { " [شاشة طرفية: $it — لا تنقر فيها]" } ?: ""
            appendLine("- شاشة «${screen.purposeAr}»$terminal")
            val clickables = screen.elements.filter { it.clickable && it.label.isNotBlank() }.take(12)
            if (clickables.isNotEmpty()) {
                appendLine("  أزرار: ${clickables.joinToString("، ") { it.label }}")
            }
        }
        if (edges.isNotEmpty()) {
            appendLine("انتقالات معروفة:")
            for (edge in edges.take(20)) {
                val from = screens.firstOrNull { it.structureHash == edge.fromHash }?.purposeAr ?: "شاشة"
                val to = screens.firstOrNull { it.structureHash == edge.toHash }?.purposeAr ?: "شاشة"
                appendLine("- من «$from» بالنقر على «${edge.byLabel}» ← «$to»")
            }
        }
        if (isStale) appendLine("تنبيه: هذا التقرير قديم (تغيّر التطبيق أو رُصد تناقض) — اعتبره دليلاً لا يقيناً.")
    }.trim()
}

internal object AppReportJson {
    fun encode(report: AppReport): String {
        val root = JSONObject()
        root.put("packageName", report.packageName)
        root.put("versionCode", report.versionCode)
        root.put("versionName", report.versionName)
        root.put("builtAtMs", report.builtAtMs)
        root.put("isStale", report.isStale)
        root.put("partial", report.partial)
        root.put("isGame", report.isGame)
        val screensArr = JSONArray()
        for (s in report.screens) {
            val so = JSONObject()
            so.put("structureHash", s.structureHash)
            so.put("title", s.title)
            so.put("purposeAr", s.purposeAr)
            if (s.terminalRule != null) so.put("terminalRule", s.terminalRule)
            val els = JSONArray()
            for (e in s.elements) {
                val eo = JSONObject()
                eo.put("label", e.label)
                eo.put("resourceId", e.resourceId)
                eo.put("className", e.className)
                eo.put("clickable", e.clickable)
                eo.put("editable", e.editable)
                eo.put("relX", e.relX.toDouble())
                eo.put("relY", e.relY.toDouble())
                els.put(eo)
            }
            so.put("elements", els)
            screensArr.put(so)
        }
        root.put("screens", screensArr)
        val edgesArr = JSONArray()
        for (e in report.edges) {
            val eo = JSONObject()
            eo.put("from", e.fromHash)
            eo.put("byLabel", e.byLabel)
            eo.put("to", e.toHash)
            edgesArr.put(eo)
        }
        root.put("edges", edgesArr)
        return root.toString()
    }

    fun decode(json: String): AppReport? {
        return try {
            val root = JSONObject(json)
            val screens = mutableListOf<ReportScreen>()
            val screensArr = root.optJSONArray("screens") ?: JSONArray()
            for (i in 0 until screensArr.length()) {
                val so = screensArr.optJSONObject(i) ?: continue
                val elements = mutableListOf<ReportElement>()
                val els = so.optJSONArray("elements") ?: JSONArray()
                for (j in 0 until els.length()) {
                    val eo = els.optJSONObject(j) ?: continue
                    elements.add(
                        ReportElement(
                            label = eo.optString("label"),
                            resourceId = eo.optString("resourceId"),
                            className = eo.optString("className"),
                            clickable = eo.optBoolean("clickable"),
                            editable = eo.optBoolean("editable"),
                            relX = eo.optDouble("relX").toFloat(),
                            relY = eo.optDouble("relY").toFloat()
                        )
                    )
                }
                screens.add(
                    ReportScreen(
                        structureHash = so.optString("structureHash"),
                        title = so.optString("title"),
                        purposeAr = so.optString("purposeAr"),
                        elements = elements,
                        terminalRule = if (so.has("terminalRule")) so.optString("terminalRule") else null
                    )
                )
            }
            val edges = mutableListOf<ReportEdge>()
            val edgesArr = root.optJSONArray("edges") ?: JSONArray()
            for (i in 0 until edgesArr.length()) {
                val eo = edgesArr.optJSONObject(i) ?: continue
                edges.add(
                    ReportEdge(
                        fromHash = eo.optString("from"),
                        byLabel = eo.optString("byLabel"),
                        toHash = eo.optString("to")
                    )
                )
            }
            AppReport(
                packageName = root.optString("packageName"),
                versionCode = root.optLong("versionCode"),
                versionName = root.optString("versionName"),
                screens = screens,
                edges = edges,
                builtAtMs = root.optLong("builtAtMs"),
                isStale = root.optBoolean("isStale"),
                partial = root.optBoolean("partial"),
                isGame = root.optBoolean("isGame")
            )
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Pre-entry report decision (v1.0.30 — automatic learning on entry, 159).
 *
 * v1.0.29 built the report lazily AFTER the first OPEN_APP succeeded,
 * so the FIRST plan for a new app ran without it. The remaining gap:
 * when Ali is ALREADY inside the target app, the report can be crawled
 * BEFORE planning — the tree is live and the service can see it.
 * This pure decision says when that pre-entry crawl is worth doing:
 * only when the foreground app IS the target and no fresh report is
 * stored (missing or stale). Otherwise the stored report (or the
 * post-entry crawl) is the path — no speculative crawling of apps Ali
 * is not in, no battery spent on apps he never opens.
 */
fun shouldCrawlBeforeEntry(
    foregroundPackage: String?,
    targetPackage: String,
    hasFreshReport: Boolean,
    hasStaleReport: Boolean
): Boolean {
    if (foregroundPackage.isNullOrBlank()) return false
    if (foregroundPackage != targetPackage) return false
    if (hasFreshReport) return false
    return true
}
