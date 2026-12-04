package com.example.organizer

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

sealed interface AppMatchResult {
    data class SingleMatch(
        val app: InstalledAppInfo,
        val score: Float,
        val matchReason: String
    ) : AppMatchResult

    data class MultipleMatches(
        val query: String,
        val candidates: List<InstalledAppInfo>
    ) : AppMatchResult

    data class NoMatch(
        val query: String,
        val normalizedQuery: String
    ) : AppMatchResult
}

data class ScoredAppCandidate(
    val app: InstalledAppInfo,
    val score: Float,
    val reason: String
)

/**
 * مطابقة ضبابية ومُطبّعة لأسماء التطبيقات (المرحلة 7 - b):
 * - إزالة التشكيل وتوحيد الألف والياء والتاء المربوطة، وعدم الحساسية لحالة الأحرف.
 * - دعم التحويل العربي للأسماء الأجنبية (مثل: «ايفتبول» = eFootball) عبر القاموس والتحويل الصوتي الخوارزمي.
 * - مطابقة بادئة وجزئية وتحمّل الأخطاء الإملائية الصغيرة (Levenshtein).
 * - كشف التطابقات المتعددة لسؤال المستخدم، والإبلاغ الصريح عند عدم التطابق بدل الفشل الصامت.
 */
object AppNameMatcher {

    private val FILLER_PREFIXES = setOf(
        "تطبيق", "برنامج", "لعبة", "لعبه", "منصة", "منصه", "app", "game"
    )

    // قاموس تحويل شائع بين العربية والأسماء الأجنبية
    private val BILINGUAL_ALIASES: List<Pair<List<String>, List<String>>> = listOf(
        listOf("ايفتبول", "ايفوتبول", "افوتبول", "إيفتبول", "إيفوتبول", "ايفوت بول", "بيس", "efootball", "pes") to listOf("efootball", "pes"),
        listOf("واتساب", "واتس", "وتساب", "واتس اب", "whatsapp") to listOf("whatsapp"),
        listOf("يوتيوب", "يوتوب", "youtube") to listOf("youtube"),
        listOf("تليجرام", "تيليجرام", "تلغرام", "تيلغرام", "telegram") to listOf("telegram"),
        listOf("انستقرام", "انستغرام", "انستا", "انستجرام", "instagram") to listOf("instagram"),
        listOf("فيسبوك", "فيس بوك", "فيس", "الفيسبوك", "facebook") to listOf("facebook", "katana"),
        listOf("تيكتوك", "تيك توك", "تيك", "tiktok") to listOf("tiktok", "musically"),
        listOf("سناب", "سناب شات", "سنابشات", "snapchat") to listOf("snapchat"),
        listOf("تويتر", "اكس", "twitter") to listOf("twitter", "x.android"),
        listOf("ببجي", "بابجي", "بوبجي", "pubg") to listOf("pubg", "ig"),
        listOf("فري فاير", "فريفاير", "freefire") to listOf("freefire", "dts.freefire"),
        listOf("روبلوكس", "روبلكس", "roblox") to listOf("roblox"),
        listOf("ماينكرافت", "ماين كرافت", "minecraft") to listOf("minecraft"),
        listOf("سبوتيفاي", "سبوتفاي", "spotify") to listOf("spotify"),
        listOf("نتفلكس", "نتفليكس", "netflix") to listOf("netflix"),
        listOf("كروم", "جوجل كروم", "chrome") to listOf("chrome"),
        listOf("جوجل", "غوغل", "قوقل", "google") to listOf("google", "googlequicksearchbox"),
        listOf("خرائط", "الخرائط", "مابس", "maps") to listOf("maps"),
        listOf("اعدادات", "الإعدادات", "الاعدادات", "الضبط", "ضبط", "settings") to listOf("settings"),
        listOf("ساعة", "الساعة", "منبه", "المنبه", "clock") to listOf("clock", "deskclock", "alarm"),
        listOf("كاميرا", "الكاميرا", "camera") to listOf("camera"),
        listOf("رسائل", "الرسائل", "messages") to listOf("messaging", "messages", "mms"),
        listOf("هاتف", "الهاتف", "اتصال", "المكالمات", "phone", "dialer") to listOf("dialer", "phone", "telecom"),
        listOf("متجر", "متجر بلاي", "بلاي ستور", "play") to listOf("vending", "play store", "google play"),
        listOf("جي ميل", "جيميل", "بريد", "gmail") to listOf("gmail", "gm"),
        listOf("حاسبة", "الحاسبة", "اله حاسبة", "calculator") to listOf("calculator"),
        listOf("تقويم", "التقويم", "calendar") to listOf("calendar"),
        listOf("معرض", "المعرض", "الصور", "gallery", "photos") to listOf("gallery", "photos"),
        // v1.0.29 (fuzzy layer): Subway Surfers — «سبواي» is the common
        // Arabic name; the game was unreachable by any spelling before
        // (no alias, and its phonetic skeleton is too short to match).
        listOf("سبواي", "سابواي", "سبوي", "سبواي سيرفرز", "سيرفرز", "subway", "subway surfers", "surfers") to listOf("subway", "surfers"),
        listOf("كاندي كراش", "كاندي", "كاندي كراش ساغا", "candy", "candy crush") to listOf("candy", "crush"),
        listOf("كلاش", "كلاش اوف كلانس", "كلاش أوف كلانس", "clash", "clash of clans") to listOf("clash"),
        listOf("لودو", "لودو كينج", "ludo") to listOf("ludo"),
        // v1.0.29 (fuzzy layer): adhkar — the phone agent holds no dhikr
        // data of its own, so «أذكار الصباح» opens the app that does:
        // Muslim Assistant (package segment «qabas», verified from its
        // applicationId com.aistudio.qabas.kxmpzq). No dhikr text is
        // stored here — the alias only routes to the app.
        listOf("مساعد المسلم", "اذكار", "أذكار", "اذكار الصباح", "اذكار المساء", "اذكار النوم", "qabas") to listOf("qabas")
    )

    fun normalize(raw: String): String {
        val asciiDigits = buildString(raw.length) {
            for (ch in raw) {
                when (ch) {
                    in '٠'..'٩' -> append(('0'.code + (ch.code - '٠'.code)).toChar())
                    in '۰'..'۹' -> append(('0'.code + (ch.code - '۰'.code)).toChar())
                    else -> append(ch)
                }
            }
        }
        return asciiDigits
            .replace(Regex("[\\u064B-\\u065F\\u0670\\u0640]"), "")
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ى', 'ي')
            .replace('ة', 'ه')
            .replace('ؤ', 'و')
            .replace('ئ', 'ي')
            .lowercase()
            .replace(Regex("[^\\p{L}\\p{N}\\s._-]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun stripLeadingFillers(normalized: String): String {
        val tokens = normalized.split(' ').filter { it.isNotBlank() }.toMutableList()
        while (tokens.size > 1 && tokens.first() in FILLER_PREFIXES) {
            tokens.removeAt(0)
        }
        return tokens.joinToString(" ").trim()
    }

    fun compactKey(normalized: String): String {
        return normalized.replace(Regex("[\\s._\\-]+"), "")
    }

    fun containsArabic(text: String): Boolean = text.any { it in '\u0600'..'\u06FF' }

    /**
     * تحويل صوتي خوارزمي للحروف العربية إلى أحرف لاتينية لتطابق أي اسم تطبيق أجنبي غير مدرج في القاموس.
     */
    fun transliterateArabicToLatin(input: String): String {
        val norm = normalize(input)
        val out = StringBuilder(norm.length * 2)
        for (i in norm.indices) {
            when (val ch = norm[i]) {
                'ا' -> out.append(if (i == 0) 'e' else 'a')
                'ب' -> out.append('b')
                'ت' -> out.append('t')
                'ث' -> out.append("th")
                'ج' -> out.append('j')
                'ح', 'ه' -> out.append('h')
                'خ' -> out.append("kh")
                'د' -> out.append('d')
                'ذ' -> out.append("dh")
                'ر' -> out.append('r')
                'ز' -> out.append('z')
                'س', 'ص' -> out.append('s')
                'ش' -> out.append("sh")
                'ض', 'ظ' -> out.append('d')
                'ط' -> out.append('t')
                'ع' -> out.append('a')
                'غ' -> out.append("gh")
                'ف' -> out.append('f')
                'ق' -> out.append('q')
                'ك' -> out.append('k')
                'ل' -> out.append('l')
                'م' -> out.append('m')
                'ن' -> out.append('n')
                // v1.0.29 (fuzzy layer): 'و' is a consonant 'w' here, not
                // a vowel 'o' — the old mapping dropped it from the
                // skeleton («سبواي» -> «sboai» -> skeleton «sb», too
                // short to match anything). Now «سبواي» -> «sbway».
                'و' -> out.append('w')
                'ي' -> out.append('i')
                in 'a'..'z', in '0'..'9' -> out.append(ch)
            }
        }
        return out.toString()
    }

    /**
     * v1.0.29 (fuzzy layer): transliteration Latine -> Arabic — the
     * reverse case (an Arabic app name typed in Latin letters, e.g.
     * «sibaq» for «سباق المعلومات», «qabas» for «قبس»). Digraphs first
     * (sh/kh/gh/th/dh/ph/ch), then single letters; Arabizi digits
     * (3=ع, 7=ح, 2=ء, 5=خ, 8=غ, 6=ط, 9=ص). Best-effort: «h» maps to «ه»
     * (the skeleton collapses ح/ه anyway) and the result is always
     * compared with Levenshtein tolerance, never required exact.
     */
    fun transliterateLatinToArabic(input: String): String {
        val lower = input.lowercase().trim()
        if (lower.isEmpty() || containsArabic(lower)) return lower
        val digraphs = mapOf(
            "sh" to "ش", "kh" to "خ", "gh" to "غ", "th" to "ث",
            "dh" to "ذ", "ph" to "ف", "ch" to "تش"
        )
        val singles = mapOf(
            'a' to "ا", 'b' to "ب", 't' to "ت", 'j' to "ج",
            'h' to "ه", 'd' to "د", 'r' to "ر", 'z' to "ز",
            's' to "س", 'f' to "ف", 'q' to "ق", 'k' to "ك",
            'l' to "ل", 'm' to "م", 'n' to "ن", 'w' to "و",
            'y' to "ي", 'i' to "ي", 'o' to "و", 'u' to "و",
            'e' to "ا", 'v' to "ف", 'p' to "ب", 'c' to "ك", 'g' to "ق",
            '3' to "ع", '7' to "ح", '2' to "ء", '5' to "خ",
            '8' to "غ", '6' to "ط", '9' to "ص"
        )
        val out = StringBuilder(lower.length)
        var i = 0
        while (i < lower.length) {
            val ch = lower[i]
            if (ch == ' ' || ch == '-' || ch == '_' || ch == '.') {
                out.append(' ')
                i++
                continue
            }
            if (i + 1 < lower.length) {
                val two = lower.substring(i, i + 2)
                val mapped = digraphs[two]
                if (mapped != null) {
                    out.append(mapped)
                    i += 2
                    continue
                }
            }
            out.append(singles[ch] ?: "")
            i++
        }
        return out.toString().replace(Regex("\\s+"), " ").trim()
    }

    /**
     * هيكل صوتي مختصر يزيل التكرار ويقرّب الحروف المتشابهة (p/b, v/f, c/k, z/s) والحركات غير الابتدائية.
     */
    fun phoneticSkeleton(latinOrMixed: String): String {
        val latin = if (containsArabic(latinOrMixed)) {
            transliterateArabicToLatin(latinOrMixed)
        } else {
            normalize(latinOrMixed)
        }
        // v1.0.29 (§9.1ب): SYMMETRIC folding on both sides — the query
        // and the label are folded the same way, so an English name still
        // matches itself: w->o (a Latin «w» for و meets the «o» the old
        // transliteration produced), g->k (Levantine ق pronounced «g»),
        // Arabizi 3->a (ع), 7->h (ح), 2 dropped (ء). Collision rate
        // (two different names folding to one skeleton) is measured in
        // the harness battery — see Fuzzy1029Test.
        val mapped = latin
            .replace("ph", "f")
            .replace("sh", "s")
            .replace("ch", "k")
            .replace('p', 'b')
            .replace('v', 'f')
            .replace('c', 'k')
            .replace('q', 'k')
            .replace('g', 'k')
            .replace('w', 'o')
            .replace('3', 'a')
            .replace('7', 'h')
            .replace("2", "")
            .replace('z', 's')
            .replace(Regex("[^a-z0-9]"), "")

        if (mapped.isEmpty()) return ""
        val result = StringBuilder()
        var prev = '\u0000'
        for (i in mapped.indices) {
            val ch = mapped[i]
            if (ch == prev) continue
            prev = ch
            val isVowel = ch in charArrayOf('a', 'e', 'i', 'o', 'u', 'y', 'h')
            if (i == 0 || !isVowel) {
                result.append(ch)
            }
        }
        return result.toString()
    }

    fun levenshteinDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }

    private fun resolveAliasHints(normQuery: String, compactQuery: String): List<String> {
        val hints = linkedSetOf<String>()
        val noAl = if (normQuery.startsWith("ال") && normQuery.length > 3) normQuery.drop(2) else normQuery
        for ((triggers, targets) in BILINGUAL_ALIASES) {
            val matched = triggers.any { trigger ->
                val nt = normalize(trigger)
                val ct = compactKey(nt)
                normQuery == nt ||
                    noAl == nt ||
                    compactQuery == ct ||
                    (nt.length >= 4 && (normQuery.contains(nt) || compactQuery.contains(ct)))
            }
            if (matched) {
                hints.addAll(targets)
            }
        }
        return hints.toList()
    }

    fun match(
        rawQuery: String,
        installedApps: List<InstalledAppInfo>
    ): AppMatchResult {
        val stripped = stripLeadingFillers(normalize(rawQuery))
        if (stripped.isBlank() || installedApps.isEmpty()) {
            return AppMatchResult.NoMatch(rawQuery, stripped)
        }
        val noAlQuery = if (stripped.startsWith("ال") && stripped.length > 3) stripped.drop(2) else stripped
        val compactQ = compactKey(stripped)
        val compactNoAlQ = compactKey(noAlQuery)
        val queryHints = resolveAliasHints(stripped, compactQ)
        val queryTranslit = transliterateArabicToLatin(stripped)
        // v1.0.29 (fuzzy layer): reverse transliteration, only when the
        // query has no Arabic letters at all.
        val queryLatinToArabic = if (!containsArabic(stripped)) {
            transliterateLatinToArabic(stripped)
        } else {
            ""
        }
        val querySkeleton = phoneticSkeleton(stripped)
        val querySkeletonNoLead = if (querySkeleton.length >= 4 && querySkeleton[0] in charArrayOf('a', 'e', 'i', 'o', 'u')) {
            querySkeleton.drop(1)
        } else {
            querySkeleton
        }

        val scored = installedApps.mapNotNull { app ->
            val candidate = scoreApp(
                app = app,
                normQuery = stripped,
                noAlQuery = noAlQuery,
                compactQ = compactQ,
                compactNoAlQ = compactNoAlQ,
                queryHints = queryHints,
                queryTranslit = queryTranslit,
                queryLatinToArabic = queryLatinToArabic,
                querySkeleton = querySkeleton,
                querySkeletonNoLead = querySkeletonNoLead
            )
            candidate?.takeIf { it.score >= 0.65f }
        }.sortedWith(
            compareByDescending<ScoredAppCandidate> { it.score }
                .thenBy { it.app.label.length }
        )

        if (scored.isEmpty()) {
            return AppMatchResult.NoMatch(rawQuery, stripped)
        }
        if (scored.size == 1) {
            val only = scored.first()
            return AppMatchResult.SingleMatch(only.app, only.score, only.reason)
        }

        val top = scored[0]
        val second = scored[1]
        if ((top.score - second.score) >= 0.15f && second.score < 0.85f) {
            return AppMatchResult.SingleMatch(top.app, top.score, top.reason)
        }

        val closeCandidates = scored
            .filter { (top.score - it.score) <= 0.15f || it.score >= 0.85f }
            .map { it.app }
            .distinctBy { it.packageName }
            .take(6)

        return if (closeCandidates.size <= 1) {
            AppMatchResult.SingleMatch(top.app, top.score, top.reason)
        } else {
            AppMatchResult.MultipleMatches(rawQuery, closeCandidates)
        }
    }

    /**
     * v1.0.29 (fuzzy layer + item 159): every name an app is known by —
     * its label, the alias-dictionary triggers that resolve to it, and
     * both transliterations of its label. The per-app report stores
     * these so Gemini does not fail where the local layer succeeds.
     */
    fun aliasesForApp(app: InstalledAppInfo): List<String> {
        val out = linkedSetOf<String>()
        out.add(app.label)
        val normLabel = normalize(app.label)
        val compactLabel = compactKey(normLabel)
        val pkgSegments = app.packageName.lowercase().split('.').filter { it.isNotBlank() }
        for ((triggers, targets) in BILINGUAL_ALIASES) {
            val hits = targets.any { target ->
                val ct = compactKey(target)
                compactLabel == ct || compactLabel.contains(ct) ||
                    pkgSegments.any { it == ct || it.contains(ct) }
            }
            if (hits) out.addAll(triggers)
        }
        val latin = transliterateArabicToLatin(app.label)
        if (latin.isNotBlank()) out.add(latin)
        if (!containsArabic(app.label)) {
            val arabic = transliterateLatinToArabic(app.label)
            if (arabic.isNotBlank()) out.add(arabic)
        }
        return out.toList()
    }

    // v1.0.29 (§9.1ج): NO silent pick — on MultipleMatches this returns
    // null so the caller ASKS instead of opening the wrong app (the old
    // code took candidates.firstOrNull() silently: the highest score
    // then the shortest label, which can be the wrong app). Callers
    // that can ask (CommandsViewModel's open-app path) use match()
    // directly and show the disambiguation; verification paths treat
    // null as "not found".
    fun findBestMatch(
        rawQuery: String,
        installedApps: List<InstalledAppInfo>
    ): InstalledAppInfo? {
        return when (val res = match(rawQuery, installedApps)) {
            is AppMatchResult.SingleMatch -> res.app
            is AppMatchResult.MultipleMatches -> null
            is AppMatchResult.NoMatch -> null
        }
    }

    /**
     * يتحقق إذا كان نص الأمر يذكر اسماً أو تحويلاً صوتياً لتطبيق مثبت (بلا حساسية لحالة الأحرف وبالتحويل العربي).
     */
    fun mentionsKnownApp(normCommand: String, knownAppNames: List<String>): Boolean {
        if (knownAppNames.isEmpty()) return false
        val normCmd = normalize(normCommand)
        val compactCmd = compactKey(normCmd)
        val cmdTokens = normCmd.split(' ').filter { it.length >= 2 }

        for (label in knownAppNames) {
            val normLabel = normalize(label)
            val compactLabel = compactKey(normLabel)
            if (normLabel.length >= 2 && (normCmd.contains(normLabel) || compactCmd.contains(compactLabel))) {
                return true
            }
            val labelSkeleton = phoneticSkeleton(normLabel)
            if (labelSkeleton.length >= 4) {
                for (tok in cmdTokens) {
                    val hints = resolveAliasHints(tok, compactKey(tok))
                    if (hints.any { hint -> compactLabel.contains(hint) || normLabel.contains(hint) }) {
                        return true
                    }
                    val tokSkeleton = phoneticSkeleton(tok)
                    val tokNoLead = tokSkeleton.dropWhile { it in charArrayOf('a', 'e', 'i', 'o', 'u') }
                    val lblNoLead = labelSkeleton.dropWhile { it in charArrayOf('a', 'e', 'i', 'o', 'u') }
                    if (tokNoLead.length >= 4 && lblNoLead == tokNoLead) {
                        return true
                    }
                }
            }
        }
        // جولة الإصلاح v1.0.29 (QA F2): تحمّل خطأ إملائياً واحداً في
        // اسم التطبيق أيضاً — نفس مطابقة المطابق (Levenshtein-1 على
        // الصيغة المدمجة). بدونه كان تصحيح الفعل وحده بلا فائدة:
        // «افتخ واتصاب» يُصحَّح فعلها إلى «افتح» ثم يفشل الدليل على
        // «واتصاب» فيسقط الأمر إلى حديث صغير رغم أن المطابق نفسه
        // كان سيحلّ «واتصاب» إلى «واتساب». وبنفس قاعدة «لا اختيار
        // صامت عند الغموض»: يُقبل الرمز فقط إن كان على بُعد 1 من
        // اسم واحد معروف بالضبط — فإن طابق اسمين («نير» من «نور»
        // و«نار») فلا دليل ويبقى الأمر حديثاً صغيراً.
        for (tok in cmdTokens) {
            if (tok.length < 3) continue
            val compactTok = compactKey(tok)
            if (compactTok.length < 3) continue
            val matches = knownAppNames.filter { label ->
                val normLabel = normalize(label)
                val compactLabel = compactKey(normLabel)
                if (levenshteinDistance(compactTok, compactLabel) <= 1) return@filter true
                normLabel.split(' ').filter { it.isNotBlank() }.any { word ->
                    val compactWord = compactKey(word)
                    compactWord.length >= 3 && levenshteinDistance(compactTok, compactWord) <= 1
                }
            }.distinct()
            if (matches.size == 1) return true
        }
        return false
    }

    private fun scoreApp(
        app: InstalledAppInfo,
        normQuery: String,
        noAlQuery: String,
        compactQ: String,
        compactNoAlQ: String,
        queryHints: List<String>,
        queryTranslit: String,
        queryLatinToArabic: String,
        querySkeleton: String,
        querySkeletonNoLead: String
    ): ScoredAppCandidate? {
        val normLabel = normalize(app.label)
        val normPkg = app.packageName.lowercase()
        val compactLabel = compactKey(normLabel)
        val labelWords = normLabel.split(' ').filter { it.isNotBlank() }
        val pkgSegments = normPkg.split('.').filter { it.isNotBlank() }

        // 1. تطابق تام أو تام بعد إزالة الفواصل وحالة الأحرف
        if (normLabel == normQuery || normLabel == noAlQuery || normPkg == normQuery) {
            return ScoredAppCandidate(app, 1.0f, "exact")
        }
        if (compactLabel == compactQ || compactLabel == compactNoAlQ) {
            return ScoredAppCandidate(app, 0.98f, "compact_exact")
        }

        // 2. تطابق عبر قاموس التحويل العربي/الأجنبي
        for (hint in queryHints) {
            val compactHint = compactKey(hint)
            if (compactLabel == compactHint) {
                return ScoredAppCandidate(app, 0.97f, "alias_exact")
            }
            if (compactLabel.startsWith(compactHint) && compactHint.length >= 3) {
                return ScoredAppCandidate(app, 0.91f, "alias_prefix")
            }
            if (compactLabel.contains(compactHint) || pkgSegments.any { it == compactHint || it.contains(compactHint) }) {
                return ScoredAppCandidate(app, 0.88f, "alias_contains")
            }
        }

        // 3. تطابق البادئة (Prefix)
        if (compactQ.length >= 2 &&
            (compactLabel.startsWith(compactQ) || compactLabel.startsWith(compactNoAlQ) ||
                labelWords.any { it.startsWith(normQuery) || it.startsWith(noAlQuery) })
        ) {
            return ScoredAppCandidate(app, 0.90f, "prefix")
        }

        // 4. تطابق جزئي (Substring / package segment)
        if (compactQ.length >= 3 &&
            (compactLabel.contains(compactQ) || compactLabel.contains(compactNoAlQ) ||
                pkgSegments.any { it.contains(compactQ) })
        ) {
            return ScoredAppCandidate(app, 0.83f, "partial")
        }

        // 5. تطابق التحويل الصوتي الخوارزمي (Arabic -> Latin phonetic skeleton)
        val labelSkeleton = phoneticSkeleton(normLabel)
        val labelSkeletonNoLead = if (labelSkeleton.length >= 4 && labelSkeleton[0] in charArrayOf('a', 'e', 'i', 'o', 'u')) {
            labelSkeleton.drop(1)
        } else {
            labelSkeleton
        }
        if (querySkeleton.length >= 3 && labelSkeleton.isNotEmpty()) {
            if (querySkeleton == labelSkeleton ||
                (querySkeletonNoLead.length >= 4 && querySkeletonNoLead == labelSkeletonNoLead)
            ) {
                return ScoredAppCandidate(app, 0.90f, "phonetic_exact")
            }
            if (labelSkeleton.startsWith(querySkeleton) ||
                (querySkeletonNoLead.length >= 4 && labelSkeletonNoLead.startsWith(querySkeletonNoLead))
            ) {
                return ScoredAppCandidate(app, 0.84f, "phonetic_prefix")
            }
        }

        // 5b. v1.0.29 (fuzzy layer): Latin query against an Arabic label
        // («sibaq» -> «سباق») — exact after transliteration, else
        // Levenshtein-tolerant like step 6.
        if (queryLatinToArabic.isNotBlank()) {
            val compactLatinAr = compactKey(normalize(queryLatinToArabic))
            if (compactLatinAr.isNotEmpty()) {
                if (compactLatinAr == compactLabel) {
                    return ScoredAppCandidate(app, 0.95f, "latin_translit_exact")
                }
                if (compactLatinAr.length >= 3 && compactLabel.length >= 3) {
                    val maxLen = max(compactLatinAr.length, compactLabel.length)
                    val allowed = when {
                        maxLen <= 5 -> 1
                        maxLen <= 9 -> 2
                        else -> 3
                    }
                    val dist = levenshteinDistance(compactLatinAr, compactLabel)
                    if (dist <= allowed) {
                        return ScoredAppCandidate(app, 0.88f - dist * 0.06f, "latin_translit_typo")
                    }
                }
            }
        }

        // 6. تحمّل الأخطاء الإملائية الصغيرة (Levenshtein) على الاسم المدمج أو التحويل الصوتي
        var bestTypoScore = 0f
        if (compactQ.length >= 3 && compactLabel.length >= 3) {
            val maxLen = max(compactQ.length, compactLabel.length)
            val allowedDist = when {
                maxLen <= 5 -> 1
                maxLen <= 9 -> 2
                else -> 3
            }
            val directDist = levenshteinDistance(compactQ, compactLabel)
            if (directDist <= allowedDist) {
                bestTypoScore = max(bestTypoScore, 0.86f - directDist * 0.06f)
            }
            if (abs(queryTranslit.length - compactLabel.length) <= 3 && queryTranslit.length >= 4) {
                val translitDist = levenshteinDistance(queryTranslit, compactLabel)
                if (translitDist <= allowedDist) {
                    bestTypoScore = max(bestTypoScore, 0.84f - translitDist * 0.06f)
                }
            }
            if (querySkeleton.length >= 4 && labelSkeleton.length >= 4) {
                val skelDist = levenshteinDistance(querySkeleton, labelSkeleton)
                if (skelDist <= 1) {
                    bestTypoScore = max(bestTypoScore, 0.80f - skelDist * 0.06f)
                }
            }
        }
        for (word in labelWords) {
            if (compactQ.length >= 4 && word.length >= 4) {
                val wordDist = levenshteinDistance(compactQ, word)
                val allowed = if (max(compactQ.length, word.length) <= 6) 1 else 2
                if (wordDist <= allowed) {
                    bestTypoScore = max(bestTypoScore, 0.80f - wordDist * 0.06f)
                }
            }
        }

        return if (bestTypoScore >= 0.65f) {
            ScoredAppCandidate(app, bestTypoScore, "typo_tolerant")
        } else {
            null
        }
    }
}
