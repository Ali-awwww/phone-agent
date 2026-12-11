// نسخ احتياطي تلقائي محلي (1.0.64): نسخة أسبوعية داخل تخزين
// التطبيق الخاص فقط (filesDir) — لا شبكة، لا صلاحيات جديدة،
// لا سحابة. الصيغة هي صيغة التصدير/الاستيراد القائمة حرفيًا
// (SettingsBackupStore.collect + SettingsBackupCodec) بنفس
// قائمة السماح: لا مفاتيح ولا هوية ولا سجلات. يُفحص الاستحقاق
// عند بدء التطبيق على IO، ويُحتفظ بآخر ٣ نسخ فقط.
//
// حدّ صريح: النسخ المحلية تضيع إن حُذف التطبيق أو فُقد الهاتف —
// التصدير اليدوي لملف خارجي يبقى الحماية الكاملة. الاستعادة
// تمر بمسار الاستيراد القائم (تحقق صارم + تأكيد + دمج) فلا
// تُحذف ذاكرة أحدث من النسخة.
//
// إعداد التفعيل وآخر إنشاء/فشل في ملف تفضيلات خاص
// (wakeel_auto_backup) خارج قائمة سماح النسخ الاحتياطي عمدًا:
// استيراد نسخة قديمة لا يبدّل قرار علي الحالي بالنسخ التلقائي.
package com.example.backup

import androidx.core.content.edit

import android.content.Context
import java.io.File

/** منطق نقي: قرار الاستحقاق، أسماء الملفات، والتدوير. */
object AutoBackupLogic {
    const val WEEK_MS = 7L * 86_400_000L
    const val MAX_KEPT = 3

    private const val PREFIX = "auto-backup-"
    private const val SUFFIX = ".json"

    /**
     * مستحقة إن كان النسخ مفعّلًا ومضى أسبوع كامل على آخر
     * إنشاء (عند الحد تمامًا تستحق)، أو لم تُنشأ نسخة قط.
     * وقت أخير في المستقبل (ساعة الجهاز رجعت) لا يستحق.
     */
    fun isDue(enabled: Boolean, lastCreatedMs: Long?, nowMs: Long): Boolean {
        if (!enabled) return false
        if (lastCreatedMs == null || lastCreatedMs <= 0L) return true
        return nowMs - lastCreatedMs >= WEEK_MS
    }

    fun fileName(createdAtMs: Long): String = "$PREFIX$createdAtMs$SUFFIX"

    /** وقت الإنشاء من اسم الملف، أو null لاسم ليس نسخة تلقائية. */
    fun parseCreatedAtMs(fileName: String): Long? {
        if (!fileName.startsWith(PREFIX) || !fileName.endsWith(SUFFIX)) {
            return null
        }
        val digits = fileName.removePrefix(PREFIX).removeSuffix(SUFFIX)
        if (digits.isEmpty() || !digits.all { it.isDigit() }) return null
        return digits.toLongOrNull()?.takeIf { it > 0L }
    }

    /**
     * أسماء تُحذف في التدوير: الأقدم أولًا، مع إبقاء أحدث
     * [keep] نسخة. أسماء ليست نسخًا تلقائية لا تُلمس أبدًا.
     */
    fun namesToDelete(fileNames: List<String>, keep: Int = MAX_KEPT): List<String> {
        val parsed = fileNames
            .mapNotNull { name -> parseCreatedAtMs(name)?.let { name to it } }
            .sortedByDescending { it.second }
        if (parsed.size <= keep) return emptyList()
        return parsed.drop(keep).map { it.first }
    }
}

/** حالة النسخ التلقائي للعرض الصادق في بطاقة «حول». */
data class AutoBackupStatus(
    val enabled: Boolean,
    /** وقت أحدث نسخة محفوظة فعليًا، أو null إن لا توجد. */
    val latestAtMs: Long?,
    val count: Int,
    /** وقت آخر فشل إنشاء إن كان أحدث من آخر نجاح، وإلا null. */
    val lastFailureAtMs: Long?
)

sealed interface AutoBackupRunResult {
    /** أُنشئت نسخة جديدة الآن. */
    data class Created(val createdAtMs: Long, val keptCount: Int) :
        AutoBackupRunResult

    /** لم يحن الأسبوع بعد، أو النسخ مطفأ — لا شيء حدث. */
    data object NotDue : AutoBackupRunResult

    /** فشل الإنشاء؛ سُجّل للعرض ولا يُزعج علي بتنبيه. */
    data object Failed : AutoBackupRunResult
}

class AutoBackupStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** مجلد النسخ داخل التخزين الخاص — لا يراه تطبيق آخر. */
    val directory: File
        get() = File(appContext.filesDir, DIRECTORY_NAME)

    /** مفعّل افتراضيًا لأنه محلي خاص فقط؛ إطفاؤه قرار علي. */
    fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, true)

    /** الإطفاء يمنع الإنشاء القادم ولا يحذف النسخ القائمة. */
    fun setEnabled(enabled: Boolean) {
        prefs.edit {
            putBoolean(KEY_ENABLED, enabled)
        }
    }

    /** ملفات النسخ المحفوظة، الأحدث أولًا. */
    fun backupFiles(): List<File> {
        val files = directory.listFiles() ?: return emptyList()
        return files
            .mapNotNull { file ->
                AutoBackupLogic.parseCreatedAtMs(file.name)
                    ?.let { file to it }
            }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    fun status(): AutoBackupStatus {
        val files = backupFiles()
        val latestAtMs = files.firstOrNull()
            ?.let { AutoBackupLogic.parseCreatedAtMs(it.name) }
        val lastFailureMs = prefs.getLong(KEY_LAST_FAILURE_MS, 0L)
        val lastCreatedMs = prefs.getLong(KEY_LAST_CREATED_MS, 0L)
        return AutoBackupStatus(
            enabled = isEnabled(),
            latestAtMs = latestAtMs,
            count = files.size,
            // فشل قديم قبل آخر نجاح لا يُعرض كأنه مشكلة قائمة.
            lastFailureAtMs = lastFailureMs
                .takeIf { it > 0L && it > lastCreatedMs }
        )
    }

    /** نص أحدث نسخة محفوظة، أو null إن لا توجد/تعذّرت قراءتها. */
    fun readLatestRaw(): String? {
        val latest = backupFiles().firstOrNull() ?: return null
        return runCatching { latest.readText(Charsets.UTF_8) }.getOrNull()
    }

    /** حذف كل النسخ التلقائية؛ يعيد عدد ما حُذف فعلًا. */
    fun deleteAll(): Int {
        var deleted = 0
        for (file in backupFiles()) {
            if (runCatching { file.delete() }.getOrDefault(false)) deleted++
        }
        return deleted
    }

    /**
     * فحص عند بدء التطبيق — على IO فقط من المستدعي. إن
     * استحقت نسخة جُمعت بنفس مُصدِّر التصدير اليدوي وكُتبت
     * ذريًا (ملف مؤقت ثم إعادة تسمية) ثم دُوّرت لآخر ٣.
     * الفشل يُبتلع ويُسجَّل وقته للعرض الصادق في «حول».
     *
     * الاستحقاق يُحسب من آخر إنشاء مسجَّل أو أحدث ملف قائم
     * (الأحدث منهما): حذف النسخ يدويًا لا يعيد إنشاءها في
     * الفتحة التالية مباشرة، بل عند استحقاق الأسبوع.
     */
    suspend fun runOnStartup(
        appVersion: String,
        nowMs: Long = System.currentTimeMillis()
    ): AutoBackupRunResult {
        val recordedMs = prefs.getLong(KEY_LAST_CREATED_MS, 0L)
            .takeIf { it > 0L }
        val latestFileMs = backupFiles().firstOrNull()
            ?.let { AutoBackupLogic.parseCreatedAtMs(it.name) }
        val lastCreatedMs = listOfNotNull(recordedMs, latestFileMs)
            .maxOrNull()
        if (!AutoBackupLogic.isDue(isEnabled(), lastCreatedMs, nowMs)) {
            return AutoBackupRunResult.NotDue
        }
        return runCatching {
            val backup = SettingsBackupStore.collect(appContext, appVersion)
            val json = SettingsBackupCodec.encode(backup)
            val dir = directory
            check(dir.exists() || dir.mkdirs()) { "auto-backup dir" }
            val target = File(dir, AutoBackupLogic.fileName(nowMs))
            val temp = File(dir, target.name + ".tmp")
            temp.writeText(json, Charsets.UTF_8)
            check(temp.renameTo(target)) { "auto-backup rename" }
            // تدوير: آخر ٣ فقط، الأقدم يُحذف.
            val names = (dir.listFiles()?.map { it.name } ?: emptyList())
            for (name in AutoBackupLogic.namesToDelete(names)) {
                runCatching { File(dir, name).delete() }
            }
            prefs.edit {
                putLong(KEY_LAST_CREATED_MS, nowMs)
                remove(KEY_LAST_FAILURE_MS)
            }
            AutoBackupRunResult.Created(nowMs, backupFiles().size)
        }.getOrElse {
            prefs.edit {
                putLong(KEY_LAST_FAILURE_MS, nowMs)
            }
            AutoBackupRunResult.Failed
        }
    }

    companion object {
        const val PREFS = "wakeel_auto_backup"
        const val DIRECTORY_NAME = "auto-backups"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_LAST_CREATED_MS = "last_created_ms"
        private const val KEY_LAST_FAILURE_MS = "last_failure_ms"
    }
}
