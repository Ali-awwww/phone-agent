package com.example.night

import android.content.Context
import android.net.ConnectivityManager
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.Result
import androidx.work.WorkerParameters
import com.example.data.local.NightSummaryEntity
import com.example.data.local.PhoneAgentDatabase
import com.example.update.AppUpdateInfo
import com.example.update.AppUpdateManager
import kotlinx.coroutines.flow.first

/**
 * وكيل الهاتف v1.0.22 — الدفعة 2 (الوكيل الليلي): العمل الليلي الدوري.
 *
 * CoroutineWorker من WorkManager ينفذ المهام القابلة للتأجيل فقط (الخطة
 * §6 — المهام الحساسة للوقت لها منبه 03:00 الدقيق، لا هذا العامل):
 * - N2: تجهيز ملخص اليوم (قراءة Room فقط + كتابة صف الملخص).
 * - N3: فحص التحديث الصامت — عبر AppUpdateManager.checkSilentOnStartup()
 *   نفسه المستخدم عند فتح التطبيق (لا منطق مقارنة مكرراً هنا إطلاقاً).
 *
 * بلا إشعار ليلي، بلا صوت/اهتزاز، بلا Gemini: النتائج تُسجَّل في
 * NightRunLogStore وتظهر في المحادثة صباحاً فقط.
 *
 * يعيد دائماً Result.success() — حتى عند فشل مهمة: الفشل يُسجَّل بصدق
 * في السجل، وإعادة المحاولة التلقائية من WorkManager قد تعمل في وقت
 * عشوائي من النهار (ملخص «الغد» حينها قديم). العمل الدوري التالي
 * (24 ساعة) هو إعادة المحاولة الصحيحة.
 *
 * لا خدمة أمامية في هذه الدفعة (الخطة تجعلها مشروطة؛ WorkManager +
 * المنبه الدقيق يكفيان — انظر FIX-1.0.22.md).
 */

/** نتيجة فحص التحديث الليلي (N3) كما تُسجَّل في سجل التشغيل. */
data class NightUpdateOutcome(
    /** هل حاول الفحص فعلاً؟ false إن لم تكن هناك شبكة. */
    val checked: Boolean,
    val available: Boolean,
    val latestVersion: String?,
    /**
     * هل حاول الفحص وفشل (شبكة موجودة لكن الجلب أو التحليل فشل)؟
     * الفشل حالة ثالثة متميزة: ليست «لا يوجد تحديث» وليست «بلا شبكة»
     * — إصلاح F2 في جولة إصلاح v1.0.22.
     */
    val checkFailed: Boolean = false
)

/**
 * يحوّل بطاقة التحديث التي أنتجها AppUpdateManager إلى نتيجة ليلية —
 * منطق نقي. يُستدعى فقط بعد فحص مكتمل بنجاح (checkSucceeded=true)؛
 * فبطاقة null حينها تعني بصدق «فُحص ولا يوجد تحديث». أما الفحص
 * الفاشل فيُحوَّل إلى checked=false + checkFailed=true، لا إلى
 * «لا يوجد تحديث» أبداً.
 */
fun nightUpdateOutcome(checkSucceeded: Boolean, info: AppUpdateInfo?): NightUpdateOutcome =
    if (checkSucceeded) {
        nightUpdateOutcomeFromCard(info)
    } else {
        NightUpdateOutcome(
            checked = false,
            available = false,
            latestVersion = null,
            checkFailed = true
        )
    }

/** يحوّل بطاقة التحديث التي أنتجها AppUpdateManager إلى نتيجة ليلية — منطق نقي. */
fun nightUpdateOutcomeFromCard(info: AppUpdateInfo?): NightUpdateOutcome =
    NightUpdateOutcome(
        checked = true,
        available = info != null,
        latestVersion = info?.latestVersion
    )

class NightWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        if (!NightPreferences(context).isNightAgentEnabled()) {
            Log.d(TAG, "NightWorker: night agent disabled, skipping")
            return Result.success()
        }
        val store = NightRunLogStore(context)
        val previous = store.getLastRun()
        val now = System.currentTimeMillis()
        var error: String? = null

        // N2: تجهيز ملخص اليوم.
        var summary: NightSummary? = null
        try {
            summary = prepareTodaySummary(context, now)
        } catch (e: Exception) {
            Log.w(TAG, "NightWorker: N2 summary failed", e)
            if (error == null) error = e.message ?: e.javaClass.simpleName
        }

        // N3: فحص التحديث الصامت (المدير نفسه — لا مقارنة مكررة).
        var updateOutcome = NightUpdateOutcome(checked = false, available = false, latestVersion = null)
        try {
            updateOutcome = runUpdateCheck(context)
        } catch (e: Exception) {
            Log.w(TAG, "NightWorker: N3 update check failed", e)
            if (error == null) error = e.message ?: e.javaClass.simpleName
        }

        // دمج الليلة: يحمل السجل عدّادات N1 من فحص 03:00 نفسه إن كان اليوم.
        val log = NightRunLog(
            lastRunAtMillis = now,
            runKind = NightRunLog.RUN_KIND_NIGHT_WORKER,
            summaryPreparedAtMillis = summary?.preparedAtMillis ?: 0L,
            summaryTaskCount = summary?.taskCount ?: 0,
            summaryReminderCount = summary?.reminderCount ?: 0,
            summaryMessageCount = summary?.messageCount ?: 0,
            updateChecked = updateOutcome.checked,
            updateAvailable = updateOutcome.available,
            updateLatestVersion = updateOutcome.latestVersion,
            updateCheckFailed = updateOutcome.checkFailed,
            errorMessage = error
        ).mergePreviousNightCounts(previous, now)
        runCatching { store.saveRun(log) }
        return Result.success()
    }

    /**
     * N2: يقرأ المهام النشطة وآخر الرسائل من Room، يبني الملخص النقي،
     * ويحفظه (صف واحد لليوم) مع حذف ملخصات أقدم من 7 أيام.
     */
    private suspend fun prepareTodaySummary(context: Context, nowMillis: Long): NightSummary {
        val db = PhoneAgentDatabase.getInstance(context.applicationContext)
        val tasks = db.agentTaskDao().getActiveTasks()
        val messages = db.chatMessageDao()
            .observeRecentMessages(NightSummaryBuilder.MAX_MESSAGES).first()
        val summary = NightSummaryBuilder.build(
            tasks = tasks.map {
                SummaryTaskInput(
                    title = it.title,
                    taskType = it.taskType,
                    dueAtMillis = it.dueAtMillis,
                    hour = it.hour,
                    minute = it.minute,
                    isCompleted = it.isCompleted,
                    isCancelled = it.isCancelled
                )
            },
            messages = messages.map {
                SummaryMessageInput(sender = it.sender, text = it.text)
            },
            nowMillis = nowMillis
        )
        val dao = db.nightSummaryDao()
        dao.insertSummary(
            NightSummaryEntity(
                targetDateMillis = summary.targetDateMillis,
                preparedAtMillis = summary.preparedAtMillis,
                taskCount = summary.taskCount,
                reminderCount = summary.reminderCount,
                messageCount = summary.messageCount,
                summaryText = summary.summaryText
            )
        )
        dao.deleteOlderThan(
            NightDates.startOfDayMillis(nowMillis) - 6 * 24 * 3_600_000L
        )
        return summary
    }

    /**
     * N3: يفحص التحديث عبر المدير نفسه (نفس المقارنة، نفس التخزين
     * المؤقت، نفس بطاقة «يوجد تحديث»). بلا شبكة لا يحاول أصلاً —
     * يُسجَّل checked=false بصدق بدل «لا يوجد تحديث» كاذبة.
     * والمدير يعيد الآن false عند فشل الجلب/التحليل، فيُسجَّل الفشل
     * checkFailed=true بدل «لا يوجد تحديث» أيضاً (F2) — فالفشل
     * حالة ثالثة متميزة عن «فُحص ولا يوجد تحديث».
     * (المدير كان يبتلع أخطاء الشبكة بصمت؛ لذلك يُفحص الاتصال هنا
     * قبل الاستدعاء.)
     */
    private suspend fun runUpdateCheck(context: Context): NightUpdateOutcome {
        val appContext = context.applicationContext
        val connectivity = appContext.getSystemService(Context.CONNECTIVITY_SERVICE)
            as? ConnectivityManager
        if (connectivity?.activeNetwork == null) {
            Log.d(TAG, "NightWorker: N3 skipped — no network")
            return NightUpdateOutcome(checked = false, available = false, latestVersion = null)
        }
        val manager = AppUpdateManager(appContext)
        val checkSucceeded = manager.checkSilentOnStartup()
        return nightUpdateOutcome(checkSucceeded, manager.updateCardInfo.value)
    }

    companion object {
        private const val TAG = "NightWorker"
    }
}
