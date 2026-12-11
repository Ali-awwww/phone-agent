// جمع/تطبيق النسخة الاحتياطية على الجهاز — الطبقة الوحيدة التي
// تلمس SharedPreferences وقاعدة البيانات؛ الترميز والتحقق في
// SettingsBackupCodec النقي.
//
// دلالة الاستيراد (مقصودة ومعلنة في الواجهة): التفضيلات تُستبدل
// ملفًا ملفًا كما في النسخة، والثيم يُثبَّت، والحقائق تُدمج (لا
// تُحذف حقيقة موجودة ولا تُكرَّر)، والإجراءات تُدمج بالاسم (نسخة
// الملف تحل محل إجراء بنفس الاسم). الاستيراد على تثبيت جديد يعيد
// الحالة كاملة، وعلى تثبيت قائم لا يمحو ذاكرة أحدث من الملف.
package com.example.backup

import androidx.core.content.edit

import android.content.Context
import com.example.data.local.LearnedProcedureEntity
import com.example.data.local.PhoneAgentDatabase
import com.example.data.local.UserMemoryEntity

data class BackupImportReport(
    val prefFilesApplied: Int,
    val themeApplied: Boolean,
    val memoriesAdded: Int,
    val memoriesSkipped: Int,
    val proceduresUpserted: Int
) {
    fun summaryAr(): String =
        "طُبّقت التفضيلات ($prefFilesApplied ملفات)" +
            (if (themeApplied) " والثيم" else "") +
            "، أُضيفت $memoriesAdded حقيقة" +
            (if (memoriesSkipped > 0) " وتُخطّيت $memoriesSkipped موجودة أصلًا" else "") +
            "، ودُمج $proceduresUpserted إجراء متعلَّم."
}

object SettingsBackupStore {

    suspend fun collect(context: Context, appVersion: String): SettingsBackup {
        val appContext = context.applicationContext
        val preferences = LinkedHashMap<String, Map<String, PrefValue>>()
        for (file in SettingsBackupCodec.ALLOWED_PREF_FILES.sorted()) {
            val prefs = appContext.getSharedPreferences(file, Context.MODE_PRIVATE)
            val entries = LinkedHashMap<String, PrefValue>()
            for ((key, value) in prefs.all) {
                if (file == SettingsBackupCodec.THEME_PREFS_FILE &&
                    key != SettingsBackupCodec.THEME_ID_KEY
                ) continue
                val typed = when (value) {
                    is Boolean -> PrefValue.Bool(value)
                    is Int -> PrefValue.LongVal(value.toLong())
                    is Long -> PrefValue.LongVal(value)
                    is Float -> PrefValue.DoubleVal(value.toDouble())
                    is Double -> PrefValue.DoubleVal(value)
                    is String -> PrefValue.Str(value)
                    is Set<*> -> PrefValue.StrSet(
                        value.filterIsInstance<String>().toSet()
                    )
                    else -> null
                }
                if (typed != null) entries[key] = typed
            }
            if (entries.isNotEmpty()) preferences[file] = entries
        }
        val themeId = (preferences[SettingsBackupCodec.THEME_PREFS_FILE]
            ?.get(SettingsBackupCodec.THEME_ID_KEY) as? PrefValue.Str)?.value

        val db = PhoneAgentDatabase.getInstance(appContext)
        val memories = db.userMemoryDao().getAllMemories().map {
            BackupMemory(
                fact = it.fact,
                source = it.source,
                confidence = it.confidence.toDouble(),
                createdAtMs = it.createdAt
            )
        }
        val procedures = db.learnedProcedureDao().getAll().map {
            BackupProcedure(
                name = it.name,
                stepsJson = it.stepsJson,
                createdAtMs = it.createdAtMs,
                status = it.status
            )
        }
        return SettingsBackup(
            exportedAtMs = System.currentTimeMillis(),
            appVersion = appVersion,
            themeId = themeId,
            preferences = preferences,
            memories = memories,
            procedures = procedures
        )
    }

    suspend fun apply(context: Context, backup: SettingsBackup): BackupImportReport {
        val appContext = context.applicationContext
        var prefFilesApplied = 0
        for ((file, entries) in backup.preferences) {
            // القائمة البيضاء تحققت في فك الترميز؛ إعادة فحص دفاعية هنا.
            if (file !in SettingsBackupCodec.ALLOWED_PREF_FILES) continue
            // commit مقصود: استيراد النسخة يجب أن يثبت على القرص قبل إعلان نجاحه.
            appContext.getSharedPreferences(file, Context.MODE_PRIVATE).edit(commit = true) {
                clear()
                for ((key, value) in entries) {
                    if (file == SettingsBackupCodec.THEME_PREFS_FILE &&
                        key != SettingsBackupCodec.THEME_ID_KEY
                    ) continue
                    when (value) {
                        is PrefValue.Bool -> putBoolean(key, value.value)
                        is PrefValue.LongVal -> putLong(key, value.value)
                        is PrefValue.DoubleVal -> putFloat(key, value.value.toFloat())
                        is PrefValue.Str -> putString(key, value.value)
                        is PrefValue.StrSet -> putStringSet(key, value.value)
                    }
                }
            }
            prefFilesApplied++
        }
        var themeApplied = false
        if (backup.themeId != null) {
            // كتابة theme_id تُشغّل مستمع AliThemeController فيتغيّر حيًا.
            appContext.getSharedPreferences(
                SettingsBackupCodec.THEME_PREFS_FILE, Context.MODE_PRIVATE
            ).edit(commit = true) {
                putString(SettingsBackupCodec.THEME_ID_KEY, backup.themeId)
            }
            themeApplied = true
        }

        val db = PhoneAgentDatabase.getInstance(appContext)
        val memoryDao = db.userMemoryDao()
        val existingFacts = memoryDao.getAllMemories()
            .map { it.fact.lowercase() }
            .toMutableSet()
        var memoriesAdded = 0
        var memoriesSkipped = 0
        for (memory in backup.memories) {
            if (!existingFacts.add(memory.fact.lowercase())) {
                memoriesSkipped++
                continue
            }
            memoryDao.insertMemory(
                UserMemoryEntity(
                    fact = memory.fact,
                    source = memory.source,
                    confidence = memory.confidence.toFloat().coerceIn(0f, 1f),
                    createdAt = if (memory.createdAtMs > 0) memory.createdAtMs
                    else System.currentTimeMillis()
                )
            )
            memoriesAdded++
        }

        val procedureDao = db.learnedProcedureDao()
        var proceduresUpserted = 0
        for (procedure in backup.procedures) {
            val existing = procedureDao.getByName(procedure.name)
            procedureDao.upsert(
                LearnedProcedureEntity(
                    id = existing?.id ?: 0,
                    name = procedure.name,
                    stepsJson = procedure.stepsJson,
                    createdAtMs = procedure.createdAtMs,
                    status = procedure.status
                )
            )
            proceduresUpserted++
        }

        return BackupImportReport(
            prefFilesApplied = prefFilesApplied,
            themeApplied = themeApplied,
            memoriesAdded = memoriesAdded,
            memoriesSkipped = memoriesSkipped,
            proceduresUpserted = proceduresUpserted
        )
    }
}
