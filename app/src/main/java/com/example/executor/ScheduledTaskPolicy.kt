package com.example.executor

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 1.1.5: منطق نقي لعرض المهام المجدولة (تذكير/منبه/مهمة بوقت):
 * حالة صريحة، تشغيل تالٍ واضح (اليوم/غدًا/تاريخ + ساعة + بقي كم)،
 * وقرار الاستئناف بعد إيقاف مؤقت. بلا أندرويد — قابل للاختبار.
 *
 * 1.1.7: التكرار صار فعليًا — `recurrencePattern` بصيغة
 * «DAILY» أو «WEEKLY:2,4» (أرقام Calendar.DAY_OF_WEEK:
 * 1=الأحد … 7=السبت). حساب التشغيل التالي هنا نقي، والتقدّم
 * بعد إطلاق/فوات عند المستقبِل وفحص الفائت والإقلاع.
 * الشبكة/الحصة لا تمس التذكير المحلي (منبه نظام) — التأجيل المعلَن
 * يخص فوات الوقت (هاتف مغلق/إذن إشعارات) لا الشبكة.
 */
object ScheduledTaskPolicy {

    enum class State { UPCOMING, PAUSED, MISSED, COMPLETED, NO_TIME }

    fun stateOf(
        dueAtMillis: Long?,
        isCompleted: Boolean,
        isPaused: Boolean,
        isMissed: Boolean,
        nowMillis: Long
    ): State = when {
        isCompleted -> State.COMPLETED
        isPaused -> State.PAUSED
        dueAtMillis == null -> State.NO_TIME
        isMissed || dueAtMillis < nowMillis -> State.MISSED
        else -> State.UPCOMING
    }

    fun stateLabelAr(state: State): String = when (state) {
        State.UPCOMING -> "قادم"
        State.PAUSED -> "موقوف مؤقتًا — لن يعمل حتى تستأنفه"
        State.MISSED -> "فات وقته — عُرض/سيُعرض متأخرًا عند فتح التطبيق"
        State.COMPLETED -> "مكتمل"
        State.NO_TIME -> "بلا وقت مجدول"
    }

    /** «التشغيل التالي: غدًا 08:00 ص (بعد 3 س 20 د)» أو سبب غيابه. */
    fun nextRunLabelAr(
        dueAtMillis: Long?,
        isCompleted: Boolean,
        isPaused: Boolean,
        isMissed: Boolean,
        nowMillis: Long
    ): String {
        val state = stateOf(dueAtMillis, isCompleted, isPaused, isMissed, nowMillis)
        if (state != State.UPCOMING || dueAtMillis == null) return stateLabelAr(state)
        return "التشغيل التالي: ${dayLabelAr(dueAtMillis, nowMillis)} " +
            "${timeLabelAr(dueAtMillis)} (${remainingLabelAr(dueAtMillis - nowMillis)})"
    }

    fun dayLabelAr(dueAtMillis: Long, nowMillis: Long): String {
        val due = Calendar.getInstance().apply { timeInMillis = dueAtMillis }
        val now = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val dueDay = due.get(Calendar.YEAR) * 1000 + due.get(Calendar.DAY_OF_YEAR)
        val nowDay = now.get(Calendar.YEAR) * 1000 + now.get(Calendar.DAY_OF_YEAR)
        return when (dueDay - nowDay) {
            0 -> "اليوم"
            1 -> "غدًا"
            else -> SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(dueAtMillis))
        }
    }

    fun timeLabelAr(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val period = if (cal.get(Calendar.HOUR_OF_DAY) < 12) "ص" else "م"
        val time = SimpleDateFormat("hh:mm", Locale.US).format(Date(millis))
        return "‏$time‏ $period"
    }

    fun remainingLabelAr(deltaMillis: Long): String {
        if (deltaMillis <= 0) return "الآن"
        val minutes = deltaMillis / 60_000L
        return when {
            minutes < 1 -> "بعد أقل من دقيقة"
            minutes < 60 -> "بعد $minutes د"
            minutes < 24 * 60 -> {
                val h = minutes / 60
                val m = minutes % 60
                if (m == 0L) "بعد $h س" else "بعد $h س $m د"
            }
            else -> "بعد ${minutes / (24 * 60)} يوم"
        }
    }

    enum class ResumeDecision { RESCHEDULE, DEFERRED_MISSED, NO_TIME }

    /** استئناف موقوف: مستقبلي يُعاد جدولته، فائت يُعلَن متأخرًا لا يصمت. */
    fun resumeDecision(dueAtMillis: Long?, nowMillis: Long): ResumeDecision = when {
        dueAtMillis == null -> ResumeDecision.NO_TIME
        dueAtMillis < nowMillis -> ResumeDecision.DEFERRED_MISSED
        else -> ResumeDecision.RESCHEDULE
    }

    // ---- 1.1.7: التكرار اليومي/الأسبوعي ----

    sealed interface Recurrence {
        data object Daily : Recurrence
        /** أيام Calendar.DAY_OF_WEEK (1=الأحد … 7=السبت)، غير فارغة. */
        data class Weekly(val days: Set<Int>) : Recurrence
    }

    private val DAY_NAMES_AR = listOf(
        "", "الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"
    )

    private val DAY_TOKENS = mapOf(
        "1" to 1, "sun" to 1, "sunday" to 1,
        "2" to 2, "mon" to 2, "monday" to 2,
        "3" to 3, "tue" to 3, "tuesday" to 3,
        "4" to 4, "wed" to 4, "wednesday" to 4,
        "5" to 5, "thu" to 5, "thursday" to 5,
        "6" to 6, "fri" to 6, "friday" to 6,
        "7" to 7, "sat" to 7, "saturday" to 7
    )

    /**
     * تحليل صيغة التكرار المخزنة/الواردة من النموذج. فارغ = مرة
     * واحدة (null بلا خطأ)؛ صيغة غير مفهومة = null أيضًا وعلى
     * المستدعي أن يميّز: نص غير فارغ رجع null فهو خطأ صريح لا
     * يُنزَّل صامتًا لمرة واحدة. أسبوعي بكل الأيام = يومي.
     */
    fun parseRecurrence(pattern: String?): Recurrence? {
        val raw = pattern?.trim()?.lowercase().orEmpty()
        if (raw.isEmpty()) return null
        if (raw == "daily" || raw == "day") return Recurrence.Daily
        if (raw == "weekly") return null // أسبوعي بلا أيام لا معنى له
        if (!raw.startsWith("weekly:")) return null
        val days = raw.removePrefix("weekly:")
            .split(',', ' ', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { DAY_TOKENS[it] ?: return null }
            .toSet()
        if (days.isEmpty()) return null
        return if (days.size == 7) Recurrence.Daily else Recurrence.Weekly(days)
    }

    /** الصيغة القانونية للحفظ، أو null إن لم تكن صالحة/فارغة. */
    fun canonicalRecurrence(pattern: String?): String? =
        when (val parsed = parseRecurrence(pattern)) {
            null -> null
            Recurrence.Daily -> "DAILY"
            is Recurrence.Weekly ->
                "WEEKLY:" + parsed.days.sorted().joinToString(",")
        }

    fun isRecurring(pattern: String?): Boolean = parseRecurrence(pattern) != null

    // ---- 1.1.8: منتقي أيام في البطاقة ----

    /** ترتيب العرض العربي المألوف: السبت أولًا حتى الجمعة. */
    val WEEK_ORDER_AR: List<Int> = listOf(7, 1, 2, 3, 4, 5, 6)

    fun dayNameAr(dayOfWeek: Int): String =
        DAY_NAMES_AR.getOrElse(dayOfWeek) { "" }

    /** الأيام المختارة حاليًا: يومي = الكل، مرة واحدة = فارغ. */
    fun daysOf(pattern: String?): Set<Int> =
        when (val parsed = parseRecurrence(pattern)) {
            null -> emptySet()
            Recurrence.Daily -> (1..7).toSet()
            is Recurrence.Weekly -> parsed.days
        }

    /**
     * الصيغة القانونية من أيام المنتقي: فارغ = إيقاف التكرار
     * (null)، كل الأيام = DAILY، غيرها WEEKLY مرتبة. أيام خارج
     * 1..7 تُتجاهل فلا تصل صيغة مشوهة لقاعدة البيانات.
     */
    fun patternForDays(days: Set<Int>): String? {
        val valid = days.filter { it in 1..7 }.toSet()
        return when {
            valid.isEmpty() -> null
            valid.size == 7 -> "DAILY"
            else -> "WEEKLY:" + valid.sorted().joinToString(",")
        }
    }

    /**
     * استحقاق ما بعد تعديل أيام من البطاقة:
     * - صار متكررًا: الوقوع الحالي المستقبلي يبقى إن كان يومه
     *   مختارًا وساعته هي ساعة المهمة، وإلا أقرب وقوع مختار
     *   تالٍ بعد الآن (الفائت يتقدّم ولا ينطلق متراكمًا).
     * - أُوقف التكرار: الوقوع التالي يبقى مرة واحدة — الحالي إن
     *   مستقبلي، وإن فات وكان متكررًا فأقرب وقوع كان قادمًا،
     *   وإن كان مرة واحدة فائتًا يبقى فائتًا كما هو (لا اختراع
     *   موعد جديد).
     */
    fun recurrenceEditDueMillis(
        oldPattern: String?,
        newPattern: String?,
        hour: Int?,
        minute: Int?,
        currentDueMillis: Long?,
        nowMillis: Long
    ): Long? {
        val dueCal = currentDueMillis?.let {
            Calendar.getInstance().apply { timeInMillis = it }
        }
        val effectiveHour = hour ?: dueCal?.get(Calendar.HOUR_OF_DAY)
        val effectiveMinute = minute ?: dueCal?.get(Calendar.MINUTE)
        if (newPattern == null) {
            return when {
                currentDueMillis == null -> null
                currentDueMillis > nowMillis -> currentDueMillis
                isRecurring(oldPattern) -> nextOccurrenceMillis(
                    oldPattern, effectiveHour, effectiveMinute,
                    nowMillis, inclusive = false
                ) ?: currentDueMillis
                else -> currentDueMillis
            }
        }
        if (currentDueMillis != null && currentDueMillis > nowMillis &&
            dueCal != null &&
            dueCal.get(Calendar.DAY_OF_WEEK) in daysOf(newPattern) &&
            (effectiveHour == null ||
                dueCal.get(Calendar.HOUR_OF_DAY) == effectiveHour) &&
            (effectiveMinute == null ||
                dueCal.get(Calendar.MINUTE) == effectiveMinute)
        ) {
            return currentDueMillis
        }
        return nextOccurrenceMillis(
            newPattern, effectiveHour, effectiveMinute,
            nowMillis, inclusive = false
        ) ?: currentDueMillis
    }

    // ---- 1.1.9: تعديل ساعة من البطاقة ----

    data class TimeEditResult(
        val dueMillis: Long,
        /** مرة واحدة فاتت ساعتها اليوم فنُقلت لغدٍ صراحة. */
        val movedToTomorrow: Boolean = false,
        /** فائت أصلًا قبل اليوم فبقي فائتًا معلنًا بلا إحياء. */
        val keptMissed: Boolean = false
    )

    /**
     * استحقاق ما بعد تعديل ساعة/دقيقة من البطاقة (يدوي من علي
     * فقط؛ إنشاء الموعد بالأمر يبقى قرار النموذج):
     * - متكرر: أقرب وقوع بيوم مختار وساعة جديدة بعد الآن تمامًا
     *   (اليوم إن لم يفت وكان مختارًا، وإلا أقرب يوم مختار).
     * - مرة واحدة: نفس يوم الاستحقاق الحالي بالساعة الجديدة.
     *   إن كان اليوم وفاتت الساعة الجديدة نُقلت لغدٍ بنفس
     *   الساعة مع علم [TimeEditResult.movedToTomorrow] ليُعلَن
     *   صراحة في المنتقي والرسالة — لا موعد صامت. وإن كان
     *   الاستحقاق فائتًا قبل اليوم بقي فائتًا معلنًا بلا إحياء
     *   موعد جديد من مهمة منسية.
     * null لساعة/دقيقة خارج النطاق أو بلا استحقاق حالي.
     */
    fun timeEditDueMillis(
        pattern: String?,
        newHour: Int,
        newMinute: Int,
        currentDueMillis: Long?,
        nowMillis: Long
    ): TimeEditResult? {
        if (newHour !in 0..23 || newMinute !in 0..59) return null
        if (currentDueMillis == null) return null
        if (isRecurring(pattern)) {
            val next = nextOccurrenceMillis(
                pattern, newHour, newMinute, nowMillis,
                inclusive = false
            ) ?: return null
            return TimeEditResult(next)
        }
        val candidate = Calendar.getInstance().apply {
            timeInMillis = currentDueMillis
            set(Calendar.HOUR_OF_DAY, newHour)
            set(Calendar.MINUTE, newMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (candidate.timeInMillis > nowMillis) {
            return TimeEditResult(candidate.timeInMillis)
        }
        val dueDay = Calendar.getInstance().apply {
            timeInMillis = currentDueMillis
        }.let { it.get(Calendar.YEAR) * 1000 + it.get(Calendar.DAY_OF_YEAR) }
        val today = Calendar.getInstance().apply {
            timeInMillis = nowMillis
        }.let { it.get(Calendar.YEAR) * 1000 + it.get(Calendar.DAY_OF_YEAR) }
        return if (dueDay == today) {
            candidate.add(Calendar.DAY_OF_YEAR, 1)
            TimeEditResult(candidate.timeInMillis, movedToTomorrow = true)
        } else {
            TimeEditResult(candidate.timeInMillis, keptMissed = true)
        }
    }

    // ---- 1.1.10: مسودة جدولة (ساعة + أيام) تُحفظ دفعة واحدة ----

    /**
     * استحقاق مسودة اللوحة المجمّعة بعد حفظ واحد (ساعة وأيام
     * معًا، تعديل يدوي من علي فقط):
     * - صارت متكررة: الوقوع الحالي المستقبلي يبقى إن كان يومه
     *   مختارًا وساعته هي ساعة المسودة، وإلا أقرب وقوع مختار
     *   بساعة المسودة بعد الآن.
     * - صارت مرة واحدة وكانت متكررة: يبقى وقوعها التالي مرة
     *   واحدة بساعة المسودة (يوم الوقوع الحالي إن مستقبلي،
     *   وإلا أقرب وقوع كان قادمًا)؛ إن فاتت ساعة المسودة اليوم
     *   نُقل لغدٍ بعلم [TimeEditResult.movedToTomorrow].
     * - مرة واحدة بقيت مرة واحدة: قواعد 1.1.9 نفسها (نفس
     *   اليوم، نقل لغدٍ معلن، فائت قبل اليوم يبقى فائتًا).
     */
    fun scheduleEditDueMillis(
        oldPattern: String?,
        newPattern: String?,
        hour: Int,
        minute: Int,
        currentDueMillis: Long?,
        nowMillis: Long
    ): TimeEditResult? {
        if (hour !in 0..23 || minute !in 0..59) return null
        if (currentDueMillis == null) return null
        if (isRecurring(newPattern)) {
            val dueCal = Calendar.getInstance().apply {
                timeInMillis = currentDueMillis
            }
            if (currentDueMillis > nowMillis &&
                dueCal.get(Calendar.DAY_OF_WEEK) in daysOf(newPattern) &&
                dueCal.get(Calendar.HOUR_OF_DAY) == hour &&
                dueCal.get(Calendar.MINUTE) == minute
            ) {
                return TimeEditResult(currentDueMillis)
            }
            val next = nextOccurrenceMillis(
                newPattern, hour, minute, nowMillis, inclusive = false
            ) ?: return null
            return TimeEditResult(next)
        }
        if (!isRecurring(oldPattern)) {
            return timeEditDueMillis(
                null, hour, minute, currentDueMillis, nowMillis
            )
        }
        if (currentDueMillis <= nowMillis) {
            val next = nextOccurrenceMillis(
                oldPattern, hour, minute, nowMillis, inclusive = false
            ) ?: return TimeEditResult(currentDueMillis, keptMissed = true)
            return TimeEditResult(next)
        }
        val candidate = Calendar.getInstance().apply {
            timeInMillis = currentDueMillis
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (candidate.timeInMillis > nowMillis) {
            return TimeEditResult(candidate.timeInMillis)
        }
        candidate.add(Calendar.DAY_OF_YEAR, 1)
        return TimeEditResult(candidate.timeInMillis, movedToTomorrow = true)
    }

    /**
     * معاينة صريحة لما سيصير قبل حفظ المسودة: التكرار الجديد
     * والتشغيل التالي المتوقع، مع إعلان النقل لغدٍ والفائت
     * والموقوف (لا يُجدول حتى الاستئناف) قبل أي حفظ.
     */
    fun schedulePreviewLabelAr(
        oldPattern: String?,
        newPattern: String?,
        hour: Int,
        minute: Int,
        currentDueMillis: Long?,
        isPaused: Boolean,
        nowMillis: Long
    ): String {
        val recurrenceAr = recurrenceLabelAr(newPattern)
            .ifBlank { "تذكير مرة واحدة" }
        val result = scheduleEditDueMillis(
            oldPattern, newPattern, hour, minute,
            currentDueMillis, nowMillis
        ) ?: return "معاينة قبل الحفظ: $recurrenceAr، " +
            "ولا موعد محسوب بعد."
        val nextAr = when {
            result.keptMissed ->
                "وقوعه فائت أصلًا وسيبقى فائتًا معلنًا " +
                    "بلا موعد مخترع"
            isPaused ->
                "الوقوع المحسوب ${dayLabelAr(result.dueMillis, nowMillis)} " +
                    "${timeLabelAr(result.dueMillis)}، لكنه موقوف " +
                    "مؤقتًا فلن يُجدول ولا يعمل حتى تستأنفه"
            result.movedToTomorrow ->
                "الساعة فاتت اليوم فينتقل لغدٍ بنفس الساعة — " +
                    nextRunLabelAr(
                        result.dueMillis, false, false, false, nowMillis
                    )
            else -> nextRunLabelAr(
                result.dueMillis, false, false, false, nowMillis
            )
        }
        return "معاينة قبل الحفظ: سيصير $recurrenceAr، $nextAr."
    }

    /** «يتكرر يوميًا» / «يتكرر أسبوعيًا: الاثنين، الأربعاء» / فارغ. */
    fun recurrenceLabelAr(pattern: String?): String =
        when (val parsed = parseRecurrence(pattern)) {
            null -> ""
            Recurrence.Daily -> "يتكرر يوميًا"
            is Recurrence.Weekly -> "يتكرر أسبوعيًا: " +
                parsed.days.sorted().joinToString("، ") { DAY_NAMES_AR[it] }
        }

    /**
     * أول وقوع عند ساعة/دقيقة بعد [afterMillis] (شاملًا إن
     * [inclusive]) — اليوم إن لم يفت وقته وكان يومًا مختارًا،
     * وإلا أقرب يوم مختار تالٍ. null لصيغة غير صالحة/وقت ناقص.
     */
    fun nextOccurrenceMillis(
        pattern: String?,
        hour: Int?,
        minute: Int?,
        afterMillis: Long,
        inclusive: Boolean = true
    ): Long? {
        val recurrence = parseRecurrence(pattern) ?: return null
        if (hour == null || minute == null) return null
        if (hour !in 0..23 || minute !in 0..59) return null
        val threshold = if (inclusive) afterMillis else afterMillis + 1
        for (offset in 0..7) {
            val cal = Calendar.getInstance().apply {
                timeInMillis = afterMillis
                add(Calendar.DAY_OF_YEAR, offset)
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val dayMatches = when (recurrence) {
                Recurrence.Daily -> true
                is Recurrence.Weekly ->
                    cal.get(Calendar.DAY_OF_WEEK) in recurrence.days
            }
            if (dayMatches && cal.timeInMillis >= threshold) {
                return cal.timeInMillis
            }
        }
        return null
    }

    /**
     * الوقوع التالي بعد إطلاق/فوات/إكمال الوقوع الحالي: لا يعود
     * للوقوع نفسه أبدًا، ويتخطى الوقوعات الفائتة الوسيطة (تُعلَن
     * مرة واحدة عند الفوات لا تنطلق متراكمة). الساعة/الدقيقة من
     * المهمة إن وُجدتا وإلا من وقت الاستحقاق نفسه.
     */
    fun advanceDueMillis(
        pattern: String?,
        hour: Int?,
        minute: Int?,
        currentDueMillis: Long,
        nowMillis: Long
    ): Long? {
        val dueCal = Calendar.getInstance().apply { timeInMillis = currentDueMillis }
        val effectiveHour = hour ?: dueCal.get(Calendar.HOUR_OF_DAY)
        val effectiveMinute = minute ?: dueCal.get(Calendar.MINUTE)
        val after = maxOf(nowMillis, currentDueMillis + 1)
        return nextOccurrenceMillis(
            pattern, effectiveHour, effectiveMinute, after, inclusive = true
        )
    }
}
