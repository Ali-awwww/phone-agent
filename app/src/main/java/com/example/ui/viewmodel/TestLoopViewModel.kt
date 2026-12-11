package com.example.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.local.LearnedProcedureEntity
import com.example.data.local.PhoneAgentDatabase
import com.example.organizer.AppOrganizer
import com.example.organizer.InstalledAppInfo
import com.example.service.ScreenStateBridge
import com.example.teach.LearnedProcedure
import com.example.teach.LearnedProcedureRunner
import com.example.teach.LearnedProcedureShortcut
import com.example.teach.LearnedStep
import com.example.testloop.TestLoopConfig
import com.example.testloop.TestLoopRunner
import com.example.testloop.TestReport
import com.example.testloop.TestTarget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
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

/** مراحل التعلّم بالتقليد (v1.0.29 — teach). */
enum class TeachPhase {
    IDLE,
    RECORDING,
    /** بانتظار تسمية الإجراء بعد إيقاف التسجيل. */
    NAMING,
    RUNNING,
    /** بانتظار إجابة المستخدم في حوار موافقة أثناء التشغيل. */
    AWAITING_CONFIRMATION
}

data class TestLoopUiState(
    val allApps: List<InstalledAppInfo> = emptyList(),
    val searchQuery: String = "",
    val selectedPackage: String? = null,
    val packageInput: String = "",
    val watchDurationMs: Long = TestLoopConfig.DEFAULT_WATCH_MS,
    val phase: TestLoopPhase = TestLoopPhase.IDLE,
    val progressText: String? = null,
    val latestReport: TestReport? = null,
    /** تقرير بانتظار تأكيد أخذ تقرير الأخطاء (يُعرض في الحوار). */
    val pendingConfirmationReport: TestReport? = null,
    val statusMessage: String? = null,
    // v1.0.29 (teach): التعلّم بالتقليد.
    /** الإجراءات المتعلَّمة المحفوظة (أزراري). */
    val procedures: List<LearnedProcedureEntity> = emptyList(),
    val teachPhase: TeachPhase = TeachPhase.IDLE,
    val teachStatusAr: String? = null,
    val teachRecordedSteps: Int = 0,
    /** سؤال موافقة بانتظار الإجابة أثناء تشغيل إجراء متعلَّم. */
    val pendingTeachConfirmationAr: String? = null,
    /** آخر إجراء صار قديماً أثناء التشغيل (يُعرض مع زر إعادة التعليم). */
    val staleProcedureId: Long? = null,
    /** نتيجة آخر تشغيل فاشل (تسمّي الخطوة والسبب — لعرضها في البطاقة). */
    val lastFailedRun: LearnedProcedureRunner.RunResult? = null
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

    // v1.0.31 (P0-3): ثواني الاختبار في تدفق مستقل — تقرؤه شاشة
    // الاختبار (القسم 1) وحدها؛ فلا يعيد كل نبضة رسم قسم التعلّم.
    // (حكم هـ: هذا يحسّن الأداء، لكنه لا يُدَّعى إصلاحاً لما رآه
    // علي حتى يعيد QA إنتاج العرض بالتقسيم الثلاثي.)
    private val _elapsedSeconds = MutableStateFlow(0)
    val elapsedSeconds: StateFlow<Int> = _elapsedSeconds.asStateFlow()

    private var testJob: Job? = null
    private var elapsedTimerJob: Job? = null
    private var confirmationDeferred: CompletableDeferred<Boolean>? = null

    // v1.0.29 (teach): التعلّم بالتقليد — قاعدة الإجراءات + حالة التسجيل.
    private val learnedProcedureDao =
        PhoneAgentDatabase.getInstance(appContext).learnedProcedureDao()
    private var teachTimerJob: Job? = null
    private var teachRunJob: Job? = null
    private var teachConfirmationDeferred: CompletableDeferred<Boolean>? = null
    private var pendingTeachSteps: List<LearnedStep> = emptyList()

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
        refreshProcedures()
    }

    // --- v1.0.29 (teach): التعلّم بالتقليد -------------------------------

    fun refreshProcedures() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { learnedProcedureDao.getAll() }
                .onSuccess { list -> _state.update { it.copy(procedures = list) } }
        }
    }

    /**
     * يبدأ التعليم: المُسجِّل في الخدمة يلتقط نقراتك وتغيّرات
     * النوافذ. نفّذ التدفق بنفسك الآن (افتح الإعدادات… إلخ)، ثم
     * عُد هنا وأوقف التسجيل.
     */
    fun startTeaching() {
        if (_state.value.teachPhase == TeachPhase.RECORDING) return
        val service = ScreenStateBridge.getService()
        if (service == null) {
            _state.update {
                it.copy(teachStatusAr = "فعّل خدمة الوصول (إمكانية الوصول) أولاً — من تبويب الإعدادات.")
            }
            return
        }
        if (!service.startDemonstrationRecording()) {
            _state.update { it.copy(teachStatusAr = "تسجيل جارٍ بالفعل.") }
            return
        }
        _state.update {
            it.copy(
                teachPhase = TeachPhase.RECORDING,
                teachRecordedSteps = 0,
                teachStatusAr = "أسجّل الآن — نفّذ الخطوات بنفسك (افتح الإعدادات واطلب تقرير الأخطاء)، ثم عُد هنا وأوقف التسجيل."
            )
        }
        teachTimerJob?.cancel()
        teachTimerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val count = service.demonstrationRecordedStepCount()
                val stillRecording = service.isDemonstrationRecording()
                if (!stillRecording) {
                    // توقف ذاتي (شاشة حساسة / سقف / مهلة) — انتقل للتسمية.
                    stopTeaching()
                    break
                }
                if (count != _state.value.teachRecordedSteps) {
                    _state.update { it.copy(teachRecordedSteps = count) }
                }
            }
        }
    }

    /** يوقف التسجيل وينتقل لتسمية الإجراء (أو يعلن أنه فارغ). */
    fun stopTeaching() {
        teachTimerJob?.cancel()
        teachTimerJob = null
        val service = ScreenStateBridge.getService()
        val steps = service?.stopDemonstrationRecording().orEmpty()
        val earlyReason = service?.demonstrationStoppedEarlyReason()
        pendingTeachSteps = steps
        _state.update {
            it.copy(
                teachPhase = if (steps.isEmpty()) TeachPhase.IDLE else TeachPhase.NAMING,
                teachRecordedSteps = steps.size,
                teachStatusAr = earlyReason
                    ?: if (steps.isEmpty()) {
                        "لم تُسجَّل أي خطوة — نفّذ الخطوات أولاً ثم أوقف التسجيل."
                    } else {
                        "سُجّلت ${steps.size} خطوة — سمِّ الإجراء ليُحفظ في «أزراري»."
                    }
            )
        }
    }

    /** يلغي التعليم الجاري بلا حفظ. */
    fun cancelTeaching() {
        teachTimerJob?.cancel()
        teachTimerJob = null
        ScreenStateBridge.getService()?.stopDemonstrationRecording()
        pendingTeachSteps = emptyList()
        _state.update {
            it.copy(teachPhase = TeachPhase.IDLE, teachRecordedSteps = 0, teachStatusAr = null)
        }
    }

    /** يحفظ الخطوات المسجَّلة إجراءً مسمّى في «أزراري». */
    fun saveProcedure(name: String) {
        val steps = pendingTeachSteps
        val cleanName = name.trim()
        if (steps.isEmpty() || cleanName.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val procedure = LearnedProcedure(
                    name = cleanName,
                    steps = steps,
                    createdAtMs = System.currentTimeMillis(),
                    androidVersion = Build.VERSION.SDK_INT,
                    appVersion = BuildConfig.VERSION_NAME,
                    // v1.0.31 (P0-2): تدفق تقرير أخطاء؟ — يميّز زر
                    // «المسار الثابت» في بطاقة الفشل.
                    isBugReportFlow = com.example.teach.LearnedRunPolicy.isBugReportFlow(
                        steps,
                        com.example.testloop.BugReportDriver.TAKE_BUG_REPORT_LABELS
                    )
                )
                // جولة الإصلاح v1.0.29 (REVIEW §A بند 3): الاسم
                // فريد — حفظ الاسم نفسه مرتين كان يصنع صفين (زرين
                // مكررين في «أزراري») لأن upsert(REPLACE) يستبدل
                // على المفتاح الأساسي المولَّد تلقائياً (id = 0 →
                // صف جديد كل مرة) لا على الاسم. نبحث بالاسم أولاً
                // ونعيد استخدام معرّف الصف القائم فيُحدَّث الزر
                // نفسه بدل إضافة مكرر؛ والفهرس الفريد على `name`
                // في الكيان يحمي من السباق على مستوى قاعدة البيانات.
                val existing = learnedProcedureDao.getByName(cleanName)
                learnedProcedureDao.upsert(
                    LearnedProcedureEntity(
                        id = existing?.id ?: 0,
                        name = procedure.name,
                        stepsJson = procedure.toJson().toString(),
                        createdAtMs = procedure.createdAtMs,
                        status = "ACTIVE"
                    )
                )
                existing != null
            }.onSuccess { replaced ->
                pendingTeachSteps = emptyList()
                refreshProcedures()
                _state.update {
                    it.copy(
                        teachPhase = TeachPhase.IDLE,
                        teachRecordedSteps = 0,
                        teachStatusAr = if (replaced) {
                            "حُدِّث الإجراء «$cleanName» في «أزراري» بالخطوات الجديدة — بقي زراً واحداً."
                        } else {
                            "حُفظ الإجراء «$cleanName» في «أزراري» — اضغطه في أي وقت لتشغيله."
                        }
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(teachStatusAr = "تعذّر حفظ الإجراء: ${err.localizedMessage}")
                }
            }
        }
    }

    fun deleteProcedure(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { learnedProcedureDao.deleteById(id) }
            refreshProcedures()
        }
    }

    /**
     * v1.0.30: يطلب تثبيت اختصار شاشة رئيسية للإجراء (بطلب المستخدم
     * الصريح من زر «أزراري» — النظام يعرض تأكيد التثبيت، ولا شيء
     * يُثبَّت تلقائياً). الرسالة صادقة عن حدود النظام: الرفض من
     * المشغّل لا يكشفه `requestPinShortcut`، فالنص يقول «اطلب» لا
     * «تم» عند الفشل الصامت.
     */
    fun pinProcedureShortcut(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val entity = runCatching { learnedProcedureDao.getById(id) }.getOrNull()
            if (entity == null) {
                _state.update { it.copy(teachStatusAr = "الإجراء غير موجود.") }
                return@launch
            }
            val ok = LearnedProcedureShortcut.pinProcedureShortcut(
                appContext, entity.id, entity.name
            )
            _state.update {
                it.copy(
                    teachStatusAr = if (ok) {
                        "طُلب تثبيت اختصار «${entity.name}» على الشاشة الرئيسية — أكّد التثبيت من النافذة التي ظهرت."
                    } else {
                        "تعذّر طلب تثبيت الاختصار — مشغّل هاتفك قد لا يدعم تثبيت الاختصارات."
                    }
                )
            }
        }
    }

    fun dismissStaleNotice() {
        _state.update { it.copy(staleProcedureId = null, lastFailedRun = null) }
    }

    /**
     * يشغّل إجراءً متعلَّماً. تغيّر إصدار Android منذ التعليم
     * يُنبَّه به ولا يمنع التشغيل — والمُشغِّل نفسه يوقف التشغيل
     * ويعلّم الإجراء قديماً إن غابت عقدة.
     */
    fun runProcedure(id: Long) {
        if (_state.value.teachPhase == TeachPhase.RUNNING) return
        teachRunJob?.cancel()
        teachRunJob = viewModelScope.launch {
            val entity = runCatching { learnedProcedureDao.getById(id) }.getOrNull()
            if (entity == null) {
                _state.update { it.copy(teachStatusAr = "الإجراء غير موجود.") }
                return@launch
            }
            val procedure = LearnedProcedure.fromJson(entity.stepsJson)
            if (procedure == null || procedure.steps.isEmpty()) {
                _state.update { it.copy(teachStatusAr = "تعذّرت قراءة الإجراء «${entity.name}» — أعد تعليمه.") }
                return@launch
            }
            val service = ScreenStateBridge.getService()
            if (service == null) {
                _state.update {
                    it.copy(teachStatusAr = "فعّل خدمة الوصول (إمكانية الوصول) أولاً — من تبويب الإعدادات.")
                }
                return@launch
            }
            // v1.0.31 (P0-4): ملاحظة إصدار Android مدمجة في تحديث
            // التشغيل الواحد — لا تحديثان متتاليان.
            val versionNote = if (procedure.androidVersion != 0 &&
                procedure.androidVersion != Build.VERSION.SDK_INT
            ) {
                " (ملاحظة: تعلّم على Android ${procedure.androidVersion} وأنت الآن على Android ${Build.VERSION.SDK_INT} — قد تكون الواجهة تغيّرت.)"
            } else {
                ""
            }
            _state.update {
                it.copy(
                    teachPhase = TeachPhase.RUNNING,
                    staleProcedureId = null,
                    lastFailedRun = null,
                    teachStatusAr = "أشغّل «${procedure.name}»…$versionNote"
                )
            }
            try {
                val result = LearnedProcedureRunner().run(
                    procedure = procedure,
                    service = service,
                    onProgress = { stepAr ->
                        _state.update { it.copy(teachStatusAr = "«${procedure.name}» — $stepAr") }
                    },
                    onNeedsUserConfirmation = { questionAr ->
                        askTeachConfirmation(questionAr)
                    }
                )
                when {
                    result.success -> {
                        // v1.0.31 (P0-4): النجاح يعيد الإجراء إلى ACTIVE —
                        // إجراء صار قديماً مرة ثم نجح بعد تحديث الواجهة
                        // لا يبقى موسوماً «قديماً» إلى الأبد.
                        runCatching { learnedProcedureDao.updateStatus(id, "ACTIVE") }
                        refreshProcedures()
                        _state.update {
                            it.copy(
                                teachPhase = TeachPhase.IDLE,
                                lastFailedRun = null,
                                teachStatusAr = buildString {
                                    append("اكتمل «${procedure.name}» — ${result.stepsExecuted} خطوة.")
                                    if (result.skippedWaits.isNotEmpty()) {
                                        append(" (تخطيت انتظار الشاشة في ${result.skippedWaits.size} خطوة — أكملت بعدها بنجاح.)")
                                    }
                                    append(" اختر الشخص في شاشة المشاركة بنفسك.")
                                }
                            )
                        }
                    }
                    result.reason == com.example.teach.FailReason.AMBIGUOUS -> {
                        // الغموض لا يُعتّق الإجراء: الواجهة لم تتغيّر —
                        // نحتاج تعليماً أدق فقط؛ البطاقة تسمّي الخطوة.
                        _state.update {
                            it.copy(
                                teachPhase = TeachPhase.IDLE,
                                lastFailedRun = result,
                                staleProcedureId = id,
                                teachStatusAr = "تعذّر «${procedure.name}»: ${result.failedStepAr}"
                            )
                        }
                    }
                    result.stale -> {
                        runCatching {
                            learnedProcedureDao.updateStatus(id, "STALE")
                        }
                        refreshProcedures()
                        _state.update {
                            it.copy(
                                teachPhase = TeachPhase.IDLE,
                                lastFailedRun = result,
                                staleProcedureId = id,
                                teachStatusAr = "صار الإجراء «${procedure.name}» قديماً: ${result.failedStepAr}"
                            )
                        }
                    }
                    else -> {
                        _state.update {
                            it.copy(
                                teachPhase = TeachPhase.IDLE,
                                lastFailedRun = result,
                                staleProcedureId = id,
                                teachStatusAr = result.failedStepAr
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                _state.update {
                    it.copy(teachPhase = TeachPhase.IDLE, teachStatusAr = "أُلغي تشغيل «${procedure.name}».")
                }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Learned procedure run failed", e)
                _state.update {
                    it.copy(teachPhase = TeachPhase.IDLE, teachStatusAr = "تعذّر تشغيل «${procedure.name}»: ${e.localizedMessage}")
                }
            }
        }
    }

    /** يلغي تشغيل إجراء متعلَّم جارٍ. */
    fun cancelProcedureRun() {
        teachRunJob?.cancel()
        teachRunJob = null
        teachConfirmationDeferred = null
        _state.update {
            it.copy(teachPhase = TeachPhase.IDLE, pendingTeachConfirmationAr = null)
        }
    }

    /**
     * حوار موافقة أثناء تشغيل إجراء متعلَّم — نفس نمط
     * askBugReportConfirmation (مهلة 120 ثانية ثم رفض).
     */
    private suspend fun askTeachConfirmation(questionAr: String): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        teachConfirmationDeferred = deferred
        _state.update {
            it.copy(
                teachPhase = TeachPhase.AWAITING_CONFIRMATION,
                pendingTeachConfirmationAr = questionAr
            )
        }
        val answer = withTimeoutOrNull(
            com.example.teach.LearnedProcedureLimits.CONFIRM_TIMEOUT_MS
        ) { deferred.await() } ?: false
        teachConfirmationDeferred = null
        _state.update {
            it.copy(
                teachPhase = TeachPhase.RUNNING,
                pendingTeachConfirmationAr = null
            )
        }
        return answer
    }

    fun answerTeachConfirmation(approved: Boolean) {
        teachConfirmationDeferred?.complete(approved)
    }

    /**
     * المسار الثابت لأخذ تقرير الأخطاء (BugReportDriver) — بديل
     * الإجراء القديم حين يتعذّر تشغيله. لا يختار الشخص في شاشة
     * المشاركة أبداً — ذلك يدوي دائماً.
     */
    fun useFixedBugReportPath(procedureId: Long? = null) {
        viewModelScope.launch {
            val service = ScreenStateBridge.getService()
            if (service == null) {
                _state.update {
                    it.copy(teachStatusAr = "فعّل خدمة الوصول (إمكانية الوصول) أولاً — من تبويب الإعدادات.")
                }
                return@launch
            }
            // v1.0.31 (P0-4): البطاقة تُمسح عند بدء المسار الثابت.
            _state.update {
                it.copy(
                    staleProcedureId = null,
                    lastFailedRun = null,
                    teachStatusAr = "أستخدم المسار الثابت لأخذ تقرير الأخطاء…"
                )
            }
            val attempt = runCatching {
                com.example.testloop.BugReportDriver(appContext).takeBugReport(
                    service = service,
                    onProgress = { stepAr ->
                        _state.update { it.copy(teachStatusAr = stepAr) }
                    }
                )
            }.getOrNull()
            if (attempt?.shareOpened == true && procedureId != null) {
                // المسار الثابت نجح — الإجراء الذي استدعاه يعود ACTIVE.
                runCatching { learnedProcedureDao.updateStatus(procedureId, "ACTIVE") }
                refreshProcedures()
            }
            _state.update {
                it.copy(
                    teachStatusAr = when {
                        attempt == null -> "تعذّر تشغيل المسار الثابت."
                        attempt.shareOpened -> "فُتحت شاشة مشاركة تقرير الأخطاء — اختر الشخص بنفسك."
                        else -> "تعذّر المسار الثابت: ${attempt.failedStepAr}"
                    }
                )
            }
        }
    }

    // --- نهاية التعلّم بالتقليد -------------------------------------------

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
        _elapsedSeconds.value = 0
        _state.update {
            it.copy(
                phase = TestLoopPhase.RUNNING,
                progressText = "جارٍ فتح «${target.label}»…",
                latestReport = null,
                pendingConfirmationReport = null,
                statusMessage = null
            )
        }
        elapsedTimerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                _elapsedSeconds.value++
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
        val chooser = Intent.createChooser(intent, "شارك تقرير الاختبار").apply {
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
