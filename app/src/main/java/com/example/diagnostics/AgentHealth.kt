package com.example.diagnostics

import com.example.backup.AutoBackupLogic
import com.example.backup.AutoBackupStatus
import com.example.providers.ProviderStatus
import com.example.quiet.QuietHoursPolicy
import com.example.quiet.QuietHoursSettings
import com.example.reports.WeeklySummary
import com.example.reports.WeeklyUsageInput
import com.example.security.SensitiveDataScrubber

/**
 * «صحة الوكيل» (1.0.72): نظرة واحدة صادقة تجمع حالة الوكيل
 * الموزعة على شاشات كثيرة — موثوقية خلفية، مزوّدات، نسخ
 * تلقائي، أوامر معلقة، أعطال، إقلاع، قفل، هدوء، استهلاك —
 * من مصادرها القائمة فقط بلا اختراع وبلا فحص شبكة مفاجئ.
 * منطق تجميع نقي هنا قابل للاختبار؛ الجمع الفعلي من النظام
 * والتخزين في شاشة الصحة، ويعيد استعمال منطق الموثوقية
 * القائم ([BackgroundReliability]) لا نسخه.
 *
 * قواعد العدّ: «لا ينطبق» (اختياري مطفأ كالقفل والهدوء،
 * منبهات على إصدار قديم، قياس لم يحدث بعد) لا يُحسب ضد علي
 * في «N من M جاهز». لا درجة ولا نسبة مخترعة.
 */

enum class HealthStatus { READY, NEEDS_ACTION, NOT_APPLICABLE }

/** وجهة زر البند — شاشة حقيقية أو إعداد نظام عبر الموثوقية. */
enum class HealthAction {
    /** إعداد نظام للبند نفسه عبر [BackgroundReliabilityProbe]. */
    SYSTEM_SETTINGS,
    PROVIDERS,
    ABOUT,
    PENDING,
    DIAGNOSTICS,
    USAGE,
    RELIABILITY,
    NONE
}

data class HealthItem(
    val id: String,
    val titleAr: String,
    val status: HealthStatus,
    /** نقصه قد يوقف الوكيل فعلًا (إمكانية وصول/بطارية). */
    val critical: Boolean = false,
    /** ترتيب «أهم إجراء»: الأصغر أولًا. */
    val priority: Int,
    /** الحالة المقاسة الآن بلغة بسيطة. */
    val detailAr: String,
    /** سطر: لماذا يهم هذا البند. */
    val whyAr: String,
    val action: HealthAction,
    val actionLabelAr: String,
    /** للبنود القادمة من موثوقية الخلفية: بندها الأصلي. */
    val reliabilityId: ReliabilityItemId? = null
)

/** حالة مزوّد احتياطي للتجميع — اسم وحالة فقط، لا مفتاح أبدًا. */
data class HealthProviderInput(
    val nameAr: String,
    val status: ProviderStatus
)

/** عدّادات الأوامر المعلقة بحالاتها الصادقة من الطابور. */
data class HealthPendingInput(
    val waiting: Int = 0,
    val running: Int = 0,
    val needsConfirm: Int = 0,
    val expired: Int = 0
) {
    val total: Int get() = waiting + running + needsConfirm + expired
}

/** كل ما جمعه الفحص الفعلي من مصادره — مدخلات التجميع النقي. */
data class AgentHealthInput(
    val reliabilityChecks: List<ReliabilityCheck>,
    val geminiCooldownUntilMs: Long = 0L,
    val providers: List<HealthProviderInput> = emptyList(),
    val autoBackup: AutoBackupStatus =
        AutoBackupStatus(enabled = true, latestAtMs = null, count = 0, lastFailureAtMs = null),
    val pending: HealthPendingInput = HealthPendingInput(),
    val lastCrashAtMs: Long? = null,
    val startupSamplesMs: List<Long> = emptyList(),
    val appLockEnabled: Boolean = false,
    val quietSettings: QuietHoursSettings = QuietHoursSettings(),
    val quietMinuteOfDay: Int = 0,
    val usage7Days: WeeklyUsageInput = WeeklyUsageInput(),
    val nowMs: Long
)

data class AgentHealthReport(
    val items: List<HealthItem>,
    val generatedAtMs: Long
) {
    val ready: Int get() = items.count { it.status == HealthStatus.READY }
    val applicable: Int
        get() = items.count { it.status != HealthStatus.NOT_APPLICABLE }
    val allReady: Boolean get() = applicable > 0 && ready == applicable

    /** أهم إجراء واحد: أعلى نقص أولوية، أو null إن لا نقص. */
    val topAction: HealthItem?
        get() = items
            .filter { it.status == HealthStatus.NEEDS_ACTION }
            .minByOrNull { it.priority }

    fun summaryLineAr(): String =
        "${BackgroundReliability.toArabicDigits(ready)} من " +
            "${BackgroundReliability.toArabicDigits(applicable)} جاهز"

    fun headlineAr(): String {
        val top = topAction
        return when {
            allReady ->
                "كل البنود المنطبقة جاهزة — لا إجراء مطلوبًا الآن."
            top != null && top.critical ->
                "أهم إجراء الآن: ${top.titleAr} — نقصه قد يوقف " +
                    "الوكيل عن العمل في الخلفية."
            top != null ->
                "أهم إجراء الآن: ${top.titleAr}."
            else -> "لا بنود منطبقة مقاسة بعد."
        }
    }
}

object AgentHealth {

    /** عطل أحدث من هذا يُعرض كيحتاج نظرًا؛ الأقدم معلومة فقط. */
    const val RECENT_CRASH_MS = 7L * 86_400_000L

    fun build(input: AgentHealthInput): AgentHealthReport {
        val items = mutableListOf<HealthItem>()
        items += reliabilityItems(input.reliabilityChecks)
        items += geminiItem(input)
        items += fallbackProvidersItem(input.providers)
        items += autoBackupItem(input.autoBackup, input.nowMs)
        items += pendingItem(input.pending)
        items += crashItem(input.lastCrashAtMs, input.nowMs)
        items += startupItem(input.startupSamplesMs)
        items += appLockItem(input.appLockEnabled)
        items += quietItem(input.quietSettings, input.quietMinuteOfDay)
        items += usageItem(input.usage7Days)
        // ترتيب العرض بالأولوية: الحرج أولًا فلا يبحث علي عنه.
        return AgentHealthReport(
            items.sortedBy { it.priority }, input.nowMs
        )
    }

    // ---------- موثوقية الخلفية (المنطق القائم نفسه) ----------

    private fun reliabilityItems(
        checks: List<ReliabilityCheck>
    ): List<HealthItem> = checks
        // قفل التطبيق له بند صحة خاص أدناه — لا عدّ مزدوج.
        .filter { it.id != ReliabilityItemId.APP_LOCK }
        .map { check ->
            val (title, why, priority) = when (check.id) {
                ReliabilityItemId.ACCESSIBILITY -> Triple(
                    "خدمة إمكانية الوصول",
                    "عين الوكيل ويده داخل التطبيقات — بدونها لا يعمل أصلًا.",
                    1
                )
                ReliabilityItemId.BATTERY -> Triple(
                    "إعفاء تحسين البطارية",
                    "بدونه قد يقتل النظام الوكيل في الخلفية فتتوقف مهامه.",
                    2
                )
                ReliabilityItemId.NOTIFICATIONS -> Triple(
                    "الإشعارات",
                    "تنبيهات التذكيرات وحالة التنفيذ وزر الإيقاف.",
                    10
                )
                ReliabilityItemId.OVERLAY -> Triple(
                    "الظهور فوق التطبيقات",
                    "للسهم المرئي وحبّة التحكم وبطاقة الموافقة العائمة.",
                    11
                )
                ReliabilityItemId.EXACT_ALARMS -> Triple(
                    "المنبهات والتذكيرات الدقيقة",
                    "حتى يرنّ المنبه والتذكير في وقتهما بالضبط.",
                    12
                )
                ReliabilityItemId.APP_LOCK -> Triple("", "", 99)
            }
            HealthItem(
                id = "reliability_${check.id.name.lowercase()}",
                titleAr = title,
                status = when (check.status) {
                    ReliabilityStatus.READY -> HealthStatus.READY
                    ReliabilityStatus.NEEDS_ACTION ->
                        HealthStatus.NEEDS_ACTION
                    ReliabilityStatus.NOT_APPLICABLE ->
                        HealthStatus.NOT_APPLICABLE
                },
                critical = check.critical,
                priority = priority,
                detailAr = when (check.status) {
                    ReliabilityStatus.READY -> "جاهز — مقاس من جهازك الآن."
                    ReliabilityStatus.NEEDS_ACTION ->
                        "غير جاهز — مقاس من جهازك الآن."
                    ReliabilityStatus.NOT_APPLICABLE ->
                        "إصدار أندرويد على جهازك لا يقيّده بإذن خاص."
                },
                whyAr = why,
                action = if (
                    check.status == ReliabilityStatus.NOT_APPLICABLE
                ) {
                    HealthAction.NONE
                } else {
                    HealthAction.SYSTEM_SETTINGS
                },
                actionLabelAr = "إعدادات النظام",
                reliabilityId = check.id
            )
        }

    // ---------- المزوّدات ----------

    private fun geminiItem(input: AgentHealthInput): HealthItem {
        val inCooldown = input.geminiCooldownUntilMs > input.nowMs
        val fallbackReady = input.providers.any {
            it.status == ProviderStatus.READY
        }
        return HealthItem(
            id = "gemini",
            titleAr = "Gemini الأساسي",
            status = if (inCooldown) {
                HealthStatus.NEEDS_ACTION
            } else {
                HealthStatus.READY
            },
            priority = if (fallbackReady) 6 else 3,
            detailAr = if (inCooldown) {
                "نفدت حصته المجانية مؤقتًا وهو في تهدئة — " +
                    if (fallbackReady) {
                        "الاحتياطي النصي يغطي القرارات النصية، " +
                            "ومهام الرؤية والصوت تنتظر عودته."
                    } else {
                        "لا احتياطي جاهزًا يغطيه، فالقرارات النصية " +
                            "والرؤية تنتظر عودته."
                    }
            } else {
                "جاهز — الأساسي لأنه يرى الشاشة ويستدعي الأدوات."
            },
            whyAr = "عقل الوكيل الأساسي؛ الاحتياطي نصي فقط ولا يرى الشاشة.",
            action = HealthAction.PROVIDERS,
            actionLabelAr = "المزوّدات المجانية"
        )
    }

    private fun fallbackProvidersItem(
        providers: List<HealthProviderInput>
    ): HealthItem {
        val anyReady = providers.any { it.status == ProviderStatus.READY }
        val anyAuthError = providers.any {
            it.status == ProviderStatus.AUTH_ERROR
        }
        val anyKey = providers.any {
            it.status != ProviderStatus.NO_KEY &&
                it.status != ProviderStatus.DISABLED
        }
        val detail = if (providers.isEmpty()) {
            "لا مزوّدات احتياطية معروفة."
        } else {
            providers.joinToString(" — ") {
                "${it.nameAr}: ${it.status.labelAr}"
            }
        }
        return HealthItem(
            id = "fallback_providers",
            titleAr = "المزوّدات الاحتياطية المجانية",
            status = when {
                anyReady -> HealthStatus.READY
                // بلا أي مفتاح: اختياري تمامًا، لا يُحسب نقصًا.
                !anyKey -> HealthStatus.NOT_APPLICABLE
                else -> HealthStatus.NEEDS_ACTION
            },
            priority = if (anyAuthError) 4 else 7,
            detailAr = when {
                !anyKey ->
                    "بلا مفاتيح بعد — اختياري؛ الوكيل يعمل على " +
                        "Gemini وحده كما اليوم. $detail"
                else -> detail
            },
            whyAr = "يغطي القرارات النصية عند نفاد حصة Gemini، " +
                "بمفتاحك المجاني فقط.",
            action = HealthAction.PROVIDERS,
            actionLabelAr = "المزوّدات المجانية"
        )
    }

    // ---------- نسخ/طابور/أعطال/إقلاع ----------

    private fun autoBackupItem(
        status: AutoBackupStatus,
        nowMs: Long
    ): HealthItem {
        val latest = status.latestAtMs
        val overdue = latest != null &&
            nowMs - latest >= AutoBackupLogic.WEEK_MS
        val needs = status.enabled &&
            (status.lastFailureAtMs != null || latest == null || overdue)
        return HealthItem(
            id = "auto_backup",
            titleAr = "النسخ الاحتياطي التلقائي المحلي",
            status = when {
                !status.enabled -> HealthStatus.NOT_APPLICABLE
                needs -> HealthStatus.NEEDS_ACTION
                else -> HealthStatus.READY
            },
            priority = 20,
            detailAr = when {
                !status.enabled ->
                    "مطفأ بقرارك — لا يُحسب نقصًا." +
                        if (latest != null) {
                            " آخر نسخة محفوظة موجودة (${status.count} نسخة)."
                        } else {
                            " لا نسخ محفوظة."
                        }
                status.lastFailureAtMs != null ->
                    "آخر محاولة إنشاء فشلت — افتح «حول» لرؤية " +
                        "الحالة واستعادة آخر نسخة إن وجدت."
                latest == null ->
                    "مفعّل لكن لا نسخة محفوظة بعد — يُفحص " +
                        "الاستحقاق عند فتح التطبيق."
                overdue ->
                    "أحدث نسخة أقدم من أسبوع (${status.count} " +
                        "نسخة محفوظة) — تُنشأ جديدة عند فتح التطبيق."
                else ->
                    "مفعّل ونسخة حديثة محفوظة (${status.count} " +
                        "نسخة، يُحتفظ بآخر ٣)."
            },
            whyAr = "نسخة أسبوعية داخل هاتفك فقط تحفظ إعداداتك " +
                "وحقائقك وإجراءاتك — بلا مفاتيح ولا سحابة.",
            action = HealthAction.ABOUT,
            actionLabelAr = "حول والنسخ الاحتياطي"
        )
    }

    private fun pendingItem(pending: HealthPendingInput): HealthItem {
        val needs = pending.needsConfirm > 0 || pending.expired > 0
        return HealthItem(
            id = "pending",
            titleAr = "الأوامر المعلقة",
            status = if (needs) {
                HealthStatus.NEEDS_ACTION
            } else {
                HealthStatus.READY
            },
            priority = 15,
            detailAr = if (pending.total == 0) {
                "لا أوامر تنتظر التنفيذ."
            } else {
                buildList {
                    if (pending.waiting > 0) {
                        add("${pending.waiting} بانتظار الشبكة")
                    }
                    if (pending.running > 0) {
                        add("${pending.running} يُنفّذ الآن")
                    }
                    if (pending.needsConfirm > 0) {
                        add(
                            "${pending.needsConfirm} بانتظار " +
                                "تأكيدك لأنه قديم"
                        )
                    }
                    if (pending.expired > 0) {
                        add("${pending.expired} منتهٍ لن يُنفّذ")
                    }
                }.joinToString(" — ")
            },
            whyAr = "أوامر طلبتها ولم تُنفّذ بعد — القديم منها " +
                "لا يُنفّذ تلقائيًا حتى تؤكده.",
            action = HealthAction.PENDING,
            actionLabelAr = "الأوامر المعلقة"
        )
    }

    private fun crashItem(lastCrashAtMs: Long?, nowMs: Long): HealthItem {
        val recent = lastCrashAtMs != null &&
            nowMs - lastCrashAtMs in 0 until RECENT_CRASH_MS
        return HealthItem(
            id = "crashes",
            titleAr = "أعطال التطبيق",
            status = if (recent) {
                HealthStatus.NEEDS_ACTION
            } else {
                HealthStatus.READY
            },
            priority = 25,
            detailAr = when {
                lastCrashAtMs == null ->
                    "لا أعطال مسجلة على هذا الجهاز."
                recent ->
                    "سُجّل عطل خلال آخر ٧ أيام — تفاصيله المنقّاة " +
                        "في التشخيص."
                else ->
                    "آخر عطل مسجل أقدم من ٧ أيام — تفاصيله في التشخيص."
            },
            whyAr = "عطل متكرر يعني مشكلة تستحق النظر قبل أن " +
                "توقف مهمة مهمة.",
            action = HealthAction.DIAGNOSTICS,
            actionLabelAr = "التشخيص وسجل الأعطال"
        )
    }

    private fun startupItem(samples: List<Long>): HealthItem {
        val median = StartupMetrics.median(samples)
        return HealthItem(
            id = "startup",
            titleAr = "زمن الإقلاع البارد",
            status = if (median == null) {
                HealthStatus.NOT_APPLICABLE
            } else {
                HealthStatus.READY
            },
            priority = 40,
            detailAr = if (median == null) {
                "غير مقاس بعد — يُقاس عند فتح التطبيق من الإغلاق."
            } else {
                "آخر قياس ${samples.last()} مللي ثانية، " +
                    "والوسيط $median من ${samples.size} قياسات."
            },
            whyAr = "إقلاع أسرع يعني وكيلًا جاهزًا لأمرك بلا انتظار.",
            action = HealthAction.DIAGNOSTICS,
            actionLabelAr = "التشخيص"
        )
    }

    // ---------- قفل/هدوء/استهلاك ----------

    private fun appLockItem(enabled: Boolean): HealthItem = HealthItem(
        id = "app_lock",
        titleAr = "قفل التطبيق",
        status = if (enabled) {
            HealthStatus.READY
        } else {
            HealthStatus.NOT_APPLICABLE
        },
        priority = 35,
        detailAr = if (enabled) {
            "مفعّل — يحمي الواجهة ببصمتك أو رمز جهازك."
        } else {
            "غير مفعّل — اختياري تمامًا ولا يُحسب نقصًا."
        },
        whyAr = "يحمي واجهة الوكيل وذاكرته ممن يمسك هاتفك.",
        action = HealthAction.ABOUT,
        actionLabelAr = "إعداد القفل في «حول»"
    )

    private fun quietItem(
        settings: QuietHoursSettings,
        minuteOfDay: Int
    ): HealthItem = HealthItem(
        id = "quiet_hours",
        titleAr = "ساعات الهدوء",
        status = if (settings.enabled) {
            HealthStatus.READY
        } else {
            HealthStatus.NOT_APPLICABLE
        },
        priority = 36,
        detailAr = if (settings.enabled) {
            QuietHoursPolicy.statusAr(settings, minuteOfDay)
        } else {
            "مطفأة — اختياري تمامًا ولا يُحسب نقصًا."
        },
        whyAr = "يكتم سرد الخطوات وإشعار اكتمال الطابور ليلًا، " +
            "ولا يكتم الموافقات ولا عمل الوكيل أبدًا.",
        action = HealthAction.ABOUT,
        actionLabelAr = "إعداد الهدوء في «حول»"
    )

    private fun usageItem(usage: WeeklyUsageInput): HealthItem =
        HealthItem(
            id = "usage_7d",
            titleAr = "استهلاك آخر ٧ أيام",
            status = if (usage.calls > 0) {
                HealthStatus.READY
            } else {
                HealthStatus.NOT_APPLICABLE
            },
            priority = 45,
            detailAr = WeeklySummary.usageLineAr(usage)
                .removePrefix("استهلاك النموذج: "),
            whyAr = "تعرف به إن كانت حصتك المجانية تكفي عادتك " +
                "أو تحتاج احتياطيًا.",
            action = HealthAction.USAGE,
            actionLabelAr = "شاشة الاستهلاك"
        )

    // ---------- مشاركة ----------

    /**
     * نص تقرير الصحة للمشاركة: بنود وحالات فقط — لا مفاتيح
     * ولا نصوص شاشة ولا حقائق ولا أوامر معلقة بنصها. يُنقّى
     * دفاعًا مزدوجًا، ولقطة لحظة المعاينة مصرّح بها في النص.
     */
    fun shareTextAr(
        report: AgentHealthReport,
        dateAr: (Long) -> String
    ): String {
        val lines = mutableListOf<String>()
        lines += "تقرير صحة وكيل الهاتف"
        lines += "وقت الفحص: ${dateAr(report.generatedAtMs)}"
        lines += "الخلاصة: ${report.summaryLineAr()} — " +
            report.headlineAr()
        lines += ""
        report.items.forEach { item ->
            val mark = when (item.status) {
                HealthStatus.READY -> "جاهز"
                HealthStatus.NEEDS_ACTION -> "يحتاج إجراء"
                HealthStatus.NOT_APPLICABLE -> "لا ينطبق"
            }
            lines += "• ${item.titleAr} [$mark]: ${item.detailAr}"
        }
        lines += ""
        lines += "هذا النص لقطة لحظة معاينته قبل المشاركة، " +
            "من فحص محلي على الجهاز بلا شبكة، ولا يحوي " +
            "مفاتيح ولا نصوص شاشة ولا حقائق محفوظة."
        return SensitiveDataScrubber.scrub(lines.joinToString("\n"))
    }
}
