package com.example.onboarding

import android.content.Context
import androidx.core.content.edit
import com.example.diagnostics.ReliabilityItemId
import com.example.model.AgentPlan
import java.util.Calendar

/**
 * «أول خمس دقائق» (1.0.80): مستخدم جديد يحب الوكيل من أول
 * خمس دقائق بلا المساس بهويته — **النموذج صاحب القرار
 * دائمًا، ولا مهمة تُنفَّذ بلا نموذج** (قاعدة علي الصريحة
 * 2026-12-11). أربع قطع صغيرة فوق القائم، توسعة لا تكرار:
 *
 * 1. لحظة إبهار أولى داخل خطوة الترحيب في الإعداد الموجَّه:
 *    يكتب المستخدم أمرًا فيفهمه النموذج نفسه ويعرض خطته
 *    (فهم + خطوات) قبل أي إذن ثقيل وبلا تنفيذ أي شيء، ثم
 *    تُطلب الأذونات واحدة واحدة مع سببها عند الحاجة الفعلية
 *    لها فقط. فشل النموذج (شبكة/حصة) لا يحجب شيئًا أبدًا.
 * 2. ثقة مرئية: «شو بشوف وشو ما بشوف» بلغة بسيطة في
 *    الإعداد الموجَّه ومركز الإعدادات — إبراز للقائم
 *    (سجل الأفعال وزر الإيقاف كما هما) لا إعادة بناء.
 * 3. تنبيه استباقي قبل موت الخدمة: بند حرج ناقص (إمكانية
 *    الوصول مطفأة أو البطارية غير مستثناة) والوكيل كان
 *    يعمل فعلًا ← تنبيه مهذب واحد، حدّه مرة باليوم، مع
 *    زر إصلاح يفتح الصفحة الصحيحة وزر «لا تنبهني». يعمل
 *    من فحوص الموثوقية القائمة بلا ادعاء كشف OEM.
 * 4. بطاقة صباح واحدة نظيفة مرة باليوم قابلة للإغلاق، من
 *    بيانات موجودة فعلًا فقط (مهام/تذكيرات/حالة) — لا
 *    شبكة جديدة ولا طقس بلا مصدر، ولا ظهور إن لم يفعّل
 *    علي الروتين الصباحي أصلًا.
 *
 * المنطق النقي هنا منفصل عن الحفظ ([FirstMinutesStore])
 * ليُختبر وحده. ملف الحفظ خاص (wakeel_first_minutes)
 * وخارج قائمة سماح النسخ الاحتياطي عمدًا: حالة تنبيه/عرض
 * حالية على هذا الجهاز لا يبدّلها استيراد قديم، كالإعداد
 * الموجَّه وقفل التطبيق وساعات الهدوء.
 */

// ----------------------------------------------------------------
// 1) لحظة الإبهار: خطة النموذج نفسه، قبل الأذونات، بلا تنفيذ
// ----------------------------------------------------------------

/** خطوة في معاينة الخطة كما قررها النموذج — عرض فقط. */
data class WowPlanStep(
    val titleAr: String,
    /** خطوة حساسة ستتوقف لموافقة المستخدم عند التنفيذ. */
    val requiresApproval: Boolean
)

/** معاينة خطة النموذج لأمر المستخدم — لا تنفيذ فيها أبدًا. */
data class WowPlanPreview(
    val command: String,
    val understandingAr: String,
    val steps: List<WowPlanStep>
)

/** إذن يلزم فعلًا لتنفيذ الخطة، مع سبب طلبه الآن تحديدًا. */
data class WowNeededPermission(
    val step: GuidedSetupStep,
    val reasonAr: String
)

object WowPolicy {

    /** أقصى خطوات تُعرض في المعاينة — الباقي يُصرَّح به عدديًا. */
    const val MAX_PREVIEW_STEPS = 6

    /**
     * طلب الخطة ممكن فقط بأمر غير فارغ وبلا طلب جارٍ —
     * وعدم إمكانه لا يحجب الإعداد ولا التطبيق أبدًا:
     * التخطي و«سأكمل لاحقًا» متاحان دائمًا بلا خطة.
     */
    fun canRequest(command: String, loading: Boolean): Boolean =
        command.isNotBlank() && !loading

    /**
     * تحويل خطة النموذج إلى معاينة عرض. لا خطوة تُخترع
     * هنا ولا تُحذف صامتة: ما زاد عن الحد يُعلن عدده.
     */
    fun previewFromPlan(plan: AgentPlan): WowPlanPreview =
        WowPlanPreview(
            command = plan.originalCommand,
            understandingAr = plan.understandingSummaryAr
                .ifBlank { plan.spokenReplyAr },
            steps = plan.steps.map { step ->
                WowPlanStep(
                    titleAr = step.titleAr,
                    requiresApproval = step.requiresApproval
                )
            }
        )

    /** خطوات المعاينة الظاهرة وعدد المتبقي مصرّحًا به. */
    fun visibleSteps(
        preview: WowPlanPreview
    ): Pair<List<WowPlanStep>, Int> =
        preview.steps.take(MAX_PREVIEW_STEPS) to
            (preview.steps.size - MAX_PREVIEW_STEPS)
                .coerceAtLeast(0)

    /**
     * الأذونات الناقصة فعلًا لتنفيذ هذه الخطة، بترتيب
     * الحاجة: إمكانية الوصول أولًا (عينه ويده داخل
     * التطبيقات)، ثم الإشعارات (حالة التنفيذ وزر الإيقاف)،
     * ثم استثناء البطارية (حتى لا يُقتل في الخلفية).
     * تُطلب واحدة واحدة: الواجهة تعرض الأولى فقط مع
     * سببها، والباقي ينتظر دوره عند حاجته الفعلية.
     */
    fun neededPermissions(
        measured: GuidedSetupMeasured
    ): List<WowNeededPermission> = buildList {
        if (!measured.accessibilityEnabled) {
            add(
                WowNeededPermission(
                    GuidedSetupStep.ACCESSIBILITY,
                    "لتنفيذ هذه الخطة داخل التطبيقات يحتاج " +
                        "الوكيل أن يقرأ الشاشة ويضغط — هذه " +
                        "خدمة إمكانية الوصول، وهي أول ما يلزم"
                )
            )
        }
        if (!measured.notificationsEnabled) {
            add(
                WowNeededPermission(
                    GuidedSetupStep.NOTIFICATIONS,
                    "أثناء التنفيذ تصلك حالة المهمة وزر " +
                        "إيقافها من الإشعارات — بدونها يعمل " +
                        "الوكيل لكن بصمت"
                )
            )
        }
        if (!measured.batteryExempt) {
            add(
                WowNeededPermission(
                    GuidedSetupStep.BATTERY,
                    "حتى لا يقتل النظام الوكيل في الخلفية " +
                        "فتتوقف الخطة في منتصفها بلا صوت"
                )
            )
        }
    }

    /** أول إذن ناقص يُطلب الآن، أو null إن اكتملت الحاجة. */
    fun nextNeeded(
        measured: GuidedSetupMeasured
    ): WowNeededPermission? = neededPermissions(measured)
        .firstOrNull()
}

// ----------------------------------------------------------------
// 2) ثقة مرئية: شو بشوف وشو ما بشوف
// ----------------------------------------------------------------

/** سطر ثقة واحد بلغة بسيطة: عنوان قصير وشرح سطر. */
data class TrustLine(val titleAr: String, val bodyAr: String)

object TrustVisibility {

    /** ما يراه الوكيل فعلًا — بلا تجميل وبلا إخفاء. */
    val sees: List<TrustLine> = listOf(
        TrustLine(
            "الشاشة الحالية أثناء أمرك",
            "يقرأها لينفّذ ويتحقق، ولقطتها تذهب " +
                "للنموذج صاحب القرار"
        ),
        TrustLine(
            "أمرك وما يلزم لتنفيذه",
            "تصل النموذج ليخطط، منقّاة من الأسرار " +
                "قبل الإرسال"
        ),
        TrustLine(
            "ما حفظته أنت عنده",
            "محفوظة على هاتفك — تراها وتحذفها من " +
                "«ما تعلّمه الوكيل»"
        )
    )

    /** ما لا يراه ولا يفعله — حدود صريحة لا وعود فضفاضة. */
    val doesNotSee: List<TrustLine> = listOf(
        TrustLine(
            "كلمات مرورك",
            "حقولها توقفه، والدفع والشراء محظوران " +
                "عليه دائمًا"
        ),
        TrustLine(
            "شاشتك بلا أمر منك",
            "لا قراءة ولا تصوير في الخلفية — العمل " +
                "يبدأ بأمرك ويتوقف بزر الإيقاف"
        ),
        TrustLine(
            "صوتك بلا ضغطتك",
            "يعمل بضغطة زر الصوت أو كلمة التنبيه إن " +
                "فعّلتها بنفسك"
        )
    )

    /** سطر الإبراز: السجل والإيقاف قائمان كما هما. */
    const val LOG_AND_STOP_AR: String =
        "كل فعل يُسجَّل في تبويب «السجل» بحالته، وزر " +
            "الإيقاف في إشعار التنفيذ يوقف المهمة فعلًا — " +
            "راجع وأوقف متى شئت"
}

// ----------------------------------------------------------------
// 3) تنبيه استباقي قبل موت الخدمة — مرة باليوم كحد أقصى
// ----------------------------------------------------------------

/** تنبيه موت خدمة واحد مهذب مع هدفه الإصلاحي الصحيح. */
data class ServiceAlert(
    val fixTarget: ReliabilityItemId,
    val messageAr: String
)

object ServiceAlertPolicy {

    /**
     * قرار التنبيه: بند حرج ناقص فعلًا (من فحص الموثوقية
     * القائم) + دليل أن الوكيل كان يعمل (محادثة/مهام/روتين
     * مفعّل — لا إزعاج لمستخدم لم يبدأ بعد) + لم يُنبَّه
     * اليوم + لم يقل «لا تنبهني». غير ذلك صمت تام.
     * لا ادعاء كشف قيود مصنّع: البنود المقاسة فقط.
     */
    fun decide(
        criticalMissing: List<ReliabilityItemId>,
        agentWasWorking: Boolean,
        optedOut: Boolean,
        lastAlertDayKey: Int,
        todayKey: Int
    ): ServiceAlert? {
        if (criticalMissing.isEmpty()) return null
        if (!agentWasWorking || optedOut) return null
        if (lastAlertDayKey == todayKey) return null
        val target = criticalMissing.first()
        val names = criticalMissing.joinToString(" و") { id ->
            when (id) {
                ReliabilityItemId.ACCESSIBILITY ->
                    "خدمة إمكانية الوصول مطفأة"
                ReliabilityItemId.BATTERY ->
                    "البطارية غير مستثناة من التحسين"
                else -> "بند حرج ناقص"
            }
        }
        return ServiceAlert(
            fixTarget = target,
            messageAr = "$names — قد تُقتل مهامه بلا صوت."
        )
    }
}

// ----------------------------------------------------------------
// 4) بطاقة صباح واحدة — مرة باليوم، ببيانات موجودة فقط
// ----------------------------------------------------------------

/** محتوى بطاقة الصباح من بيانات موجودة فعلًا فقط. */
data class MorningBrief(
    val greetingAr: String,
    /** سطور المهام/التذكيرات أو سطر «لا شيء اليوم» الصادق. */
    val linesAr: List<String>,
    /** حالة الوكيل بسطر واحد من فحص الموثوقية القائم. */
    val statusAr: String
)

object MorningCardPolicy {

    /** نافذة الصباح: من 5 فجرًا حتى قبل 13 ظهرًا. */
    const val MORNING_START_HOUR = 5
    const val MORNING_END_HOUR_EXCLUSIVE = 13

    /** أقصى مهام تُسمّى في البطاقة — الباقي بعدده مصرّحًا. */
    const val MAX_NAMED_TASKS = 3

    /**
     * تظهر مرة باليوم في نافذة الصباح فقط، وفقط إن فعّل
     * علي الروتين الصباحي بنفسه (لا إشعار ولا بطاقة
     * مفاجئة لمن لم يفعّله)، وتختفي بإغلاقها لليوم كله.
     */
    fun shouldShow(
        routineEnabledByUser: Boolean,
        hourOfDay: Int,
        dismissedDayKey: Int,
        todayKey: Int
    ): Boolean =
        routineEnabledByUser &&
            hourOfDay in MORNING_START_HOUR until
            MORNING_END_HOUR_EXCLUSIVE &&
            dismissedDayKey != todayKey

    /**
     * بناء البطاقة من عناوين مهام/تذكيرات معلّقة قائمة
     * وحالة مقاسة — لا طقس ولا شبكة ولا رقم مخترع.
     */
    fun brief(
        pendingTaskTitles: List<String>,
        agentReady: Boolean
    ): MorningBrief {
        val lines = if (pendingTaskTitles.isEmpty()) {
            listOf("لا مهام ولا تذكيرات معلّقة اليوم")
        } else {
            val named = pendingTaskTitles
                .take(MAX_NAMED_TASKS)
                .map { "• $it" }
            val rest = pendingTaskTitles.size - named.size
            if (rest > 0) {
                named + "• و$rest أخرى في قائمتك"
            } else {
                named
            }
        }
        return MorningBrief(
            greetingAr = "صباح الخير — موجز يومك",
            linesAr = lines,
            statusAr = if (agentReady) {
                "الوكيل جاهز: خدمته تعمل وبطاريته مستثناة"
            } else {
                "تنبيه حالة: بند حرج ناقص — راجع " +
                    "«موثوقية الخلفية» حتى لا تتوقف مهامك"
            }
        )
    }
}

/** مفتاح يوم محلي (سنة*10000+شهر*100+يوم) لحدود مرة-باليوم. */
object DayKey {
    fun of(millis: Long): Int {
        val cal = Calendar.getInstance()
            .apply { timeInMillis = millis }
        return cal.get(Calendar.YEAR) * 10_000 +
            (cal.get(Calendar.MONTH) + 1) * 100 +
            cal.get(Calendar.DAY_OF_MONTH)
    }

    fun today(): Int = of(System.currentTimeMillis())

    fun hourNow(): Int =
        Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
}

/**
 * حفظ حالة «أول خمس دقائق» في ملف خاص خارج قائمة سماح
 * النسخ الاحتياطي عمدًا (انظر تعليق الملف). لا أسرار هنا:
 * أيام وأعلام فقط.
 */
class FirstMinutesStore(context: Context) {

    private val prefs = context.getSharedPreferences(
        PREFS_FILE, Context.MODE_PRIVATE
    )

    fun alertOptedOut(): Boolean =
        prefs.getBoolean(KEY_ALERT_OPT_OUT, false)

    fun setAlertOptedOut() {
        prefs.edit { putBoolean(KEY_ALERT_OPT_OUT, true) }
    }

    fun lastAlertDayKey(): Int =
        prefs.getInt(KEY_LAST_ALERT_DAY, 0)

    fun markAlertShownToday() {
        prefs.edit { putInt(KEY_LAST_ALERT_DAY, DayKey.today()) }
    }

    fun morningDismissedDayKey(): Int =
        prefs.getInt(KEY_MORNING_DISMISSED_DAY, 0)

    fun dismissMorningToday() {
        prefs.edit {
            putInt(KEY_MORNING_DISMISSED_DAY, DayKey.today())
        }
    }

    // 1.0.95: احتفال أول نجاح مرة واحدة — إغلاقه أو أخذ
    // اقتراحه يحسمه نهائيًا فلا يعود.
    fun firstSuccessCelebrationDismissed(): Boolean =
        prefs.getBoolean(KEY_FIRST_SUCCESS_DISMISSED, false)

    fun dismissFirstSuccessCelebration() {
        prefs.edit {
            putBoolean(KEY_FIRST_SUCCESS_DISMISSED, true)
        }
    }

    companion object {
        const val PREFS_FILE = "wakeel_first_minutes"
        private const val KEY_ALERT_OPT_OUT = "alert_opt_out"
        private const val KEY_LAST_ALERT_DAY = "last_alert_day"
        private const val KEY_MORNING_DISMISSED_DAY =
            "morning_dismissed_day"
        private const val KEY_FIRST_SUCCESS_DISMISSED =
            "first_success_dismissed"
    }
}
