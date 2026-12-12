package com.example.system

import android.content.Context
import androidx.core.content.edit
import com.example.data.ai.ModelUsageDaily

/**
 * بطارية بلا مفاجآت (1.1.20): مدد تشغيل مقاسة محليًا فقط.
 *
 * التدقيق: لا WakeLock في التطبيق أصلًا، والمنبهات الدقيقة
 * للتذكيرات وفحص الليل والحديث الصباحي فقط، وعمل WorkManager
 * احتياطي كل 24 ساعة. المصدران اللذان يمسكان عملية حية فعلًا:
 * خدمة تنفيذ المهمة (أثناء خطة فقط) واستماع كلمة التنبيه
 * (حين يفعّله علي ويوجد نموذج). هذه البطاقة تقيس مدة عمل
 * كل منهما اليوم — مدد فقط، بلا نسبة بطارية مخترعة: النسبة
 * الحقيقية يحسبها نظام الهاتف وحده.
 *
 * المدة الجارية تعيش في الذاكرة (companion كل خدمة) والمجموع
 * المكتمل يُحفظ هنا. موت العملية يفقد الجارية غير المكتملة
 * فلا تظهر مدة وهمية ضخمة — حد مصرّح في البطاقة.
 */
enum class BatterySource(val labelAr: String) {
    TASK_SERVICE("خدمة تنفيذ مهمة"),
    WAKE_LISTENING("استماع كلمة التنبيه «يا وكيل»")
}

/** لقطة بطاقة «بطاريتي»: ما يعمل الآن ومدد اليوم. */
data class BatterySnapshot(
    val taskRunningSinceMs: Long?,
    val wakeListeningSinceMs: Long?,
    val taskTodayMs: Long,
    val wakeTodayMs: Long,
    val nowMs: Long
) {
    val nothingRunning: Boolean
        get() = taskRunningSinceMs == null &&
            wakeListeningSinceMs == null

    /** نصيحة عملية واحدة عند عمل مصدر طويلًا، وإلا لا شيء. */
    val adviceAr: String?
        get() = BatteryRuntimePolicy.adviceAr(this)
}

object BatteryRuntimePolicy {

    /** استماع جارٍ أطول من هذا يستحق تنبيهًا عمليًا. */
    const val WAKE_LONG_MS = 2L * 60 * 60 * 1000

    /** تنفيذ جارٍ أطول من هذا يستحق فحصًا من علي. */
    const val TASK_LONG_MS = 30L * 60 * 1000

    /**
     * خدمة تنفيذ بلا أي تحديث تقدم أطول من هذا تُوقَف بإعلان:
     * خطوة بسقف 20 وموافقة بمهلة دقيقتين لا تصمت نصف ساعة
     * شرعيًا، فالصمت الطويل يعني علقة لا عملًا.
     */
    const val TASK_IDLE_STOP_MS = TASK_LONG_MS

    fun shouldStopIdleTaskService(
        lastUpdateMs: Long,
        nowMs: Long
    ): Boolean =
        lastUpdateMs > 0 && nowMs - lastUpdateMs >= TASK_IDLE_STOP_MS

    /**
     * نصيب اليوم من فترة [startedMs, endedMs]: ما قبل منتصف
     * ليل اليوم لا يُحسب لليوم، وفترة معكوسة صفر.
     */
    fun todayPortionMs(
        startedMs: Long,
        endedMs: Long,
        nowMs: Long
    ): Long {
        val from = maxOf(startedMs, ModelUsageDaily.dayStartMs(nowMs))
        return (endedMs - from).coerceAtLeast(0L)
    }

    fun adviceAr(snapshot: BatterySnapshot): String? {
        val wakeSince = snapshot.wakeListeningSinceMs
        if (wakeSince != null &&
            snapshot.nowMs - wakeSince >= WAKE_LONG_MS
        ) {
            return "الاستماع لكلمة التنبيه يعمل منذ مدة طويلة " +
                "وهو أكبر مصدر استهلاك هنا. إن لم تحتجه الآن، " +
                "أوقفه بلمسة من إشعاره الدائم."
        }
        val taskSince = snapshot.taskRunningSinceMs
        if (taskSince != null &&
            snapshot.nowMs - taskSince >= TASK_LONG_MS
        ) {
            return "تنفيذ مهمة يعمل منذ مدة طويلة. افتح " +
                "الوكيل لترى تقدمه، أو أوقفه من إشعاره إن علق."
        }
        return null
    }

    /** مدة عربية مقروءة بلا دقة مخترعة. */
    fun formatDurationAr(ms: Long): String {
        if (ms < 60_000L) return "أقل من دقيقة"
        val totalMinutes = ms / 60_000L
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours == 0L -> "$minutes دقيقة"
            minutes == 0L -> "$hours ساعة"
            else -> "$hours ساعة و$minutes دقيقة"
        }
    }
}

/**
 * مجموع مدد اليوم المكتملة لكل مصدر. مدد وطابع يوم فقط —
 * بلا محتوى ولا أسرار، خارج النسخ الاحتياطي (لا يقرأه
 * SettingsBackup أصلًا)، وتشمله «حذف كل بياناتي» مع كل
 * ملفات التفضيلات وباسمه في الجرد.
 */
class BatteryRuntimeStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** يضيف فترة مكتملة لنصيب اليوم منها. */
    @Synchronized
    fun recordCompleted(
        source: BatterySource,
        startedMs: Long,
        endedMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val portion = BatteryRuntimePolicy.todayPortionMs(
            startedMs, endedMs, nowMs
        )
        if (portion <= 0L) return
        val today = ModelUsageDaily.dayStartMs(nowMs)
        val sameDay = prefs.getLong(KEY_DAY_START, 0L) == today
        val task = if (sameDay) prefs.getLong(KEY_TASK_MS, 0L) else 0L
        val wake = if (sameDay) prefs.getLong(KEY_WAKE_MS, 0L) else 0L
        prefs.edit {
            putLong(KEY_DAY_START, today)
            putLong(
                KEY_TASK_MS,
                task + if (source == BatterySource.TASK_SERVICE) {
                    portion
                } else {
                    0L
                }
            )
            putLong(
                KEY_WAKE_MS,
                wake + if (source == BatterySource.WAKE_LISTENING) {
                    portion
                } else {
                    0L
                }
            )
        }
    }

    /** مجموع اليوم المكتمل لمصدر (يصفّر تلقائيًا بيوم جديد). */
    @Synchronized
    fun todayCompletedMs(
        source: BatterySource,
        nowMs: Long = System.currentTimeMillis()
    ): Long {
        if (prefs.getLong(KEY_DAY_START, 0L) !=
            ModelUsageDaily.dayStartMs(nowMs)
        ) {
            return 0L
        }
        return prefs.getLong(
            if (source == BatterySource.TASK_SERVICE) {
                KEY_TASK_MS
            } else {
                KEY_WAKE_MS
            },
            0L
        )
    }

    companion object {
        const val PREFS_NAME = "wakeel_battery_runtime"
        private const val KEY_DAY_START = "day_start_ms"
        private const val KEY_TASK_MS = "task_service_today_ms"
        private const val KEY_WAKE_MS = "wake_listening_today_ms"
    }
}
