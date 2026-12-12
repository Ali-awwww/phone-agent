package com.example.executor

import com.example.data.local.AgentTaskType
import com.example.model.AppFolder
import com.example.model.extractAppInfoTarget
import com.example.model.parseBrightnessDelta
import com.example.model.parseBrightnessPercent
import com.example.model.parseRingerMode
import com.example.game.PlaySubMode
import com.example.modes.AgentMode
import java.text.Normalizer
import org.json.JSONObject

sealed interface ChatRouteIntent {
    data class ShowApps(
        val folderFilter: AppFolder? = null,
        val searchQuery: String = "",
        val titleAr: String = "التطبيقات المثبتة"
    ) : ChatRouteIntent

    data object ReadScreen : ChatRouteIntent

    data object ListTasksAndReminders : ChatRouteIntent

    data class CancelTaskOrReminder(val queryText: String) : ChatRouteIntent

    data class CreateTaskOrReminder(
        val title: String,
        val taskType: AgentTaskType,
        val delayMinutes: Int? = null,
        val hour: Int? = null,
        val minute: Int? = null,
        /** v1.0.29 (153): إزاحة الأيام — 0 اليوم، 1 غداً. */
        val dayOffset: Int = 0
    ) : ChatRouteIntent

    /**
     * v1.0.27 (116/item 108): N reminders/alarms from one command
     * («ذكّرني بالدواء 8 وبالاجتماع 10»). `items` are the parsed
     * (title, time) pairs to create via the existing single-reminder
     * path; `failed` are the clauses that could not become a reminder
     * — reported, never silently dropped (see splitBatchReminder).
     */
    data class BatchReminderItem(
        val title: String,
        val taskType: AgentTaskType,
        val delayMinutes: Int? = null,
        val hour: Int? = null,
        val minute: Int? = null,
        /** v1.0.29 (153): إزاحة الأيام — 0 اليوم، 1 غداً. */
        val dayOffset: Int = 0
    )

    data class BatchReminderFailure(
        val segmentText: String,
        val reasonAr: String
    )

    data class CreateMultipleTasksOrReminders(
        val items: List<BatchReminderItem>,
        val failed: List<BatchReminderFailure>
    ) : ChatRouteIntent

    data class StartGameplay(val goalText: String, val gameQuery: String? = null) : ChatRouteIntent

    data object ShowActionHistory : ChatRouteIntent

    data object PromptReminderDetails : ChatRouteIntent

    data class ConversationalChat(val message: String) : ChatRouteIntent

    data class ExecuteCommandPlan(val command: String) : ChatRouteIntent

    data class FileManagement(val queryText: String) : ChatRouteIntent

    data object MorningRoutine : ChatRouteIntent

    data object SummarizeMyDay : ChatRouteIntent

    data class LocalOpenApp(
        val appQuery: String,
        val rawCommand: String
    ) : ChatRouteIntent

    data class LocalDialPhone(
        val targetQuery: String,
        val phoneNumber: String?,
        val rawCommand: String
    ) : ChatRouteIntent

    data class LocalToggleWifi(
        val enableHint: Boolean?,
        val rawCommand: String
    ) : ChatRouteIntent

    /**
     * ضبط وضع الرنين محلياً (v1.0.17): صامت / اهتزاز / عادي.
     * mode أحد ثوابت `AudioManager.RINGER_MODE_*` — يحدده الموجّه من نص الأمر.
     */
    data class LocalSetRingerMode(
        val mode: Int,
        val rawCommand: String
    ) : ChatRouteIntent

    /**
     * ضبط سطوع الشاشة محلياً (v1.0.18): نسبة مطلقة (targetPercent) أو رفع/خفض
     * نسبي (deltaPercent ±20) — أحدهما فقط غير null. يحتاج إذن «تعديل
     * إعدادات النظام» (WRITE_SETTINGS) عند التنفيذ.
     */
    data class LocalSetBrightness(
        val targetPercent: Int?,
        val deltaPercent: Int?,
        val rawCommand: String
    ) : ChatRouteIntent

    /**
     * فتح صفحة معلومات تطبيق محلياً (v1.0.18) — الطريق إلى مسح الكاش:
     * «امسح كاش واتساب» / «افتح معلومات تطبيق واتساب».
     */
    data class LocalOpenAppInfo(
        val appQuery: String,
        val rawCommand: String
    ) : ChatRouteIntent

    /**
     * تنزيل وتثبيت تطبيق من Play Store محلياً (v1.0.23 — المنفّذ العام).
     * appQuery اسم التطبيق كما قاله علي؛ packageName إن أعطى حزمة صريحة
     * (com.…‎)؛ installThisOpenApp true لأمر «ثبّت هذا التطبيق» حين تكون
     * صفحة التفاصيل مفتوحة أمامه في المتجر (بلا حزمة معروفة).
     * الكشف محلي حتمي (بحث §6.2) — لا تخطيط نموذج لتدفق التثبيت.
     */
    data class LocalInstallApp(
        val appQuery: String,
        val packageName: String?,
        val installThisOpenApp: Boolean,
        val rawCommand: String
    ) : ChatRouteIntent

    /**
     * مهمة زر مسمّى واحد في لعبة (v1.0.23 — الشريحة الصادقة، بحث §4):
     * فتح اللعبة وقراءة شاشتها ثم نقر زر ظاهر واحد مع تحقق.
     * gameQuery اسم اللعبة، buttonLabel الزر المطلوب كما قاله علي.
     */
    data class LocalGameTask(
        val gameQuery: String,
        val buttonLabel: String,
        val rawCommand: String
    ) : ChatRouteIntent

    data class ActivateAgentMode(
        val mode: AgentMode,
        val enable: Boolean,
        val rawCommand: String
    ) : ChatRouteIntent

    /**
     * v1.0.31 (شريحة الأوضاع): تبديل وضع فرعي داخل وضع اللعب
     * («مدرب» / «مساعد اللعبة» / «لاعب بطيء») — بالصوت أو النص.
     * ليس وضع وكيل (AgentMode) ولا أداة.
     */
    data class SelectPlaySubMode(
        val mode: PlaySubMode,
        val rawCommand: String
    ) : ChatRouteIntent
}

enum class GameGestureAction {
    TAP_TEXT,
    TAP_XY,
    SWIPE,
    SCROLL,
    BACK,
    WAIT,
    DONE
}

data class GameActionDecision(
    val action: GameGestureAction,
    val targetText: String = "",
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val endX: Float = 0.5f,
    val endY: Float = 0.25f,
    val reasonAr: String = ""
)

enum class ModelRouteTier(val labelAr: String) {
    LITE("سؤال عام / نقاش (Lite)"),
    FLASH("استخدام الهاتف / تنفيذ (Flash)")
}

object ChatIntentRouter {

    fun normalizeDigitsAndArabic(input: String): String {
        val asciiDigits = buildString(input.length) {
            for (ch in input) {
                when (ch) {
                    in '٠'..'٩' -> append(('0'.code + (ch.code - '٠'.code)).toChar())
                    in '۰'..'۹' -> append(('0'.code + (ch.code - '۰'.code)).toChar())
                    else -> append(ch)
                }
            }
        }
        // v1.0.26 (101/92 — shared rule, same in the service,
        // GenericTaskEngine and AgentPolicy): NFKC (presentation forms →
        // standard letters) + tatweel U+0640 + zero-width
        // U+200B/U+200C/U+200D/U+FEFF, before the diacritics strip and
        // alef/yeh unification below. Correction to the research note:
        // diacritics were ALREADY stripped here (the «ذكّرني» case
        // routed locally before this change — verified by probe, see
        // BUILD-1.0.26.md §101); what was missing was tatweel and
        // friends, so «ذكّـرني» fell through to Gemini and failed
        // offline. (NFKC does not convert Arabic-Indic digits — verified
        // by a local probe — so the digit loop above stays necessary.)
        return Normalizer.normalize(asciiDigits, Normalizer.Form.NFKC)
            .replace("\u0640", "")
            .replace(Regex("[\\u200B-\\u200D\\uFEFF]"), "")
            .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ى', 'ي')
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /**
     * v1.0.27 (113/NB-9): the same normalisation as
     * normalizeDigitsAndArabic, but tracking for every output
     * character the index of the raw character it came from, so the
     * verb strip can be applied to the RAW text (see
     * extractTaskTitleRaw) while the title body keeps its letters and
     * digits as typed. The stages mirror normalizeDigitsAndArabic
     * exactly — digit loop (1:1), NFKC, tatweel/ZW/diacritics drop,
     * alef/yeh unify, whitespace collapse + trim — and a differential
     * probe asserts the produced string is identical to
     * normalizeDigitsAndArabic for every test input (Arabic
     * diacritics/tatweel/ZW/presentation forms, ligatures, digits,
     * alef variants, decomposed Latin accents).
     *
     * Two implementation notes: (1) NFKC runs per combining-sequence
     * chunk (a base character plus its following combining marks),
     * not per character and not on the whole string — whole-string
     * NFKC can compose a base with a following mark (alef + madda →
     * آ, e + acute → é), and chunking at sequence boundaries keeps
     * those compositions exact while still tracking indices. A chunk's
     * output characters all map to the chunk's LAST raw index, so a
     * verb match ending on a composed character strips through the
     * whole raw chunk. (2) The whitespace step uses the same ASCII
     * set as the `\s` in normalizeDigitsAndArabic's `\\s+` regex, not
     * Char.isWhitespace (which is wider). Hangul jamo composition is
     * the one known non-goal: jamo are letters, not combining marks,
     * so a Korean syllable is not chunked as one sequence.
     */
    internal fun normalizeWithIndexMap(input: String): Pair<String, IntArray> {
        // Stage 1: digit conversion, 1:1 (same loop as above).
        val chars = ArrayList<Char>(input.length)
        val srcIdx = ArrayList<Int>(input.length)
        for (i in input.indices) {
            val ch = input[i]
            chars.add(
                when (ch) {
                    in '٠'..'٩' -> ('0'.code + (ch.code - '٠'.code)).toChar()
                    in '۰'..'۹' -> ('0'.code + (ch.code - '۰'.code)).toChar()
                    else -> ch
                }
            )
            srcIdx.add(i)
        }
        // Stage 2: NFKC per combining-sequence chunk.
        val nfkcChars = ArrayList<Char>()
        val nfkcIdx = ArrayList<Int>()
        var j = 0
        while (j < chars.size) {
            var k = j + 1
            while (k < chars.size && isCombiningMark(chars[k])) k++
            val chunk = chars.subList(j, k).joinToString("")
            val norm = Normalizer.normalize(chunk, Normalizer.Form.NFKC)
            for (c in norm) {
                nfkcChars.add(c)
                nfkcIdx.add(srcIdx[k - 1])
            }
            j = k
        }
        // Stage 3: drop tatweel, zero-width, diacritics (same sets).
        val keptChars = ArrayList<Char>()
        val keptIdx = ArrayList<Int>()
        for (idx in nfkcChars.indices) {
            val c = nfkcChars[idx]
            if (c == '\u0640' || c in '\u200B'..'\u200D' || c == '\uFEFF' ||
                c in '\u064B'..'\u065F' || c == '\u0670'
            ) {
                continue
            }
            keptChars.add(c)
            keptIdx.add(nfkcIdx[idx])
        }
        // Stage 4: alef/yeh unify, 1:1.
        val unified = keptChars.map { c ->
            when (c) {
                'أ', 'إ', 'آ' -> 'ا'
                'ى' -> 'ي'
                else -> c
            }
        }
        // Stage 5: whitespace collapse + trim. A collapsed run maps to
        // its FIRST raw index, so a verb match ending on the collapsed
        // space still strips through the whole raw run.
        val out = StringBuilder()
        val outIdx = ArrayList<Int>()
        var k2 = 0
        while (k2 < unified.size) {
            val c = unified[k2]
            if (isRegexWhitespace(c)) {
                out.append(' ')
                outIdx.add(keptIdx[k2])
                while (k2 < unified.size && isRegexWhitespace(unified[k2])) k2++
            } else {
                out.append(c)
                outIdx.add(keptIdx[k2])
                k2++
            }
        }
        var start = 0
        var end = out.length
        while (start < end && out[start] == ' ') start++
        while (end > start && out[end - 1] == ' ') end--
        val text = out.substring(start, end)
        val idx = IntArray(end - start) { outIdx[start + it] }
        return text to idx
    }

    private fun isCombiningMark(c: Char): Boolean {
        // Character.getType returns Int; the *_MARK constants are
        // Byte, so compare with .toInt() (a bare == does not compile).
        val type = Character.getType(c)
        return type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.ENCLOSING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt()
    }

    private fun isRegexWhitespace(c: Char): Boolean =
        c == ' ' || c == '\t' || c == '\n' || c == '\u000B' ||
            c == '\u000C' || c == '\r'

    /**
     * v1.0.27 (113): light clean for the title BODY — strips only the
     * invisible/noise marks (NFKC presentation forms, tatweel,
     * zero-width, diacritics) and collapses whitespace. It deliberately
     * does NOT unify alef/yeh and does NOT convert digits, so «صلى» /
     * «أحمد» / «١٢٣» survive in the saved title exactly as typed
     * (NB-9 fix). The diacritic strip stays because QA's F8 probe locks
     * it in (a body full of combining marks reads badly); the
     * time-phrase strips below still run, so the pre-existing
     * bare-digit eating (REVIEW-1.0.26.md R5) is unchanged.
     */
    private fun lightCleanTitleBody(input: String): String {
        return Normalizer.normalize(input, Normalizer.Form.NFKC)
            .replace("\u0640", "")
            .replace(Regex("[\\u200B-\\u200D\\uFEFF]"), "")
            .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }


    /**
     * 1.1.19 «يفهم عاميتك»: سؤال معلومة بالفصحى أو العامية الشامية
     * («شو يعني بلوتوث؟»، «اشرحلي…»، «كيف بشغل الواي فاي؟») ليس أمر
     * تنفيذ — قبلها كان «اشرحلي شو يعني واي فاي» يبدّل الواي فاي فعليًا
     * و«شو يعني بلوتوث» يذهب لخطة تنفيذ. مصدر واحد لكل الكاشفات.
     */
    internal fun isInformationalQuestionAr(norm: String): Boolean {
        val cleaned = norm.replace("؟", "").replace("?", "").replace("!", "").trim()
        return Regex(
            "^(?:ما\\s*(?:هو|هي|معني|فائدة|الفرق)|شو\\s*(?:يعني|هو|هي|معني|الفرق)|" +
                "اشرح(?:لي)?|معلومات\\s+عن|كيف\\s+(?:يعمل|بشغل|بفتح|بطفي|بسكر|فيني|بقدر|بعمل)|" +
                "حدثني\\s+عن|اخبرني\\s+عن|ليش|what\\s+is|how\\s+(?:do|does|to))(?:\\s|$)"
        ).containsMatchIn(cleaned)
    }

    fun classifyIntent(
        rawInput: String,
        knownAppNames: List<String> = emptyList()
    ): ChatRouteIntent {
        val resolution = ToolRegistry.resolveIntent(rawInput, knownAppNames)
        if (resolution.toolName == "UNKNOWN") {
            return ChatRouteIntent.ConversationalChat("عذراً، أداة غير معروفة أو غير مدعومة: ${resolution.errorReason ?: rawInput}")
        }
        return resolution.intent
    }

    fun classifyIntentInternal(
        rawInput: String,
        knownAppNames: List<String> = emptyList(),
        // v1.0.29 (fuzzy layer): false on the correct-and-retry pass so a
        // second typo cannot recurse the fuzzy fallback forever.
        allowFuzzy: Boolean = true
    ): ChatRouteIntent {
        val raw = rawInput.trim()
        val norm = normalizeDigitsAndArabic(raw).lowercase()

        // 1. قراءة الشاشة الحالية
        if (isScreenReadRequest(norm)) {
            return ChatRouteIntent.ReadScreen
        }

        // 1.3 أوضاع الوكيل (الوضع العادي فقط منذ v1.0.31 — التعلّم
        // والتنظيف والسفر حُذفت)
        detectAgentModeIntent(raw, norm)?.let { return it }

        // 1.3b أوضاع اللعب الفرعية (v1.0.31): «مدرب» / «مساعد اللعبة» /
        // «لاعب بطيء» — قبل طلب اللعب (خطوة 2) لأن «العب ببطء» يطابق
        // أيضاً isGameplayRequest.
        detectPlaySubModeIntent(raw, norm)?.let { return it }

        // 1.4 الروتين الصباحي (أمر واحد بعد الموافقة الأولى)
        if (isMorningRoutineRequest(norm)) {
            return ChatRouteIntent.MorningRoutine
        }

        // 1.45 لخّص يومي من المحادثة (S2-5c)
        if (isSummarizeDayRequest(norm)) {
            return ChatRouteIntent.SummarizeMyDay
        }

        // 1.5 عرض سجل ما فعله الوكيل («ماذا فعلت؟»)
        if (isActionHistoryRequest(norm)) {
            return ChatRouteIntent.ShowActionHistory
        }

        // 1.75 معلومات تطبيق / مسح كاش لتطبيق محدد — قبل إدارة الملفات (1.8):
        // «امسح ذاكرة التخزين المؤقت لتطبيق X» تطابق عبارة إدارة الملفات
        // العامة، لكن التطبيق المحدد فيها يجعلها طلب معلومات تطبيق لا فحص
        // ملفات. بلا تطبيق محدد يعيد الكاشف null فتسلك إدارة الملفات مسارها.
        detectLocalOpenAppInfoIntent(raw, norm)?.let { return it }

        // 1.8 إدارة الملفات ومسح المجلدات الفارغة
        if (isFileManagementRequest(norm)) {
            return ChatRouteIntent.FileManagement(raw)
        }

        // 2. وضع اللعب العام المجاني
        if (isGameplayRequest(norm)) {
            return ChatRouteIntent.StartGameplay(raw, extractPlayGameQuery(raw, norm))
        }

        // 3. عرض التطبيقات والألعاب من الدردشة
        detectShowAppsIntent(norm)?.let { return it }

        // 4. إدارة التذكيرات والمهام والمنبهات (عرض / إلغاء / إنشاء)
        if (isListTasksRequest(norm)) {
            return ChatRouteIntent.ListTasksAndReminders
        }
        detectCancelTaskRequest(norm)?.let { return it }
        // 1.1.7: سؤال معلوماتي عن التذكير («ما هو التذكير
        // اليومي؟») محادثة لا إنشاء — كلمة «تذكير» وحدها كانت
        // تلتقطه كأمر إنشاء.
        if (Regex("^(?:ما\\s*(?:هو|هي|معني)|اشرح|كيف يعمل|what\\s+is)(?:\\s|$)")
                .containsMatchIn(norm) &&
            (norm.contains("تذكير") || norm.contains("منبه") ||
                norm.contains("reminder"))
        ) {
            return ChatRouteIntent.ConversationalChat(raw)
        }
        // 1.1.7: أمر تذكير متكرر («ذكّرني كل يوم 8 بالدواء»،
        // «كل اثنين وأربعاء…») يذهب للنموذج صاحب القرار ليقرر
        // التكرار وأيامه — الموجّه الحتمي لا يخترع تكرارًا ولا
        // ينزّله صامتًا لتذكير مرة واحدة. الإلغاء والعرض أعلاه
        // يبقيان كما هما، والسؤال المعلوماتي يبقى محادثة.
        if (isRecurringReminderCommand(norm)) {
            return ChatRouteIntent.ExecuteCommandPlan(raw)
        }
        detectTaskIntentOrPrompt(raw, norm)?.let { return it }

        // 4.5 أوامر محلية فورية بلا نموذج أو شبكة (الواي فاي، الاتصال، فتح تطبيق، وضع الرنين،
        // السطوع) — كاشف معلومات التطبيق في 1.75 (قبل إدارة الملفات) لا هنا:
        // «امسح ذاكرة التخزين المؤقت لتطبيق X» تطابق عبارة إدارة الملفات العامة.
        detectLocalSetBrightnessIntent(raw, norm)?.let { return it }
        detectLocalToggleWifiIntent(raw, norm)?.let { return it }
        detectLocalSetRingerModeIntent(raw, norm)?.let { return it }
        detectLocalDialPhoneIntent(raw, norm)?.let { return it }
        detectLocalOpenAppIntent(raw, norm)?.let { return it }

        // 4.6 المنفّذ العام (v1.0.23): تثبيت تطبيق / زر مسمّى في لعبة —
        // قبل مسار Gemini (الخطوة 5) لأن أفعال «نزّل/ثبّت/اضغط زر…» تطابق
        // أفعال مسار التنفيذ العام، ولأن التثبيت خطة محلية حتمية أصلاً
        // (بحث §6.2) لا يحتاج نموذجاً. الترتيب مقصود: «افتح تطبيق X» أعلاه
        // يلتقط «افتح» فقط، وهنا «نزّل/ثبّت» و«اضغط زر… في لعبة…».
        detectLocalInstallAppIntent(raw, norm)?.let { return it }
        detectLocalGameTaskIntent(raw, norm)?.let { return it }

        // FIX ROUND 1 (D5/D6/D7): أمر تثبيت/زر بلا هدف حقيقي لا يُوجَّه
        // للتنفيذ — بل سؤال توضيح صادق («أي تطبيق؟» / «أي زر؟» /
        // «في أي لعبة؟») قبل أن يسلك مسار Gemini العام.
        bareInstallClarification(raw, norm)?.let { return ChatRouteIntent.ConversationalChat(it) }
        bareGameTaskClarification(raw, norm)?.let { return ChatRouteIntent.ConversationalChat(it) }

        // 5. أوامر الهاتف التنفيذية داخل التطبيقات والإعدادات (Flash)
        // v1.0.29 (fuzzy layer): the correct-and-retry MUST run before
        // this step — a one-letter verb error («افتخ واتساب») does not
        // match the open-app regex, so isPhoneUsageCommand below would
        // swallow it as a generic ExecuteCommandPlan before the fuzzy
        // fallback (ex-step 6) ever saw it. A near-miss that is a real
        // word with no evidence («افضح فلان») still falls through to
        // small-talk — never a wrong action.
        if (allowFuzzy) {
            fuzzyCorrectedIntent(raw, norm, knownAppNames)?.let { return it }
        }

        if (isPhoneUsageCommand(norm, knownAppNames)) {
            return ChatRouteIntent.ExecuteCommandPlan(raw)
        }

        // 6. النقاشات والأسئلة العامة والاستشارات والتحيات (Lite)
        return ChatRouteIntent.ConversationalChat(raw)
    }

    /**
     * تصنيف خفيف للنية لاختيار النموذج المناسب عبر Firebase AI Logic:
     * - نقاش / سؤال عام / استشارة / معرفة عامة / تلخيص يومي → ModelRouteTier.LITE
     * - استخدام الهاتف (فتح تطبيق، تنفيذ أمر، اللعب، قراءة الشاشة، تنفيذ مهمة) → ModelRouteTier.FLASH
     */
    // v1.0.29 (fuzzy layer): canonical command verbs by family. The
    // table holds CANONICAL forms only — a token one Levenshtein edit
    // away from one of these is a typo candidate, never a match by
    // itself: the corrected command must re-route to a real intent.
    private val FUZZY_VERB_FAMILIES: List<Pair<String, String>> = listOf(
        "افتح" to "open", "شغل" to "open", "تشغيل" to "open",
        "فتح" to "open", "افتحي" to "open", "شغلي" to "open",
        "open" to "open", "launch" to "open",
        "العب" to "play", "العبها" to "play",
        "ذكرني" to "remind", "اذكرني" to "remind", "ذكر" to "remind",
        "فكرني" to "remind",
        "احجز" to "book", "اتصل" to "call", "ارسل" to "send",
        "ابعت" to "send", "ابحث" to "search", "دور" to "search",
        "ثبت" to "install", "نزل" to "install", "الغي" to "cancel",
        "اوقف" to "stop", "وقف" to "stop",
        "اطفئ" to "off", "اطفي" to "off", "طفي" to "off"
    )

    // Local two-row Levenshtein (same algorithm as
    // AppNameMatcher.levenshteinDistance; kept local so this file stays
    // free of the organizer's imports, per the shared-rule discipline).
    private fun levenshteinDistanceLocal(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(minOf(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }

    private fun fuzzyCorrectedIntent(
        raw: String,
        norm: String,
        knownAppNames: List<String>
    ): ChatRouteIntent? {
        val tokens = norm.split(' ').filter { it.length >= 3 }
        for (token in tokens) {
            for ((canonical, family) in FUZZY_VERB_FAMILIES) {
                if (token == canonical) continue
                if (levenshteinDistanceLocal(token, canonical) != 1) continue
                val corrected = norm.replaceFirst(
                    Regex("(?<=^|\\s)" + Regex.escape(token) + "(?=\\s|$)"),
                    canonical
                )
                if (corrected == norm) continue
                when (family) {
                    "open", "play" -> {
                        // An app/game must actually be named, or the
                        // correction is just a guess («افضح فلان»).
                        if (!com.example.organizer.AppNameMatcher.mentionsKnownApp(
                                corrected, knownAppNames
                            )
                        ) continue
                    }
                    "remind" -> {
                        val hasTime = corrected.contains("بعد") ||
                            corrected.contains("ساعه") ||
                            corrected.contains("دقيقه") ||
                            corrected.contains("غدا") ||
                            corrected.any { it.isDigit() }
                        if (!hasTime) continue
                    }
                }
                val retry = classifyIntentInternal(corrected, knownAppNames, allowFuzzy = false)
                if (retry !is ChatRouteIntent.ConversationalChat) return retry
            }
        }
        return null
    }

    fun classifyModelTier(
        rawInput: String,
        knownAppNames: List<String> = emptyList()
    ): ModelRouteTier {
        return when (classifyIntent(rawInput, knownAppNames)) {
            is ChatRouteIntent.ConversationalChat,
            is ChatRouteIntent.SummarizeMyDay -> ModelRouteTier.LITE
            is ChatRouteIntent.ReadScreen,
            is ChatRouteIntent.StartGameplay,
            is ChatRouteIntent.ExecuteCommandPlan,
            is ChatRouteIntent.CreateTaskOrReminder,
            is ChatRouteIntent.CreateMultipleTasksOrReminders,
            is ChatRouteIntent.ListTasksAndReminders,
            is ChatRouteIntent.CancelTaskOrReminder,
            is ChatRouteIntent.ShowApps,
            is ChatRouteIntent.ShowActionHistory,
            is ChatRouteIntent.PromptReminderDetails,
            is ChatRouteIntent.FileManagement,
            is ChatRouteIntent.MorningRoutine,
            is ChatRouteIntent.LocalOpenApp,
            is ChatRouteIntent.LocalDialPhone,
            is ChatRouteIntent.LocalToggleWifi,
            is ChatRouteIntent.LocalSetRingerMode,
            is ChatRouteIntent.LocalSetBrightness,
            is ChatRouteIntent.LocalOpenAppInfo,
            is ChatRouteIntent.LocalInstallApp,
            is ChatRouteIntent.LocalGameTask,
            is ChatRouteIntent.ActivateAgentMode,
            is ChatRouteIntent.SelectPlaySubMode -> ModelRouteTier.FLASH
        }
    }

    private fun detectAgentModeIntent(raw: String, norm: String): ChatRouteIntent.ActivateAgentMode? {
        val cleaned = norm.replace("؟", "").replace("?", "").replace("!", "").trim()
        val isInformationalQuestion = isInformationalQuestionAr(cleaned)
        if (isInformationalQuestion) return null

        val disablePattern = Regex("(?:^|\\s)(?:اوقف|ايقاف|عطل|تعطيل|الغ|الغي|الغاء|انهاء|انه|اخرج\\s+من|خروج\\s+من|اطفئ|اطفاء|stop|disable|exit|deactivate|turn\\s+off)(?:\\s|$)")
        val wantsDisable = disablePattern.containsMatchIn(cleaned)

        // v1.0.31 (D3): عبارات التعلّم/التنظيف/السفر حُذفت — لم يبقَ
        // إلا «الوضع العادي» (عودة إلى NORMAL بلا ضغطة).
        val matchesNormal = listOf(
            "الوضع العادي", "الوضع الافتراضي", "اوقف الوضع", "الغاء الوضع", "انهاء الوضع",
            "تعطيل الوضع", "اخرج من الوضع", "normal mode", "reset mode"
        ).any { cleaned.contains(it) }

        return when {
            matchesNormal -> ChatRouteIntent.ActivateAgentMode(
                mode = AgentMode.NORMAL,
                enable = false,
                rawCommand = raw
            )
            else -> null
        }
    }

    /**
     * v1.0.31 (N8): كشف تبديل وضع فرعي داخل وضع اللعب بالصوت/النص.
     * حارس السؤال المعلوماتي نفسه كما في detectAgentModeIntent:
     * «ما هو وضع المدرب؟» يبقى محادثة ولا يبدّل.
     */
    private fun detectPlaySubModeIntent(raw: String, norm: String): ChatRouteIntent.SelectPlaySubMode? {
        val cleaned = norm.replace("؟", "").replace("?", "").replace("!", "").trim()
        val isInformationalQuestion = isInformationalQuestionAr(cleaned)
        if (isInformationalQuestion) return null
        val mode = when {
            listOf("وضع المدرب", "بدل للمدرب", "صر مدرب", "مدرب اللعب").any { cleaned.contains(it) } ->
                PlaySubMode.COACH
            listOf("مساعد اللعبة", "ساعدني حول اللعبة").any { cleaned.contains(it) } ->
                PlaySubMode.GAME_ASSISTANT
            listOf("العب ببطء", "العب انت", "لاعب بطيء", "وضع اللاعب البطيء").any { cleaned.contains(it) } ->
                PlaySubMode.SLOW_PLAYER
            else -> return null
        }
        return ChatRouteIntent.SelectPlaySubMode(mode = mode, rawCommand = raw)
    }

    private fun isMorningRoutineRequest(norm: String): Boolean {
        val cleaned = norm.replace("؟", "").replace("?", "").trim()
        val phrases = listOf(
            "الروتين الصباحي",
            "روتين الصباح",
            "روتيني الصباحي",
            "شغل الروتين الصباحي",
            "ابدا الروتين الصباحي",
            "تنفيذ الروتين الصباحي",
            "morning routine"
        )
        return phrases.any { cleaned.contains(it) }
    }

    private fun isSummarizeDayRequest(norm: String): Boolean {
        val cleaned = norm.replace("؟", "").replace("?", "").trim()
        val phrases = listOf(
            "لخص يومي",
            "لخص لي يومي",
            "تلخيص يومي",
            "ملخص يومي",
            "ملخص اليوم",
            "تقرير يومي",
            "تقرير اليوم",
            "كيف كان يومي",
            "ماذا انجزت اليوم",
            "summarize my day",
            "daily summary"
        )
        return phrases.any { cleaned.contains(it) }
    }

    private fun isFileManagementRequest(norm: String): Boolean {
        val cleaned = norm.replace("؟", "").replace("?", "").trim()
        val phrases = listOf(
            "فحص الملفات",
            "فحص الهاتف",
            "فحص التخزين",
            "فحص المجلدات",
            "مسح الهاتف",
            "مسح الملفات",
            "ملفات الهاتف",
            "ملفات الجهاز",
            "مجلدات فارغة",
            "مجلدات فارغه",
            "المجلدات الفارغة",
            "المجلدات الفارغه",
            "حذف المجلدات",
            "حذف الملفات",
            "تنظيف الملفات",
            "تنظيف المجلدات",
            "تنظيف الهاتف",
            "تنظيف التخزين",
            "تنظيف الكاش",
            "ملفات كبيرة",
            "ملفات كبيره",
            "ملفات مكررة",
            "ملفات مكرره",
            "ملفات مؤقتة",
            "ملفات مؤقته",
            "ذاكرة التخزين المؤقت",
            "سلة المهملات",
            "استعادة الملفات",
            "استرجاع الملفات",
            "التخزين",
            "file management",
            "clean empty folders",
            "empty folders",
            "scan files",
            "scan storage"
        )
        return phrases.any { cleaned.contains(it) } ||
            cleaned == "ملفات" ||
            cleaned == "الملفات"
    }

    private fun isActionHistoryRequest(norm: String): Boolean {
        val cleaned = norm.replace("؟", "").replace("?", "").trim()
        val phrases = listOf(
            "ماذا فعلت",
            "ما الذي فعلته",
            "ايش سويت",
            "وش سويت",
            "ماذا نفذت",
            "اعرض السجل",
            "عرض السجل",
            "سجل الافعال",
            "سجل افعالي",
            "اخر الافعال",
            "what did you do",
            "action log"
        )
        return phrases.any { cleaned.contains(it) }
    }

    private fun isScreenReadRequest(norm: String): Boolean {
        val phrases = listOf(
            "ماذا في شاشتي",
            "ما في شاشتي",
            "ايش في شاشتي",
            "وش في شاشتي",
            "شو في بشاشتي",
            "شو في عالشاشة",
            "شو طالع عالشاشة",
            "شو طالع عندي",
            "شو مبين عالشاشة",
            "اقرا الشاشة",
            "اقرا شاشتي",
            "ماذا على الشاشة",
            "ما على الشاشة",
            "اشرح الشاشة",
            "وصف الشاشة",
            "what is on my screen",
            "read screen"
        )
        return phrases.any { norm.contains(it) }
    }

    private fun isGameplayRequest(norm: String): Boolean {
        // استبعاد طلبات مثل «اعرض ألعابي» التي تعني عرض قائمة الألعاب
        if (norm.contains("اعرض") || norm.contains("عرض") || norm.contains("قائمة")) {
            return false
        }
        val playPhrases = listOf(
            "تولي اللعب",
            "العب معي",
            "العب مع الوكيل",
            "وضع اللعب",
            "محرك اللعب",
            "شغل اللعب",
            "ابدا اللعب",
            "العب هذه اللعبة",
            "العب اللعبة",
            "play with agent",
            "play game"
        )
        return playPhrases.any { norm.contains(it) } ||
            Regex("^(?:العب|ساعدني في اللعب)(?:\\s|$)").containsMatchIn(norm)
    }

    /**
     * v1.0.33: استخراج اسم اللعبة من أمر اللعب (SPEC-1.0.33 §7.2).
     * يجرّد بادئات اللعب (الأطول أولاً) ثم حشو «في/لعبة/اللعبة» البادئ
     * وأدب الطلب اللاحق والتنصيص، ويعيد الباقي منظفاً، أو null إن لم
     * يبقَ شيء يسمّي لعبة. أمثلة ملزمة: «العب لعبة» → null؛ «العب» →
     * null؛ «العب معي في لعبة ببجي» → «ببجي»؛ «العب لعبة سباق
     * المعلومات» → «سباق المعلومات»؛ «تولي اللعب» → null.
     */
    internal fun extractPlayGameQuery(raw: String, norm: String): String? {
        var rest = norm.trim()
        val prefixes = listOf(
            "العب معي في لعبة",
            "العب مع الوكيل في لعبة",
            "العب هذه اللعبة",
            "العب اللعبة",
            "العب معي",
            "العب مع الوكيل",
            "العب لعبة",
            "ساعدني في اللعب",
            "تولي اللعب",
            "شغل اللعب",
            "ابدا اللعب",
            "وضع اللعب",
            "محرك اللعب",
            "play with agent",
            "play game",
            "العب"
        )
        for (prefix in prefixes) {
            if (rest.startsWith(prefix)) {
                rest = rest.removePrefix(prefix).trim()
                break
            }
        }
        var previous: String
        do {
            previous = rest
            rest = rest.replace(LEADING_APP_WORD_REGEX, "").trim()
                .replace(Regex("^(?:في)\\s+"), "").trim()
        } while (rest != previous)
        rest = stripQuotes(rest)
            .replace(TRAILING_POLITENESS_REGEX, "").trim()
            .replace(Regex("[؟?.!]+$"), "").trim()
        if (rest.isBlank()) return null
        if (rest in setOf("لعبة", "لعبه", "اللعبة", "اللعبه")) return null
        return rest
    }

    private fun detectShowAppsIntent(norm: String): ChatRouteIntent.ShowApps? {
        val asksToShow = listOf("اعرض", "عرض", "اظهر", "اظهار", "ورني", "ورجيني", "فرجيني", "شوفني", "قائمة", "ما هي", "وش عندي", "شو عندي", "show", "list")
            .any { norm.contains(it) }
        val directShorthand = norm in listOf("العابي", "الالعاب", "تطبيقاتي", "التطبيقات")
        if (!asksToShow && !directShorthand) return null

        return when {
            norm.contains("العاب") || norm.contains("لعبة") || norm.contains("games") ->
                ChatRouteIntent.ShowApps(
                    folderFilter = AppFolder.GAMES,
                    titleAr = "ألعابك المثبتة"
                )
            norm.contains("تواصل") || norm.contains("محادثة") ->
                ChatRouteIntent.ShowApps(
                    folderFilter = AppFolder.COMMUNICATION,
                    titleAr = "تطبيقات التواصل"
                )
            norm.contains("عمل") || norm.contains("مكتب") ->
                ChatRouteIntent.ShowApps(
                    folderFilter = AppFolder.WORK,
                    titleAr = "تطبيقات العمل"
                )
            norm.contains("تسوق") || norm.contains("متاجر") ->
                ChatRouteIntent.ShowApps(
                    folderFilter = AppFolder.SHOPPING,
                    titleAr = "تطبيقات التسوق"
                )
            norm.contains("وسائط") || norm.contains("فيديو") || norm.contains("موسيقي") ->
                ChatRouteIntent.ShowApps(
                    folderFilter = AppFolder.MEDIA,
                    titleAr = "تطبيقات الوسائط"
                )
            norm.contains("ادوات") ->
                ChatRouteIntent.ShowApps(
                    folderFilter = AppFolder.TOOLS,
                    titleAr = "تطبيقات الأدوات"
                )
            norm.contains("تطبيقات") || norm.contains("تطبيقاتي") || norm.contains("apps") ->
                ChatRouteIntent.ShowApps(
                    folderFilter = null,
                    titleAr = "تطبيقاتك المثبتة"
                )
            else -> null
        }
    }

    private fun isListTasksRequest(norm: String): Boolean {
        val listWords = listOf("اعرض", "عرض", "ما هي", "وش", "شو", "قائمة", "شوف", "اظهر", "ورجيني", "فرجيني", "list", "show")
        val targetWords = listOf("تذكير", "تذكيرات", "مهام", "مهمات", "منبه", "منبهات", "reminder", "task", "alarm")
        val matchesShorthand = norm in listOf("تذكيراتي", "مهامي", "التذكيرات", "المهام", "المنبهات", "منبهاتي")
        return matchesShorthand || (listWords.any { norm.contains(it) } && targetWords.any { norm.contains(it) })
    }

    /**
     * 1.1.7: أمر تذكير/منبه/مهمة فيه عبارة تكرار صريحة على النص
     * المطبَّع (ألف موحّدة، تشكيل محذوف). التوجيه للنموذج فقط —
     * لا حساب تكرار هنا، النموذج يقرر النمط والأيام.
     */
    private fun isRecurringReminderCommand(norm: String): Boolean {
        if (Regex("^(?:ما\\s*(?:هو|هي|معني)|اشرح|كيف|what\\s+is)(?:\\s|$)")
                .containsMatchIn(norm)
        ) {
            return false
        }
        val reminderWords = listOf(
            "ذكرني", "اذكرني", "فكرني", "فيقني", "صحيني", "نبهني", "تذكير", "منبه", "مهمة",
            "remind", "alarm"
        )
        if (reminderWords.none { norm.contains(it) }) return false
        val recurrencePhrases = listOf(
            "كل يوم", "كل صباح", "كل مساء", "كل ليلة", "كل اسبوع",
            "يوميا", "اسبوعيا", "يتكرر", "تكرار", "متكرر",
            "كل احد", "كل الاحد", "كل اثنين", "كل الاثنين",
            "كل ثلاثاء", "كل الثلاثاء", "كل اربعاء", "كل الاربعاء",
            "كل خميس", "كل الخميس", "كل جمعة", "كل الجمعة",
            "كل سبت", "كل السبت",
            "daily", "every day", "every morning", "every evening",
            "weekly", "every week", "recurring", "repeats",
            "every sunday", "every monday", "every tuesday",
            "every wednesday", "every thursday", "every friday",
            "every saturday"
        )
        return recurrencePhrases.any { norm.contains(it) }
    }

    private fun detectCancelTaskRequest(norm: String): ChatRouteIntent.CancelTaskOrReminder? {
        val cancelWords = listOf("الغي", "الغ", "الغاء", "اوقف", "ايقاف", "ازل", "ازالة", "cancel", "stop")
        val targetWords = listOf("تذكير", "مهمة", "منبه", "reminder", "task", "alarm")
        if (cancelWords.any { norm.contains(it) } && targetWords.any { norm.contains(it) }) {
            val cleaned = norm
                .replace(Regex("^(?:الغي|الغ|الغاء|اوقف|ايقاف|ازل|ازالة|cancel|stop)\\s*"), "")
                .replace(Regex("^(?:ال)?(?:تذكير|مهمة|منبه|reminder|task|alarm)\\s*"), "")
                .trim()
            return ChatRouteIntent.CancelTaskOrReminder(cleaned)
        }
        return null
    }

    // v1.0.27 (114 + 119 — single source for detection and title
    // strip): the three detection regexes in detectTaskIntentOrPrompt
    // and the verb strip in extractTaskTitleRaw used to carry SEPARATE
    // hand-written alternative lists, and they drifted — detection
    // knew «انشئ تذكير» / «سجل مهمة» / «remind me» (114), bare
    // «تذكير» / «منبه», «set alarm», «add task» (119), while the
    // strip knew none of them, so those commands routed and fired
    // with the verb phrase still in the saved title. The lists below
    // are the single source: detection builds its three regexes from
    // them, and the strip list is their union plus the two prefix
    // forms detection only catches by substring («ضبط تذكير» /
    // «سجل تذكير» — «تذكير» alone cannot match at `^` when «ضبط»
    // precedes it) plus tanwin variants. All spellings are the
    // NORMALISED ones (diacritics/tatweel stripped, alef/yeh unified)
    // because both consumers match on normalised text.
    private val reminderVerbAlternatives = listOf(
        "ذكرني", "فكرني", "فيقني", "صحيني", "نبهني", "تذكير", "اضبط تذكير", "انشئ تذكير", "remind me"
    )
    private val alarmVerbAlternatives = listOf(
        "منبه", "اضبط منبه", "ضبط منبه", "set alarm"
    )
    private val taskVerbAlternatives = listOf(
        "اضف مهمة", "انشئ مهمة", "مهمة جديدة", "سجل مهمة", "مهمة:", "add task"
    )
    // Prefix forms the detection regexes catch only via the bare
    // «تذكير» substring — they must be explicit in the strip list
    // because the strip regex is anchored at `^`.
    private val reminderPrefixAlternatives = listOf(
        "ضبط تذكير", "سجل تذكير"
    )

    /**
     * v1.0.27 (114 + 119): the title-strip alternatives — the union of
     * the three detection lists plus the prefix forms, plus a tanwin
     * variant (`…ا`) for every alternative ending in «تذكير»/«منبه»
     * («اضبط تذكيراً» normalises to «اضبط تذكيرا», and the plain form
     * alone would leave a trailing «ا» in the title). Sorted longest
     * first so a tanwin form always wins over its plain form and a
     * longer verb wins over a shorter one that is its prefix
     * («اضبط تذكير» before «تذكير»).
     */
    internal fun taskTitleStripAlternatives(): List<String> {
        val base = reminderVerbAlternatives + alarmVerbAlternatives +
            taskVerbAlternatives + reminderPrefixAlternatives
        val tanwin = base
            .filter { it.endsWith("تذكير") || it.endsWith("منبه") }
            // NOTE: "${it}ا" with a bare $it would parse as the single
            // identifier `itا` (Arabic letters are valid identifier
            // characters) — the braces are required, and the alef is
            // written as an escape so no transport can mangle it.
            .map { "${it}\u0627" }
        return (base + tanwin).distinct().sortedByDescending { it.length }
    }

    private val taskTitleStripRegex: Regex by lazy {
        Regex(
            "^(?:من فضلك\\s+)?(?:${taskTitleStripAlternatives().joinToString("|")})\\s*",
            RegexOption.IGNORE_CASE
        )
    }

    private fun detectTaskIntentOrPrompt(raw: String, norm: String): ChatRouteIntent? {
        if (Regex("^(?:افتح|شغل|تشغيل|فتح)\\s+(?:تطبيق\\s+|برنامج\\s+)?(?:ال)?(?:منبه|ساعة|الساعة)(?:\\s|$)").containsMatchIn(norm)) {
            return null
        }
        // v1.0.27 (116): a batch command («… 8 و… 10») splits into N
        // reminders before the single-reminder path below.
        splitBatchReminder(raw)?.let { return it }
        // v1.0.27 (114 + 119): detection regexes built from the single
        // source lists above — the pattern strings are identical to
        // the old literals.
        val isReminder = Regex("(?:${reminderVerbAlternatives.joinToString("|")})").containsMatchIn(norm)
        val isAlarm = Regex("(?:${alarmVerbAlternatives.joinToString("|")})").containsMatchIn(norm)
        val isTask = Regex("(?:${taskVerbAlternatives.joinToString("|")})").containsMatchIn(norm)

        if (!isReminder && !isAlarm && !isTask) return null

        val taskType = when {
            isAlarm -> AgentTaskType.ALARM
            isTask && !isReminder -> AgentTaskType.TASK
            else -> AgentTaskType.REMINDER
        }

        val (delayMinutes, parsedHour, parsedMinute) = parseReminderTiming(norm)
        // v1.0.29 (153): «بكرا / غداً / tomorrow» — يوم الغد لا اليوم.
        // (قبلها كان «tomorrow at H» يُقبل كـ «at H» بلا تاريخ —
        // انظر قيد BUILD §3 في 1.0.28.)

        val extracted = extractTaskTitleRaw(raw)
        if (extracted.isBlank() && delayMinutes == null && parsedHour == null) {
            return ChatRouteIntent.PromptReminderDetails
        }

        // v1.0.28 (129): the raw fallback keeps the time in the
        // title (as the Arabic bare-alarm case does — «منبه الساعة 7»
        // is the raw command, locked by test); it only drops a bare
        // am/pm marker, the N-QA7 junk fragment («am» as a title).
        // `\\b` is safe here: it is ASCII-only and «am»/«pm» are ASCII.
        val cleanTitle = extracted.ifBlank {
            raw.trim()
                .replace(Regex("\\b(?:am|pm)\\b", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s+"), " ")
                .trim()
                .ifBlank { raw.trim() }
        }
        return ChatRouteIntent.CreateTaskOrReminder(
            title = cleanTitle,
            taskType = taskType,
            delayMinutes = delayMinutes,
            hour = parsedHour,
            minute = parsedMinute,
            dayOffset = detectTomorrowOffset(norm)
        )
    }

    /**
     * v1.0.29 (153): كشف يوم الغد في النص المطبَّع — 1 إن ورد
     * «بكرا/بكره/بكرة/غدا/غداً/tomorrow»، وإلا 0. التطبيع يزيل
     * التنوين («غداً»→«غدا») ويوحّد الألف، لذا تُفحص الصيغتان.
     * يعمل على المسار المفرد وعلى كل بند في الدفعات.
     */
    internal fun detectTomorrowOffset(norm: String): Int {
        // Whole-word only (start/space before, space/end after) —
        // «الغداء» (lunch) must never count as «غدا» (tomorrow).
        return if (
            Regex("(?:^|\\s)(?:بكرا|بكره|بكرة|غدا|غداً|tomorrow)(?=\\s|$)").containsMatchIn(norm)
        ) {
            1
        } else {
            0
        }
    }

    /**
     * v1.0.28 (128/134): the upper delay bound — 5 years in minutes
     * (the researcher's example bound, RESEARCH-1.0.28 §6-134). Any
     * plausible «بعد N ساعة» request is far below it (1000 hours =
     * 60,000 minutes); anything above it is clamped to the bound,
     * never wrapped into a negative (134) and never silently dropped
     * to a timeless reminder (128c). Internal so the tests can assert
     * the clamp value.
     */
    internal const val MAX_DELAY_MINUTES: Int = 2_628_000

    /**
     * v1.0.28 (128/134): clamp a parsed delay count to [1, bound].
     * The raw count is clamped BEFORE multiplying by the unit, so the
     * multiply itself can never overflow — not in Int (the 134 bug:
     * 40,000,000 hours × 60 wrapped to −1,894,967,296 minutes, and
     * computeDueMillis then returned a past time that fired at once)
     * and not in Long (a 19-digit count would overflow even Long). A
     * digit string too long for Long is certainly above the bound, so
     * it clamps to the bound instead of parsing to null. Zero stays 1
     * (the pre-existing «بعد 0 دقائق» → 1 behaviour).
     */
    private fun clampDelayMinutes(rawDigits: String, minutesPerUnit: Long): Int {
        val maxUnits = MAX_DELAY_MINUTES.toLong() / minutesPerUnit
        val units = rawDigits.toLongOrNull()?.coerceIn(1L, maxUnits) ?: maxUnits
        return (units * minutesPerUnit).toInt()
    }

    /**
     * v1.0.27 (116): the relative-delay / clock-time parse shared by
     * the single-reminder path above and the batch-clause parse —
     * extracted verbatim (same regexes, same order, same clamps), so
     * the single path behaves exactly as before. `allowBareTrailingHour`
     * is batch-only: a trailing bare number in a batch clause is the
     * hour («بالدواء 8» = at 8); the single path deliberately has no
     * such rule (there a bare number is usually a quantity).
     */

    /** 1.1.19: ساعة مكتوبة بالكلمات («عالسبعة»/«الساعة سبعة»/«على التمانية»). */
    internal fun wordHourMatch(norm: String): Int? {
        val words = mapOf(
            "واحدة" to 1, "وحده" to 1, "تنتين" to 2, "ثنتين" to 2, "اتنين" to 2,
            "تلاتة" to 3, "ثلاثة" to 3, "اربعة" to 4, "أربعة" to 4, "خمسة" to 5,
            "ستة" to 6, "سبعة" to 7, "تمانية" to 8, "ثمانية" to 8, "تسعة" to 9,
            "عشرة" to 10, "حداش" to 11, "احد عشر" to 11, "اتناشر" to 12, "اثنا عشر" to 12
        )
        val m = Regex(
            "(?:عال|على\\s+ال|الساعة\\s+|ساعة\\s+)(" +
                words.keys.joinToString("|") + ")(?=\\s|$)"
        ).find(norm) ?: return null
        return words[m.groupValues[1]]
    }

    private fun parseReminderTiming(
        norm: String,
        allowBareTrailingHour: Boolean = false
    ): Triple<Int?, Int?, Int?> {
        // استخراج تأخير نسبي: «بعد 10 دقائق» أو «بعد ساعة» أو «بعد ساعتين»
        var delayMinutes: Int? = null
        val minsMatch = Regex("بعد\\s+(\\d+)\\s*(?:دقيقة|دقائق|دقيق[ةه]|min)").find(norm)
        val hoursMatch = Regex("بعد\\s+(\\d+)\\s*(?:ساعة|ساعات|hour)").find(norm)
        // v1.0.28 (129): bounded English delay — "in N minutes/hours".
        // Arabic takes precedence when both match (first match wins).
        val enMinsMatch = Regex("in\\s+(\\d+)\\s*(?:minutes?|mins?)").find(norm)
        val enHoursMatch = Regex("in\\s+(\\d+)\\s*(?:hours?|hrs?)").find(norm)
        when {
            minsMatch != null -> delayMinutes = clampDelayMinutes(minsMatch.groupValues[1], 1L)
            hoursMatch != null -> delayMinutes = clampDelayMinutes(hoursMatch.groupValues[1], 60L)
            enMinsMatch != null -> delayMinutes = clampDelayMinutes(enMinsMatch.groupValues[1], 1L)
            enHoursMatch != null -> delayMinutes = clampDelayMinutes(enHoursMatch.groupValues[1], 60L)
            norm.contains("بعد نصف ساعة") -> delayMinutes = 30
            norm.contains("بعد ربع ساعة") -> delayMinutes = 15
            norm.contains("بعد ساعة") -> delayMinutes = 60
            norm.contains("بعد ساعتين") -> delayMinutes = 120
            norm.contains("بعد دقيقة") -> delayMinutes = 1
            norm.contains("in an hour") -> delayMinutes = 60
            norm.contains("in a minute") -> delayMinutes = 1
        }
        // v1.0.28 (128b): a NEGATIVE delay («بعد -5 دقائق») matches no
        // branch above — the `\\d+` needs digits, not a minus sign —
        // so delay stays null ("treat as no delay"). The title is
        // fixed separately in extractTaskTitleRaw, which strips the
        // whole negative phrase instead of mangling it.

        // استخراج وقت محدد: «7:30» أو «الساعة 8» أو «الساعة 19:00»
        var parsedHour: Int? = null
        var parsedMinute: Int? = null
        // v1.0.28 (129): the am/pm marker captured with an English
        // time, if any — used for the 12-hour adjustment below instead
        // of the substring `contains("am"/"pm")`, which also matches
        // unrelated words («I am…»).
        var hourAmPm: String? = null
        if (delayMinutes == null) {
            val hhmmMatch = Regex("(?:الساعة\\s*)?(\\d{1,2}):(\\d{2})").find(norm)
            val hourOnlyMatch = Regex("الساعة\\s*(\\d{1,2})(?:\\s|$)").find(norm)
            // v1.0.28 (129): bounded English clock — "at H[:MM] [am|pm]"
            // ("tomorrow at H" matches here on its "at H"; the intent
            // carries no date, so "tomorrow" is accepted as "at H" —
            // see the limitation note in BUILD §3) and a bare "H am/pm"
            // ("set alarm 7 am"). `\\b` is safe: «at»/«am»/«pm» are
            // ASCII, and it keeps "at" from matching inside "cat".
            val enAtMatch = Regex("\\bat\\s+(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?").find(norm)
            val enAmPmMatch = Regex("\\b(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)").find(norm)
            if (hhmmMatch != null) {
                parsedHour = hhmmMatch.groupValues[1].toIntOrNull()
                parsedMinute = hhmmMatch.groupValues[2].toIntOrNull()
            } else if (hourOnlyMatch != null) {
                parsedHour = hourOnlyMatch.groupValues[1].toIntOrNull()
                parsedMinute = 0
            } else if (wordHourMatch(norm) != null) {
                // 1.1.19: ساعة بالكلمات بالعامية («عالسبعة»، «الساعة سبعة»)
                parsedHour = wordHourMatch(norm)
                parsedMinute = 0
            } else if (enAtMatch != null) {
                parsedHour = enAtMatch.groupValues[1].toIntOrNull()
                parsedMinute = enAtMatch.groupValues[2].toIntOrNull() ?: 0
                hourAmPm = enAtMatch.groupValues[3].ifBlank { null }
            } else if (enAmPmMatch != null) {
                parsedHour = enAmPmMatch.groupValues[1].toIntOrNull()
                parsedMinute = enAmPmMatch.groupValues[2].toIntOrNull() ?: 0
                hourAmPm = enAmPmMatch.groupValues[3]
            } else if (allowBareTrailingHour) {
                // v1.0.27 (116): a trailing bare number in a batch
                // clause is the hour («بالدواء 8» = at 8).
                val bareHour = Regex("(\\d{1,2})\\s*$").find(norm)
                if (bareHour != null) {
                    parsedHour = bareHour.groupValues[1].toIntOrNull()
                    parsedMinute = 0
                }
            }

            if (parsedHour != null) {
                // v1.0.29 (156): the am/pm fallback used to be a bare
                // contains("am"/"pm") — it fired inside unrelated words
                // («I am…», «sample», «camp»). Word boundaries now:
                // only a standalone «am» / «pm» counts.
                val hasPmWord = Regex("\\bpm\\b").containsMatchIn(norm)
                val hasAmWord = Regex("\\bam\\b").containsMatchIn(norm)
                val isPm = hourAmPm == "pm" || norm.contains("مساء") || norm.contains("عصرا") || norm.contains("ليلا") || hasPmWord
                val isAm = hourAmPm == "am" || norm.contains("صباحا") || norm.contains("فجرا") || hasAmWord
                if (isPm && parsedHour in 1..11) parsedHour += 12
                if (isAm && parsedHour == 12) parsedHour = 0
                // v1.0.28 (128e): an invalid clock time is not a time
                // at all — drop BOTH halves together, never a
                // half-parsed pair. («الساعة 25» used to leave minute
                // 0 behind; «الساعة 7:99» used to keep hour 7 with
                // minute null.)
                if (parsedHour !in 0..23 || (parsedMinute ?: 0) !in 0..59) {
                    parsedHour = null
                    parsedMinute = null
                }
            }
        }
        return Triple(delayMinutes, parsedHour, parsedMinute)
    }

    // v1.0.27 (116): at most 5 reminders from one batch command — a
    // safety bound, not a silent drop (clauses past the cap are
    // reported as failed; see splitBatchReminder).
    private const val MAX_BATCH_REMINDERS = 5

    /**
     * v1.0.27 (116/item 108): split a batch-reminder command
     * («ذكّرني بالدواء 8 وبالاجتماع 10») into N (title, time) pairs.
     * Returns null when this is NOT a batch — the single-reminder path
     * below handles it exactly as before. A batch needs a reminder
     * verb at the START — including the bare verbs «تذكير»/«منبه»
 * (fix round NB-8: «تذكير الدواء 8 وبالاجتماع 10» is a batch too;
 * a single bare-verb reminder is unchanged — the batch still needs
 * two usable clauses) — (so a non-reminder command that merely mentions
     * times is never hijacked) and at least TWO usable clauses; a
     * clause is usable only when it has both a real title and a time
     * (delay, clock time, or trailing bare hour). Clauses that fail
     * either check are reported in `failed`, never silently dropped —
     * and neither are clauses past the cap of 5: they are reported
     * with the cap as the reason. More than 5 usable clauses still
     * creates the first 5; the cap is a safety bound, not a silent
     * drop. A command whose clauses are mostly time-less («ذكّرني
     * بالدواء والماء بعد 10 دقائق») is not a batch at all: only one
     * clause has a time, so the single path keeps the whole title.
     */
    internal fun splitBatchReminder(raw: String): ChatRouteIntent.CreateMultipleTasksOrReminders? {
        val norm = normalizeDigitsAndArabic(raw).lowercase()
        if (!Regex("^(?:من فضلك\\s+)?(?:ذكرني|فكرني|فيقني|صحيني|نبهني|تذكير|منبه|اضبط تذكير|انشئ تذكير|remind me)").containsMatchIn(norm)) {
            return null
        }
        val segments = raw.split(Regex("\\s+و\\s*")).map { it.trim() }.filter { it.isNotBlank() }
        if (segments.size < 2) return null
        val parsed = segments.map { parseBatchClause(it) }
        val usable = parsed.filterIsInstance<BatchClauseParsed.Usable>()
        if (usable.size < 2) return null
        val created = usable.take(MAX_BATCH_REMINDERS).map {
            ChatRouteIntent.BatchReminderItem(
                title = it.title,
                taskType = it.taskType,
                delayMinutes = it.delayMinutes,
                hour = it.hour,
                minute = it.minute,
                dayOffset = it.dayOffset
            )
        }
        val failed = parsed.filterIsInstance<BatchClauseParsed.Unusable>().map {
            ChatRouteIntent.BatchReminderFailure(
                segmentText = it.segmentText,
                reasonAr = it.reasonAr
            )
        } + usable.drop(MAX_BATCH_REMINDERS).map {
            ChatRouteIntent.BatchReminderFailure(
                segmentText = it.segmentText,
                reasonAr = "أكثر من $MAX_BATCH_REMINDERS تذكيرات في أمر واحد"
            )
        }
        return ChatRouteIntent.CreateMultipleTasksOrReminders(items = created, failed = failed)
    }

    private sealed interface BatchClauseParsed {
        data class Usable(
            val segmentText: String,
            val title: String,
            val taskType: AgentTaskType,
            val delayMinutes: Int?,
            val hour: Int?,
            val minute: Int?,
            /** v1.0.29 (153): إزاحة الأيام — 0 اليوم، 1 غداً. */
            val dayOffset: Int = 0
        ) : BatchClauseParsed

        data class Unusable(
            val segmentText: String,
            val reasonAr: String
        ) : BatchClauseParsed
    }

    private fun parseBatchClause(segment: String): BatchClauseParsed {
        val segNorm = normalizeDigitsAndArabic(segment).lowercase()
        val title = extractTaskTitleRaw(segment)
        if (title.isBlank()) {
            return BatchClauseParsed.Unusable(segment, "بلا عنوان واضح")
        }
        val (delayMinutes, hour, minute) = parseReminderTiming(segNorm, allowBareTrailingHour = true)
        if (delayMinutes == null && hour == null) {
            return BatchClauseParsed.Unusable(segment, "بلا وقت واضح")
        }
        val taskType = when {
            Regex("(?:${alarmVerbAlternatives.joinToString("|")})").containsMatchIn(segNorm) -> AgentTaskType.ALARM
            Regex("(?:${taskVerbAlternatives.joinToString("|")})").containsMatchIn(segNorm) &&
                !Regex("(?:${reminderVerbAlternatives.joinToString("|")})").containsMatchIn(segNorm) -> AgentTaskType.TASK
            else -> AgentTaskType.REMINDER
        }
        return BatchClauseParsed.Usable(
            segment, title, taskType, delayMinutes, hour, minute,
            dayOffset = detectTomorrowOffset(segNorm)
        )
    }

    private fun extractTaskTitleRaw(raw: String): String {
        // v1.0.27 (113/NB-9): normalise a COPY for the verb-prefix
        // match only, and strip the verb from the RAW text — the old
        // code normalised the whole string first, so the saved title
        // itself was rewritten («صلى»→«صلي», «أحمد»→«احمد»,
        // Eastern digits→Latin). The index map says, for every
        // character of the normalised copy, which raw character it
        // came from; the verb match ends at normalised index m, so the
        // raw prefix to strip ends one past the raw index of
        // normalised[m-1] (dropped marks inside the span — a tanwin
        // after «منبها», a tatweel inside «ذكّرني» — are inside the
        // stripped prefix by construction). The remainder is then
        // light-cleaned (noise marks only, letters/digits as typed)
        // before the time-phrase strips, which keep their old
        // behaviour (including the pre-existing bare-digit eating).
        // The verb list itself is the single-source strip list (114 +
        // 119): every detection verb plus the prefix forms, tanwin
        // variants longest-first.
        val (cleaned, indexMap) = normalizeWithIndexMap(raw)
        val verbMatch = taskTitleStripRegex.find(cleaned)
        var remainder = raw
        if (verbMatch != null && verbMatch.range.last >= 0) {
            val rawEnd = indexMap[verbMatch.range.last] + 1
            remainder = if (rawEnd < raw.length) raw.substring(rawEnd) else ""
        }
        return lightCleanTitleBody(remainder)
            .replace(Regex("(?:بعد\\s+[\\d٠-٩]+\\s*(?:دقيقة|دقائق|ساعة|ساعات)|بعد\\s+(?:نصف ساعة|ربع ساعة|ساعة|ساعتين|دقيقة))"), "")
            // v1.0.28 (128b): strip a NEGATIVE delay phrase whole
            // («بعد -5 دقائق») — otherwise the clock strip below eats
            // the «5» and the leading-«ب» strip eats the «ب» of «بعد»,
            // leaving the mangled «عد -دقائق …».
            .replace(Regex("بعد\\s+-\\s*[\\d٠-٩]+\\s*(?:دقيقة|دقائق|ساعة|ساعات)"), "")
            // v1.0.29 (153): strip the tomorrow marker («بكرا/بكره/
            // بكرة/غدا/غداً/tomorrow») — BEFORE the leading-«ب» strip
            // below, which would otherwise eat the «ب» of «بكرا» and
            // leave the mangled «كرا …» in the title. Whole-word only
            // (start/space before, space/end after) so «الغداء» is
            // never touched.
            .replace(Regex("(?:^|\\s)(?:بكرا|بكره|بكرة|غدا|غداً|tomorrow)(?=\\s|$)", RegexOption.IGNORE_CASE), "")
            // v1.0.28 (129): strip bounded English time phrases — the
            // delay ("in N minutes/hours", "in an hour", "in a
            // minute"), the clock ("[tomorrow] at H[:MM] [am|pm]") and
            // a bare "H[:MM] am/pm". IGNORE_CASE: the remainder is RAW
            // text, not the lowercased norm.
            .replace(Regex("in\\s+[\\d٠-٩]+\\s*(?:minutes?|mins?|hours?|hrs?)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("in\\s+(?:an\\s+hour|a\\s+minute)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("(?:tomorrow\\s+)?at\\s+[\\d٠-٩]{1,2}(?::[\\d٠-٩]{2})?\\s*(?:am|pm)?", RegexOption.IGNORE_CASE), "")
            .replace(Regex("[\\d٠-٩]{1,2}(?::[\\d٠-٩]{2})?\\s*(?:am|pm)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("(?:على\\s+|في\\s+)?(?:الساعة\\s*)?[\\d٠-٩]{1,2}(?::[\\d٠-٩]{2})?\\s*(?:صباحاً|صباحا|مساءً|مساء|فجراً|فجرا|عصراً|عصرا|ليلاً|ليلا)?"), "")
            .replace(Regex("(?:عال|على\\s+ال|الساعة\\s+)(?:واحدة|وحده|تنتين|ثنتين|اتنين|تلاتة|ثلاثة|اربعة|خمسة|ستة|سبعة|تمانية|ثمانية|تسعة|عشرة|حداش|اتناشر)"), "")
            .trim()
            // v1.0.28 (128a): strip the leading «و» left when two delay
            // phrases were joined by it («… بعد 10 دقائق وبعد 20 دقيقة
            // …» → «و اشرب الماء»). Only «و» + whitespace — never an
            // attached «و» (a title may genuinely start with a
            // و-initial word such as «وليد»).
            .replace(Regex("^و\\s+"), "")
            // v1.0.28 (129): strip the English infinitive marker left
            // after the delay phrase («in 10 minutes to drink water»
            // → «to drink water» → «drink water»).
            .replace(Regex("^to\\s+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^ب\\s*(?=\\S)"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun isPhoneUsageCommand(
        norm: String,
        knownAppNames: List<String>
    ): Boolean {
        val phoneActionVerbs = listOf(
            Regex("(?:^|\\s)(?:افتح|شغل|ابحث|دور\\s+علي|دورلي|فتش|اضغط|اكبس|دوس|انقر|مرر|اسحب|نزل\\s+لتحت|انزل\\s+لتحت|طلع\\s+لفوق|تصفح|اضبط|فعل|عطل|اوقف|ثبت|انقل|اخف|اخفاء|صنف|تصنيف|ارفع|اخفض|خفض|زد|نقص|كتم|اكتم|اقفل|اغلق|سكر|اتصل\\s+ب|حاكي|احكي\\s+مع|علي\\s+(?:صوت|الصوت)|وطي\\s+(?:صوت|الصوت)|صور\\s+الشاشة|خد\\s+سكرين|(?:كبر|صغر)\\s+(?:خط|الخط)|رجعني\\s+(?:للشاشة\\s+الرئيسية|للرئيسية|لورا)|روح\\s+عالرئيسية|(?:(?:و)?ارسل(?:ها|ه)?|ابعت(?:ها|ه)?)\\s+(?:رسالة|واتساب|في|علي|عبر|ل|بـ?)|اكتب\\s+رسالة|جرب\\s+(?:تطبيق|التطبيق|برنامج)|افحص\\s+(?:تطبيق|التطبيق|الشاشة)|لخص\\s+(?:تطبيق|التطبيق|الشاشة)|اقرا\\s+(?:تطبيق|التطبيق|الشاشة|شاشتي))"),
            Regex("(?:رتب|نظم|تنظيم)\\s+(?:تطبيقات|التطبيقات|تطبيقاتي|العابي|الالعاب|مجلد|المجلدات|الشاشة)"),
            Regex("(?:اكتب|ادخل)\\s+(?:في|داخل)\\s+(?:حقل|مربع|التطبيق|الشاشة)"),
            Regex("\\b(?:open|launch|search\\s+(?:in|on|for)|turn\\s+(?:on|off)|enable|disable|toggle|tap|click|swipe|scroll|arrange|organize\\s+apps|send\\s+message|set\\s+alarm)\\b", RegexOption.IGNORE_CASE)
        )
        if (phoneActionVerbs.any { it.containsMatchIn(norm) }) {
            return true
        }

        // v1.0.18-fix: سؤال معلوماتي («ما هو السطوع؟») ليس أمر تحكم بالجهاز —
        // كلمات التحكم (السطوع/الصوت/بلوتوث...) كانت تطابق السؤال قبل فحص
        // السؤال أدناه، فيُوجَّه لخطة تنفيذ بدل المحادثة. يُفحص السؤال هنا
        // أولاً وتُستثنى منه كلمات التحكم فقط؛ أفعال التنفيذ أعلاه لا تطابق
        // صيغ الأسئلة أصلاً. ملاحظة: الحد `(?:\s|$)` بدل `\b` عمداً — فـ
        // `\b` في Kotlin/Java حدود ASCII فقط ولا يطابق بعد كلمة عربية
        // (لهذا كان فحص السؤال الأصلي يعيد false دائماً للعربية).
        val isInformationalQuestion = isInformationalQuestionAr(norm)

        val deviceControlKeywords = listOf(
            Regex("(?:واي\\s*فاي|بلوتوث|السطوع|سطوع\\s*الشاشة|مستوي\\s*الصوت|صوت\\s*(?:الجهاز|الهاتف)|وضع\\s*الطيران|الكشاف|اعدادات\\s*(?:الجهاز|الهاتف|النظام)|\\bwifi\\b|\\bbluetooth\\b|\\bbrightness\\b|\\bvolume\\b|\\bflashlight\\b)")
        )
        if (!isInformationalQuestion && deviceControlKeywords.any { it.containsMatchIn(norm) }) {
            return true
        }

        if (!isInformationalQuestion) {
            if (com.example.organizer.AppNameMatcher.mentionsKnownApp(norm, knownAppNames)) {
                return true
            }
        }

        return false
    }

    private fun detectLocalToggleWifiIntent(raw: String, norm: String): ChatRouteIntent.LocalToggleWifi? {
        val isInformationalQuestion = isInformationalQuestionAr(norm)
        if (isInformationalQuestion) return null

        val hasWifiWord = Regex("(?:واي\\s*فاي|\\bwi-?fi\\b)").containsMatchIn(norm)
        if (!hasWifiWord) return null

        val compoundMarkers = listOf("وابحث", "وارسل", "وابعت", "واضغط", " ثم ", " وبعد", " بلوتوث")
        if (compoundMarkers.any { norm.contains(it) }) return null

        val enableVerbs = Regex("(?:شغل|افتح|فعل|تشغيل|تفعيل|turn\\s+on|enable|open)")
        val disableVerbs = Regex("(?:اطفئ|اطفاء|طفي|اغلق|ايقاف|عطل|تعطيل|سكر|turn\\s+off|disable)")
        val enableHint = when {
            disableVerbs.containsMatchIn(norm) -> false
            enableVerbs.containsMatchIn(norm) -> true
            else -> null
        }
        return ChatRouteIntent.LocalToggleWifi(enableHint = enableHint, rawCommand = raw)
    }

    /**
     * كشف أمر السطوع محلياً (v1.0.18): «سطوع 70%»، «اضبط السطوع على 80
     * بالمئة»، «ارفع/خفف السطوع».
     * الصيغ المركبة («... ثم افتح ...») والأسئلة المعلوماتية («ما هو
     * السطوع؟») تُترك لمسار Gemini/المحادثة. «ارفع مستوى الصوت» لا يطابق
     * هنا عمداً (parseBrightnessDelta يشترط كلمة «سطوع»).
     */
    private fun detectLocalSetBrightnessIntent(raw: String, norm: String): ChatRouteIntent.LocalSetBrightness? {
        val isInformationalQuestion = isInformationalQuestionAr(norm)
        if (isInformationalQuestion) return null

        val compoundMarkers = listOf("وابحث", "وارسل", "واضغط", " ثم ", " وبعد", " وافتح")
        if (compoundMarkers.any { norm.contains(it) }) return null

        val percent = parseBrightnessPercent(norm)
        if (percent != null) {
            return ChatRouteIntent.LocalSetBrightness(
                targetPercent = percent,
                deltaPercent = null,
                rawCommand = raw
            )
        }
        val delta = parseBrightnessDelta(norm) ?: return null
        return ChatRouteIntent.LocalSetBrightness(
            targetPercent = null,
            deltaPercent = delta,
            rawCommand = raw
        )
    }

    /**
     * كشف طلب معلومات تطبيق / مسح كاش محلياً (v1.0.18): «امسح كاش واتساب»،
     * «امسح ذاكرة التخزين المؤقت لتطبيق فيسبوك»، «افتح معلومات تطبيق X».
     * بلا تطبيق محدد («امسح الكاش» وحدها) يعيد null فتتولاها إدارة الملفات
     * أو المحادثة؛ والأسئلة المعلوماتية («ما هي ذاكرة التخزين المؤقت؟»)
     * والمركبة تُترك لمسارها المعتاد.
     */
    private fun detectLocalOpenAppInfoIntent(raw: String, norm: String): ChatRouteIntent.LocalOpenAppInfo? {
        val isInformationalQuestion = isInformationalQuestionAr(norm)
        if (isInformationalQuestion) return null

        val compoundMarkers = listOf("وابحث", "وارسل", "واضغط", " ثم ", " وبعد", " وافتح")
        if (compoundMarkers.any { norm.contains(it) }) return null

        val target = extractAppInfoTarget(norm) ?: return null
        return ChatRouteIntent.LocalOpenAppInfo(appQuery = target, rawCommand = raw)
    }

    /**
     * كشف أمر وضع الرنين محلياً (v1.0.17): «اكتم صوت الهاتف»، «ضع الهاتف
     * على الصامت/الاهتزاز»، «رجّع الصوت عادي».
     * «ارفع/اخفض الصوت» مستوى صوت وسائط وليس وضع رنين — لا يطابق هنا عمداً
     * (parseRingerMode لا يعرفهما)، فيسقطان على مسار Gemini المعتاد.
     * الأوامر المركبة («... ثم افتح ...») تُترك لمخطط Gemini بدل التنفيذ المحلي.
     */
    private fun detectLocalSetRingerModeIntent(raw: String, norm: String): ChatRouteIntent.LocalSetRingerMode? {
        val isInformationalQuestion = isInformationalQuestionAr(norm)
        if (isInformationalQuestion) return null

        val compoundMarkers = listOf("وابحث", "وارسل", "واضغط", " ثم ", " وبعد", " وافتح")
        if (compoundMarkers.any { norm.contains(it) }) return null

        val mode = parseRingerMode(norm) ?: return null
        return ChatRouteIntent.LocalSetRingerMode(mode = mode, rawCommand = raw)
    }

    private fun detectLocalDialPhoneIntent(raw: String, norm: String): ChatRouteIntent.LocalDialPhone? {
        val normMatch = Regex(
            "^(?:من\\s+فضلك\\s+)?(?:اتصل\\s+(?:بـ?|علي|على)?|مكالمة\\s+(?:مع|الي|لـ?)?|دق\\s+(?:علي|على)?|اجر(?:ي)?\\s+مكالمة\\s*(?:مع|الي)?|\\bcall\\b|\\bdial\\b)\\s*(.+)$",
            RegexOption.IGNORE_CASE
        ).find(norm) ?: return null

        val rawMatch = Regex(
            "^(?:من\\s+فضلك\\s+)?(?:اتصل\\s+(?:بـ?|علي|على)?|مكالمة\\s+(?:مع|إلي|الي|لـ?)?|دق\\s+(?:علي|على)?|أجر(?:ي)?|اجر(?:ي)?\\s+مكالمة\\s*(?:مع|إلي|الي)?|\\bcall\\b|\\bdial\\b)\\s*(.+)$",
            RegexOption.IGNORE_CASE
        ).find(raw)

        val target = rawMatch?.groupValues?.get(1)?.trim() ?: normMatch.groupValues[1].trim()
        if (target.isBlank()) return null

        val digitsOnly = target.replace(Regex("[^+0-9]"), "")
        val phoneNumber = digitsOnly.takeIf { it.count { c -> c.isDigit() } >= 3 }
        return ChatRouteIntent.LocalDialPhone(
            targetQuery = target,
            phoneNumber = phoneNumber,
            rawCommand = raw
        )
    }

    private fun detectLocalOpenAppIntent(raw: String, norm: String): ChatRouteIntent.LocalOpenApp? {
        val compoundMarkers = listOf(
            "وابحث", "وارسل", "واكتب", "واضغط", "وانقر", " ثم ", "وبعدها", " و ", " عن "
        )
        if (compoundMarkers.any { norm.contains(it) }) return null

        val match = Regex(
            "^(?:(?:من\\s+فضلك|بدي|هلأ|هلا)\\s+)?(?:افتح|شغل|تشغيل|فتح|افتحي|شغلي|\\bopen\\b|\\blaunch\\b)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        ).find(norm) ?: return null

        val rawTarget = match.groupValues[1]
            .replace(Regex("^(?:تطبيق|برنامج|لعبة|لعبه|app|game)\\s+"), "")
            .replace(Regex("[؟?.!]+$"), "")
            .trim()
        if (rawTarget.isBlank()) return null

        // تجنّب التقاط طلبات الإشعارات أو الشاشة أو السجل العامة
        val excludedTargets = listOf("شاشتي", "الشاشة", "السجل", "الملفات", "المجلدات", "سلة المهملات")
        if (excludedTargets.any { rawTarget.contains(it) }) return null

        return ChatRouteIntent.LocalOpenApp(
            appQuery = rawTarget,
            rawCommand = raw
        )
    }

    /**
     * FIX ROUND 1 (D4): يجرّد علامات التنصيص العربية «» والإنجليزية "" و''
     * من الاسم المستخرج — الاقتباس لا يطابق نص الزر على الشاشة ولا بحث
     * المتجر، فيفشل النقر والبحث به.
     */
    private fun stripQuotes(value: String): String {
        val quoteChars = setOf('«', '»', '“', '”', '‘', '’', '"', '\'', '`')
        return value.filterNot { it in quoteChars }.trim()
    }

    /** أدب الطلب اللاحق الذي يلوّث الاسم إن بقي في آخره (D3). */
    private val TRAILING_POLITENESS_REGEX = Regex(
        "\\s+(?:من\\s+فضلكم?|لو\\s+سمحت(?:م)?|رجاء[\\u064B]?|فضلا[\\u064B]?|إذا\\s+سمحت|ان\\s+سمحت|إن\\s+سمحت|بعد\\s+إذنك|من\\s+بعد\\s+إذنك)\\s*$"
    )

    /** «لي» البادئة (D1) — مع صيغة «لـ» الملصقة. */
    private val LEADING_LI_REGEX = Regex("^(?:لي\\s+|لـ)")

    /** اسم جنس بادئ («تطبيق»/«التطبيق»/«البرنامج»/«لعبة»…) — ضجيج لا اسم (D2). */
    private val LEADING_APP_WORD_REGEX = Regex("^(?:ال)?(?:تطبيق|برنامج|لعبة|لعبه)\\s+")

    /**
     * ينظّف هدف التثبيت المستخرج (FIX ROUND 1، D1–D5):
     * - يجرّد التنصيص (D4) وعلامات الترقيم الختامية؛
     * - يحذف أدب الطلب اللاحق «من فضلك»/«لو سمحت»/«رجاءً»… (D3)؛
     * - يحذف «لي» البادئة (D1) واسم الجنس البادئ بصيغتيه «تطبيق» و
     *   «التطبيق» (D2) — بالتكرار حتى الثبات («لي التطبيق الفلاني» →
     *   «الفلاني»)؛
     * - يحذف «لي» اللاحقة («ثبّت واتساب لي» → «واتساب») و«من المتجر».
     * قد يعيد سلسلة فارغة — على المتصل رفضها (D5).
     */
    private fun cleanInstallTarget(rawTarget: String): String {
        var target = stripQuotes(rawTarget)
            .replace(Regex("[؟?.!]+$"), "")
            .trim()
        var previous: String
        do {
            previous = target
            target = target.replace(TRAILING_POLITENESS_REGEX, "").trim()
        } while (target != previous)
        do {
            previous = target
            target = target
                .replace(LEADING_LI_REGEX, "")
                .replace(LEADING_APP_WORD_REGEX, "")
                .trim()
        } while (target != previous)
        target = target
            .replace(Regex("\\s+لي\\s*$"), "")
            .replace(Regex("\\s+(?:من\\s+المتجر|من\\s+متجر\\s+بلاي|من\\s+play\\s+store)\\s*$"), "")
            .trim()
        return stripQuotes(target).replace(Regex("[؟?.!]+$"), "").trim()
    }

    /** هل الهدف المنظَّف ضجيج لا يسمّي تطبيقاً («التطبيق»/«لي»/«تحديثات»…)؟ (D5) */
    private fun isInstallNoiseTarget(target: String): Boolean {
        // 1.1.19: «نزّل لتحت» تمرير بالعامية لا تثبيت تطبيق اسمه «لتحت»
        if (target.startsWith("لتحت") || target.startsWith("لفوق")) return true
        if (target.isBlank()) return true
        val norm = normalizeDigitsAndArabic(target)
        if (norm in setOf(
                "التطبيق", "البرنامج", "اللعبة", "اللعبه",
                "تطبيق", "برنامج", "لعبة", "لعبه", "لي", "هذا",
                "هذا التطبيق", "هذا البرنامج",
                "التطبيقات", "تطبيقات", "الالعاب", "التحديثات", "تحديثات"
            )
        ) return true
        return norm.contains("تحديث")
    }

    /** ينظّف تسمية زر/لعبة مستخرجة: تجريد التنصيص وحذف «زر»/«لعبة» البادئة (D4/D6/D7). */
    private fun cleanGameLabel(rawValue: String): String {
        var label = stripQuotes(rawValue).replace(Regex("[؟?.!]+$"), "").trim()
        var previous: String
        do {
            previous = label
            label = label
                .replace(Regex("^(?:ال)?زر\\s+"), "")
                .replace(Regex("^(?:ال)?(?:لعبة|لعبه)\\s+"), "")
                .trim()
        } while (label != previous)
        return stripQuotes(label).replace(Regex("[؟?.!]+$"), "").trim()
    }

    /** هل القيمة المنظَّفة وهمية («لعبة»/«زر» وحدهما لا يسمّيان شيئاً)؟ (D6/D7) */
    private fun isGameNoiseName(value: String): Boolean {
        val norm = normalizeDigitsAndArabic(value).trim()
        return norm.isBlank() || norm in setOf("لعبة", "لعبه", "اللعبة", "اللعبه", "زر", "الزر")
    }

    /**
     * كاشف أمر التثبيت (FIX ROUND 1، D1): بدائل «نزل لي»/«ثبّت لي»
     * قبل الفعل العاري — ترتيب التناوب في الـ regex كان يطابق «نزل»
     * أولاً فيبقى «لي» في الهدف. التنظيف في cleanInstallTarget حاجز
     * ثانٍ إن تغيّر الترتيب مستقبلاً.
     */
    private val installVerbRegex = Regex(
        "^(?:من\\s+فضلك\\s+)?(?:نزل لي|نزّل لي|ثبت لي|ثبّت لي|حمل لي|حمّل لي|نزل|نزّل|ثبت|ثبّت|حمل|حمّل|ركب|ركّب|\\binstall\\b|\\bdownload\\b)\\s+(?:تطبيق\\s+|برنامج\\s+|لعبة\\s+|لعبه\\s+)?(.+)$",
        RegexOption.IGNORE_CASE
    )

    /** كاشف أمر زر اللعبة — يُستخدم في الكشف وفي توضيح الأمر الناقص (D6/D7). */
    private val gameTaskRegex = Regex(
        "^(?:من\\s+فضلك\\s+)?(?:اضغط|انقر|دوس|\\btap\\b|\\bclick\\b)\\s+(?:زر\\s+|على\\s+زر\\s+|علي\\s+زر\\s+)?(.+?)\\s+(?:في|داخل|من)\\s+(?:لعبة\\s+|لعبه\\s+)?(.+)$",
        RegexOption.IGNORE_CASE
    )

    /**
     * توضيح أمر تثبيت بلا هدف حقيقي (FIX ROUND 1، D5): «ثبّت التطبيق» /
     * «ثبّت لي» / «نزل لي التطبيق» تطابق فعل التثبيت لكن هدفها المنظَّف
     * ضجيج — يعيد سؤال «أي تطبيق؟» الصريح بدل توجيهها للتثبيت. يعيد
     * null إن لم يكن الأمر أمر تثبيت أصلاً أو كان هدفه حقيقياً.
     */
    private fun bareInstallClarification(raw: String, norm: String): String? {
        val match = installVerbRegex.find(raw) ?: installVerbRegex.find(norm) ?: return null
        val target = cleanInstallTarget(match.groupValues[1])
        // 1.1.19: «نزّل لتحت» تمرير لا تثبيت ناقص — لا سؤال «أي تطبيق؟»
        if (target.startsWith("لتحت") || target.startsWith("لفوق")) return null
        if (!isInstallNoiseTarget(target)) return null
        return "أي تطبيق تريد تثبيته؟ لم تذكر اسم تطبيق — قل مثلاً «نزّل تطبيق واتساب»."
    }

    /**
     * توضيح أمر زر لعبة ناقص (FIX ROUND 1، D6/D7): زر بلا لعبة مسماة
     * («اضغط زر ابدأ في لعبة») أو لعبة بلا زر مسمّى («اضغط زر في لعبة
     * X») — يعيد السؤال الصريح المناسب. يعيد null إن لم يكن الأمر أمر
     * زر لعبة أصلاً أو كان مكتملاً.
     */
    private fun bareGameTaskClarification(raw: String, norm: String): String? {
        val match = gameTaskRegex.find(raw) ?: gameTaskRegex.find(norm) ?: return null
        val button = cleanGameLabel(match.groupValues[1])
        val game = cleanGameLabel(match.groupValues[2])
        val buttonNoise = isGameNoiseName(button)
        val gameNoise = isGameNoiseName(game)
        return when {
            buttonNoise && gameNoise -> "أي زر وفي أي لعبة؟"
            buttonNoise -> "أي زر تريد أن أضغطه في لعبة «$game»؟"
            gameNoise -> "في أي لعبة تريد أن أضغط زر «$button»؟"
            else -> null
        }
    }

    /**
     * كشف أمر تنزيل/تثبيت تطبيق محلياً (v1.0.23، بحث §6.2):
     * «نزّل تطبيق X» / «ثبّت تطبيق X» / «حمّل X» / «نزّل X» / «ثبّت X»
     * / «ثبّت com.example.app» / «ثبّت هذا التطبيق».
     * - حزمة صريحة (com.…‎) تُستخدم مباشرة — لا بحث ولا تخمين.
     * - اسم فقط → بحث المتجر + عرض النتائج على علي للاختيار (لا تثبيت
     *   تلقائي لأول نتيجة أبداً — بحث §5).
     * - «هذا التطبيق» → التثبيت من صفحة المتجر المفتوحة أمامه.
     * الأسئلة المعلوماتية («ما هو التثبيت؟») والمركبة («... ثم افتح ...»)
     * تُترك لمسارها المعتاد. «ثبّت تحديثات التطبيقات» ليست أمر تثبيت
     * لتطبيق محدد — تُترك لمسار Gemini.
     */
    private fun detectLocalInstallAppIntent(raw: String, norm: String): ChatRouteIntent.LocalInstallApp? {
        val isInformationalQuestion = isInformationalQuestionAr(norm)
        if (isInformationalQuestion) return null

        val compoundMarkers = listOf(" ثم ", " وبعد", " وافتح", " وابحث", " وارسل", " واضغط")
        if (compoundMarkers.any { norm.contains(it) }) return null

        // «ثبّت هذا التطبيق» / «نزّل هذا التطبيق» — من صفحة المتجر المفتوحة.
        // المطابقة على النص الخام أولاً (يحفظ صياغة علي كما قالها) ثم على
        // المطبَّع عند الحاجة — نفس نمط detectLocalDialPhoneIntent.
        val thisAppRegex = Regex(
            "^(?:من\\s+فضلك\\s+)?(?:نزل|نزّل|ثبت|ثبّت|حمل|حمّل|ركب|ركّب|install|download)\\s+(?:هذا\\s+)?(?:التطبيق|البرنامج|اللعبة|اللعبه)(?:\\s|$)",
            RegexOption.IGNORE_CASE
        )
        if ((thisAppRegex.containsMatchIn(raw) || thisAppRegex.containsMatchIn(norm)) &&
            (raw.contains("هذا التطبيق") || raw.contains("هذا البرنامج") ||
                raw.contains("هذه اللعبة") || raw.contains("هذه اللعبه") ||
                norm.contains("هذا التطبيق") || norm.contains("هذا البرنامج"))
        ) {
            return ChatRouteIntent.LocalInstallApp(
                appQuery = "هذا التطبيق",
                packageName = null,
                installThisOpenApp = true,
                rawCommand = raw
            )
        }

        val match = installVerbRegex.find(raw) ?: installVerbRegex.find(norm) ?: return null

        // FIX ROUND 1 (D1–D5): تنظيف مركزي للهدف (لي/ال/من فضلك/«») ثم
        // رفض الهدف الوهمي («التطبيق»/«لي» وحدهما) بدل توجيهه للتثبيت.
        val target = cleanInstallTarget(match.groupValues[1])
        if (isInstallNoiseTarget(target)) return null

        // حزمة صريحة تُستخدم مباشرة.
        val packageName = target.takeIf { isValidPackageName(it) }
        val appQuery = if (packageName != null) target else target
        return ChatRouteIntent.LocalInstallApp(
            appQuery = appQuery,
            packageName = packageName,
            installThisOpenApp = false,
            rawCommand = raw
        )
    }

    /**
     * كشف أمر زر مسمّى واحد في لعبة محلياً (v1.0.23 — الشريحة الصادقة):
     * «اضغط زر ابدأ في لعبة X» / «انقر زر العب في X» / «اضغط ابدأ في لعبة X».
     * يتطلب زراً مسمّى ولعبة مسماة معاً؛ بلا زر («العب اللعبة») يسلك مسار
     * اللعب العام، وبلا لعبة يُترك لمسار Gemini. الأوامر المركبة تُستثنى.
     */
    private fun detectLocalGameTaskIntent(raw: String, norm: String): ChatRouteIntent.LocalGameTask? {
        val compoundMarkers = listOf(" ثم ", " وبعد", " وافتح", " وابحث", " وارسل")
        if (compoundMarkers.any { norm.contains(it) }) return null

        // المطابقة على النص الخام أولاً ليبقى اسم الزر واللعبة كما قالهما علي
        // («ابدأ» لا «ابدا») — نفس نمط detectLocalDialPhoneIntent؛ والمطبَّع
        // احتياط عند اختلاف الهمزات في النطق الصوتي.
        val match = gameTaskRegex.find(raw) ?: gameTaskRegex.find(norm) ?: return null

        // FIX ROUND 1 (D4/D6/D7): تجريد التنصيص، ورفض القيم الوهمية —
        // «لعبة» وحدها ليست اسم لعبة و«زر» وحده ليس زراً.
        val buttonLabel = cleanGameLabel(match.groupValues[1])
        val gameQuery = cleanGameLabel(match.groupValues[2])
        if (isGameNoiseName(buttonLabel) || isGameNoiseName(gameQuery)) return null
        return ChatRouteIntent.LocalGameTask(
            gameQuery = gameQuery,
            buttonLabel = buttonLabel,
            rawCommand = raw
        )
    }

    /**
     * v1.0.22 (F3): كان هذا التنفيذ نسخة مكررة حرفياً من
     * BootRescheduleDecider.computeDueMillis (نفس الساعة/الدقيقة، نفس
     * الانقلاب للغد، نفس احتياط 10 دقائق) — فصار يستدعي القانوني وحده.
     * التوقيع العام لم يتغير (المتصل الوحيد: CommandsViewModel عند إنشاء
     * تذكير/مهمة). تغيير سلوكي واحد مقصود مع التوحيد (O3): ساعة/دقيقة
     * تساوي الآن تماماً تُطلق اليوم (الآن) بدل الغد.
     */
    fun computeDueMillis(
        delayMinutes: Int?,
        hour: Int?,
        minute: Int?,
        nowMillis: Long = System.currentTimeMillis(),
        dayOffset: Int = 0
    ): Long {
        return com.example.night.BootRescheduleDecider.computeDueMillis(
            hour = hour,
            minute = minute,
            nowMillis = nowMillis,
            delayMinutes = delayMinutes,
            dayOffset = dayOffset
        )
    }

    /**
     * Parses a JSON directive returned by Gemini during the general gameplay observe-and-act loop.
     */
    fun parseGameActionDecision(rawText: String): GameActionDecision {
        val cleaned = rawText
            .replace("```json", "")
            .replace("```", "")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start >= 0 && end > start) {
            val jsonSlice = cleaned.substring(start, end + 1)
            runCatching {
                val json = JSONObject(jsonSlice)
                val actionStr = json.optString("action", "").trim().uppercase()
                val action = GameGestureAction.entries.firstOrNull { it.name == actionStr }
                    ?: return GameActionDecision(
                        action = GameGestureAction.WAIT,
                        reasonAr = "إجراء غير معروف في رد النموذج (${actionStr.ifBlank { "فارغ" }}) — تم الإيقاف احترازياً."
                    )

                fun safeCoord(key: String, defaultVal: Float): Float {
                    val d = json.optDouble(key, defaultVal.toDouble())
                    if (d.isNaN() || d.isInfinite()) return defaultVal
                    return d.toFloat().coerceIn(0.02f, 0.98f)
                }

                return GameActionDecision(
                    action = action,
                    targetText = json.optString("text", ""),
                    x = safeCoord("x", 0.5f),
                    y = safeCoord("y", 0.5f),
                    endX = safeCoord("endX", 0.5f),
                    endY = safeCoord("endY", 0.25f),
                    reasonAr = json.optString("reasonAr", "")
                )
            }
        }
        return GameActionDecision(
            action = GameGestureAction.WAIT,
            reasonAr = rawText.take(120).ifBlank { "مراقبة الشاشة الحالية قبل الخطوة التالية." }
        )
    }
}
