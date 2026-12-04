package com.example.executor

import android.content.Context
import com.example.data.local.ActionLogRepository
import com.example.data.local.ActionStatus
import com.example.service.ScreenStateBridge
import kotlinx.coroutines.delay

/**
 * منسّق المنفّذ العام — تثبيت تطبيق (v1.0.23).
 *
 * يستدعيه CommandsViewModel **بعد** موافقة علي الصريحة على التطبيق المحدد
 * في حوار التثبيت — بلا موافقة لا يُستدعى أصلاً (آلة الحالات تبدأ
 * AWAITING_CONSENT ولا تنتقل إلى RUNNING إلا عبر onConsentGranted()).
 *
 * المسار (بحث §5 الخيار أ):
 * فتح صفحة التفاصيل ← (نقر الوكيل للزر فقط إن فُعّل مفتاح Q1 بقرار علي،
 * وإلا انتظار ضغطة علي بيده) ← مراقبة الاكتمال باستطلاع PackageManager
 * كل ثانيتين حتى 10 دقائق ← تقرير + سجل INSTALL_APP.
 *
 * لا يرمي استثناءات إلى المتصل — أي فشل يُعاد كتقرير فاشل مع قاعدته
 * ورسالتها العربية، ليظهر في المحادثة والسجل.
 */
class GenericTaskRunner(
    private val context: Context,
    private val actionLogRepository: ActionLogRepository
) {
    private val playStoreDriver = PlayStoreDriver(context)

    /** نتيجة مهمة تثبيت واحدة — تقرير جاهز للعرض في المحادثة. */
    data class InstallReport(
        val target: InstallTarget,
        val success: Boolean,
        val stopRule: StopRule? = null,
        val reportAr: String,
        /** اسم التطبيق كما ظهر على صفحة المتجر (يفيد مسار «ثبّت هذا التطبيق»). */
        val storeTitleAr: String? = null
    )

    /**
     * ينفّذ التثبيت بعد الموافقة.
     *
     * @param target الهدف (حزمة معروفة أو null لمسار «ثبّت هذا التطبيق»).
     * @param onProgress تقدّم عربي قصير يُعرض حياً في المحادثة.
     * @param onBeforeInstallTap (v1.0.29 arrow) يُستدعى بحدود زر
     *   «تثبيت» قبل النقر عليه مباشرة — ليحرّك السهم المرئي إليه؛
     *   null تعني أن الزر ليس على الشاشة بعد.
     */
    suspend fun runInstall(
        target: InstallTarget,
        onProgress: ((String) -> Unit)? = null,
        onBeforeInstallTap: (suspend (android.graphics.Rect?) -> Unit)? = null
    ): InstallReport {
        val machine = GenericTaskStateMachine().apply { onConsentGranted() }
        val startedAtMs = System.currentTimeMillis()

        val service = ScreenStateBridge.getService()
        if (service == null) {
            val stopped = machine.onStopRule(StopRule.SERVICE_NOT_ENABLED)
            return finishWithLog(
                target = target, success = false, stopRule = stopped.stopRule,
                reportAr = StopRule.SERVICE_NOT_ENABLED.messageAr, startedAtMs = startedAtMs
            )
        }

        val packageName = target.packageName
        if (!packageName.isNullOrBlank()) {
            // مثبّت أصلاً؟ لا خطة ولا حوار ولا نقر — تقرير فوري.
            if (playStoreDriver.isInstalled(packageName)) {
                machine.onDone()
                return finishWithLog(
                    target = target, success = true, stopRule = null,
                    reportAr = "تطبيق «${target.appName}» مثبّت أصلاً على جهازك — لا حاجة لتنزيله.",
                    startedAtMs = startedAtMs
                )
            }
            onProgress?.invoke("جارٍ فتح صفحة «${target.appName}» في Play Store…")
            if (!playStoreDriver.openDetailsPage(packageName)) {
                val stopped = machine.onStopRule(StopRule.STEP_TIMEOUT)
                return finishWithLog(
                    target = target, success = false, stopRule = stopped.stopRule,
                    reportAr = "تعذّر فتح صفحة «${target.appName}» في المتجر — تأكد من اتصال الشبكة وأن المتجر يعمل.",
                    startedAtMs = startedAtMs
                )
            }
        } else {
            // مسار «ثبّت هذا التطبيق»: صفحة التفاصيل مفتوحة أصلاً أمام علي.
            onProgress?.invoke("أقرأ صفحة التطبيق المفتوحة أمامك في المتجر…")
            val foreground = runCatching { service.getActivePackageName() }.getOrDefault("")
            if (foreground != GenericTaskConfig.PLAY_STORE_PACKAGE) {
                machine.onStopRule(StopRule.STEP_TIMEOUT)
                return finishWithLog(
                    target = target, success = false, stopRule = StopRule.STEP_TIMEOUT,
                    reportAr = "لم أجد المتجر مفتوحاً أمامك — افتح صفحة التطبيق في Play Store أولاً ثم قل «ثبّت هذا التطبيق».",
                    startedAtMs = startedAtMs
                )
            }
        }
        machine.onStepCompleted()

        // انتظار ظهور صفحة المتجر (مع كشف شروط التوقف أثناء الانتظار).
        val pageStop = playStoreDriver.waitForStorePage(service)
        if (pageStop != null) {
            machine.onStopRule(pageStop)
            return finishWithLog(
                target = target, success = false, stopRule = pageStop,
                reportAr = pageStop.messageAr, startedAtMs = startedAtMs
            )
        }

        // عنوان التطبيق كما يظهر على الصفحة (للسجل — يفيد مسار «هذا التطبيق»).
        val storeTitle = runCatching { service.captureCurrentScreen()?.visibleTexts?.firstOrNull { it.isNotBlank() } }.getOrNull()
        val effectiveTarget = if (packageName.isNullOrBlank() && !storeTitle.isNullOrBlank()) {
            target.copy(appName = storeTitle)
        } else {
            target
        }

        // v1.0.29 (arrow): السهم إلى زر «تثبيت» قبل النقر عليه.
        onBeforeInstallTap?.invoke(service.findTargetBounds("تثبيت"))
        // نقر الزر عبر الوكيل فقط خلف مفتاح Q1؛ افتراضياً انتظار ضغطة علي.
        // v1.0.29 (Q4a): التطبيق الموافَق عليه هو effectiveTarget نفسه
        // (الخطة التي وافق عليها علي تسمّيه) — والبوابة داخل
        // clickInstallIfAllowed ترفض النقر إن انحرفت الصفحة إلى تطبيق آخر.
        when (playStoreDriver.clickInstallIfAllowed(service, approved = effectiveTarget)) {
            PlayStoreDriver.InstallTapResult.TAPPED_BY_AGENT -> {
                onProgress?.invoke("نقرت زر «تثبيت» بعد موافقتك — جارٍ التنزيل…")
                machine.onStepCompleted()
            }
            PlayStoreDriver.InstallTapResult.DISABLED_BY_FLAG -> {
                machine.onWaitingForUser()
                onProgress?.invoke("صفحة «${effectiveTarget.appName}» مفتوحة في المتجر — اضغط زر «تثبيت» بنفسك وسأراقب اكتمال التثبيت.")
                delay(2000L)
                machine.onUserActed()
            }
            PlayStoreDriver.InstallTapResult.NOT_FOUND -> {
                // قد تكون تسمية مختلفة على XOS أو التطبيق مدفوع — لا نفشل فوراً:
                // ننتقل للمراقبة، فإن ظهرت شاشة دفع أوقفها المراقب بقاعدتها،
                // وإن ضغط علي «تثبيت» بيده رُصد الاكتمال.
                onProgress?.invoke("لم أجد زر «تثبيت» على الصفحة — إن كان ظاهراً اضغطه بنفسك وسأراقب الاكتمال.")
            }
            PlayStoreDriver.InstallTapResult.NOT_APPROVED_FOR_THIS_APP -> {
                // v1.0.29 (Q4a): الصفحة أمامنا ليست التطبيق الموافَق عليه —
                // توقف صريح بلا نقر وبلا مراقبة (المراقبة قد ترصد تثبيتاً
                // لتطبيق لم يوافق عليه علي).
                machine.onStopRule(StopRule.NOT_APPROVED_APP)
                return finishWithLog(
                    target = effectiveTarget, success = false, stopRule = StopRule.NOT_APPROVED_APP,
                    reportAr = StopRule.NOT_APPROVED_APP.messageAr,
                    startedAtMs = startedAtMs
                )
            }
            PlayStoreDriver.InstallTapResult.SENSITIVE_BLOCKED -> {
                machine.onStopRule(StopRule.SENSITIVE_SCREEN)
                return finishWithLog(
                    target = effectiveTarget, success = false, stopRule = StopRule.SENSITIVE_SCREEN,
                    reportAr = "الصفحة تحوي عنصراً حساساً (دفع أو كلمة مرور) فرفضت النقر — ${StopRule.SENSITIVE_SCREEN.messageAr}",
                    startedAtMs = startedAtMs
                )
            }
        }

        // مراقبة الاكتمال (PackageManager + نصوص الصفحة) حتى 10 دقائق.
        return when (val outcome = playStoreDriver.waitForInstallCompletion(service, packageName, onProgress)) {
            is PlayStoreDriver.InstallWaitOutcome.Installed -> {
                machine.onStepCompleted()
                machine.onDone()
                finishWithLog(
                    target = effectiveTarget, success = true, stopRule = null,
                    // FIX ROUND 1 (F2 للمراجع): في مسار «ثبّت هذا التطبيق»
                    // (بلا حزمة) لا زر فتح مرفقاً، فالنص لا يعد به — يقول
                    // «افتحه من المتجر» بدل «اضغط على التطبيق أدناه».
                    reportAr = installSuccessReportAr(
                        effectiveTarget.appName,
                        packageKnown = !packageName.isNullOrBlank()
                    ),
                    startedAtMs = startedAtMs,
                    storeTitleAr = storeTitle
                )
            }
            is PlayStoreDriver.InstallWaitOutcome.TimedOut -> {
                machine.onStopRule(StopRule.INSTALL_TIMEOUT)
                finishWithLog(
                    target = effectiveTarget, success = false, stopRule = StopRule.INSTALL_TIMEOUT,
                    reportAr = StopRule.INSTALL_TIMEOUT.messageAr, startedAtMs = startedAtMs
                )
            }
            is PlayStoreDriver.InstallWaitOutcome.Stopped -> {
                machine.onStopRule(outcome.rule)
                val detail = if (outcome.rule == StopRule.PLAY_PROTECT && outcome.detailAr.isNotBlank()) {
                    "\nالتحذير كما ظهر: «${outcome.detailAr}»"
                } else ""
                finishWithLog(
                    target = effectiveTarget, success = false, stopRule = outcome.rule,
                    reportAr = outcome.rule.messageAr + detail, startedAtMs = startedAtMs
                )
            }
        }
    }

    private suspend fun finishWithLog(
        target: InstallTarget,
        success: Boolean,
        stopRule: StopRule?,
        reportAr: String,
        startedAtMs: Long,
        storeTitleAr: String? = null
    ): InstallReport {
        val status = when {
            success -> ActionStatus.SUCCESS
            stopRule == StopRule.USER_CANCELLED -> ActionStatus.CANCELLED
            else -> ActionStatus.FAILED
        }
        val elapsedSeconds = (System.currentTimeMillis() - startedAtMs) / 1000L
        runCatching {
            actionLogRepository.logAction(
                title = if (success) "تثبيت «${target.appName}» — تم" else "تثبيت «${target.appName}» — لم يكتمل",
                details = "$reportAr (استغرق ${elapsedSeconds} ث، الحزمة: ${target.packageName ?: "غير معروفة"})",
                status = status,
                actionType = "INSTALL_APP"
            )
        }
        return InstallReport(
            target = target,
            success = success,
            stopRule = stopRule,
            reportAr = reportAr,
            storeTitleAr = storeTitleAr
        )
    }
}
