package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.teach.FailReason
import com.example.teach.LearnedProcedure
import com.example.teach.LearnedRunPolicy
import com.example.testloop.BugReportStatus
import com.example.testloop.TestLoopConfig
import com.example.testloop.TestOutcome
import com.example.ui.theme.AppleCard
import com.example.ui.theme.AppleGroupedSection
import com.example.ui.theme.ApplePrimaryButton
import com.example.ui.theme.AppleQuietNote
import com.example.ui.theme.AppleTeal
import com.example.ui.theme.AppleOnTeal
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary
import com.example.ui.theme.AppleSeparator
import com.example.ui.theme.AppleCardSecondary
import com.example.ui.viewmodel.TeachPhase
import com.example.ui.viewmodel.TestLoopPhase
import com.example.ui.viewmodel.TestLoopViewModel
import com.ali.theme.aliButtonShape
import com.ali.theme.aliAccentBorder
import com.ali.theme.aliPersonalityShape
import com.example.ui.theme.AppleAccentRule
import com.example.ui.components.DialogSecondaryAction

/**
 * شاشة «اختبار تطبيقاً» — إعادة التصميم المعتمدة (v1.0.29):
 * قسمان واضحان على نمط Apple الداكن:
 *  (1) «اختبار تطبيق»: اختيار التطبيق + المدة + «ابدأ الاختبار»
 *      (كما كان، منظّفاً).
 *  (2) «علّم الوكيل»: «ابدأ التعليم» → ينفّذ علي التدفق مرة
 *      → يتعلّمه الوكيل → إجراءات مسماة في «أزراري»، ضغطة
 *      واحدة تشغّل التدفق كاملاً، وكل زر قابل للحذف.
 * بلا لافتة كهرمانية — التحذير سطر هادئ تحت العنوان.
 * نص محايد بلا أسماء أشخاص. حارس التفاف النص في كل الصفوف.
 */
@Composable
fun TestLoopScreen(viewModel: TestLoopViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // v1.0.31 (P0-3): ثواني الاختبار في تدفق مستقل — نص المؤقّت
    // وحده يعيد الرسم، لا قسم التعلّم كله.
    val elapsedSeconds by viewModel.elapsedSeconds.collectAsStateWithLifecycle()
    val isBusy = state.phase == TestLoopPhase.RUNNING ||
        state.phase == TestLoopPhase.AWAITING_BUG_REPORT_CONFIRMATION
    val isTeaching = state.teachPhase == TeachPhase.RECORDING ||
        state.teachPhase == TeachPhase.AWAITING_CONFIRMATION
    val isTeachRunning = state.teachPhase == TeachPhase.RUNNING ||
        state.teachPhase == TeachPhase.AWAITING_CONFIRMATION
    var teachName by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            text = stringResource(R.string.testloop_title),
            color = AppleTextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            softWrap = true
        )
        AppleAccentRule()
        Spacer(modifier = Modifier.height(4.dp))
        // التحذير سطر هادئ تحت العنوان — بلا لافتة كهرمانية.
        AppleQuietNote(text = stringResource(R.string.testloop_quiet_warning))
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.testloop_subtitle),
            color = AppleTextSecondary,
            fontSize = 13.sp,
            softWrap = true
        )
        Spacer(modifier = Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // ---- القسم 1: اختبار تطبيق ----
            item {
                AppleGroupedSection(
                    header = stringResource(R.string.testloop_section_test)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            shape = aliButtonShape(),
                            value = state.searchQuery,
                            onValueChange = { viewModel.updateSearchQuery(it) },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = {
                                Text(
                                    stringResource(R.string.testloop_search_hint),
                                    color = AppleTextSecondary,
                                    softWrap = true
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = AppleTextSecondary
                                )
                            },
                            singleLine = true,
                            enabled = !isBusy,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = AppleTextPrimary,
                                unfocusedTextColor = AppleTextPrimary,
                                focusedBorderColor = AppleTeal,
                                unfocusedBorderColor = AppleSeparator.copy(alpha = 0.3f)
                            )
                        )

                        state.filteredApps.forEach { app ->
                            val selected = state.selectedPackage == app.packageName
                            AppleCard(
                                containerColor = if (selected) {
                                    AppleTeal.copy(alpha = 0.12f)
                                } else {
                                    AppleCardSecondary
                                },
                                onClick = { if (!isBusy) viewModel.selectApp(app) }
                            ) {
                                Column(
                                    modifier = Modifier.padding(
                                        horizontal = 12.dp,
                                        vertical = 10.dp
                                    )
                                ) {
                                    Text(
                                        text = app.label,
                                        color = AppleTextPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        softWrap = true
                                    )
                                    Text(
                                        text = app.packageName,
                                        color = AppleTextSecondary,
                                        fontSize = 12.sp,
                                        softWrap = true
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            shape = aliButtonShape(),
                            value = state.packageInput,
                            onValueChange = { viewModel.updatePackageInput(it) },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = {
                                Text(
                                    stringResource(R.string.testloop_package_hint),
                                    color = AppleTextSecondary,
                                    softWrap = true
                                )
                            },
                            singleLine = true,
                            enabled = !isBusy,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = AppleTextPrimary,
                                unfocusedTextColor = AppleTextPrimary,
                                focusedBorderColor = AppleTeal,
                                unfocusedBorderColor = AppleSeparator.copy(alpha = 0.3f)
                            )
                        )

                        Text(
                            text = stringResource(R.string.testloop_watch_label),
                            color = AppleTextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            softWrap = true
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TestLoopConfig.WATCH_OPTIONS_MS.forEach { optionMs ->
                                val selected = state.watchDurationMs == optionMs
                                val label = when (optionMs) {
                                    60_000L -> stringResource(R.string.testloop_watch_1min)
                                    180_000L -> stringResource(R.string.testloop_watch_3min)
                                    else -> stringResource(R.string.testloop_watch_5min)
                                }
                                if (selected) {
                                    Button(
                                        border = aliAccentBorder(),
                                        shape = aliButtonShape(),
                                        onClick = { viewModel.setWatchDuration(optionMs) },
                                        enabled = !isBusy,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = AppleTeal,
                                            contentColor = AppleOnTeal
                                        )
                                    ) {
                                        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    OutlinedButton(
                                        shape = aliButtonShape(),
                                        onClick = { viewModel.setWatchDuration(optionMs) },
                                        enabled = !isBusy,
                                        border = aliAccentBorder() ?: (BorderStroke(
                                            1.dp,
                                            AppleSeparator.copy(alpha = 0.3f)
                                        )),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = AppleTextSecondary
                                        )
                                    ) {
                                        Text(label, fontSize = 13.sp)
                                    }
                                }
                            }
                        }

                        if (isBusy) {
                            AppleCard {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = stringResource(R.string.testloop_running),
                                        color = AppleTeal,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        softWrap = true
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = (state.progressText ?: "") +
                                            " — مرّ ${elapsedSeconds} ث",
                                        color = AppleTextSecondary,
                                        fontSize = 13.sp,
                                        softWrap = true
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    OutlinedButton(
                                        shape = aliButtonShape(),
                                        onClick = { viewModel.cancelTest() },
                                        border = aliAccentBorder() ?: (BorderStroke(
                                            1.dp,
                                            AppleSeparator.copy(alpha = 0.3f)
                                        )),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = AppleTextSecondary
                                        )
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = null)
                                        Text(stringResource(R.string.testloop_cancel))
                                    }
                                }
                            }
                        } else {
                            ApplePrimaryButton(
                                text = stringResource(R.string.testloop_start),
                                onClick = { viewModel.startTest() },
                                icon = Icons.Rounded.PlayArrow
                            )
                        }

                        state.statusMessage?.let { message ->
                            Text(
                                text = message,
                                color = AppleTextSecondary,
                                fontSize = 13.sp,
                                softWrap = true
                            )
                        }

                        state.latestReport?.let { report ->
                            AppleCard {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = stringResource(R.string.testloop_report_title),
                                        color = AppleTextPrimary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        softWrap = true
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = report.toShareTextAr(),
                                        color = AppleTextPrimary,
                                        fontSize = 13.sp,
                                        softWrap = true
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            border = aliAccentBorder(),
                                            shape = aliButtonShape(),
                                            onClick = { viewModel.shareReport() },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = AppleTeal,
                                                contentColor = AppleOnTeal
                                            )
                                        ) {
                                            Icon(Icons.Rounded.Share, contentDescription = null)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                stringResource(R.string.testloop_share),
                                                softWrap = true
                                            )
                                        }
                                        OutlinedButton(
                                            shape = aliButtonShape(),
                                            onClick = { viewModel.dismissReport() },
                                            border = aliAccentBorder() ?: (BorderStroke(
                                                1.dp,
                                                AppleSeparator.copy(alpha = 0.3f)
                                            )),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = AppleTextSecondary
                                            )
                                        ) {
                                            Text(
                                                stringResource(R.string.testloop_dismiss),
                                                softWrap = true
                                            )
                                        }
                                    }
                                    if (report.outcome == TestOutcome.CRASHED ||
                                        report.outcome == TestOutcome.EXITED_UNEXPECTEDLY
                                    ) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        val hint = when (report.bugReportStatus) {
                                            BugReportStatus.TAKEN_AND_SHARE_OPENED ->
                                                stringResource(R.string.testloop_bugreport_share_hint)
                                            BugReportStatus.DECLINED_BY_USER ->
                                                stringResource(R.string.testloop_bugreport_declined_hint)
                                            BugReportStatus.FAILED ->
                                                stringResource(R.string.testloop_bugreport_failed_hint)
                                            BugReportStatus.NOT_NEEDED -> ""
                                        }
                                        if (hint.isNotBlank()) {
                                            Text(
                                                text = hint,
                                                color = AppleTextSecondary,
                                                fontSize = 12.sp,
                                                softWrap = true
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ---- القسم 2: علّم الوكيل ----
            item {
                AppleGroupedSection(
                    header = stringResource(R.string.testloop_section_teach)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.School,
                                contentDescription = null,
                                tint = AppleTeal,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = stringResource(R.string.testloop_teach_desc),
                                color = AppleTextSecondary,
                                fontSize = 13.sp,
                                softWrap = true,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }

                        when (state.teachPhase) {
                            TeachPhase.RECORDING -> {
                                Text(
                                    text = state.teachStatusAr
                                        ?: "أسجّل الآن…",
                                    color = AppleTeal,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    softWrap = true
                                )
                                Text(
                                    text = "الخطوات المسجَّلة: ${state.teachRecordedSteps}",
                                    color = AppleTextSecondary,
                                    fontSize = 13.sp,
                                    softWrap = true
                                )
                                ApplePrimaryButton(
                                    text = stringResource(R.string.testloop_teach_stop),
                                    onClick = { viewModel.stopTeaching() }
                                )
                                OutlinedButton(
                                    shape = aliButtonShape(),
                                    onClick = { viewModel.cancelTeaching() },
                                    modifier = Modifier.fillMaxWidth(),
                                    border = aliAccentBorder() ?: (BorderStroke(
                                        1.dp,
                                        AppleSeparator.copy(alpha = 0.3f)
                                    )),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = AppleTextSecondary
                                    )
                                ) {
                                    Text(
                                        stringResource(R.string.testloop_teach_cancel),
                                        softWrap = true
                                    )
                                }
                            }
                            TeachPhase.RUNNING,
                            TeachPhase.AWAITING_CONFIRMATION -> {
                                Text(
                                    text = state.teachStatusAr ?: "جارٍ التشغيل…",
                                    color = AppleTeal,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    softWrap = true
                                )
                                OutlinedButton(
                                    shape = aliButtonShape(),
                                    onClick = { viewModel.cancelProcedureRun() },
                                    modifier = Modifier.fillMaxWidth(),
                                    border = aliAccentBorder() ?: (BorderStroke(
                                        1.dp,
                                        AppleSeparator.copy(alpha = 0.3f)
                                    )),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = AppleTextSecondary
                                    )
                                ) {
                                    Text(
                                        stringResource(R.string.testloop_teach_cancel_run),
                                        softWrap = true
                                    )
                                }
                            }
                            else -> {
                                ApplePrimaryButton(
                                    text = stringResource(R.string.testloop_teach_start),
                                    onClick = { viewModel.startTeaching() },
                                    enabled = !isBusy,
                                    icon = Icons.Rounded.School
                                )
                            }
                        }

                        state.teachStatusAr?.let { status ->
                            if (state.teachPhase != TeachPhase.RECORDING &&
                                state.teachPhase != TeachPhase.RUNNING
                            ) {
                                Text(
                                    text = status,
                                    color = AppleTextSecondary,
                                    fontSize = 13.sp,
                                    softWrap = true
                                )
                            }
                        }

                        // v1.0.31 (P0-2): بطاقة الفشل تسمّي الخطوة الفاشلة
                        // والشاشة والسبب — لا «قديم» عاماً بعد اليوم.
                        // زر «المسار الثابت» يظهر فقط لتدفق تقرير أخطاء؛
                        // والشاشة المتغيرة (مشاركة) لا زر إعادة تعليم لها.
                        state.staleProcedureId?.let { staleId ->
                            val failedRun = state.lastFailedRun
                            val procedure = state.procedures
                                .firstOrNull { it.id == staleId }
                                ?.let { runCatching { LearnedProcedure.fromJson(it.stepsJson) }.getOrNull() }
                            val totalSteps = procedure?.steps?.size ?: 0
                            val isBugReportFlow = procedure?.isBugReportFlow == true
                            val title = if (failedRun != null && totalSteps > 0) {
                                LearnedRunPolicy.staleCardTitle(
                                    failedStepIndex = failedRun.failedStepIndex,
                                    totalSteps = totalSteps,
                                    soughtLabel = failedRun.soughtLabel
                                )
                            } else {
                                stringResource(R.string.testloop_teach_stale_title)
                            }
                            val body = failedRun?.reason?.let { reason ->
                                LearnedRunPolicy.staleCardBody(
                                    reason = reason,
                                    soughtScreenAr = failedRun.soughtScreenAr,
                                    soughtLabel = failedRun.soughtLabel
                                )
                            }
                            AppleCard {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = title,
                                        color = AppleTextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        softWrap = true
                                    )
                                    body?.let {
                                        Text(
                                            text = it,
                                            color = AppleTextSecondary,
                                            fontSize = 13.sp,
                                            softWrap = true
                                        )
                                    }
                                    // زرّان بعرض كامل فوق بعضهما — جنباً إلى جنب
                                    // يتجاوزان 312dp المتاحة بعرض 360dp.
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (failedRun?.reason == FailReason.SCREEN_CHANGED) {
                                            Button(
                                                border = aliAccentBorder(),
                                                shape = aliButtonShape(),
                                                onClick = { viewModel.dismissStaleNotice() },
                                                modifier = Modifier.fillMaxWidth(),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = AppleTeal,
                                                    contentColor = AppleOnTeal
                                                )
                                            ) {
                                                Text("فهمت", softWrap = true)
                                            }
                                        } else {
                                            Button(
                                                border = aliAccentBorder(),
                                                shape = aliButtonShape(),
                                                onClick = {
                                                    viewModel.dismissStaleNotice()
                                                    viewModel.startTeaching()
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = AppleTeal,
                                                    contentColor = AppleOnTeal
                                                )
                                            ) {
                                                Text(
                                                    stringResource(R.string.testloop_teach_reteach),
                                                    softWrap = true
                                                )
                                            }
                                            if (isBugReportFlow) {
                                                OutlinedButton(
                                                    shape = aliButtonShape(),
                                                    onClick = {
                                                        viewModel.dismissStaleNotice()
                                                        viewModel.useFixedBugReportPath(staleId)
                                                    },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    border = aliAccentBorder() ?: (BorderStroke(
                                                        1.dp,
                                                        AppleSeparator.copy(alpha = 0.3f)
                                                    )),
                                                    colors = ButtonDefaults.outlinedButtonColors(
                                                        contentColor = AppleTextSecondary
                                                    )
                                                ) {
                                                    Text(
                                                        stringResource(R.string.testloop_teach_fixed_path),
                                                        softWrap = true
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Text(
                            text = stringResource(R.string.testloop_teach_my_buttons),
                            color = AppleTextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            softWrap = true
                        )
                        if (state.procedures.isEmpty()) {
                            Text(
                                text = stringResource(R.string.testloop_teach_empty),
                                color = AppleTextSecondary,
                                fontSize = 13.sp,
                                softWrap = true
                            )
                        } else {
                            state.procedures.forEach { procedure ->
                                val stepCount = remember(procedure.stepsJson) {
                                    LearnedProcedure.fromJson(procedure.stepsJson)
                                        ?.steps?.size ?: 0
                                }
                                val isStale = procedure.status == "STALE"
                                AppleCard {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f, fill = false)
                                        ) {
                                            Text(
                                                text = procedure.name,
                                                color = AppleTextPrimary,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                softWrap = true
                                            )
                                            Text(
                                                text = "$stepCount خطوة" +
                                                    if (isStale) {
                                                        " — " + stringResource(R.string.testloop_teach_stale_badge)
                                                    } else {
                                                        ""
                                                    },
                                                color = if (isStale) {
                                                    AppleTeal
                                                } else {
                                                    AppleTextSecondary
                                                },
                                                fontSize = 12.sp,
                                                softWrap = true
                                            )
                                        }
                                        Button(
                                            border = aliAccentBorder(),
                                            shape = aliButtonShape(),
                                            onClick = { viewModel.runProcedure(procedure.id) },
                                            enabled = !isTeachRunning && !isBusy,
                                            contentPadding = PaddingValues(
                                                horizontal = 12.dp,
                                                vertical = 6.dp
                                            ),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = AppleTeal,
                                                contentColor = AppleOnTeal
                                            )
                                        ) {
                                            Text(
                                                stringResource(R.string.testloop_teach_run),
                                                fontSize = 13.sp,
                                                softWrap = true
                                            )
                                        }
                                        OutlinedButton(
                                            shape = aliButtonShape(),
                                            onClick = { viewModel.deleteProcedure(procedure.id) },
                                            enabled = !isTeachRunning,
                                            contentPadding = PaddingValues(
                                                horizontal = 8.dp,
                                                vertical = 6.dp
                                            ),
                                            border = aliAccentBorder() ?: (BorderStroke(
                                                1.dp,
                                                AppleSeparator.copy(alpha = 0.3f)
                                            )),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = AppleTextSecondary
                                            )
                                        ) {
                                            Icon(
                                                Icons.Rounded.Delete,
                                                contentDescription = stringResource(R.string.testloop_teach_delete),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        // v1.0.30: اختصار شاشة رئيسية
                                        // للإجراء — بطلب المستخدم الصريح
                                        // (النظام يعرض تأكيد التثبيت).
                                        IconButton(
                                            onClick = { viewModel.pinProcedureShortcut(procedure.id) },
                                            enabled = !isTeachRunning,
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.Home,
                                                contentDescription = "أضف إلى الشاشة الرئيسية",
                                                tint = AppleTeal,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // حوار تسمية الإجراء بعد إيقاف التسجيل.
    if (state.teachPhase == TeachPhase.NAMING) {
        AlertDialog(
            shape = aliPersonalityShape(28.dp),
            onDismissRequest = { viewModel.cancelTeaching() },
            containerColor = AppleCardSecondary,
            title = {
                Text(
                    stringResource(R.string.testloop_teach_name_title),
                    color = AppleTextPrimary,
                    fontWeight = FontWeight.Bold,
                    softWrap = true
                )
            },
            text = {
                OutlinedTextField(
                    shape = aliButtonShape(),
                    value = teachName,
                    onValueChange = { teachName = it },
                    placeholder = {
                        Text(
                            stringResource(R.string.testloop_teach_name_hint),
                            color = AppleTextSecondary,
                            softWrap = true
                        )
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = AppleTextPrimary,
                        unfocusedTextColor = AppleTextPrimary,
                        focusedBorderColor = AppleTeal,
                        unfocusedBorderColor = AppleSeparator.copy(alpha = 0.3f)
                    )
                )
            },
            confirmButton = {
                Button(
                    border = aliAccentBorder(),
                    shape = aliButtonShape(),
                    onClick = {
                        viewModel.saveProcedure(teachName)
                        teachName = ""
                    },
                    enabled = teachName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppleTeal,
                        contentColor = AppleOnTeal
                    )
                ) {
                    Text(
                        stringResource(R.string.testloop_teach_save),
                        fontWeight = FontWeight.Bold,
                        softWrap = true
                    )
                }
            },
            dismissButton = {
                DialogSecondaryAction(onClick = {
                    teachName = ""
                    viewModel.cancelTeaching()
                }) {
                    Text(
                        stringResource(R.string.testloop_dismiss),
                        color = AppleTeal,
                        softWrap = true
                    )
                }
            }
        )
    }

    // حوار موافقة أثناء تشغيل إجراء متعلَّم.
    state.pendingTeachConfirmationAr?.let { question ->
        AlertDialog(
            shape = aliPersonalityShape(28.dp),
            onDismissRequest = { /* لا يُغلق إلا بإجابة صريحة — الفعل حساس */ },
            containerColor = AppleCardSecondary,
            title = {
                Text(
                    stringResource(R.string.testloop_teach_confirm_title),
                    color = AppleTextPrimary,
                    fontWeight = FontWeight.Bold,
                    softWrap = true
                )
            },
            text = {
                Text(text = question, color = AppleTextPrimary, softWrap = true)
            },
            confirmButton = {
                Button(
                    border = aliAccentBorder(),
                    shape = aliButtonShape(),
                    onClick = { viewModel.answerTeachConfirmation(true) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppleTeal,
                        contentColor = AppleOnTeal
                    )
                ) {
                    Text(
                        stringResource(R.string.testloop_teach_confirm_yes),
                        fontWeight = FontWeight.Bold,
                        softWrap = true
                    )
                }
            },
            dismissButton = {
                DialogSecondaryAction(onClick = { viewModel.answerTeachConfirmation(false) }) {
                    Text(
                        stringResource(R.string.testloop_teach_confirm_no),
                        color = AppleTeal,
                        softWrap = true
                    )
                }
            }
        )
    }

    state.pendingConfirmationReport?.let { pending ->
        AlertDialog(
            shape = aliPersonalityShape(28.dp),
            onDismissRequest = { /* لا يُغلق إلا بإجابة صريحة — الفعل حساس */ },
            containerColor = AppleCardSecondary,
            title = {
                Text(
                    stringResource(R.string.testloop_bugreport_confirm_title),
                    color = AppleTextPrimary,
                    fontWeight = FontWeight.Bold,
                    softWrap = true
                )
            },
            text = {
                Text(
                    stringResource(
                        R.string.testloop_bugreport_confirm_body,
                        pending.target.label
                    ),
                    color = AppleTextPrimary,
                    softWrap = true
                )
            },
            confirmButton = {
                Button(
                    border = aliAccentBorder(),
                    shape = aliButtonShape(),
                    onClick = { viewModel.answerBugReportConfirmation(true) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppleTeal,
                        contentColor = AppleOnTeal
                    )
                ) {
                    Text(
                        stringResource(R.string.testloop_bugreport_confirm_yes),
                        fontWeight = FontWeight.Bold,
                        softWrap = true
                    )
                }
            },
            dismissButton = {
                DialogSecondaryAction(onClick = { viewModel.answerBugReportConfirmation(false) }) {
                    Text(
                        stringResource(R.string.testloop_bugreport_confirm_no),
                        color = AppleTeal,
                        softWrap = true
                    )
                }
            }
        )
    }
}
