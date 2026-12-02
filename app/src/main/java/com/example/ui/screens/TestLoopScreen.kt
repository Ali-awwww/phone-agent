package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.testloop.BugReportStatus
import com.example.testloop.TestLoopConfig
import com.example.testloop.TestOutcome
import com.example.ui.theme.CyberBorderGlow
import com.example.ui.theme.CyberElectricCyan
import com.example.ui.theme.CyberOnCyan
import com.example.ui.theme.CyberSurfaceElevated
import com.example.ui.theme.CyberTextPrimary
import com.example.ui.theme.CyberTextSecondary
import com.example.ui.viewmodel.TestLoopPhase
import com.example.ui.viewmodel.TestLoopViewModel

/**
 * شاشة «اختبر تطبيقاً» (حلقة اختبار التطبيقات v1.0.16):
 * يختار المستخدم تطبيقاً مثبّتاً (أو يكتب اسم حزمة)، يحدد مدة المراقبة،
 * ويضغط «ابدأ الاختبار» — الوكيل يفتح التطبيق ويراقبه، وإن خرج طلب تأكيد
 * المستخدم قبل أخذ تقرير الأخطاء، ثم يعرض تقريراً واحداً واضحاً مع زر
 * مشاركته إلى معاذ.
 */
@Composable
fun TestLoopScreen(viewModel: TestLoopViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isBusy = state.phase == TestLoopPhase.RUNNING ||
        state.phase == TestLoopPhase.AWAITING_BUG_REPORT_CONFIRMATION

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            text = stringResource(R.string.testloop_title),
            color = CyberTextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.testloop_subtitle),
            color = CyberTextSecondary,
            fontSize = 13.sp
        )
        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = { viewModel.updateSearchQuery(it) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.testloop_search_hint), color = CyberTextSecondary) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = CyberTextSecondary) },
            singleLine = true,
            enabled = !isBusy,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = CyberTextPrimary,
                unfocusedTextColor = CyberTextPrimary,
                focusedBorderColor = CyberElectricCyan,
                unfocusedBorderColor = CyberBorderGlow.copy(alpha = 0.3f)
            )
        )
        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(state.filteredApps, key = { it.packageName }) { app ->
                val selected = state.selectedPackage == app.packageName
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isBusy) { viewModel.selectApp(app) },
                    border = BorderStroke(
                        1.dp,
                        if (selected) CyberElectricCyan.copy(alpha = 0.65f) else CyberBorderGlow.copy(alpha = 0.3f)
                    ),
                    colors = CardDefaults.cardColors(
                        containerColor = if (selected) {
                            CyberElectricCyan.copy(alpha = 0.12f)
                        } else {
                            CyberSurfaceElevated
                        }
                    )
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(
                            text = app.label,
                            color = CyberTextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = app.packageName,
                            color = CyberTextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = state.packageInput,
            onValueChange = { viewModel.updatePackageInput(it) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.testloop_package_hint), color = CyberTextSecondary) },
            singleLine = true,
            enabled = !isBusy,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = CyberTextPrimary,
                unfocusedTextColor = CyberTextPrimary,
                focusedBorderColor = CyberElectricCyan,
                unfocusedBorderColor = CyberBorderGlow.copy(alpha = 0.3f)
            )
        )
        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = stringResource(R.string.testloop_watch_label),
            color = CyberTextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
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
                // رقائق المدة (DESIGN-SYSTEM §6): المختارة نيون مملوء + نص داكن،
                // وغير المختارة مفرّغة بحد سماوي خافت — لا نص سماوي على داكن هنا.
                if (selected) {
                    Button(
                        onClick = { viewModel.setWatchDuration(optionMs) },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyberElectricCyan,
                            contentColor = CyberOnCyan
                        )
                    ) {
                        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    OutlinedButton(
                        onClick = { viewModel.setWatchDuration(optionMs) },
                        enabled = !isBusy,
                        border = BorderStroke(1.dp, CyberBorderGlow.copy(alpha = 0.3f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = CyberTextSecondary
                        )
                    ) {
                        Text(label, fontSize = 13.sp)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        if (isBusy) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, CyberBorderGlow.copy(alpha = 0.3f)),
                colors = CardDefaults.cardColors(containerColor = CyberSurfaceElevated)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = stringResource(R.string.testloop_running),
                        color = CyberElectricCyan,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = (state.progressText ?: "") + " — مرّ ${state.elapsedSeconds} ث",
                        color = CyberTextSecondary,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.cancelTest() },
                        border = BorderStroke(1.dp, CyberBorderGlow.copy(alpha = 0.3f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = CyberTextSecondary
                        )
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null)
                        Text(stringResource(R.string.testloop_cancel))
                    }
                }
            }
        } else {
            Button(
                onClick = { viewModel.startTest() },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyberElectricCyan,
                    contentColor = CyberOnCyan
                )
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Text(stringResource(R.string.testloop_start), fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }

        state.statusMessage?.let { message ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = message, color = CyberTextSecondary, fontSize = 13.sp)
        }

        state.latestReport?.let { report ->
            Spacer(modifier = Modifier.height(12.dp))
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                border = BorderStroke(1.dp, CyberBorderGlow.copy(alpha = 0.3f)),
                colors = CardDefaults.cardColors(containerColor = CyberSurfaceElevated)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = stringResource(R.string.testloop_report_title),
                        color = CyberTextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = report.toShareTextAr(),
                        color = CyberTextPrimary,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.shareReport() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyberElectricCyan,
                                contentColor = CyberOnCyan
                            )
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null)
                            Text(stringResource(R.string.testloop_share))
                        }
                        OutlinedButton(
                            onClick = { viewModel.dismissReport() },
                            border = BorderStroke(1.dp, CyberBorderGlow.copy(alpha = 0.3f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = CyberTextSecondary
                            )
                        ) {
                            Text(stringResource(R.string.testloop_dismiss))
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
                            Text(text = hint, color = CyberTextSecondary, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }

    state.pendingConfirmationReport?.let { pending ->
        AlertDialog(
            onDismissRequest = { /* لا يُغلق إلا بإجابة صريحة — الفعل حساس */ },
            containerColor = CyberSurfaceElevated,
            title = {
                Text(
                    stringResource(R.string.testloop_bugreport_confirm_title),
                    color = CyberTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    stringResource(
                        R.string.testloop_bugreport_confirm_body,
                        pending.target.label
                    ),
                    color = CyberTextPrimary
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.answerBugReportConfirmation(true) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberElectricCyan,
                        contentColor = CyberOnCyan
                    )
                ) {
                    Text(
                        stringResource(R.string.testloop_bugreport_confirm_yes),
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.answerBugReportConfirmation(false) }) {
                    Text(
                        stringResource(R.string.testloop_bugreport_confirm_no),
                        color = CyberElectricCyan
                    )
                }
            }
        )
    }
}
