package com.example.testloop

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import com.example.data.local.ActionLogRepository
import com.example.data.local.ActionStatus
import com.example.game.GameAccessGate
import com.example.organizer.AppOrganizer
import com.example.service.ScreenStateBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

/**
 * منسّق حلقة «اختبر وبلّغ» — يشغّل التطبيق ويراقبه ويقود أخذ تقرير الأخطاء.
 *
 * يعيد استخدام القطع الموجودة ولا يعيد اختراعها:
 * - الإطلاق عبر AppOrganizer.createLaunchIntent (نفس ما يستخدمه التلخيص).
 * - بوابة الألعاب GameAccessGate قبل الفتح (تمنع فتح لعبة دون إمكانية وصول).
 * - المراقبة عبر خدمة إمكانية الوصول: getActivePackageName() كل 500ms
 *   + لقطة شاشة لحظة الخروج فقط لتمييز الانهيار (بلا قراءة logcat أبداً).
 * - السجل عبر ActionLogRepository (نفس جدول السجل — بلا تغيير في قاعدة
 *   البيانات ولا رفع لإصدارها).
 *
 * الإرسال (قرار v1 الصريح): لا رفع تلقائي إلى Drive — التطبيق لا يملك
 * مصادقة Drive أصلاً (لا Google Sign-In ولا نطاق Drive؛ Firebase Auth
 * معطّل في build.gradle.kts)، وإضافتها تعني إذناً ونطاقاً جديدين خارج
 * نطاق هذه الميزة. بدلاً من ذلك: (أ) القائد يولّد تقرير الأخطاء ويفتح
 * شاشة المشاركة النظامية فينقر المستخدم Drive/واتساب/بريد لإرساله إلى
 * المطوّر بنقرة واحدة؛ (ب) بطاقة تقرير الاختبار النصية تُشارك من التطبيق
 * نفسه عبر شاشة المشاركة (ACTION_SEND) إلى المطوّر.
 */
class TestLoopRunner(
    private val context: Context,
    private val actionLogRepository: ActionLogRepository
) {
    private val bugReportDriver = BugReportDriver(context)

    /**
     * يشغّل اختباراً كاملاً ويعيد تقريره.
     *
     * @param confirmBugReport يُستدعى بعد الخروج/الانهيار فقط، مع التقرير
     * الأولي، ويعلّق حتى يجيب المستخدم في حوار التأكيد (true = خذ التقرير
     * وشاركه، false = اكتفِ بتقرير الاختبار). لا يُستدعى أبداً إن بقي
     * التطبيق حياً أو فشل الإطلاق.
     */
    suspend fun runTest(
        target: TestTarget,
        watchDurationMs: Long = TestLoopConfig.DEFAULT_WATCH_MS,
        onProgress: ((String) -> Unit)? = null,
        confirmBugReport: suspend (TestReport) -> Boolean
    ): TestReport {
        val startedAtMs = System.currentTimeMillis()
        val resolvedTarget = target.copy(versionName = resolveVersionName(target.packageName))
        try {
            return execute(resolvedTarget, watchDurationMs, startedAtMs, onProgress, confirmBugReport)
        } catch (e: CancellationException) {
            runCatching {
                actionLogRepository.logAction(
                    title = "اختبار «${resolvedTarget.label}» — أُلغي",
                    details = "ألغى المستخدم اختبار «${resolvedTarget.label}» قبل اكتماله.",
                    status = ActionStatus.CANCELLED,
                    actionType = "TESTLOOP_RUN"
                )
            }
            throw e
        }
    }

    private suspend fun execute(
        target: TestTarget,
        watchDurationMs: Long,
        startedAtMs: Long,
        onProgress: ((String) -> Unit)?,
        confirmBugReport: suspend (TestReport) -> Boolean
    ): TestReport {
        val service = ScreenStateBridge.getService()
        if (service == null) {
            return finishWithLog(
                TestReport(
                    target = target,
                    startedAtMs = startedAtMs,
                    outcome = TestOutcome.LAUNCH_FAILED,
                    aliveMs = 0L,
                    watchedMs = watchDurationMs,
                    noteAr = "خدمة إمكانية الوصول غير مفعّلة — فعّلها من شاشة الإعدادات أولاً."
                )
            )
        }

        val gate = GameAccessGate.checkBeforeOpeningApp(
            context = context,
            packageName = target.packageName,
            label = target.label
        )
        if (!gate.allowed) {
            return finishWithLog(
                TestReport(
                    target = target,
                    startedAtMs = startedAtMs,
                    outcome = TestOutcome.LAUNCH_FAILED,
                    aliveMs = 0L,
                    watchedMs = watchDurationMs,
                    noteAr = gate.explanationAr
                )
            )
        }

        val launchIntent = AppOrganizer.createLaunchIntent(context, target.packageName)
        if (launchIntent == null) {
            return finishWithLog(
                TestReport(
                    target = target,
                    startedAtMs = startedAtMs,
                    outcome = TestOutcome.LAUNCH_FAILED,
                    aliveMs = 0L,
                    watchedMs = watchDurationMs,
                    noteAr = "لا يمكن فتح التطبيق «${target.label}» — لا نشاط إطلاق له."
                )
            )
        }

        ScreenStateBridge.setScreenReadActive(true)
        try {
            onProgress?.invoke("جارٍ فتح «${target.label}»…")
            context.startActivity(launchIntent)
            val launchedAtMs = SystemClock.elapsedRealtime()
            val machine = TestLoopStateMachine(
                targetPackage = target.packageName,
                watchDurationMs = watchDurationMs,
                launchedAtMs = launchedAtMs
            )

            // حلقة المراقبة: قراءة حزمة المقدمة كل 500ms، ولقطة شاشة فقط
            // عند مغادرة التطبيق للمقدمة (لتمييز حوار الانهيار).
            var lastResult = machine.onTick("", crashDialogVisible = false, nowMs = launchedAtMs)
            var watchStartedAtMs: Long? = null
            while (!machine.isFinished) {
                coroutineContext.ensureActive()
                delay(TestLoopConfig.POLL_INTERVAL_MS)
                val nowMs = SystemClock.elapsedRealtime()
                val foreground = runCatching { service.getActivePackageName() }.getOrDefault("")
                val crashVisible = if (foreground != target.packageName) {
                    val snapshot = runCatching { service.captureCurrentScreen() }.getOrNull()
                    CrashDialogPhrases.containsCrashPhrase(snapshot?.visibleTexts.orEmpty())
                } else {
                    false
                }
                lastResult = machine.onTick(foreground, crashVisible, nowMs)
                if (lastResult.state == TestLoopStateMachine.State.WATCHING && watchStartedAtMs == null) {
                    watchStartedAtMs = nowMs
                    onProgress?.invoke("«${target.label}» يعمل — جارٍ مراقبته…")
                }
                // شبكة أمان: إن بقيت قراءات الحزمة فارغة إلى الأبد (تطبيق يحجب
                // حزمته عن إمكانية الوصول) فلا نعلّق — بعد انتهاء مدة المراقبة
                // زائد دقيقة يُحسب حياً لأنه لم يُرصد خروجه أبداً.
                val watchStart = watchStartedAtMs
                if (watchStart != null && nowMs - watchStart > watchDurationMs + 60_000L) {
                    lastResult = TestLoopStateMachine.TickResult(
                        state = TestLoopStateMachine.State.FINISHED,
                        finishReason = TestLoopStateMachine.FinishReason.ALIVE,
                        aliveMs = watchDurationMs
                    )
                    break
                }
            }

            // لقطة أخيرة بعد انتهاء المراقبة (v1.0.17 — ملاحظة المراجع 1):
            // حوار انهيار يظهر متأخراً بعد ثانية تأكيد الخروج، أو فوق التطبيق
            // وهو ما زال في المقدمة (فلا تُلتقط له لقطة أثناء الحلقة)، كان
            // يُصنَّف خروجاً مفاجئاً. اللقطة الأخيرة ترقّيه إلى انهيار مؤكد.
            // لا تغيّر النتيجة إن لم يظهر حوار انهيار، ولا تؤثر في ALIVE.
            if (lastResult.finishReason == TestLoopStateMachine.FinishReason.EXITED_UNEXPECTEDLY) {
                val finalSnapshot = runCatching { service.captureCurrentScreen() }.getOrNull()
                val lateCrashVisible = CrashDialogPhrases.containsCrashPhrase(
                    finalSnapshot?.visibleTexts.orEmpty()
                )
                lastResult = machine.noteCrashDialogAfterExit(
                    crashDialogVisible = lateCrashVisible,
                    nowMs = SystemClock.elapsedRealtime()
                )
            }

            val outcome = when (lastResult.finishReason) {
                TestLoopStateMachine.FinishReason.ALIVE -> TestOutcome.ALIVE
                TestLoopStateMachine.FinishReason.CRASHED -> TestOutcome.CRASHED
                TestLoopStateMachine.FinishReason.EXITED_UNEXPECTEDLY -> TestOutcome.EXITED_UNEXPECTEDLY
                TestLoopStateMachine.FinishReason.LAUNCH_FAILED -> TestOutcome.LAUNCH_FAILED
                null -> TestOutcome.CANCELLED
            }
            var report = TestReport(
                target = target,
                startedAtMs = startedAtMs,
                outcome = outcome,
                aliveMs = lastResult.aliveMs,
                watchedMs = watchDurationMs
            )

            if (report.needsBugReport) {
                onProgress?.invoke("خرج التطبيق — يُطلب تأكيدك قبل أخذ تقرير الأخطاء…")
                val approved = confirmBugReport(report)
                report = if (!approved) {
                    report.copy(bugReportStatus = BugReportStatus.DECLINED_BY_USER)
                } else {
                    onProgress?.invoke("جارٍ أخذ تقرير الأخطاء من واجهة النظام…")
                    val attempt = bugReportDriver.takeBugReport(service, onProgress)
                    if (attempt.shareOpened) {
                        report.copy(bugReportStatus = BugReportStatus.TAKEN_AND_SHARE_OPENED)
                    } else {
                        report.copy(
                            bugReportStatus = BugReportStatus.FAILED,
                            bugReportFailureStepAr = attempt.failedStepAr
                        )
                    }
                }
            }
            return finishWithLog(report)
        } finally {
            ScreenStateBridge.setScreenReadActive(false)
        }
    }

    private suspend fun finishWithLog(report: TestReport): TestReport {
        val status = when (report.outcome) {
            TestOutcome.ALIVE -> ActionStatus.SUCCESS
            TestOutcome.CRASHED, TestOutcome.EXITED_UNEXPECTEDLY,
            TestOutcome.LAUNCH_FAILED -> ActionStatus.FAILED
            TestOutcome.CANCELLED -> ActionStatus.CANCELLED
        }
        runCatching {
            actionLogRepository.logAction(
                title = "اختبار «${report.target.label}» — ${report.outcome.labelAr}",
                details = report.toShareTextAr(),
                status = status,
                actionType = "TESTLOOP_RUN"
            )
        }
        return report
    }

    private fun resolveVersionName(packageName: String): String? {
        return runCatching {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0L)
                ).versionName
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0).versionName
            }
        }.getOrNull()
    }
}
