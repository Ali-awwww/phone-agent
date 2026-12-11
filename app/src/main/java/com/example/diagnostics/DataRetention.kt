// الاحتفاظ بالبيانات (1.0.60): اختيار علي لحذف تلقائي عند
// إقلاع التطبيق لسجلات الأفعال ورؤوس المهام وسجل الأعطال
// الأقدم من حدّ يختاره (٣٠/٩٠ يومًا) — أو بلا حذف تلقائي
// وهو الافتراضي حتى لا يُفاجأ. لا يمس الحقائق ولا الإجراءات
// المتعلمة ولا ذاكرة الألعاب ولا تجميع الاستهلاك اليومي
// (له حدّ ٣٠ يومًا قائم). آخر تنفيذ وعدد ما حُذف فعلًا
// يُحفظان ويُعرضان بأرقام حقيقية فقط.
package com.example.diagnostics

import androidx.core.content.edit

import android.content.Context
import com.example.data.local.ActionLogDao
import com.example.data.local.TaskRunDao

enum class RetentionChoice(val days: Int, val labelAr: String) {
    NEVER(0, "بلا حذف"),
    DAYS_30(30, "٣٠ يومًا"),
    DAYS_90(90, "٩٠ يومًا");

    companion object {
        fun fromName(name: String?): RetentionChoice =
            entries.firstOrNull { it.name == name } ?: NEVER
    }
}

data class RetentionRunResult(
    val ranAtMs: Long,
    val deletedActionLogs: Int,
    val deletedTaskRuns: Int,
    val deletedCrashes: Int
) {
    val totalDeleted: Int
        get() = deletedActionLogs + deletedTaskRuns + deletedCrashes
}

object DataRetentionLogic {
    const val DAY_MS = 86_400_000L

    /**
     * حد الحذف: ما هو أقدم منه (أصغر تمامًا) يُحذف، وما عند
     * الحد أو أحدث يبقى. null عند «بلا حذف تلقائي».
     */
    fun cutoffMs(nowMs: Long, choice: RetentionChoice): Long? =
        if (choice == RetentionChoice.NEVER) null
        else nowMs - choice.days * DAY_MS
}

class DataRetentionStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun choice(): RetentionChoice =
        RetentionChoice.fromName(prefs.getString(KEY_CHOICE, null))

    fun setChoice(choice: RetentionChoice) {
        prefs.edit {
            putString(KEY_CHOICE, choice.name)
        }
    }

    fun lastRun(): RetentionRunResult? {
        val ranAt = prefs.getLong(KEY_LAST_RUN_MS, 0L)
        if (ranAt <= 0L) return null
        return RetentionRunResult(
            ranAtMs = ranAt,
            deletedActionLogs = prefs.getInt(KEY_DELETED_ACTIONS, 0),
            deletedTaskRuns = prefs.getInt(KEY_DELETED_TASKS, 0),
            deletedCrashes = prefs.getInt(KEY_DELETED_CRASHES, 0)
        )
    }

    fun recordRun(result: RetentionRunResult) {
        prefs.edit {
            putLong(KEY_LAST_RUN_MS, result.ranAtMs)
            putInt(KEY_DELETED_ACTIONS, result.deletedActionLogs)
            putInt(KEY_DELETED_TASKS, result.deletedTaskRuns)
            putInt(KEY_DELETED_CRASHES, result.deletedCrashes)
        }
    }

    /**
     * يُستدعى عند إقلاع التطبيق على IO فقط. عند «بلا حذف
     * تلقائي» لا يحذف شيئًا ولا يسجّل تنفيذًا (لم يحدث حذف
     * أصلًا فلا ندّعيه). غير ذلك يحذف الأقدم من الحد من
     * المصادر الثلاثة ويسجّل العدد الحقيقي لكل مصدر.
     */
    suspend fun runOnStartup(
        actionLogDao: ActionLogDao,
        taskRunDao: TaskRunDao,
        diagnosticsStore: DiagnosticsStore,
        nowMs: Long = System.currentTimeMillis()
    ): RetentionRunResult? {
        val cutoff = DataRetentionLogic.cutoffMs(nowMs, choice())
            ?: return null
        val result = RetentionRunResult(
            ranAtMs = nowMs,
            deletedActionLogs = actionLogDao.deleteOlderThan(cutoff),
            deletedTaskRuns = taskRunDao.deleteOlderThan(cutoff),
            deletedCrashes = diagnosticsStore.pruneCrashesOlderThan(cutoff)
        )
        recordRun(result)
        return result
    }

    companion object {
        const val PREFS = "data_retention"
        private const val KEY_CHOICE = "choice"
        private const val KEY_LAST_RUN_MS = "last_run_ms"
        private const val KEY_DELETED_ACTIONS = "last_deleted_action_logs"
        private const val KEY_DELETED_TASKS = "last_deleted_task_runs"
        private const val KEY_DELETED_CRASHES = "last_deleted_crashes"
    }
}
