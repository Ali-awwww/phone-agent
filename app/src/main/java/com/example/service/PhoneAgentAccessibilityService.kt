package com.example.service

import androidx.core.graphics.get
import androidx.core.graphics.scale

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.example.model.ScreenSnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import java.text.Normalizer
import kotlin.coroutines.resume

data class GameElementBound(
    val label: String,
    val centerXRatio: Float,
    val centerYRatio: Float,
    val isClickable: Boolean,
    // v1.0.29 (159): هوية البنية لتقرير كل تطبيق — اسم الصنف ومعرّف
    // المورد. افتراضيان فتبقى كل الإنشاءات القائمة صالحة؛ يُملآن في
    // traverse أدناه. التسمية ليست جزءاً من الهوية (المحتوى يتغير،
    // البنية تثبت — نمط DroidBot structure_str).
    val className: String = "",
    val resourceId: String = "",
    // v1.0.29 (teach): وصف المحتوى — لتمييز الأزرار بلا نص (أيقونات)
    // عند إعادة حلّ خطوة متعلَّمة حياً. افتراضي فتبقى كل الإنشاءات
    // القائمة صالحة؛ يُملأ في traverse أدناه (مُنقّى مثل التسمية).
    val contentDescription: String = "",
    // Slice 1 (rich observation): role/state/bounds so the model can
    // tell a checked switch from a button, an editable field from a
    // label, and duplicate labels apart by position. All defaulted —
    // existing constructions keep compiling.
    val isEditable: Boolean = false,
    val isScrollable: Boolean = false,
    val isChecked: Boolean = false,
    val isSelected: Boolean = false,
    val isEnabled: Boolean = true,
    val leftRatio: Float = 0f,
    val topRatio: Float = 0f,
    val rightRatio: Float = 0f,
    val bottomRatio: Float = 0f
)

data class GameScreenObservation(
    val snapshot: ScreenSnapshot,
    val elements: List<GameElementBound>
) {
    fun isNearEmptyTree(): Boolean {
        val meaningfulElements = elements.count { it.label.isNotBlank() && it.label != "عنصر تفاعلي" }
        return snapshot.visibleTexts.isEmpty() &&
            snapshot.clickableLabels.isEmpty() &&
            meaningfulElements == 0
    }

    fun toPromptSummary(privacyMode: Boolean = false): String {
        return buildString {
            if (privacyMode) {
                appendLine(snapshot.toMinimalPrivacyPromptText())
                val clickableElements = elements.filter { it.isClickable && it.label.isNotBlank() && it.label != "عنصر تفاعلي" }.take(8)
                if (clickableElements.isNotEmpty()) {
                    appendLine("مواقع أزرار التحكم (نسبية):")
                    clickableElements.forEach { el ->
                        val x = String.format(java.util.Locale.US, "%.2f", el.centerXRatio)
                        val y = String.format(java.util.Locale.US, "%.2f", el.centerYRatio)
                        val scrubbed = com.example.security.SensitiveDataScrubber.scrub(el.label)
                        appendLine("- زر «$scrubbed» عند (x=$x, y=$y)")
                    }
                }
            } else {
                append(snapshot.toCompactPromptText())
                if (elements.isNotEmpty()) {
                    appendLine("مواقع العناصر المرصودة (نسبية 0.0 إلى 1.0):")
                    elements.take(25).forEach { el ->
                        val kind = if (el.isClickable) "زر" else "عنصر"
                        val x = String.format(java.util.Locale.US, "%.2f", el.centerXRatio)
                        val y = String.format(java.util.Locale.US, "%.2f", el.centerYRatio)
                        val scrubbed = com.example.security.SensitiveDataScrubber.scrub(el.label)
                        appendLine("- $kind «$scrubbed» عند (x=$x, y=$y)")
                    }
                }
            }
        }.trim()
    }

    /**
     * العناصر المرقّمة كما يراها الموديل (v1.0.30): نفس القائمة التي
     * يعرضها `toIndexedPromptText` — بلا عناصر بلا تسمية — حتى يحلّ
     * المنفّذ الرقم N إلى العنصر نفسه الذي رآه الموديل. أي حلّ لرقم
     * من قائمة أخرى (غير المفلترة) ينقر عنصراً خاطئاً.
     */
    fun indexedElements(maxElements: Int = 60): List<GameElementBound> =
        elements
            .filter { it.label.isNotBlank() && it.label != "عنصر تفاعلي" }
            // Slice 1: importance order — actionable elements first
            // (clickable/editable/scrollable), stable within each tier
            // so traversal order (reading order) is preserved. The
            // executor resolves indices against this same list.
            .sortedByDescending { it.isClickable || it.isEditable || it.isScrollable }
            .take(maxElements)

    /**
     * الشجرة مرقّمة للموديل (v1.0.30 — الاستدعاء بالأدوات): كل عنصر
     * برقمه وتسميته فقط، بلا إحداثيات أبداً. الموديل يختار بالرقم
     * (tap_element element_index=N) والمنفّذ يحلّ الرقم إلى مركز
     * العنصر من شجرة طازجة — الإحداثيات من الشجرة لا من تخمين
     * الموديل (research §2.1). العناصر بلا تسمية تُذكر برقمها ووصف
     * محتواها إن وجد، وإلا تُحذف من القائمة حتى لا يختار الموديل
     * رقماً أعمى.
     */
    fun toIndexedPromptText(maxElements: Int = 60): String {
        val numbered = indexedElements(maxElements)
        if (numbered.isEmpty()) return "لا عناصر مرقّمة على الشاشة."
        val labelCounts = numbered.groupingBy { it.label }.eachCount()
        val seenCounts = mutableMapOf<String, Int>()
        return buildString {
            appendLine("العناصر على الشاشة (اختر بالرقم فقط):")
            numbered.forEachIndexed { index, el ->
                val kind = when {
                    el.isEditable -> "حقل إدخال"
                    el.isScrollable -> "قابل للتمرير"
                    el.isClickable -> "زر"
                    else -> "عنصر"
                }
                val scrubbed = com.example.security.SensitiveDataScrubber.scrub(el.label)
                val desc = com.example.security.SensitiveDataScrubber.scrub(el.contentDescription)
                val states = buildList {
                    if (el.isChecked) add("مفعّل")
                    if (el.isSelected) add("محدد")
                    if (!el.isEnabled) add("معطّل")
                }
                // Slice 1: duplicate labels are disambiguated by
                // occurrence + screen position, so «حذف الثاني» is
                // distinguishable from the first.
                val dupNote = if ((labelCounts[el.label] ?: 0) > 1) {
                    val n = (seenCounts[el.label] ?: 0) + 1
                    seenCounts[el.label] = n
                    val vPos = when {
                        el.centerYRatio < 0.34f -> "أعلى الشاشة"
                        el.centerYRatio > 0.67f -> "أسفل الشاشة"
                        else -> "وسط الشاشة"
                    }
                    " — نسخة $n ($vPos)"
                } else ""
                val boundsNote = if (el.rightRatio > el.leftRatio) {
                    val l = (el.leftRatio * 100).toInt(); val tp = (el.topRatio * 100).toInt()
                    val r = (el.rightRatio * 100).toInt(); val b = (el.bottomRatio * 100).toInt()
                    " [حدود $l,$tp-$r,$b%]"
                } else ""
                appendLine(
                    "$index: $kind «$scrubbed»" +
                        (if (desc.isNotBlank() && desc != scrubbed) " — $desc" else "") +
                        (if (states.isNotEmpty()) " (${states.joinToString("، ")})" else "") +
                        dupNote + boundsNote
                )
            }
        }.trim()
    }
}

class PhoneAgentAccessibilityService : AccessibilityService() {
    private val screenshotExecutor =
        java.util.concurrent.Executors.newSingleThreadExecutor { r ->
            Thread(r, "agent-screenshot").apply { isDaemon = true }
        }


    private var lastWindowEventCaptureMs: Long = 0L
    private var lastClickEventCaptureMs: Long = 0L
    private var lastContentEventCaptureMs: Long = 0L
    private var lastCapturedPackageName: String = ""

    // v1.0.31 (P0-1): last foreground package seen in a window-state
    // event — the foreground-window selector prefers this window.
    private var lastForegroundPackage: String = ""

    // لعب-3: لمس علي = تسليم تحكم. نميّز نقرة علي الحقيقية
    // (TYPE_VIEW_CLICKED من حزمة اللعبة) عن إيماءات الوكيل نفسه
    // بنافذة زمنية بعد كل dispatchGesture. ألعاب Canvas قد لا
    // تبث حدث نقر أصلًا — عندها زر الحبّة هو المضمون (يُعلن بصراحة).
    @Volatile var playTouchTakeoverEnabled: Boolean = false
    @Volatile var onUserTouchDuringPlay: (() -> Unit)? = null
    @Volatile private var lastAgentGestureAtMs: Long = 0L

    // v1.0.29 (teach): مُسجِّل التعلّم بالتقليد — يُبنى عند اتصال
    // الخدمة (يحتاج حزمة التطبيق + التقاط الشاشة).
    private lateinit var demonstrationRecorder: com.example.teach.DemonstrationRecorder

    /** يبدأ تسجيل إجراء متعلَّم (false إن كان تسجيل جارياً). */
    fun startDemonstrationRecording(): Boolean {
        if (!::demonstrationRecorder.isInitialized) return false
        return demonstrationRecorder.start()
    }

    /** يوقف التسجيل ويعيد الخطوات المسجَّلة. */
    fun stopDemonstrationRecording(): List<com.example.teach.LearnedStep> {
        if (!::demonstrationRecorder.isInitialized) return emptyList()
        return demonstrationRecorder.stop()
    }

    fun isDemonstrationRecording(): Boolean {
        if (!::demonstrationRecorder.isInitialized) return false
        return demonstrationRecorder.isRecording
    }

    fun demonstrationRecordedStepCount(): Int {
        if (!::demonstrationRecorder.isInitialized) return 0
        return demonstrationRecorder.recordedStepCount()
    }

    /** سبب توقف مبكر للتسجيل (شاشة حساسة / سقف / مهلة) أو null. */
    fun demonstrationStoppedEarlyReason(): String? {
        if (!::demonstrationRecorder.isInitialized) return null
        return demonstrationRecorder.stoppedEarlyReasonAr
    }

    companion object {
        const val WINDOW_STATE_THROTTLE_MS = 450L
        const val VIEW_CLICKED_THROTTLE_MS = 500L
        const val CONTENT_CHANGED_THROTTLE_MS = 1_200L

        // v1.0.28 (120): the word-scan cap — traverse keeps scanning
        // for sensitive/purchase words up to this many nodes even
        // after the 80-element bounds list is full (see traverse).
        // 500 covers a dense real screen; the bounds list still
        // stops at 80.
        const val MAX_SCREEN_SCAN_NODES = 500

        // v1.0.29 (155): the WORD SCAN (sensitive/purchase flags) runs
        // to the end of the tree, bounded only by depth 25 and this
        // higher cap — a purchase word at node 550 of a 600-node tree
        // must be found. The 500 cap above now bounds only the
        // EXPENSIVE collections (visible texts / clickable labels /
        // editable hints / bounds); the word scan itself is cheap
        // (normalise + contains on short strings) and must never be
        // the thing that stops early.
        const val MAX_WORD_SCAN_NODES = 5000

        val SENSITIVE_KEYWORDS = listOf(
            "كلمة المرور", "كلمة السر", "الرقم السري", "البصمة", "بصمة",
            "الدفع", "بطاقة ائتمان", "رمز التحقق", "pin", "password",
            "passcode", "fingerprint", "biometric", "payment", "checkout", "cvv", "cvc",
            "iban", "credit card", "debit card", "رقم البطاقة", "كود التحقق", "رمز التأكيد",
            "رقم الهوية", "رقم الحساب", "حساب بنكي", "الرمز السري", "رمز الأمان", "otp",
            "التحقق البشري", "تأكيد عملية الدفع"
        )

        // v1.0.26 (F1 — purchase words are target-scoped, not screen-wide):
        // the five purchase words used to live in SENSITIVE_KEYWORDS, so
        // ANY node on the screen mentioning one blocked every tap and
        // every screen read (a free «اشترك في قناة» command on YouTube was
        // refused; a screen merely mentioning «سعر الشراء 50 ريال» blocked
        // a tap on «افتح الإعدادات»). They now live in their own list:
        // the screen-wide flag hasSensitiveSecurityField is set ONLY by
        // the sensitive list above (and password nodes), while a purchase
        // word blocks ONLY the action whose own target label contains one
        // (findAndClickByText / the element under a tap / swipe endpoints).
        // A real payment screen is still blocked screen-wide — it contains
        // «الدفع» / «بطاقة ائتمان» / «payment» / «checkout» from the
        // sensitive list above, not just a purchase word.
        // Keywords are normalised before contains (see the D12 guard
        // below), so the two spellings of the buy verb collapse to one
        // form at match time; both are kept here for readability.
        // v1.0.26 (91): the English purchase verbs — the list used to
        // hold only «payment»/«checkout» in English while the game-button
        // list (BLOCKED_GAME_BUTTON_LABELS) held them all, so a «Buy now»
        // or «Subscribe» button slipped past this last click gate. Added
        // as substrings like everything else here (the normaliser
        // lowercases first, so «Buy» matches «buy»): «pay» also matches
        // «PayPal» (a payment button — correct to block) and «buy»
        // matches «buyer» / «subscribe» matches «unsubscribe» —
        // accepted over-block, safe direction, rare targets.
        // «subscription» does NOT contain «subscribe» (subscri-p-tion
        // vs subscri-b-e) and is correctly NOT blocked; see the
        // boundary probes in BUILD-1.0.26.md §7.3 (v1.0.27, NB-1).
        // v1.0.29 (154): the tap layer now matches the gate — booking
        // («احجز»), top-up («اشحن») and subscription («اشتراك») verbs
        // block a tap exactly like a buy verb does. «اطلب» is NOT in
        // this substring list on purpose: bare «اطلب» is ambiguous
        // («اطلب المساعدة» is allowed by the gate), so it is handled
        // by containsFoodOrderWord below — «اطلب» + a food/store noun
        // only, mirroring the gate's food-order pattern.
        val PURCHASE_KEYWORDS = listOf(
            "شراء", "اشترِ", "اشتر", "ادفع", "اشترك", "اشتراك",
            "احجز", "اشحن",
            "buy", "pay", "purchase", "subscribe"
        )

        /** «اطلب» + a food/drink/store noun — the gate's food-order reading. */
        private val FOOD_ORDER_NOUNS = listOf(
            "بيتزا", "طعام", "اكل", "وجبه", "سندويش", "برجر", "شاورما",
            "قهوه", "عصير", "مشروب", "حلويات", "خبز", "دواء", "ادويه",
            "فطور", "غداء", "عشاء", "مطعم", "متجر", "صيدليه", "مخبز",
            "مقهي", "سوبرماركت", "بقاله"
        )

        internal fun containsFoodOrderWord(normalizedText: String): Boolean {
            if (!normalizedText.contains("اطلب")) return false
            val folded = normalizedText.replace('ة', 'ه')
            return FOOD_ORDER_NOUNS.any { folded.contains(it) }
        }

        /** Does this already-normalised text contain a sensitive keyword? */
        internal fun containsSensitiveWord(normalizedText: String): Boolean =
            SENSITIVE_KEYWORDS.any { normalizedText.contains(normalizeArabicForMatch(it)) }

        /** Does this already-normalised text contain a purchase word? */
        internal fun containsPurchaseWord(normalizedText: String): Boolean =
            PURCHASE_KEYWORDS.any { normalizedText.contains(normalizeArabicForMatch(it)) }

        /**
         * v1.0.26 (F1 — channel-subscribe exemption): subscribing to a
         * channel is free by definition, not a purchase. A label that
         * says «اشترك» together with a channel word («قناة» / «قناه» —
         * matched via the shared prefix «قنا») is exempt from the
         * purchase block. Bare «اشترك» without a channel word stays
         * blocked, as does any label with «شراء» / «ادفع».
         * v1.0.27 (118d/NB-8): English too, symmetric with the policy
         * gate's isFreeChannelSubscribe — «subscribe» + «channel» is
         * the same free subscription, so «Subscribe to the channel»
         * is no longer blocked at the guard while the gate exempts
         * it. («unsubscribe» contains «subscribe», so leaving a
         * channel is exempt too — correct, it is not a purchase.)
         */
        internal fun isChannelSubscribeLabel(normalizedLabel: String): Boolean =
            // v1.0.29 (151): keep in sync with AgentPolicy
            // .isFreeChannelSubscribe — a PAID channel («مدفوع» / «paid»)
            // is a purchase, never a free subscribe.
            !normalizedLabel.contains("مدفوع") &&
                !normalizedLabel.contains("paid") &&
                ((normalizedLabel.contains("اشترك") && normalizedLabel.contains("قنا")) ||
                    (normalizedLabel.contains("subscribe") && normalizedLabel.contains("channel")))

        /**
         * v1.0.26 (F1): should an action on this (already-normalised)
         * target label be blocked as a purchase? True when the target's
         * own label contains a purchase word, unless it is the free
         * channel-subscribe label above.
         */
        internal fun isPurchaseBlockedTarget(normalizedTargetLabel: String): Boolean =
            (containsPurchaseWord(normalizedTargetLabel) ||
                containsFoodOrderWord(normalizedTargetLabel)) &&
                !isChannelSubscribeLabel(normalizedTargetLabel)

        internal fun normalizeArabicForMatch(input: String): String {
            // v1.0.26 (92 — shared rule, same in GenericTaskEngine,
            // AgentPolicy and ChatIntentRouter; the three copies are
            // deliberate, each file must stay free of the others' imports,
            // so keep the rule text identical in all four places):
            // 1. NFKC — Arabic presentation forms (U+FB50–FEFF) become
            //    their standard letters («ﺍﻟﻣﺭﻭﺭ» → «المرور», «ﷲ» →
            //    «الله»); 2. tatweel U+0640 («كـلـمـة» → «كلمة», F3);
            // 3. zero-width chars U+200B/U+200C/U+200D/U+FEFF («كلمة‌
            //    المرور» with a ZWNJ → «كلمة المرور»); 4. diacritics
            //    (D12); 5. alef/yeh unification; 6. trim + lowercase.
            // NFKC does NOT strip tatweel, zero-width chars or
            // Arabic-Indic digits — those need their own steps (verified
            // by a local NFKC probe, see BUILD-1.0.26.md §92).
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

        internal fun isInteractiveNodeEligible(node: AccessibilityNodeInfo?): Boolean {
            if (node == null) return false
            return node.isVisibleToUser && node.isEnabled
        }

        /**
         * F11: أولوية المطابقة الدقيقة على البادئة ثم السلسلة الجزئية لمنع النقر الخاطئ على أول سلسلة جزئية.
         */
        internal fun matchPriorityScore(
            normalizedQuery: String,
            text: String,
            contentDesc: String
        ): Int {
            if (normalizedQuery.isEmpty()) return 0
            val t = normalizeArabicForMatch(text)
            val d = normalizeArabicForMatch(contentDesc)
            return when {
                t == normalizedQuery || d == normalizedQuery -> 3
                (t.startsWith(normalizedQuery) || d.startsWith(normalizedQuery)) -> 2
                (t.contains(normalizedQuery) || d.contains(normalizedQuery)) -> 1
                else -> 0
            }
        }

        internal fun matchPriorityScore(node: AccessibilityNodeInfo, query: String): Int {
            return matchPriorityScore(
                normalizedQuery = normalizeArabicForMatch(query),
                text = node.text?.toString().orEmpty(),
                contentDesc = node.contentDescription?.toString().orEmpty()
            )
        }

        internal fun rankMatchingNodes(
            candidates: List<AccessibilityNodeInfo>,
            query: String
        ): List<AccessibilityNodeInfo> {
            val normalizedQuery = normalizeArabicForMatch(query)
            return candidates
                .mapNotNull { node ->
                    if (!node.isVisibleToUser || !node.isEnabled) return@mapNotNull null
                    val score = matchPriorityScore(
                        normalizedQuery = normalizedQuery,
                        text = node.text?.toString().orEmpty(),
                        contentDesc = node.contentDescription?.toString().orEmpty()
                    )
                    if (score > 0) node to score else null
                }
                .sortedByDescending { it.second }
                .map { it.first }
        }

        internal fun shouldProcessAccessibilityEvent(
            eventType: Int,
            eventPackage: String?,
            lastEventPackage: String?,
            nowMs: Long,
            lastCaptureMs: Long,
            lastPackageChangeMs: Long = lastCaptureMs,
            isOperationActive: Boolean = true
        ): Boolean {
            if (!isOperationActive) return false
            val pkg = eventPackage.orEmpty()
            val packageChanged = pkg.isNotBlank() && pkg != lastEventPackage
            return when (eventType) {
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ->
                    packageChanged || (nowMs - lastCaptureMs >= WINDOW_STATE_THROTTLE_MS)
                AccessibilityEvent.TYPE_VIEW_CLICKED ->
                    nowMs - lastCaptureMs >= VIEW_CLICKED_THROTTLE_MS
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ->
                    packageChanged || (nowMs - lastCaptureMs >= CONTENT_CHANGED_THROTTLE_MS)
                else -> false
            }
        }

        internal fun extractScreenObservationFromRoot(
            root: AccessibilityNodeInfo,
            screenW: Float = 1080f,
            screenH: Float = 2400f,
            recycleRoot: Boolean = true
        ): GameScreenObservation {
            val packageName = root.packageName?.toString().orEmpty()
            val visibleTexts = linkedSetOf<String>()
            val clickableLabels = linkedSetOf<String>()
            val editableHints = linkedSetOf<String>()
            val elementBounds = mutableListOf<GameElementBound>()
            var hasSensitiveField = false
            // v1.0.26 (F1): purchase words tracked separately from the
            // screen-wide sensitive flag — see PURCHASE_KEYWORDS above.
            var hasPurchaseWord = false
            // v1.0.28 (120): nodes visited by the word scan (traverse).
            var scannedNodes = 0
            val rect = Rect()

            fun traverse(node: AccessibilityNodeInfo?, depth: Int, isRootNode: Boolean) {
                // v1.0.26 (93): the guard used to stop at depth 14 while
                // click collection (collectNodes) reaches 25 — a password
                // or purchase node deeper than 14 (deep WebView trees are
                // common) was never flagged sensitive, yet its button was
                // still clickable. Both depths are 25 now; the traversal
                // is still bounded by the 80-element cap below, so the
                // deeper walk costs nothing on wide trees.
                // v1.0.28 (120): the 80-element cap used to stop the
                // WHOLE scan here — a password field or pay button
                // below the cap was never word-scanned, so
                // hasSensitiveSecurityField / hasPurchaseWord stayed
                // false. The cap now stops adding BOUNDS only (see
                // the `elementBounds.size < 80` check at the add
                // site); the word scan runs to the end of the tree,
                // bounded only by depth 25 and the separate, higher
                // scan cap below.
                if (node == null || depth > 25 || scannedNodes >= MAX_WORD_SCAN_NODES) return
                scannedNodes++
                try {
                    if (node.isPassword) {
                        hasSensitiveField = true
                    }
                    val text = node.text?.toString()?.trim().orEmpty()
                    val desc = node.contentDescription?.toString()?.trim().orEmpty()
                    val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        node.hintText?.toString()?.trim().orEmpty()
                    } else {
                        ""
                    }

                    // v1.0.25 (D12 diacritics): the guard used bare lowercase()
                    // + contains, so a diacriticised screen ("أكمل التَّحقق
                    // البشري", "أدخل كَلِمَة المُرُور") slipped past it while
                    // findAndClickByText in this same file already strips
                    // diacritics via normalizeArabicForMatch. Normalise the
                    // text AND the keyword: two keywords contain «أ»
                    // ("رمز التأكيد", "تأكيد عملية الدفع"), and normalising
                    // only the text would break them ("التأكيد" -> "التاكيد").
                    // v1.0.26 (F1): the two lists are checked separately —
                    // a sensitive word sets the screen-wide flag, a purchase
                    // word only records that the screen mentions one; the
                    // action paths below decide per target whether a
                    // purchase word blocks.
                    val combinedNormalized = normalizeArabicForMatch("$text $desc $hint")
                    if (containsSensitiveWord(combinedNormalized)) {
                        hasSensitiveField = true
                    }
                    if (containsPurchaseWord(combinedNormalized)) {
                        hasPurchaseWord = true
                    }

                    // v1.0.29 (155): collections stop at 500 nodes;
                    // the word scan above already ran for this node.
                    val isInteractableVisible = node.isVisibleToUser && node.isEnabled && scannedNodes <= MAX_SCREEN_SCAN_NODES
                    if (isInteractableVisible) {
                        if (!node.isPassword) {
                            if (text.isNotEmpty()) {
                                visibleTexts.add(com.example.security.SensitiveDataScrubber.scrub(text))
                            } else if (desc.isNotEmpty()) {
                                visibleTexts.add(com.example.security.SensitiveDataScrubber.scrub(desc))
                            }
                        }

                        if (node.isClickable && !node.isPassword) {
                            val label = text.ifEmpty { desc }
                            if (label.isNotEmpty()) {
                                clickableLabels.add(com.example.security.SensitiveDataScrubber.scrub(label))
                            }
                        }

                        if (node.isEditable) {
                            if (node.isPassword) {
                                editableHints.add("حقل كلمة مرور محمي")
                            } else {
                                val label = hint.ifEmpty { desc.ifEmpty { text.ifEmpty { "حقل نص" } } }
                                editableHints.add(com.example.security.SensitiveDataScrubber.scrub(label))
                            }
                        }

                        val labelForBound = text.ifEmpty { desc }
                        if (!node.isPassword && (labelForBound.isNotEmpty() || node.isClickable) && elementBounds.size < 80) {
                            node.getBoundsInScreen(rect)
                            if (rect.width() > 0 && rect.height() > 0) {
                                val cx = (rect.exactCenterX() / screenW).coerceIn(0.02f, 0.98f)
                                val cy = (rect.exactCenterY() / screenH).coerceIn(0.02f, 0.98f)
                                val displayLabel = com.example.security.SensitiveDataScrubber.scrub(labelForBound.ifEmpty { "عنصر تفاعلي" })
                                elementBounds.add(
                                    GameElementBound(
                                        label = displayLabel,
                                        centerXRatio = cx,
                                        centerYRatio = cy,
                                        isClickable = node.isClickable,
                                        className = node.className?.toString().orEmpty(),
                                        resourceId = node.viewIdResourceName.orEmpty(),
                                        contentDescription = com.example.security.SensitiveDataScrubber.scrub(desc),
                                        isEditable = node.isEditable,
                                        isScrollable = node.isScrollable,
                                        isChecked = node.isChecked,
                                        isSelected = node.isSelected,
                                        isEnabled = node.isEnabled,
                                        leftRatio = (rect.left / screenW).coerceIn(0f, 1f),
                                        topRatio = (rect.top / screenH).coerceIn(0f, 1f),
                                        rightRatio = (rect.right / screenW).coerceIn(0f, 1f),
                                        bottomRatio = (rect.bottom / screenH).coerceIn(0f, 1f)
                                    )
                                )
                            }
                        }
                    }

                    for (i in 0 until node.childCount) {
                        val child = node.getChild(i)
                        if (child != null) {
                            traverse(child, depth + 1, isRootNode = false)
                        }
                    }
                } finally {
                    if (!isRootNode) {
                        runCatching { node.recycle() }
                    }
                }
            }

            try {
                traverse(root, 0, isRootNode = true)
            } finally {
                if (recycleRoot) {
                    runCatching { root.recycle() }
                }
            }

            val snapshot = ScreenSnapshot(
                packageName = packageName,
                visibleTexts = visibleTexts.toList(),
                clickableLabels = clickableLabels.toList(),
                editableHints = editableHints.toList(),
                hasSensitiveSecurityField = hasSensitiveField,
                hasPurchaseWord = hasPurchaseWord
            )
            return GameScreenObservation(
                snapshot = snapshot,
                elements = elementBounds
            )
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        ScreenStateBridge.attachService(this)
        // v1.0.29 (teach): مُسجِّل التعلّم — يلتقط من الشاشة الحية.
        demonstrationRecorder = com.example.teach.DemonstrationRecorder(
            appPackageName = applicationContext.packageName,
            captureScreen = { captureDetailedScreenForGame() }
        )
        if (ScreenStateBridge.isOperationActive()) {
            captureCurrentScreen()?.let { ScreenStateBridge.updateSnapshot(it) }
        }
    }

    internal fun shouldProcessAccessibilityEvent(
        eventType: Int,
        packageName: String?,
        nowMs: Long,
        isOperationActive: Boolean
    ): Boolean {
        if (!isOperationActive) return false
        val pkg = packageName.orEmpty()
        val packageChanged = pkg.isNotBlank() && pkg != lastCapturedPackageName

        val allowed = when (eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ->
                packageChanged || (nowMs - lastWindowEventCaptureMs >= WINDOW_STATE_THROTTLE_MS)
            AccessibilityEvent.TYPE_VIEW_CLICKED ->
                nowMs - lastClickEventCaptureMs >= VIEW_CLICKED_THROTTLE_MS
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ->
                packageChanged || (nowMs - lastContentEventCaptureMs >= CONTENT_CHANGED_THROTTLE_MS)
            else -> false
        }
        if (!allowed) return false

        if (pkg.isNotBlank()) {
            lastCapturedPackageName = pkg
        }
        when (eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> lastWindowEventCaptureMs = nowMs
            AccessibilityEvent.TYPE_VIEW_CLICKED -> lastClickEventCaptureMs = nowMs
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> lastContentEventCaptureMs = nowMs
        }
        return true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // 1.1.0 (تصليب): حدث شاذ واحد لا يُسقط خدمة الوصول
        // كلها؛ يُسجَّل بفئته وصنفه فقط (مخنوق مرة/دقيقة)
        // ويُتخطى هذا الحدث وحده.
        try {
            handleAccessibilityEvent(event)
        } catch (e: Exception) {
            runCatching {
                com.example.diagnostics.DiagnosticsStore(this)
                    .recordGuarded("accessibility-event", e)
            }
        }
    }

    private fun handleAccessibilityEvent(event: AccessibilityEvent?) {
        // v1.0.29 (teach): التسجيل — قبل بوابة العملية النشطة،
        // فالتعليم عملية بحد ذاته (والمُسجِّل يتجاهل أحداث تطبيقنا).
        if (::demonstrationRecorder.isInitialized) {
            demonstrationRecorder.onAccessibilityEvent(event)
        }
        val eventType = event?.eventType ?: return
        val pkgName = event.packageName?.toString()
        // لعب-3: نقرة حقيقية من علي داخل اللعبة أثناء لعب الوكيل
        // (ليست إيماءة الوكيل: أبعد من 1.2ث عن آخر إيماءة له)
        // تسلّمه التحكم فورًا.
        if (playTouchTakeoverEnabled &&
            eventType == AccessibilityEvent.TYPE_VIEW_CLICKED &&
            !pkgName.isNullOrBlank() &&
            pkgName != applicationContext.packageName &&
            SystemClock.elapsedRealtime() - lastAgentGestureAtMs > 1200L
        ) {
            onUserTouchDuringPlay?.invoke()
        }
        // v1.0.31 (P0-1): remember the last foreground package from
        // window-state events (before the throttle below can drop the
        // event) — the foreground-window selector prefers it.
        if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val fg = pkgName.orEmpty()
            if (fg.isNotBlank() && fg != applicationContext.packageName) {
                lastForegroundPackage = fg
            }
        }
        val nowMs = SystemClock.elapsedRealtime()
        if (!shouldProcessAccessibilityEvent(eventType, pkgName, nowMs, ScreenStateBridge.isOperationActive())) {
            return
        }
        val snapshot = captureCurrentScreen() ?: return
        ScreenStateBridge.updateSnapshot(snapshot)
    }

    override fun onInterrupt() {
        // تم إيقاف الخدمة مؤقتاً من النظام
    }

    override fun onDestroy() {
        super.onDestroy()
        ScreenStateBridge.detachService()
    }

    @Suppress("DEPRECATION")
    private fun safeRecycle(node: AccessibilityNodeInfo?) {
        if (node != null) {
            runCatching { node.recycle() }
        }
    }

    /**
     * v1.0.31 (P0-1): the root of the FOREGROUND app's window — never
     * the agent's own overlay. Enumerates `windows`, skips own-package
     * and every non-application window (see
     * `selectForegroundWindow`), prefers the last known foreground
     * package, and returns null when nothing qualifies (the caller then
     * falls back to `rootInActiveWindow`). Roots that are not chosen are
     * recycled here; the chosen root is owned by the caller.
     */
    private fun selectForegroundRoot(): AccessibilityNodeInfo? {
        val wins = runCatching { windows }.getOrNull() ?: return null
        val candidates = mutableListOf<ForegroundWindow>()
        val roots = mutableListOf<AccessibilityNodeInfo?>()
        for (win in wins) {
            val root = runCatching { win.root }.getOrNull()
            roots += root
            candidates += ForegroundWindow(
                packageName = root?.packageName?.toString().orEmpty(),
                isOverlay = win.type != AccessibilityWindowInfo.TYPE_APPLICATION
            )
        }
        // v1.0.31 fix round 7: applicationContext throws (mBase null) when
        // the service was never attached — a bare PhoneAgentAccessibilityService()
        // in unit tests. Guard it like the `windows` access above: an
        // unknown own package falls back to "" and the selector still
        // returns null on empty input, so the caller falls back to
        // rootInActiveWindow exactly as before. In production the service
        // is always attached, so this never triggers there.
        val picked = selectForegroundWindow(
            candidates,
            ownPackage = runCatching { applicationContext.packageName }.getOrNull().orEmpty(),
            preferredPackage = lastForegroundPackage.takeIf { it.isNotBlank() }
        )
        val pickedIndex = if (picked == null) -1 else candidates.indexOf(picked)
        // Recycle every root except the chosen one.
        roots.forEachIndexed { index, root ->
            if (index != pickedIndex) safeRecycle(root)
        }
        if (pickedIndex < 0) return null
        return roots[pickedIndex]
    }

    /**
     * Slice 0 (update plan): ONE root for perception AND action — the
     * foreground app's window, never the agent's own overlay/mini-chat.
     * Every action path below uses this instead of rootInActiveWindow,
     * which could point at the floating chat layer above the target app.
     */
    private fun actionRoot(): AccessibilityNodeInfo? =
        selectForegroundRoot()
            ?: rootInActiveWindow
            ?: windows?.firstOrNull { it.isActive }?.root

    fun getActivePackageName(): String {
        val root = selectForegroundRoot()
            ?: rootInActiveWindow
            ?: windows?.firstOrNull { it.isActive }?.root
        return try {
            root?.packageName?.toString().orEmpty()
        } finally {
            safeRecycle(root)
        }
    }

    fun captureCurrentScreen(): ScreenSnapshot? {
        return captureDetailedScreenForGame()?.snapshot
    }

    fun captureDetailedScreenForGame(): GameScreenObservation? {
        val root = selectForegroundRoot()
            ?: rootInActiveWindow
            ?: windows?.firstOrNull { it.isActive }?.root
            ?: return null
        val dm = resources.displayMetrics
        val screenW = dm.widthPixels.coerceAtLeast(1).toFloat()
        val screenH = dm.heightPixels.coerceAtLeast(1).toFloat()
        return extractScreenObservationFromRoot(root, screenW, screenH, recycleRoot = true)
    }

    internal fun extractScreenObservationFromRoot(
        root: AccessibilityNodeInfo,
        screenW: Float = 1080f,
        screenH: Float = 2400f,
        recycleRoot: Boolean = true
    ): GameScreenObservation {
        return Companion.extractScreenObservationFromRoot(root, screenW, screenH, recycleRoot)
    }

    internal fun rankMatchingNodes(
        normalizedQuery: String,
        candidates: List<AccessibilityNodeInfo>
    ): List<AccessibilityNodeInfo> {
        return Companion.rankMatchingNodes(candidates, normalizedQuery)
    }

    fun findAndClickByText(query: String): Boolean {
        val root = actionRoot() ?: return false
        val acquiredNodes = mutableListOf<AccessibilityNodeInfo>()
        try {
            val dm = resources.displayMetrics
            val obs = extractScreenObservationFromRoot(
                root = root,
                screenW = dm.widthPixels.coerceAtLeast(1).toFloat(),
                screenH = dm.heightPixels.coerceAtLeast(1).toFloat(),
                recycleRoot = false
            )
            // Screen-wide block for sensitive words only (password / OTP /
            // payment details). v1.0.26 (F1): purchase words no longer set
            // this flag — they are checked per target below, so a screen
            // merely mentioning «سعر الشراء 50 ريال» no longer blocks a
            // tap on an unrelated label.
            if (obs.snapshot.hasSensitiveSecurityField) {
                return false
            }

            val normalizedQuery = normalizeArabicForMatch(query)
            if (normalizedQuery.isEmpty()) return false

            val candidates = collectNodes(root, 0, acquiredNodes) { node ->
                node.isVisibleToUser && node.isEnabled && matchPriorityScore(
                    normalizedQuery = normalizedQuery,
                    text = node.text?.toString().orEmpty(),
                    contentDesc = node.contentDescription?.toString().orEmpty()
                ) > 0
            }
            val matches = rankMatchingNodes(normalizedQuery, candidates)

            // Slice 0: ambiguity guard BEFORE any tap (it used to live
            // only in findAndClickHumanLike, after this path had already
            // clicked the first duplicate). Two equally-scored matches
            // in DIFFERENT places = refuse rather than guess (e.g. two
            // «حذف» buttons). Overlapping bounds = same control seen
            // twice (text + description nodes) — not ambiguous.
            if (matches.size > 1 &&
                matchPriorityScore(matches[0], query) == matchPriorityScore(matches[1], query)
            ) {
                val r0 = Rect().also { matches[0].getBoundsInScreen(it) }
                val r1 = Rect().also { matches[1].getBoundsInScreen(it) }
                if (!Rect.intersects(r0, r1)) return false
            }

            for (match in matches) {
                var target: AccessibilityNodeInfo? = match
                val ancestors = mutableListOf<AccessibilityNodeInfo>()
                while (target != null && !target.isClickable) {
                    val parent = target.parent
                    if (parent != null && parent !== root) {
                        acquiredNodes.add(parent)
                        ancestors.add(parent)
                    }
                    target = parent
                }
                if (target != null && target.isVisibleToUser && target.isClickable && target.isEnabled) {
                    // v1.0.26 (F1): purchase words block only when the
                    // TARGET label contains one — the matched node's own
                    // label plus the clickable ancestor's (the ancestor
                    // often carries no text while the child does). A
                    // blocked match is skipped, not fatal: another match
                    // for the same query may be a legitimate target.
                    // The free «اشترك في القناة» label is exempt.
                    // v1.0.29 (132): every intermediate ancestor's label
                    // is in the check too (see targetLabelNormalized).
                    val targetLabel = targetLabelNormalized(match, target, ancestors)
                    if (isPurchaseBlockedTarget(targetLabel)) {
                        continue
                    }
                    lastAgentGestureAtMs = SystemClock.elapsedRealtime()
                    if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        return true
                    }
                }
            }
            return false
        } finally {
            acquiredNodes.distinct().forEach { safeRecycle(it) }
            safeRecycle(root)
        }
    }

    /**
     * v1.0.29 (arrow): حدود أفضل عقدة مطابقة للاستعلام على الشاشة
     * الحية — يحرّك السهم المرئي إليها قبل التنفيذ. نفس جمع
     * المرشحين وترتيبهم في findAndClickByText، لكن بلا نقر.
     * null تعني أن الهدف ليس على الشاشة بعد (فيُبقي السهم مكانه
     * ويُحدَّث نص الخطوة فقط) — ولا يوقف التنفيذ أبداً.
     */
    fun findTargetBounds(query: String): Rect? {
        val root = actionRoot() ?: return null
        val acquiredNodes = mutableListOf<AccessibilityNodeInfo>()
        try {
            val normalizedQuery = normalizeArabicForMatch(query)
            if (normalizedQuery.isEmpty()) return null

            val candidates = collectNodes(root, 0, acquiredNodes) { node ->
                node.isVisibleToUser && node.isEnabled && matchPriorityScore(
                    normalizedQuery = normalizedQuery,
                    text = node.text?.toString().orEmpty(),
                    contentDesc = node.contentDescription?.toString().orEmpty()
                ) > 0
            }
            val match = rankMatchingNodes(normalizedQuery, candidates).firstOrNull() ?: return null
            var target: AccessibilityNodeInfo? = match
            while (target != null && !target.isClickable) {
                val parent = target.parent
                if (parent != null && parent !== root) {
                    acquiredNodes.add(parent)
                }
                target = parent
            }
            if (target == null || !target.isVisibleToUser || !target.isClickable || !target.isEnabled) {
                return null
            }
            val bounds = Rect()
            target.getBoundsInScreen(bounds)
            return if (bounds.isEmpty) null else bounds
        } finally {
            acquiredNodes.distinct().forEach { safeRecycle(it) }
            safeRecycle(root)
        }
    }

    suspend fun findAndClickHumanLike(query: String): Boolean {
        if (findAndClickByText(query)) return true

        val root = actionRoot() ?: return false
        val acquiredNodes = mutableListOf<AccessibilityNodeInfo>()
        var tapCoords: Pair<Float, Float>? = null
        try {
            val dm = resources.displayMetrics
            val screenW = dm.widthPixels.coerceAtLeast(1).toFloat()
            val screenH = dm.heightPixels.coerceAtLeast(1).toFloat()
            val obs = extractScreenObservationFromRoot(
                root = root,
                screenW = screenW,
                screenH = screenH,
                recycleRoot = false
            )
            // v1.0.26 (F1): sensitive words only, screen-wide — purchase
            // words are checked per match below, not here.
            if (obs.snapshot.hasSensitiveSecurityField) {
                return false
            }

            val normalizedQuery = normalizeArabicForMatch(query)
            if (normalizedQuery.isEmpty()) return false

            val candidates = collectNodes(root, 0, acquiredNodes) { node ->
                node.isVisibleToUser && node.isEnabled && matchPriorityScore(
                    normalizedQuery = normalizedQuery,
                    text = node.text?.toString().orEmpty(),
                    contentDesc = node.contentDescription?.toString().orEmpty()
                ) > 0
            }
            val matches = rankMatchingNodes(normalizedQuery, candidates)
            // v1.0.31 (Learn P0-1): تعادل أعلى نتيجتين = غموض —
            // لا نقر صامتاً على عقدة قد تكون الخاطئة (نفس حارس
            // LearnedRunPolicy.resolveStep).
            if (matches.size > 1) {
                val topScore = matchPriorityScore(matches[0], query)
                val secondScore = matchPriorityScore(matches[1], query)
                if (topScore == secondScore) return false
            }
            val rect = Rect()

            for (match in matches) {
                // v1.0.27 (110/NB-2): reuse the ancestor-inclusive check
                // from findAndClickByText — walk to the clickable
                // ancestor and check the combined label, so a purchase
                // word living only on the ancestor is not missed (the
                // old code checked only the matched node's own text).
                // Parents acquired here are recycled with the rest in
                // `finally`, exactly like findAndClickByText; a match
                // with no clickable ancestor falls back to its own
                // label instead of being skipped.
                var target: AccessibilityNodeInfo? = match
                val ancestors = mutableListOf<AccessibilityNodeInfo>()
                while (target != null && !target.isClickable) {
                    val parent = target.parent
                    if (parent != null && parent !== root) {
                        acquiredNodes.add(parent)
                        ancestors.add(parent)
                    }
                    target = parent
                }
                val matchLabel = if (target != null) {
                    targetLabelNormalized(match, target, ancestors)
                } else {
                    normalizeArabicForMatch(
                        "${match.text?.toString().orEmpty()} " +
                            match.contentDescription?.toString().orEmpty()
                    )
                }
                if (isPurchaseBlockedTarget(matchLabel)) {
                    continue
                }
                match.getBoundsInScreen(rect)
                if (rect.width() > 0 && rect.height() > 0) {
                    val cx = (rect.exactCenterX() / screenW).coerceIn(0.02f, 0.98f)
                    val cy = (rect.exactCenterY() / screenH).coerceIn(0.02f, 0.98f)
                    tapCoords = cx to cy
                    break
                }
            }
        } finally {
            acquiredNodes.distinct().forEach { safeRecycle(it) }
            safeRecycle(root)
        }

        val coords = tapCoords ?: return false
        return performTapAt(coords.first, coords.second)
    }

    fun findAndInputText(hintOrLabel: String, textToType: String, mode: String = "replace"): Boolean {
        val root = actionRoot() ?: return false
        val acquiredNodes = mutableListOf<AccessibilityNodeInfo>()
        try {
            val dm = resources.displayMetrics
            val obs = extractScreenObservationFromRoot(
                root = root,
                screenW = dm.widthPixels.coerceAtLeast(1).toFloat(),
                screenH = dm.heightPixels.coerceAtLeast(1).toFloat(),
                recycleRoot = false
            )
            // v1.0.26 (F1): typing into a field is not a purchase — the
            // screen-wide block here covers sensitive words only, and a
            // purchase word on the screen no longer blocks input.
            if (obs.snapshot.hasSensitiveSecurityField) {
                return false
            }

            val editableNodes = collectNodes(root, 0, acquiredNodes) {
                it.isVisibleToUser && it.isEditable && it.isEnabled
            }
            if (editableNodes.isEmpty()) return false

            val queryLower = normalizeArabicForMatch(hintOrLabel)
            fun fieldScore(node: AccessibilityNodeInfo): Int {
                val h = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    node.hintText?.toString().orEmpty()
                } else ""
                val d = node.contentDescription?.toString().orEmpty()
                val t = node.text?.toString().orEmpty()
                return maxOf(
                    matchPriorityScore(queryLower, h, d),
                    matchPriorityScore(queryLower, t, d)
                )
            }
            val ranked = if (queryLower.isNotEmpty()) {
                editableNodes.sortedByDescending { fieldScore(it) }
            } else {
                editableNodes
            }
            // Slice 0: a named field that matches NOTHING must fail —
            // never type into the first field on screen and claim success.
            if (queryLower.isNotEmpty() && fieldScore(ranked.first()) == 0) return false
            val chosen = ranked.first()

            chosen.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            // Slice 1: append keeps existing text; clear empties.
            val effectiveText = when (mode) {
                "append" -> chosen.text?.toString().orEmpty() + textToType
                "clear" -> ""
                else -> textToType
            }
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, effectiveText)
            }
            return chosen.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        } finally {
            acquiredNodes.distinct().forEach { safeRecycle(it) }
            safeRecycle(root)
        }
    }

    fun scrollForward(): Boolean {
        // v1.0.26 (93): scrollForward was the only service action with no
        // guard check at all (performTapAt/performSwipe check the
        // snapshot). Scrolling alone cannot buy anything, so the check is
        // sensitive-only — a purchase word on the screen does not block a
        // scroll, a password/payment screen does.
        if (captureCurrentScreen()?.hasSensitiveSecurityField == true) {
            return false
        }
        val root = actionRoot() ?: return false
        val acquiredNodes = mutableListOf<AccessibilityNodeInfo>()
        try {
            val scrollables = collectNodes(root, 0, acquiredNodes) {
                it.isVisibleToUser && it.isEnabled && it.isScrollable
            }
            for (node in scrollables) {
                if (node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) {
                    return true
                }
            }
            return false
        } finally {
            acquiredNodes.distinct().forEach { safeRecycle(it) }
            safeRecycle(root)
        }
    }

    /**
     * v1.0.26 (F1): the normalised label of the element being acted on —
     * the matched node's own text/description plus the clickable
     * ancestor's (the ancestor often carries no text while the child
     * does). Used by findAndClickByText for the per-target purchase check.
     * v1.0.29 (132): ALL ancestor labels on the walk to the clickable
     * ancestor are collected (text/description/hint of every node on the
     * chain) — a purchase word living on an INTERMEDIATE container
     * (clickable card ← «اشترِ الآن» container ← «تأكيد» button) used to
     * be invisible because only the match and the final ancestor were
     * checked; that tap must now be BLOCKED.
     */
    private fun targetLabelNormalized(
        match: AccessibilityNodeInfo,
        target: AccessibilityNodeInfo,
        ancestors: List<AccessibilityNodeInfo> = emptyList()
    ): String {
        val nodes = listOf(match) + ancestors + listOf(target)
        return nodes.distinct()
            .map { nodeLabelNormalized(it) }
            .filter { it.isNotBlank() }
            .joinToString(" ")
    }

    /**
     * v1.0.26 (F1): true when the element under the tap point (x/y in
     * pixels) carries a purchase word in its own label or in any
     * ancestor's label along the containing path — and is not the free
     * channel-subscribe label. v1.0.27 (110/NB-2): the label is
     * accumulated, not just the deepest one (see deepestLabelAtPoint).
     * The root is fetched and recycled here; a missing root means "no
     * element", so the tap is not blocked on this ground.
     */
    private fun isPurchaseBlockedAtPoint(xPx: Float, yPx: Float): Boolean {
        // v1.0.29 (137): fail CLOSED — when no root is available the tap
        // cannot be proven safe, so it is BLOCKED (was: return false,
        // fail-open — a tap at an unchecked point slipped through).
        val root = actionRoot() ?: return true
        return try {
            val label = deepestLabelAtPoint(root, xPx, yPx)
            label.isNotBlank() && isPurchaseBlockedTarget(label)
        } finally {
            safeRecycle(root)
        }
    }

    /**
     * v1.0.26 (F1): the normalised label of the deepest node whose bounds
     * contain the point, preferring the deepest non-blank label (a tap
     * may land on a blank image child of a labelled purchase button —
     * the button's label still counts). v1.0.27 (110/NB-2): labels are
     * ACCUMULATED along the containing path, not overwritten — the old
     * `best = childLabel` let an innocently-labelled child overwrite a
     * purchase word living only on its ancestor, so a tap on that child
     * slipped through the tap/human-like paths. Returns "" when no
     * containing node carries a label. Child nodes acquired with
     * getChild are recycled here; the root stays owned by the caller.
     */
    private fun deepestLabelAtPoint(
        node: AccessibilityNodeInfo,
        xPx: Float,
        yPx: Float,
        depth: Int = 0
    ): String {
        // v1.0.29 (138): depth cap 20 -> 25, matching traverse /
        // collectNodes — a purchase word deeper than 20 used to be
        // invisible to the tap-point check.
        if (depth > 25) return ""
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (xPx < rect.left || xPx >= rect.right || yPx < rect.top || yPx >= rect.bottom) {
            return ""
        }
        var best = nodeLabelNormalized(node)
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            try {
                val childLabel = deepestLabelAtPoint(child, xPx, yPx, depth + 1)
                if (childLabel.isNotBlank()) {
                    best = if (best.isBlank()) childLabel else "$best $childLabel"
                }
            } finally {
                safeRecycle(child)
            }
        }
        return best
    }

    /** Normalised text + description + hint of one node ("" when blank). */
    private fun nodeLabelNormalized(node: AccessibilityNodeInfo): String {
        val text = node.text?.toString().orEmpty()
        val desc = node.contentDescription?.toString().orEmpty()
        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            node.hintText?.toString().orEmpty()
        } else {
            ""
        }
        return normalizeArabicForMatch("$text $desc $hint")
    }

    suspend fun performTapAt(xRatio: Float, yRatio: Float): Boolean {
        // v1.0.29 (137): fail CLOSED — when no snapshot is available the
        // tap cannot be checked, so retry ONCE after a short settle delay
        // and then REFUSE (was: a null snapshot skipped every guard and
        // the tap went through unchecked).
        var snapshot = captureCurrentScreen()
        if (snapshot == null) {
            delay(150)
            snapshot = captureCurrentScreen()
        }
        if (snapshot == null) {
            return false
        }
        if (snapshot.hasSensitiveSecurityField) {
            return false
        }
        val dm = resources.displayMetrics
        val x = (dm.widthPixels * xRatio.coerceIn(0.02f, 0.98f))
        val y = (dm.heightPixels * yRatio.coerceIn(0.02f, 0.98f))
        // v1.0.26 (F1): a purchase word on the screen blocks only a tap
        // whose OWN element carries one — the element under the tap point
        // is known at tap time, so check its label, not the whole screen.
        // A screen merely mentioning a purchase word no longer blocks a
        // tap on an unrelated element.
        if (snapshot.hasPurchaseWord && isPurchaseBlockedAtPoint(x, y)) {
            return false
        }
        val path = Path().apply {
            moveTo(x, y)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 65L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureSuspend(gesture)
    }

    suspend fun performSwipe(
        startXRatio: Float,
        startYRatio: Float,
        endXRatio: Float,
        endYRatio: Float,
        durationMs: Long = 360L
    ): Boolean {
        val snapshot = captureCurrentScreen()
        if (snapshot?.hasSensitiveSecurityField == true) {
            return false
        }
        val dm = resources.displayMetrics
        val startX = dm.widthPixels * startXRatio.coerceIn(0.02f, 0.98f)
        val startY = dm.heightPixels * startYRatio.coerceIn(0.02f, 0.98f)
        val endX = dm.widthPixels * endXRatio.coerceIn(0.02f, 0.98f)
        val endY = dm.heightPixels * endYRatio.coerceIn(0.02f, 0.98f)
        // v1.0.26 (F1): a swipe has no single target label — check the
        // elements at BOTH ends; a purchase word on either blocks it.
        if (snapshot?.hasPurchaseWord == true &&
            (isPurchaseBlockedAtPoint(startX, startY) || isPurchaseBlockedAtPoint(endX, endY))
        ) {
            return false
        }

        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(
            path,
            0L,
            durationMs.coerceIn(80L, 2000L)
        )
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureSuspend(gesture)
    }

    suspend fun performDrag(
        startXRatio: Float,
        startYRatio: Float,
        endXRatio: Float,
        endYRatio: Float,
        durationMs: Long = 650L
    ): Boolean {
        return performSwipe(startXRatio, startYRatio, endXRatio, endYRatio, durationMs)
    }

    private suspend fun dispatchGestureSuspend(gesture: GestureDescription): Boolean {
        lastAgentGestureAtMs = SystemClock.elapsedRealtime()
        return suspendCancellableCoroutine { cont ->
            val dispatched = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                },
                null
            )
            if (!dispatched && cont.isActive) {
                cont.resume(false)
            }
        }
    }

    fun navigateBack(): Boolean {
        return performGlobalAction(GLOBAL_ACTION_BACK)
    }

    /**
     * يفتح ستارة الإشعارات (v1.0.16 — حلقة الاختبار: للنقر على إشعار
     * «تم التقاط تقرير الأخطاء» وفتح شاشة مشاركته). إجراء نظام عادي من
     * خدمة إمكانية الوصول — بلا إذن جديد.
     */
    fun openNotifications(): Boolean {
        return performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
    }

    /** زر الرئيسية في النظام (v1.0.30 — إكمال مجموعة الإجراءات). */
    fun pressHome(): Boolean {
        return performGlobalAction(GLOBAL_ACTION_HOME)
    }

    /**
     * ضغطة مطوّلة على نقطة (v1.0.30 — أداة long_press_element).
     * الحراس نفسها في `performTapAt`: شاشة حساسة ترفض، وكلمة شراء
     * تحت نقطة الضغط ترفض. المدة 600ms — ضغطة مطوّلة حقيقية لا نقرة.
     */
    suspend fun performLongPressAt(xRatio: Float, yRatio: Float): Boolean {
        var snapshot = captureCurrentScreen()
        if (snapshot == null) {
            delay(150)
            snapshot = captureCurrentScreen()
        }
        if (snapshot == null) return false
        if (snapshot.hasSensitiveSecurityField) return false
        val dm = resources.displayMetrics
        val x = (dm.widthPixels * xRatio.coerceIn(0.02f, 0.98f))
        val y = (dm.heightPixels * yRatio.coerceIn(0.02f, 0.98f))
        if (snapshot.hasPurchaseWord && isPurchaseBlockedAtPoint(x, y)) {
            return false
        }
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 600L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureSuspend(gesture)
    }

    /** Slice 1: system Recents. */
    fun openRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    /**
     * Slice 1: keyboard Enter — IME action on the focused editable
     * node (submit search / send). Falls back to ACTION_CLICK on a
     * focused node only when it is editable; never taps blindly.
     */
    fun pressEnter(): Boolean {
        if (captureCurrentScreen()?.hasSensitiveSecurityField == true) return false
        val root = actionRoot() ?: return false
        val acquired = mutableListOf<AccessibilityNodeInfo>()
        try {
            val focused = collectNodes(root, 0, acquired) {
                it.isVisibleToUser && it.isEditable && (it.isFocused || it.isAccessibilityFocused)
            }.firstOrNull()
                ?: collectNodes(root, 0, acquired) {
                    it.isVisibleToUser && it.isEditable && it.isEnabled
                }.firstOrNull()
                ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val imeEnterId =
                    AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id
                if (focused.actionList.any { it.id == imeEnterId }) {
                    return focused.performAction(imeEnterId)
                }
            }
            // Older APIs / no IME action exposed: newline append is
            // the honest subset (multi-line fields); single-line
            // search fields usually expose IME_ENTER above.
            val current = focused.text?.toString().orEmpty()
            val args = Bundle().apply {
                putCharSequence(
                    AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                    current + "\n"
                )
            }
            return focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        } finally {
            acquired.distinct().forEach { safeRecycle(it) }
            safeRecycle(root)
        }
    }

    /** Slice 1: scroll backward (mirror of scrollForward). */
    fun scrollBackward(): Boolean {
        if (captureCurrentScreen()?.hasSensitiveSecurityField == true) return false
        val root = actionRoot() ?: return false
        val acquiredNodes = mutableListOf<AccessibilityNodeInfo>()
        try {
            val scrollables = collectNodes(root, 0, acquiredNodes) {
                it.isVisibleToUser && it.isEnabled && it.isScrollable
            }
            for (node in scrollables) {
                if (node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) {
                    return true
                }
            }
            return false
        } finally {
            acquiredNodes.distinct().forEach { safeRecycle(it) }
            safeRecycle(root)
        }
    }

    /**
     * Slice 1: scroll-search — look for [label] on the current
     * screen; if absent, scroll forward (up to [maxScrolls]) and
     * look again; tap it when found (ambiguity guard inside
     * findAndClickHumanLike still applies). Stops early when the
     * screen stops changing (end of list).
     */
    suspend fun scrollSearchAndTap(label: String, maxScrolls: Int = 6): Boolean {
        if (label.isBlank()) return false
        repeat(maxScrolls + 1) { attempt ->
            if (findTargetBounds(label) != null) {
                return findAndClickHumanLike(label)
            }
            if (attempt == maxScrolls) return false
            val before = screenFingerprint()
            val scrolled = scrollForward() ||
                performSwipe(0.5f, 0.78f, 0.5f, 0.28f)
            if (!scrolled) return false
            awaitScreenStable(timeoutMs = 1_500L)
            if (screenFingerprint() == before) return false
        }
        return false
    }

    /**
     * Slice 1 + 1.1.18: بصمة بنيوية رخيصة للشاشة الحالية.
     * كانت تبني رصدًا مفصّلًا كاملًا (تطبيع ومسح كلمات وتنقية
     * وحدود وقوائم) عند كل فحص استقرار ثم ترميه؛ صارت مشيًا
     * خفيفًا يخلط المدخلات نفسها مباشرة (LightScreenFingerprint
     * محافظة: استقرارها يلزم استقرار القديمة). عند تعذر المشي
     * الخفيف (استثناء) رجوع معلن للالتقاط الكامل القديم — واختلاف
     * صيغة البصمتين وسط انتظار يعني عدم تطابق فينتظر للمهلة،
     * لا حكم متسرع. لا جذر = "" كما كان.
     */
    fun screenFingerprint(): String {
        val root = selectForegroundRoot()
            ?: rootInActiveWindow
            ?: windows?.firstOrNull { it.isActive }?.root
            ?: return ""
        return try {
            lightFingerprintFromRoot(root)
        } catch (e: Exception) {
            // إعلان الرجوع بصنف العطل فقط — لا محتوى شاشة في السجل.
            android.util.Log.w(
                "PhoneAgent",
                "light fingerprint failed (${e.javaClass.simpleName}); full capture fallback"
            )
            val obs = captureDetailedScreenForGame() ?: return ""
            com.example.tools.screenFingerprint(
                packageName = obs.snapshot.packageName,
                visibleTexts = obs.snapshot.visibleTexts,
                clickableLabels = obs.snapshot.clickableLabels,
                elementCount = obs.elements.size
            )
        }
    }

    /**
     * 1.1.18: مشي البصمة الخفيفة — حدود المشي نفسها في
     * الاستخراج الكامل (عمق 25، مسح 5000، مجموعات أول 500)،
     * لكن بلا قراءة تلميح ولا تطبيع ولا مسح كلمات ولا تنقية،
     * ونص كلمة المرور لا يُقرأ أصلًا، وما بعد العقدة 500
     * يُمشى لأبنائه فقط بلا قراءة نصه.
     */
    private fun lightFingerprintFromRoot(root: AccessibilityNodeInfo): String {
        val builder = com.example.tools.LightScreenFingerprint(
            root.packageName?.toString().orEmpty()
        )
        var scannedNodes = 0
        val rect = Rect()

        fun traverse(node: AccessibilityNodeInfo?, depth: Int, isRootNode: Boolean) {
            if (node == null || depth > 25 || scannedNodes >= MAX_WORD_SCAN_NODES) return
            scannedNodes++
            try {
                if (scannedNodes <= MAX_SCREEN_SCAN_NODES &&
                    node.isVisibleToUser && node.isEnabled && !node.isPassword
                ) {
                    val text = node.text?.toString().orEmpty()
                    val desc = node.contentDescription?.toString().orEmpty()
                    val clickable = node.isClickable
                    val candidate = text.isNotBlank() || desc.isNotBlank() || clickable
                    val boundsNonEmpty = if (candidate) {
                        node.getBoundsInScreen(rect)
                        rect.width() > 0 && rect.height() > 0
                    } else {
                        false
                    }
                    builder.addNode(
                        scannedIndex = scannedNodes,
                        visible = true,
                        enabled = true,
                        password = false,
                        text = text,
                        description = desc,
                        clickable = clickable,
                        boundsNonEmpty = boundsNonEmpty
                    )
                }
                for (i in 0 until node.childCount) {
                    val child = node.getChild(i)
                    if (child != null) {
                        traverse(child, depth + 1, isRootNode = false)
                    }
                }
            } finally {
                if (!isRootNode) {
                    runCatching { node.recycle() }
                }
            }
        }

        try {
            traverse(root, 0, isRootNode = true)
        } finally {
            runCatching { root.recycle() }
        }
        return builder.finish()
    }

    /**
     * Slice 1: wait until the screen stops changing (same
     * fingerprint twice in a row) or [timeoutMs] passes — replaces
     * fixed sleeps. Returns true when stability was observed.
     */
    suspend fun awaitScreenStable(
        timeoutMs: Long = 3_000L,
        pollMs: Long = 150L
    ): Boolean {
        var last = screenFingerprint()
        var elapsed = 0L
        var attempt = 0
        while (elapsed < timeoutMs) {
            // 1.0.81: فحص أول سريع يلتقط المستقرة أصلًا،
            // ثم الإيقاع السابق نفسه — نفس شرط التطابق.
            val waitMs = if (pollMs == 150L) {
                com.example.data.ai.DecisionSpeed.stabilityPollMs(attempt)
            } else {
                pollMs
            }
            delay(waitMs)
            elapsed += waitMs
            attempt++
            val now = screenFingerprint()
            if (now.isNotEmpty() && now == last) return true
            last = now
        }
        return false
    }

    /**
     * لقطة شاشة للنموذج (v1.0.30 — "يرى الشاشة بنفسه"، قرار D2:
     * نص أولاً، ولقطة فقط عند الحاجة).
     *
     * - `takeScreenshot()` متاح من API 30 فقط؛ minSdk ‏24 — دون 30
     *   يعيد null ويكتفي المتصل بالشجرة النصية (لا MediaProjection:
     *   يحتاج موافقة مستخدم تُعاد كل موت عملية على Android ‏14+).
     * - شاشة حساسة (`hasSensitiveSecurityField`) ترفض قبل الالتقاط —
     *   اللقطة بيانات مستخدم تغادر الجهاز إلى خوادم Google.
     * - نافذة `FLAG_SECURE` تعطي إطاراً أسوداً: يُكتشف كإطار موحّد
     *   داكن فيعيد null — إشارة توقف، لا "شاشة فارغة".
     * - تُصغَّر إلى عرض 768 كحد أقصى (ScreenshotPrep) قبل الإرجاع؛
     *   لا تُخزَّن ولا تُسجَّل أبداً — المتصل يمرّرها للنموذج ثم
     *   ينساها.
     */
    suspend fun captureScreenshotForModel(): android.graphics.Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        if (captureCurrentScreen()?.hasSensitiveSecurityField == true) return null
        val shot = kotlinx.coroutines.withTimeoutOrNull(5_000L) {
            suspendCancellableCoroutine<android.graphics.Bitmap?> { cont ->
                // أداء/كراش: نسخ bitmap كامل الدقة على الخيط الرئيسي
                // كان يجمّد الواجهة؛ الاستدعاء والنسخ على خيط خلفي.
                takeScreenshot(
                    android.view.Display.DEFAULT_DISPLAY,
                    screenshotExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshot: ScreenshotResult) {
                            // Slice 0: copy to a software bitmap BEFORE
                            // closing the hardware buffer — closing first
                            // could invalidate the wrapped bitmap before
                            // the caller copied it.
                            val bitmap = runCatching {
                                android.graphics.Bitmap.wrapHardwareBuffer(
                                    screenshot.hardwareBuffer,
                                    screenshot.colorSpace
                                )?.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
                            }.getOrNull()
                            screenshot.hardwareBuffer.close()
                            if (cont.isActive) cont.resume(bitmap)
                        }

                        override fun onFailure(errorCode: Int) {
                            // Slice 0: never fail silently — a missing
                            // canTakeScreenshot config hid here for releases.
                            android.util.Log.w(
                                "PhoneAgentA11y",
                                "takeScreenshot failed, errorCode=$errorCode"
                            )
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                )
            }
        } ?: return null
        // النسخة البرمجية صارت في الاستدعاء نفسه — لا نسخة ثانية كاملة.
        val software = shot
        if (isUniformDarkBitmap(software)) return null
        val (targetW, targetH) = com.example.tools.downscaledSize(software.width, software.height)
        if (targetW == software.width && targetH == software.height) return software
        val scaled = runCatching {
            software.scale(targetW, targetH)
        }.getOrNull()
        if (scaled != null && scaled !== software) software.recycle()
        return scaled ?: software
    }

    /** إطار موحّد داكن (أسود تقريباً) — بصمة نافذة FLAG_SECURE.
     * v1.0.30 fix round (F3): 36 عينة (6×6) بدل 16 — شاشة الوضع
     * الداكن تحمل نصاً وفقاعات فيراها أخذ العينات الأكثف؛ والإطار
     * الأسود الحقيقي أسود عند كل عينة. والحكم نفسه في
     * `ScreenshotPrep.isUniformDarkLuminances` (متوسط < 8 لا 24). */
    private fun isUniformDarkBitmap(bitmap: android.graphics.Bitmap): Boolean {
        return runCatching {
            val w = bitmap.width
            val h = bitmap.height
            if (w <= 0 || h <= 0) return true
            val luminances = ArrayList<Int>(36)
            for (gy in 0..5) {
                for (gx in 0..5) {
                    val x = ((gx + 0.5f) * w / 6f).toInt().coerceIn(0, w - 1)
                    val y = ((gy + 0.5f) * h / 6f).toInt().coerceIn(0, h - 1)
                    val pixel = bitmap[x, y]
                    luminances.add(
                        (android.graphics.Color.red(pixel) +
                            android.graphics.Color.green(pixel) +
                            android.graphics.Color.blue(pixel)) / 3
                    )
                }
            }
            com.example.tools.isUniformDarkLuminances(luminances)
        }.getOrDefault(true)
    }

    private fun collectNodes(
        node: AccessibilityNodeInfo?,
        depth: Int,
        acquiredChildNodes: MutableList<AccessibilityNodeInfo>,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): List<AccessibilityNodeInfo> {
        if (node == null || depth > 25) return emptyList()
        val result = mutableListOf<AccessibilityNodeInfo>()
        if (predicate(node)) {
            result.add(node)
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i)
            if (child != null) {
                acquiredChildNodes.add(child)
                result.addAll(collectNodes(child, depth + 1, acquiredChildNodes, predicate))
            }
        }
        return result
    }
}
