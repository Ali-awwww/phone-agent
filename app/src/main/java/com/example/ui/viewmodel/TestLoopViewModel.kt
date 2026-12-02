package com.example.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.organizer.AppOrganizer
import com.example.organizer.InstalledAppInfo
import com.example.testloop.TestLoopConfig
import com.example.testloop.TestLoopRunner
import com.example.testloop.TestReport
import com.example.testloop.TestTarget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "TestLoopViewModel"

/** مهلة تأكيد أخذ تقرير الأخطاء — نفس مهلة بوابة الموافقة (120 ثانية). */
private const val BUG_REPORT_CONFIRM_TIMEOUT_MS = 120_000L

enum class TestLoopPhase {
    IDLE,
    RUNNING,
    /** بانتظار إجابة المستخدم في حوار تأكيد تقرير الأخطاء. */
    AWAITING_BUG_REPORT_CONFIRMATION,
    DONE
}

data class TestLoopUiState(
    val allApps: List<InstalledAppInfo> = emptyList(),
    val searchQuery: String = "",
    val selectedPackage: String? = null,
    val packageInput: String = "",
    val watchDurationMs: Long = TestLoopConfig.DEFAULT_WATCH_MS,
    val phase: TestLoopPhase = TestLoopPhase.IDLE,
    val progressText: String? = null,
    val elapsedSeconds: Int = 0,
    val latestReport: TestReport? = null,
    /** تقرير بانتظار تأكيد أخذ تقرير الأخطاء (يُعرض في الحوار). */
    val pendingConfirmationReport: TestReport? = null,
    val statusMessage: String? = null
) {
    val filteredApps: List<InstalledAppInfo>
        get() = allApps.filter { app ->
            val q = searchQuery.trim().lowercase()
            q.isEmpty() ||
                app.label.lowercase().contains(q) ||
                app.packageName.lowercase().contains(q)
        }

    val selectedApp: InstalledAppInfo?
        get() = allApps.firstOrNull { it.packageName == selectedPackage }
}

class TestLoopViewModel(
    private val appOrganizer: AppOrganizer,
    private val testLoopRunner: TestLoopRunner,
    private val appContext: Context
) : ViewModel() {

    private val _state = MutableStateFlow(TestLoopUiState())
    val state: StateFlow<TestLoopUiState> = _state.asStateFlow()

    private var testJob: Job? = null
    private var elapsedTimerJob: Job? = null
    private var confirmationDeferred: CompletableDeferred<Boolean>? = null

    init {
        viewModelScope.launch {
            try {
                appOrganizer.installedAppsFlow.collectLatest { apps ->
                    _state.update { it.copy(allApps = apps) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load installed apps", e)
                _state.update {
                    it.copy(statusMessage = "تعذر تحميل قائمة التطبيقات: ${e.localizedMessage}")
                }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query) }
    }

    fun selectApp(app: InstalledAppInfo) {
        _state.update { it.copy(selectedPackage = app.packageName, packageInput = "") }
    }

    fun updatePackageInput(input: String) {
        _state.update { it.copy(packageInput = input, selectedPackage = null) }
    }

    fun setWatchDuration(durationMs: Long) {
        _state.update { it.copy(watchDurationMs = durationMs) }
    }

    fun startTest() {
        if (_state.value.phase == TestLoopPhase.RUNNING ||
            _state.value.phase == TestLoopPhase.AWAITING_BUG_REPORT_CONFIRMATION
        ) return
        val target = resolveTarget() ?: return
        _state.update {
            it.copy(
                phase = TestLoopPhase.RUNNING,
                progressText = "جارٍ فتح «${target.label}»…",
                elapsedSeconds = 0,
                latestReport = null,
                pendingConfirmationReport = null,
                statusMessage = null
            )
        }
        elapsedTimerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                _state.update { it.copy(elapsedSeconds = it.elapsedSeconds + 1) }
            }
        }
        testJob = viewModelScope.launch {
            try {
                val watchMs = _state.value.watchDurationMs
                val report = withTimeoutOrNull(watchMs + 360_000L) {
                    testLoopRunner.runTest(
                        target = target,
                        watchDurationMs = watchMs,
                        onProgress = { step ->
                            _state.update { it.copy(progressText = step) }
                        },
                        confirmBugReport = { preliminary ->
                            askBugReportConfirmation(preliminary)
                        }
                    )
                }
                elapsedTimerJob?.cancel()
                if (report == null) {
                    _state.update {
                        it.copy(
                            phase = TestLoopPhase.IDLE,
                            progressText = null,
                            statusMessage = "انتهت مهلة الاختبار."
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            phase = TestLoopPhase.DONE,
                            progressText = null,
                            elapsedSeconds = 0,
                            latestReport = report
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                elapsedTimerJob?.cancel()
                _state.update {
                    it.copy(
                        phase = TestLoopPhase.IDLE,
                        progressText = null,
                        statusMessage = "انتهت مهلة الاختبار."
                    )
                }
            } catch (e: CancellationException) {
                elapsedTimerJob?.cancel()
                _state.update {
                    it.copy(
                        phase = TestLoopPhase.IDLE,
                        progressText = null,
                        statusMessage = "تم إلغاء الاختبار."
                    )
                }
                throw e
            } catch (e: Exception) {
                elapsedTimerJob?.cancel()
                Log.e(TAG, "Test loop failed", e)
                _state.update {
                    it.copy(
                        phase = TestLoopPhase.IDLE,
                        progressText = null,
                        statusMessage = "تعذّر إكمال الاختبار: ${e.localizedMessage}"
                    )
                }
            }
        }
    }

    /**
     * إلغاء الاختبار (v1.0.17 — ملاحظة المراجع 5): كان الإلغاء أثناء انتظار
     * تأكيد تقرير الأخطاء يكمل الـdeferred بـfalse إضافة إلى إلغاء المهمة،
     * فيتسابق الأمران — فإن فاز الإكمال رأى المستخدم تقريراً مكتملاً
     * «رُفض التقرير» بدل «أُلغي الاختبار». الآن يُلغى العمل وحده؛ فينتشر
     * CancellationException من await() داخل askBugReportConfirmation،
     * فيسجّل المنسّق CANCELLED وتعود الواجهة إلى IDLE برسالة الإلغاء.
     * لا يُكمل الـdeferred هنا أبداً — يُستبدل بواحد جديد عند بدء اختبار لاحق.
     */
    fun cancelTest() {
        testJob?.cancel()
        elapsedTimerJob?.cancel()
        confirmationDeferred = null
        testJob = null
        elapsedTimerJob = null
        _state.update {
            it.copy(
                phase = TestLoopPhase.IDLE,
                progressText = null,
                pendingConfirmationReport = null,
                statusMessage = "تم إلغاء الاختبار."
            )
        }
    }

    /**
     * يُستدعى من المنسّق بعد الخروج/الانهيار: يعرض حوار التأكيد ويعلّق
     * حتى يجيب المستخدم، أو 120 ثانية (بعدها يُعتبر رفضاً — Fail-Closed،
     * مثل بوابة الموافقة).
     */
    private suspend fun askBugReportConfirmation(preliminary: TestReport): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        confirmationDeferred = deferred
        _state.update {
            it.copy(
                phase = TestLoopPhase.AWAITING_BUG_REPORT_CONFIRMATION,
                pendingConfirmationReport = preliminary,
                progressText = "بانتظار تأكيدك لأخذ تقرير الأخطاء…"
            )
        }
        val answer = withTimeoutOrNull(BUG_REPORT_CONFIRM_TIMEOUT_MS) { deferred.await() } ?: false
        confirmationDeferred = null
        _state.update {
            it.copy(
                phase = TestLoopPhase.RUNNING,
                pendingConfirmationReport = null,
                progressText = "جارٍ أخذ تقرير الأخطاء…"
            )
        }
        return answer
    }

    fun answerBugReportConfirmation(approved: Boolean) {
        confirmationDeferred?.complete(approved)
    }

    /** يشارك نص تقرير الاختبار عبر شاشة المشاركة النظامية (واتساب/Drive/بريد). */
    fun shareReport() {
        val report = _state.value.latestReport ?: return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "تقرير اختبار «${report.target.label}»")
            putExtra(Intent.EXTRA_TEXT, report.toShareTextAr())
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "شارك تقرير الاختبار مع معاذ").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { appContext.startActivity(chooser) }
            .onFailure { err ->
                _state.update { it.copy(statusMessage = "تعذّر فتح شاشة المشاركة: ${err.localizedMessage}") }
            }
    }

    fun dismissReport() {
        _state.update { it.copy(latestReport = null, phase = TestLoopPhase.IDLE) }
    }

    fun clearStatusMessage() {
        _state.update { it.copy(statusMessage = null) }
    }

    /** يحدد الهدف: التطبيق المختار من القائمة، أو اسم حزمة مكتوب يدوياً (مثبّت فقط). */
    private fun resolveTarget(): TestTarget? {
        val state = _state.value
        state.selectedApp?.let { app ->
            return TestTarget(packageName = app.packageName, label = app.label)
        }
        val typed = state.packageInput.trim()
        if (typed.isEmpty()) {
            _state.update { it.copy(statusMessage = "اختر تطبيقاً من القائمة أو اكتب اسم حزمة أولاً.") }
            return null
        }
        val installed = state.allApps.firstOrNull { it.packageName == typed }
        if (installed != null) {
            return TestTarget(packageName = installed.packageName, label = installed.label)
        }
        val pm = appContext.packageManager
        val info = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    typed,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(typed, 0)
            }
        }.getOrNull()
        if (info == null || AppOrganizer.createLaunchIntent(appContext, typed) == null) {
            _state.update { it.copy(statusMessage = "التطبيق «$typed» غير مثبّت أو لا يمكن فتحه على هذا الهاتف.") }
            return null
        }
        val label = runCatching {
            info.applicationInfo?.let { pm.getApplicationLabel(it).toString() } ?: typed
        }.getOrDefault(typed)
        return TestTarget(packageName = typed, label = label)
    }

    class Factory(
        private val appOrganizer: AppOrganizer,
        private val testLoopRunner: TestLoopRunner,
        private val appContext: Context
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TestLoopViewModel(appOrganizer, testLoopRunner, appContext) as T
        }
    }
}
