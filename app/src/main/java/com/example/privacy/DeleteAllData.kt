package com.example.privacy

import android.app.NotificationManager
import android.content.Context
import androidx.core.content.edit
import androidx.work.WorkManager
import com.example.data.local.ActionLogEntity
import com.example.data.local.ActionStatus
import com.example.data.local.PhoneAgentDatabase
import java.io.File
import java.security.KeyStore

/**
 * حذف كل بياناتي (1.0.94، خطة القمة 1): زر واحد في
 * الإعدادات بتأكيد صريح مزدوج يحذف كل ما يملكه التطبيق
 * محليًا على هذا الهاتف. لا حذف تلقائي أبدًا — المسار
 * الوحيد ضغط علي وتأكيده مرتين في الواجهة.
 *
 * يُحذف: كل جداول قاعدة البيانات (مهام ومحادثات وذاكرة
 * وعادات وإجراءات متعلَّمة وسجلات واستهلاك وتقارير)، كل
 * ملفات التفضيلات (مفاتيح مزوّدات ورموز موصّلات مشفرة،
 * سماح دائم، إعدادات وثيم وقفل وهدوء وإعداد موجَّه)،
 * ملفات التطبيق الخاصة والكاش (نسخ محلية تلقائية، عينات
 * كلمة التنبيه، سلة ملفات الوكيل، تسجيلات صوت مؤقتة)،
 * ومفتاح تشفير الأسرار في Android Keystore، وتُلغى
 * الأعمال المجدولة والإشعارات الظاهرة.
 *
 * لا يملكه التطبيق فلا يُحذف من هنا: نسخ صدّرها علي
 * خارج التطبيق، حساباته ومفاتيحه عند المزوّدين أنفسهم
 * (الحذف المحلي لا يلغي مفتاحًا عند مزوّده)، وبيانات
 * التطبيقات الأخرى، وأذونات النظام الممنوحة (تُسحب من
 * إعدادات النظام).
 *
 * بعد الحذف يبقى سجل حدث واحد فقط بتاريخ الحذف، بلا أي
 * محتوى محذوف — شفافية لا بقايا بيانات. الإعدادات تعود
 * لافتراضيات التطبيق عند الاستعمال التالي.
 */
object DeleteAllDataPolicy {

    const val EVENT_ACTION_TYPE = "DELETE_ALL_DATA"
    const val EVENT_TITLE_AR = "حُذفت كل بيانات التطبيق المحلية"
    const val EVENT_DETAILS_AR =
        "حذف شامل بطلب صريح وتأكيد مزدوج من الإعدادات. " +
            "هذا السجل وحده بقي، بلا أي محتوى محذوف."

    /** جرد مصرّح بما يُحذف — يُعرض قبل التأكيد الأول. */
    val deletedInventoryAr: List<String> = listOf(
        "المهام والتذكيرات وسجل المهام والأفعال",
        "المحادثات وملخصاتها والأوامر المعلقة والمفضلة",
        "الذاكرة والعادات والإجراءات المتعلَّمة وذاكرة الألعاب",
        "مفاتيح المزوّدات ورموز الموصّلات المشفرة ومفتاح تشفيرها",
        "السماح الدائم وكل الموافقات المحفوظة",
        "النسخ الاحتياطية المحلية داخل التطبيق",
        "عينات كلمة التنبيه وسلة ملفات الوكيل والتسجيلات المؤقتة",
        "كل الإعدادات والثيم والقفل وساعات الهدوء — تعود للافتراضي",
        "تقارير التطبيقات واستهلاك النموذج وعدّادات الحصص وأسباب فشل المهام ومدد عمل البطارية وملخصات الليل"
    )

    /** جرد مصرّح بما لا يملكه التطبيق فلا يصله الحذف. */
    val notOwnedInventoryAr: List<String> = listOf(
        "نسخ احتياطية صدّرتها خارج التطبيق (ملفات عندك)",
        "حساباتك ومفاتيحك عند المزوّدين أنفسهم — الحذف هنا " +
            "لا يلغي مفتاحًا عند مزوّده، ألغه من صفحته إن أردت",
        "بيانات التطبيقات الأخرى ورسائلك فيها",
        "أذونات النظام الممنوحة (إمكانية الوصول وغيرها) — " +
            "تُسحب من إعدادات النظام، لا من هنا"
    )

    /**
     * أسماء ملفات تفضيلات معروفة تُمسح حتى لو لم تُكتب
     * ملفاتها بعد (نسخة في الذاكرة فقط). المسح الأساسي
     * يعدّ ملفات مجلد shared_prefs الفعلية فيشمل أي ملف
     * جديد مستقبلًا بلا تحديث هذه القائمة.
     */
    val knownPrefsNames: List<String> = listOf(
        "ali_theme",
        "app_check",
        "benchmark_history",
        "graduated_approvals",
        "learned_game_memory",
        "onboarding",
        "phone_agent_debug_identity",
        "phone_agent_hadith",
        "phone_agent_reminders",
        "task_survival",
        "data_retention",
        "wakeel_app_lock",
        "wakeel_auto_backup",
        "wakeel_battery_runtime",
        "wakeel_chat_ui_settings",
        "wakeel_execution_arrow_settings",
        "wakeel_first_minutes",
        "wakeel_free_providers",
        "wakeel_guided_setup",
        "wakeel_hadith_preferences",
        "wakeel_mcp_connectors",
        "wakeel_memory_habit_settings",
        "wakeel_night_preferences",
        "wakeel_night_run_log",
        "wakeel_play_sub_mode_settings",
        "wakeel_privacy_settings",
        "wakeel_quiet_hours",
        "wakeel_scheduled_run_log",
        "wakeel_update_preferences",
        "wakeel_wakeword_settings"
    )

    /** اسم مفتاح تشفير أسرار المزوّدات/الموصّلات في Keystore. */
    const val KEYSTORE_ALIAS = "wakeel_free_providers_key"
}

/** نتيجة الحذف بأرقام حقيقية وفئات فشل مصرّحة إن وُجدت. */
data class DeleteAllDataResult(
    val databaseCleared: Boolean,
    val prefsFilesCleared: Int,
    val filesDeleted: Int,
    val keystoreKeyDeleted: Boolean,
    /** فئات لم تُحذف كاملة، بأسماء عربية عامة بلا محتوى. */
    val failuresAr: List<String>,
    val eventRecordedAtMs: Long
) {
    val fullySucceeded: Boolean
        get() = failuresAr.isEmpty()

    fun summaryAr(): String {
        val base = "حُذفت قاعدة البيانات و$prefsFilesCleared " +
            "ملف إعدادات و$filesDeleted ملفًا محليًا" +
            if (keystoreKeyDeleted) {
                " ومفتاح تشفير الأسرار."
            } else {
                "."
            }
        return if (failuresAr.isEmpty()) {
            base + " بقي سجل حدث واحد بتاريخ الحذف فقط."
        } else {
            base + " لم يكتمل حذف: " +
                failuresAr.joinToString("، ") +
                " — أعد المحاولة أو امسح بيانات التطبيق " +
                "من إعدادات النظام."
        }
    }
}

class DeleteAllDataStore(
    context: Context,
    private val database: PhoneAgentDatabase =
        PhoneAgentDatabase.getInstance(context)
) {
    private val appContext = context.applicationContext

    /**
     * الحذف الفعلي — على IO فقط من المستدعي (clearAllTables
     * وملفات). لا يُستدعى إلا بعد تأكيد علي المزدوج.
     * كل خطوة محروسة: فشل فئة لا يوقف بقية الفئات،
     * ويُصرَّح به في النتيجة بلا محتوى.
     */
    suspend fun wipeAll(
        nowMs: Long = System.currentTimeMillis()
    ): DeleteAllDataResult {
        val failures = mutableListOf<String>()

        // أعمال مجدولة وإشعارات أولًا حتى لا يعيد عملٌ
        // كتابةَ ما يُحذف أثناء الحذف أو بعده مباشرة.
        runCatching {
            WorkManager.getInstance(appContext).cancelAllWork()
        }
        runCatching {
            val manager = appContext.getSystemService(
                Context.NOTIFICATION_SERVICE
            ) as? NotificationManager
            manager?.cancelAll()
        }

        val databaseCleared = runCatching {
            database.clearAllTables()
            true
        }.getOrElse {
            failures.add("قاعدة البيانات")
            false
        }

        val prefsCleared = clearAllPrefs(failures)
        val filesDeleted = deleteAppFiles(failures)
        val keyDeleted = deleteKeystoreKey(failures)

        // سجل الحدث الوحيد بعد الحذف: تاريخ وفعل فقط.
        val eventRecorded = runCatching {
            database.actionLogDao().insertLog(
                ActionLogEntity(
                    timestamp = nowMs,
                    title = DeleteAllDataPolicy.EVENT_TITLE_AR,
                    details = DeleteAllDataPolicy.EVENT_DETAILS_AR,
                    status = ActionStatus.SUCCESS.name,
                    actionType = DeleteAllDataPolicy.EVENT_ACTION_TYPE
                )
            )
            true
        }.getOrDefault(false)
        if (!eventRecorded) failures.add("سجل حدث الحذف")

        return DeleteAllDataResult(
            databaseCleared = databaseCleared,
            prefsFilesCleared = prefsCleared,
            filesDeleted = filesDeleted,
            keystoreKeyDeleted = keyDeleted,
            failuresAr = failures,
            eventRecordedAtMs = nowMs
        )
    }

    /**
     * مسح كل ملف تفضيلات: تعداد المجلد الفعلي + الأسماء
     * المعروفة. المسح عبر SharedPreferences نفسها يفرّغ
     * النسخة في الذاكرة أيضًا، ثم يُحذف الملف. ملف حدث
     * الحذف لا يوجد هنا — الحدث في قاعدة البيانات.
     */
    private fun clearAllPrefs(failures: MutableList<String>): Int {
        val names = linkedSetOf<String>()
        names.addAll(DeleteAllDataPolicy.knownPrefsNames)
        runCatching {
            val dir = File(appContext.dataDir, "shared_prefs")
            dir.listFiles()?.forEach { file ->
                if (file.name.endsWith(".xml")) {
                    names.add(file.name.removeSuffix(".xml"))
                }
            }
        }
        var cleared = 0
        var anyFailure = false
        for (name in names) {
            val ok = runCatching {
                val prefs = appContext.getSharedPreferences(
                    name, Context.MODE_PRIVATE
                )
                val hadContent = prefs.all.isNotEmpty()
                // commit لا apply: الحذف يجب أن يصل
                // القرص قبل حذف الملف وإعلان النتيجة.
                prefs.edit(commit = true) { clear() }
                // حذف الملف نفسه إن وُجد؛ غيابه ليس فشلًا.
                runCatching {
                    File(
                        File(appContext.dataDir, "shared_prefs"),
                        "$name.xml"
                    ).delete()
                }
                hadContent
            }.getOrElse {
                anyFailure = true
                false
            }
            if (ok) cleared++
        }
        if (anyFailure) failures.add("بعض ملفات الإعدادات")
        return cleared
    }

    /**
     * حذف ملفات التطبيق الخاصة والكاش كلها (نسخ محلية،
     * عينات صوت، سلة، نموذج كلمة تنبيه يُعاد استخراجه،
     * تسجيلات مؤقتة) بما فيها التخزين الخارجي الخاص
     * بالتطبيق إن وُجد. لا يُلمس أي ملف خارج مساحات
     * التطبيق الخاصة.
     */
    private fun deleteAppFiles(failures: MutableList<String>): Int {
        val roots = listOfNotNull(
            appContext.filesDir,
            appContext.cacheDir,
            appContext.codeCacheDir,
            appContext.noBackupFilesDir,
            appContext.externalCacheDir
        ) + appContext.getExternalFilesDirs(null)
            .filterNotNull()
        var deleted = 0
        var anyFailure = false
        for (root in roots) {
            val children = runCatching {
                root.listFiles()?.toList().orEmpty()
            }.getOrDefault(emptyList())
            for (child in children) {
                val count = countFiles(child)
                val ok = runCatching {
                    child.deleteRecursively()
                }.getOrDefault(false)
                if (ok) deleted += count else anyFailure = true
            }
        }
        if (anyFailure) failures.add("بعض الملفات المحلية")
        return deleted
    }

    private fun countFiles(file: File): Int =
        if (file.isDirectory) {
            file.listFiles()?.sumOf { countFiles(it) } ?: 0
        } else {
            1
        }

    /**
     * حذف مفتاح تشفير الأسرار من Android Keystore: حتى
     * لو بقي نص مشفر في مكان ما صار غير قابل للفك.
     * غياب المفتاح أصلًا نجاح لا فشل.
     */
    private fun deleteKeystoreKey(
        failures: MutableList<String>
    ): Boolean {
        return runCatching {
            val keyStore = KeyStore.getInstance("AndroidKeyStore")
                .apply { load(null) }
            if (keyStore.containsAlias(
                    DeleteAllDataPolicy.KEYSTORE_ALIAS
                )
            ) {
                keyStore.deleteEntry(
                    DeleteAllDataPolicy.KEYSTORE_ALIAS
                )
                true
            } else {
                false
            }
        }.getOrElse {
            failures.add("مفتاح تشفير الأسرار")
            false
        }
    }
}
