// نسخ احتياطي للإعدادات — نواة نقية (ترميز/فك/تحقق) بلا Android.
//
// الملف الواحد JSON يحمل: الثيم المثبّت، ملفات تفضيلات الإعدادات
// المسموحة فقط (قائمة بيضاء صريحة)، الحقائق المتذكَّرة، والإجراءات
// المتعلَّمة. لا مفاتيح API ولا هويات App Check ولا سجلات عابرة:
// ملفاتها ليست في القائمة البيضاء أصلًا، وأي ملف/مفتاح خارجها عند
// الاستيراد يُرفض كاملًا بدل أن يُطبَّق جزئيًا بصمت.
//
// التحقق صارم عمدًا: علامة صيغة + إصدار مدعوم + أنواع دقيقة +
// حدود أحجام + لا مفاتيح مجهولة. كل رفض برسالة عربية تسمّي المشكلة.
package com.example.backup

import com.example.teach.LearnedProcedure
import org.json.JSONArray
import org.json.JSONObject

/** قيمة تفضيل واحدة بنوعها الأصلي حتى تعود كما كانت تمامًا. */
sealed interface PrefValue {
    data class Bool(val value: Boolean) : PrefValue
    data class LongVal(val value: Long) : PrefValue
    data class DoubleVal(val value: Double) : PrefValue
    data class Str(val value: String) : PrefValue
    data class StrSet(val value: Set<String>) : PrefValue
}

data class BackupMemory(
    val fact: String,
    val source: String = "CONVERSATION",
    val confidence: Double = 1.0,
    val createdAtMs: Long = 0L
)

data class BackupProcedure(
    val name: String,
    /** LearnedProcedure كاملًا بصيغته JSON الأصلية. */
    val stepsJson: String,
    val createdAtMs: Long = 0L,
    val status: String = "ACTIVE"
)

data class SettingsBackup(
    val exportedAtMs: Long,
    val appVersion: String,
    val themeId: String?,
    /** اسم ملف التفضيلات ← (مفتاح ← قيمة). */
    val preferences: Map<String, Map<String, PrefValue>>,
    val memories: List<BackupMemory>,
    val procedures: List<BackupProcedure>
)

sealed interface BackupDecodeResult {
    data class Ok(val backup: SettingsBackup) : BackupDecodeResult
    data class Error(val messageAr: String) : BackupDecodeResult
}

object SettingsBackupCodec {
    const val FORMAT = "wakeel-settings-backup"
    const val VERSION = 1

    /** ملف تفضيلات الثيم: لا يُسمح منه إلا بمفتاح الثيم المثبّت. */
    const val THEME_PREFS_FILE = "ali_theme"
    const val THEME_ID_KEY = "theme_id"

    /**
     * ملفات تفضيلات الإعدادات المسموحة في النسخ الاحتياطي.
     * المستبعد بقصد: app_check وphone_agent_debug_identity (هوية)،
     * task_survival (حالة عابرة + أعطال)، wakeel_night_run_log
     * وbenchmark_history (سجلات)، learned_game_memory (ذاكرة لعب
     * ليست إعدادًا)، wakeel_app_lock وwakeel_auto_backup
     * وwakeel_quiet_hours وwakeel_guided_setup وwakeel_first_minutes (قرارات حالية
     * لعلي لا يبدّلها استيراد نسخة قديمة)، wakeel_free_providers
     * (مفاتيح مزوّدات علي
     * المشفرة — لا تخرج في نسخة أبدًا)، wakeel_mcp_connectors
     * (رموز موصّلات MCP المشفرة وإعداداتها — لا تخرج في
     * نسخة أبدًا)، وأي ملف آخر غير
     * مذكور هنا.
     */
    val ALLOWED_PREF_FILES: Set<String> = setOf(
        THEME_PREFS_FILE,
        "wakeel_play_sub_mode_settings",
        "wakeel_hadith_preferences",
        "wakeel_night_preferences",
        "wakeel_execution_arrow_settings",
        "wakeel_memory_habit_settings",
        "wakeel_privacy_settings",
        "wakeel_chat_ui_settings",
        "wakeel_wakeword_settings",
        "onboarding"
    )

    private const val MAX_RAW_CHARS = 5_000_000
    private const val MAX_PREF_STRING_CHARS = 8_192
    private const val MAX_PREF_SET_ITEMS = 256
    private const val MAX_PREF_SET_ITEM_CHARS = 1_024
    private const val MAX_MEMORIES = 5_000
    private const val MAX_FACT_CHARS = 2_000
    private const val MAX_PROCEDURES = 500
    private const val MAX_STEPS_JSON_CHARS = 262_144

    private val TOP_KEYS = setOf(
        "format", "version", "exportedAtMs", "appVersion",
        "themeId", "preferences", "memories", "procedures"
    )
    private val PREF_KEY_REGEX = Regex("[A-Za-z0-9_.\\-]{1,128}")
    private val THEME_ID_REGEX = Regex("[a-z0-9_\\-]{1,64}")

    fun encode(backup: SettingsBackup): String {
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("version", VERSION)
        root.put("exportedAtMs", backup.exportedAtMs)
        root.put("appVersion", backup.appVersion)
        root.put("themeId", backup.themeId ?: JSONObject.NULL)
        val prefsObj = JSONObject()
        for ((file, entries) in backup.preferences.toSortedMap()) {
            val fileObj = JSONObject()
            for ((key, value) in entries.toSortedMap()) {
                fileObj.put(key, encodePrefValue(value))
            }
            prefsObj.put(file, fileObj)
        }
        root.put("preferences", prefsObj)
        root.put("memories", JSONArray().apply {
            backup.memories.forEach { m ->
                put(JSONObject().apply {
                    put("fact", m.fact)
                    put("source", m.source)
                    put("confidence", m.confidence)
                    put("createdAtMs", m.createdAtMs)
                })
            }
        })
        root.put("procedures", JSONArray().apply {
            backup.procedures.forEach { p ->
                put(JSONObject().apply {
                    put("name", p.name)
                    put("stepsJson", p.stepsJson)
                    put("createdAtMs", p.createdAtMs)
                    put("status", p.status)
                })
            }
        })
        return root.toString(2)
    }

    private fun encodePrefValue(value: PrefValue): JSONObject = JSONObject().apply {
        when (value) {
            is PrefValue.Bool -> { put("t", "bool"); put("v", value.value) }
            is PrefValue.LongVal -> { put("t", "long"); put("v", value.value) }
            is PrefValue.DoubleVal -> { put("t", "double"); put("v", value.value) }
            is PrefValue.Str -> { put("t", "string"); put("v", value.value) }
            is PrefValue.StrSet -> {
                put("t", "set")
                put("v", JSONArray().apply { value.value.sorted().forEach { put(it) } })
            }
        }
    }

    fun decode(raw: String): BackupDecodeResult {
        if (raw.isBlank()) return err("الملف فارغ — اختر ملف نسخ احتياطي صدّرته من هذا التطبيق.")
        if (raw.length > MAX_RAW_CHARS) {
            return err("الملف كبير جدًا (${raw.length / 1024}KB) — ليس ملف نسخ احتياطي من هذا التطبيق على الأرجح.")
        }
        val root = try {
            JSONObject(raw)
        } catch (e: Exception) {
            return err("الملف ليس JSON صالحًا — قد يكون تالفًا أو ليس نسخة احتياطية.")
        }
        val unknownTop = root.keys().asSequence().filter { it !in TOP_KEYS }.toList()
        if (unknownTop.isNotEmpty()) {
            return err("الملف يحمل حقولًا غير معروفة (${unknownTop.joinToString("، ")}) — رُفض حفاظًا على بياناتك.")
        }
        if (root.optString("format") != FORMAT) {
            return err("هذا ليس ملف نسخ احتياطي من «وكيل الهاتف» (علامة الصيغة غير مطابقة).")
        }
        val version = root.opt("version")
        if (version !is Number || version.toDouble() != version.toLong().toDouble()) {
            return err("إصدار صيغة النسخة الاحتياطية مفقود أو غير صالح.")
        }
        if (version.toLong() != VERSION.toLong()) {
            return err("إصدار صيغة النسخة الاحتياطية (${version.toLong()}) غير مدعوم في هذا الإصدار من التطبيق.")
        }
        val exportedAtMs = when (val v = root.opt("exportedAtMs")) {
            null, JSONObject.NULL -> 0L
            is Number -> v.toLong().also {
                if (it < 0) return err("وقت التصدير في الملف غير صالح.")
            }
            else -> return err("وقت التصدير في الملف غير صالح.")
        }
        val appVersion = when (val v = root.opt("appVersion")) {
            null, JSONObject.NULL -> ""
            is String -> v.also {
                if (it.length > 32) return err("حقل إصدار التطبيق في الملف غير صالح.")
            }
            else -> return err("حقل إصدار التطبيق في الملف غير صالح.")
        }
        val themeId = when (val v = root.opt("themeId")) {
            null, JSONObject.NULL -> null
            is String -> v.also {
                if (!THEME_ID_REGEX.matches(it)) return err("معرّف الثيم في الملف غير صالح.")
            }
            else -> return err("معرّف الثيم في الملف غير صالح.")
        }

        val preferences = decodePreferences(root.opt("preferences"))
            ?: return lastError
        val memories = decodeMemories(root.opt("memories"))
            ?: return lastError
        val procedures = decodeProcedures(root.opt("procedures"))
            ?: return lastError

        return BackupDecodeResult.Ok(
            SettingsBackup(
                exportedAtMs = exportedAtMs,
                appVersion = appVersion,
                themeId = themeId,
                preferences = preferences,
                memories = memories,
                procedures = procedures
            )
        )
    }

    // خطأ آخر فك جزئي — يبقى decode خطيًا بلا استثناءات تحكم.
    private var lastError: BackupDecodeResult.Error =
        BackupDecodeResult.Error("ملف غير صالح.")

    private fun err(messageAr: String): BackupDecodeResult.Error =
        BackupDecodeResult.Error(messageAr).also { lastError = it }

    private fun decodePreferences(
        node: Any?
    ): Map<String, Map<String, PrefValue>>? {
        if (node == null || node == JSONObject.NULL) return emptyMap()
        if (node !is JSONObject) {
            err("قسم التفضيلات في الملف غير صالح."); return null
        }
        val result = LinkedHashMap<String, Map<String, PrefValue>>()
        for (file in node.keys()) {
            if (file !in ALLOWED_PREF_FILES) {
                err("الملف يطلب كتابة تفضيلات غير مسموحة («$file») — رُفض كاملًا.")
                return null
            }
            val fileObj = node.opt(file)
            if (fileObj !is JSONObject) {
                err("تفضيلات «$file» في الملف غير صالحة."); return null
            }
            val entries = LinkedHashMap<String, PrefValue>()
            for (key in fileObj.keys()) {
                if (!PREF_KEY_REGEX.matches(key)) {
                    err("مفتاح تفضيل غير صالح («$key») في «$file»."); return null
                }
                if (file == THEME_PREFS_FILE && key != THEME_ID_KEY) {
                    err("الملف يطلب كتابة مفتاح غير مسموح في تفضيلات الثيم («$key»).")
                    return null
                }
                val value = decodePrefValue(fileObj.opt(key), file, key)
                    ?: return null
                if (file == THEME_PREFS_FILE) {
                    val s = (value as? PrefValue.Str)?.value
                    if (s == null || !THEME_ID_REGEX.matches(s)) {
                        err("معرّف الثيم في تفضيلات الثيم غير صالح."); return null
                    }
                }
                entries[key] = value
            }
            result[file] = entries
        }
        return result
    }

    private fun decodePrefValue(node: Any?, file: String, key: String): PrefValue? {
        if (node !is JSONObject) {
            err("قيمة التفضيل «$key» في «$file» غير صالحة."); return null
        }
        val keys = node.keys().asSequence().toSet()
        if (keys != setOf("t", "v")) {
            err("قيمة التفضيل «$key» في «$file» غير صالحة."); return null
        }
        val v = node.opt("v")
        return when (node.optString("t")) {
            "bool" -> (v as? Boolean)?.let { PrefValue.Bool(it) }
                ?: run { err("قيمة التفضيل «$key» في «$file» ليست منطقية."); null }
            "long" -> (v as? Number)?.takeIf {
                it.toDouble() == it.toLong().toDouble()
            }?.let { PrefValue.LongVal(it.toLong()) }
                ?: run { err("قيمة التفضيل «$key» في «$file» ليست عددًا صحيحًا."); null }
            "double" -> (v as? Number)?.toDouble()?.takeIf { it.isFinite() }
                ?.let { PrefValue.DoubleVal(it) }
                ?: run { err("قيمة التفضيل «$key» في «$file» ليست عددًا صالحًا."); null }
            "string" -> (v as? String)?.takeIf { it.length <= MAX_PREF_STRING_CHARS }
                ?.let { PrefValue.Str(it) }
                ?: run { err("قيمة التفضيل «$key» في «$file» ليست نصًا صالحًا."); null }
            "set" -> {
                if (v !is JSONArray || v.length() > MAX_PREF_SET_ITEMS) {
                    err("قيمة التفضيل «$key» في «$file» ليست مجموعة نصوص صالحة.")
                    return null
                }
                val items = LinkedHashSet<String>()
                for (i in 0 until v.length()) {
                    val item = v.opt(i)
                    if (item !is String || item.length > MAX_PREF_SET_ITEM_CHARS) {
                        err("قيمة التفضيل «$key» في «$file» ليست مجموعة نصوص صالحة.")
                        return null
                    }
                    items.add(item)
                }
                PrefValue.StrSet(items)
            }
            else -> {
                err("نوع قيمة التفضيل «$key» في «$file» غير معروف."); null
            }
        }
    }

    private fun decodeMemories(node: Any?): List<BackupMemory>? {
        if (node == null || node == JSONObject.NULL) return emptyList()
        if (node !is JSONArray) {
            err("قسم الحقائق المتذكَّرة في الملف غير صالح."); return null
        }
        if (node.length() > MAX_MEMORIES) {
            err("عدد الحقائق في الملف (${node.length()}) أكبر من الحد المسموح.")
            return null
        }
        val allowed = setOf("fact", "source", "confidence", "createdAtMs")
        val result = ArrayList<BackupMemory>(node.length())
        for (i in 0 until node.length()) {
            val obj = node.opt(i)
            if (obj !is JSONObject ||
                obj.keys().asSequence().any { it !in allowed }
            ) {
                err("حقيقة رقم ${i + 1} في الملف غير صالحة."); return null
            }
            val fact = obj.opt("fact") as? String
            if (fact.isNullOrBlank() || fact.length > MAX_FACT_CHARS) {
                err("حقيقة رقم ${i + 1} في الملف فارغة أو طويلة جدًا."); return null
            }
            val source = when (val s = obj.opt("source")) {
                null, JSONObject.NULL -> "CONVERSATION"
                is String -> s.takeIf { it.length <= 64 }
                    ?: run { err("مصدر حقيقة رقم ${i + 1} غير صالح."); return null }
                else -> { err("مصدر حقيقة رقم ${i + 1} غير صالح."); return null }
            }
            val confidence = when (val c = obj.opt("confidence")) {
                null, JSONObject.NULL -> 1.0
                is Number -> c.toDouble().takeIf { it.isFinite() && it in 0.0..1.0 }
                    ?: run { err("ثقة حقيقة رقم ${i + 1} خارج النطاق."); return null }
                else -> { err("ثقة حقيقة رقم ${i + 1} غير صالحة."); return null }
            }
            val createdAtMs = when (val t = obj.opt("createdAtMs")) {
                null, JSONObject.NULL -> 0L
                is Number -> t.toLong().takeIf { it >= 0 }
                    ?: run { err("وقت حقيقة رقم ${i + 1} غير صالح."); return null }
                else -> { err("وقت حقيقة رقم ${i + 1} غير صالح."); return null }
            }
            result.add(BackupMemory(fact, source, confidence, createdAtMs))
        }
        return result
    }

    private fun decodeProcedures(node: Any?): List<BackupProcedure>? {
        if (node == null || node == JSONObject.NULL) return emptyList()
        if (node !is JSONArray) {
            err("قسم الإجراءات المتعلَّمة في الملف غير صالح."); return null
        }
        if (node.length() > MAX_PROCEDURES) {
            err("عدد الإجراءات في الملف (${node.length()}) أكبر من الحد المسموح.")
            return null
        }
        val allowed = setOf("name", "stepsJson", "createdAtMs", "status")
        val seenNames = HashSet<String>()
        val result = ArrayList<BackupProcedure>(node.length())
        for (i in 0 until node.length()) {
            val obj = node.opt(i)
            if (obj !is JSONObject ||
                obj.keys().asSequence().any { it !in allowed }
            ) {
                err("إجراء رقم ${i + 1} في الملف غير صالح."); return null
            }
            val name = obj.opt("name") as? String
            if (name.isNullOrBlank() || name.length > 128) {
                err("اسم إجراء رقم ${i + 1} فارغ أو طويل جدًا."); return null
            }
            if (!seenNames.add(name)) {
                err("اسم الإجراء «$name» مكرر في الملف."); return null
            }
            val stepsJson = obj.opt("stepsJson") as? String
            if (stepsJson.isNullOrBlank() || stepsJson.length > MAX_STEPS_JSON_CHARS) {
                err("خطوات الإجراء «$name» مفقودة أو كبيرة جدًا."); return null
            }
            val parsed = LearnedProcedure.fromJson(stepsJson)
            if (parsed == null || parsed.steps.isEmpty()) {
                err("خطوات الإجراء «$name» تالفة أو فارغة — رُفض الملف.")
                return null
            }
            val createdAtMs = when (val t = obj.opt("createdAtMs")) {
                null, JSONObject.NULL -> 0L
                is Number -> t.toLong().takeIf { it >= 0 }
                    ?: run { err("وقت الإجراء «$name» غير صالح."); return null }
                else -> { err("وقت الإجراء «$name» غير صالح."); return null }
            }
            val status = when (val s = obj.opt("status")) {
                null, JSONObject.NULL -> "ACTIVE"
                is String -> s.takeIf { it == "ACTIVE" || it == "STALE" }
                    ?: run { err("حالة الإجراء «$name» غير صالحة."); return null }
                else -> { err("حالة الإجراء «$name» غير صالحة."); return null }
            }
            result.add(BackupProcedure(name, stepsJson, createdAtMs, status))
        }
        return result
    }
}
