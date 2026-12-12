package com.example.tools

/**
 * Slice 1 (update plan): screen-stability fingerprint — pure and
 * unit-testable. Two captures of an unchanged screen produce the
 * same fingerprint; any visible text/label/package change alters
 * it. Used by `awaitScreenStable` instead of fixed sleeps: poll
 * until the fingerprint repeats, then verify/act.
 *
 * Deliberately coarse (texts + labels + element count): a blinking
 * cursor or a clock ticking in a label can keep it "unstable" —
 * callers cap the wait with a timeout and proceed anyway.
 */
fun screenFingerprint(
    packageName: String,
    visibleTexts: List<String>,
    clickableLabels: List<String>,
    elementCount: Int
): String {
    val joined = buildString {
        append(packageName)
        append('|')
        append(elementCount)
        append('|')
        append(visibleTexts.joinToString(""))
        append('|')
        append(clickableLabels.joinToString(""))
    }
    return joined.hashCode().toString(16) + ":" + joined.length
}

/**
 * 1.1.18: بصمة استقرار خفيفة — نفس حكم «استقرت/تتغير» بلا بناء
 * رصد مفصّل كامل عند كل فحص. الفحص القديم كان يستدعي
 * captureDetailedScreenForGame: تطبيع NFKC ومسح كلمات حساسة/شراء
 * وتنقية regex لكل نص وبناء حدود حتى 80 عنصرًا وقوائم — ثم يرمي
 * كل شيء إلا الحزمة والنصوص الظاهرة وتسميات القابلة للنقر وعدد
 * العناصر. هذه البصمة تخلط (FNV-1a ‏64 بت) المدخلات نفسها أثناء
 * المشي مباشرة: بلا تطبيع ولا مسح كلمات ولا تنقية ولا كائنات
 * حدود ولا قوائم، ونصوص كلمات المرور لا تُقرأ أصلًا.
 *
 * محافظة الاتجاه عمدًا: النص خام لا منظّف، والتكرارات تُحسب
 * (القديمة مجموعة تُزيل التكرار)، والتسلسل بترتيب المشي. لذا
 * استقرار الخفيفة يلزم استقرار القديمة (تساوي الخام ⇒ تساوي
 * المنظّف، وتساوي التسلسل ⇒ تساوي المجموعة)، والعكس غير لازم:
 * أرقام سرية تتغير أو تكرار يظهر قد يبقيها «تتغير» حتى مهلة
 * الانتظار القائمة ثم يتابع المنفّذ كما كان مع ساعة تتكتك —
 * لا حكم استقرار متسرع أبدًا. البصمة رقم مخلوط فقط: لا نص
 * شاشة يُحفظ أو يُسجَّل.
 *
 * قواعد الترشيح مطابقة لمجموعات الاستخراج الكامل: مرئي ومفعّل
 * وغير كلمة مرور، والمجموعات لأول 500 عقدة ممسوحة فقط، وعدد
 * العناصر لما له تسمية أو قابل للنقر وحدوده غير فارغة بسقف 80.
 */
class LightScreenFingerprint(packageName: String) {
    private var hash: Long = FNV_OFFSET
    private var elementCount: Int = 0
    private var textCount: Int = 0

    init {
        mix(packageName)
        mixSeparator()
    }

    fun addNode(
        scannedIndex: Int,
        visible: Boolean,
        enabled: Boolean,
        password: Boolean,
        text: String,
        description: String,
        clickable: Boolean,
        boundsNonEmpty: Boolean
    ) {
        if (scannedIndex > MAX_COLLECTED_NODES || !visible || !enabled || password) return
        val trimmedText = text.trim()
        val trimmedDesc = description.trim()
        val visibleText = trimmedText.ifEmpty { trimmedDesc }
        if (visibleText.isNotEmpty()) {
            mixMarker('T')
            mix(visibleText)
            mixSeparator()
            textCount++
        }
        if (clickable && visibleText.isNotEmpty()) {
            mixMarker('C')
            mix(visibleText)
            mixSeparator()
        }
        if ((visibleText.isNotEmpty() || clickable) &&
            elementCount < MAX_ELEMENTS && boundsNonEmpty
        ) {
            elementCount++
        }
    }

    fun finish(): String =
        "light:" + hash.toULong().toString(16) + ":" + elementCount + ":" + textCount

    private fun mix(value: String) {
        for (ch in value) {
            hash = (hash xor ch.code.toLong()) * FNV_PRIME
        }
    }

    private fun mixMarker(marker: Char) {
        hash = (hash xor marker.code.toLong()) * FNV_PRIME
    }

    private fun mixSeparator() {
        hash = (hash xor SEPARATOR) * FNV_PRIME
    }

    companion object {
        // مطابقة لسقوف الاستخراج الكامل في الخدمة
        // (MAX_SCREEN_SCAN_NODES / سقف حدود 80).
        const val MAX_COLLECTED_NODES = 500
        const val MAX_ELEMENTS = 80
        private const val FNV_OFFSET: Long = -3750763034362895579L // 14695981039346656037
        private const val FNV_PRIME: Long = 1099511628211L
        private const val SEPARATOR: Long = 0x1FL
    }
}

/**
 * 1.1.18 قياس محاكى مصرّح: التقاطات شجرة كاملة في خطوة محروسة
 * نموذجية — 3 التقاطات قرار بعد 1.1.14 (حارس، داخل النقر، بعد
 * المنفّذ) + فحوص استقرار [stabilityPolls] كانت كلها التقاطًا
 * كاملًا وصارت بصمة خفيفة. شاشة مستقرة أصلًا: فحصان (ابتدائي +
 * بعد 60ms) فالمجموع 5←3. شاشة لا تستقر حتى مهلة 3 ثوانٍ:
 * 22 فحصًا فالمجموع 25←3. لا أرقام زمن من آلة البناء.
 */
fun simulatedFullCapturesPerGuardedStep(
    stabilityPolls: Int,
    lightFingerprint: Boolean
): Int = 3 + if (lightFingerprint) 0 else stabilityPolls

/**
 * Slice 1: is the tree too sparse to ground a decision by index?
 * This is the tap_at gate: coordinate taps are allowed ONLY when a
 * screenshot was sent AND this returns true (Canvas game, WebView
 * without labels, icon-only surface). On a labelled screen the
 * model must use tap_element — coordinates there are guessing.
 */
fun isSparseTree(clickableCount: Int, namedNodeCount: Int, isGame: Boolean): Boolean =
    isGame || namedNodeCount == 0 || clickableCount < SCREENSHOT_MIN_CLICKABLE_FOR_TEXT_ONLY
