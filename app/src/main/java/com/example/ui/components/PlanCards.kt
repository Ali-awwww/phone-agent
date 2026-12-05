package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import com.example.organizer.InstalledAppInfo
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.PendingActions
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AgentPlan
import com.example.model.AgentPlanStep
import com.example.model.StepActionType
import com.example.model.StepStatus
import com.example.ui.theme.AppleSeparator
import com.example.ui.theme.AppleTeal
import com.example.ui.theme.AppleTeal
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTealSoft
import com.example.ui.theme.AppleCardSecondary
import com.example.ui.theme.AppleCardSurface
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary
import com.example.ui.theme.StatusCyanInfoContainer
import com.example.ui.theme.StatusCancelled
import com.example.ui.theme.StatusCancelledContainer
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusPendingContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer

@Composable
fun ApplePlanCard(
    plan: AgentPlan,
    isExecuting: Boolean,
    isPlanComplete: Boolean,
    executionMessage: String,
    onNewPlan: () -> Unit,
    onExecutePlan: () -> Unit,
    onExecuteNextStep: () -> Unit = onExecutePlan,
    onCancelExecution: () -> Unit,
    modifier: Modifier = Modifier
) {
    ApplePanelCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("active_plan_card"),
        glowAccent = true
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "خطة التنفيذ المرقّمة",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = AppleTextPrimary,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text(
                    text = "${plan.steps.size} خطوات",
                    style = MaterialTheme.typography.labelLarge,
                    color = AppleTealSoft
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = plan.understandingSummaryAr,
                style = MaterialTheme.typography.bodyMedium,
                color = AppleTextSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))


            if (executionMessage.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = StatusCyanInfoContainer,
                    border = BorderStroke(1.dp, AppleSeparator),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                ) {
                    Text(
                        text = executionMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = AppleTextPrimary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            plan.steps.forEach { step ->
                AppleStepRow(step = step, isExecuting = isExecuting)
                Spacer(modifier = Modifier.height(8.dp))
            }

            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onExecutePlan,
                enabled = !isExecuting && !plan.isCancelled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("execute_plan_button"),
                contentPadding = PaddingValues(horizontal = 16.dp),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppleTeal,
                    contentColor = AppleTextPrimary
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isPlanComplete) "إعادة تنفيذ الخطة" else "تنفيذ الخطة خطوة بخطوة",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (!isPlanComplete && !plan.isCancelled) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onExecuteNextStep,
                    enabled = !isExecuting && !plan.isCancelled && !isPlanComplete,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("execute_next_step_button"),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, AppleTeal),
                    contentPadding = PaddingValues(horizontal = 16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = AppleTeal,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.execute_next_button),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AppleTeal
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onNewPlan,
                    enabled = !isExecuting,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, AppleSeparator),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        tint = AppleTextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "إغلاق الخطة", fontSize = 14.sp, color = AppleTextPrimary)
                }

                OutlinedButton(
                    onClick = onCancelExecution,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("plan_cancel_task_button"),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, StatusCancelled),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = StatusCancelled
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.Cancel,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "إلغاء المهمة", fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
private fun AppleStepRow(step: AgentPlanStep, isExecuting: Boolean) {
    val isDone = step.status == StepStatus.COMPLETED
    val isUnverified = step.status == StepStatus.UNVERIFIED
    val isCurrent = isExecuting && (step.status == StepStatus.RUNNING || step.status == StepStatus.VERIFYING)
    val isFailed = step.status == StepStatus.FAILED || step.status == StepStatus.CANCELLED
    val stepIcon = when (step.actionType) {
        StepActionType.OPEN_APP -> Icons.Filled.Add
        StepActionType.SEARCH_IN_APP -> Icons.Filled.Add
        StepActionType.SET_ALARM, StepActionType.SET_REMINDER -> Icons.Outlined.Schedule
        StepActionType.SEND_MESSAGE -> Icons.Filled.Send
        StepActionType.CHANGE_SETTING -> Icons.Filled.Settings
        StepActionType.SET_RINGER_MODE -> Icons.Filled.VolumeUp
        StepActionType.SET_BRIGHTNESS -> Icons.Filled.WbSunny
        StepActionType.OPEN_APP_INFO -> Icons.Filled.Info
        StepActionType.TAP_ELEMENT, StepActionType.LONG_PRESS, StepActionType.INPUT_TEXT -> Icons.Filled.Add
        StepActionType.SCROLL_SCREEN, StepActionType.SWIPE, StepActionType.WAIT_AND_VERIFY -> Icons.Outlined.Autorenew
        StepActionType.OPEN_NOTIFICATIONS, StepActionType.PRESS_HOME, StepActionType.PRESS_BACK -> Icons.Filled.Add
        StepActionType.READ_SCREEN_AND_SUMMARIZE -> Icons.Outlined.PendingActions
        StepActionType.SPEAK_ANSWER -> Icons.Filled.Mic
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = when {
            isFailed -> StatusCancelledContainer
            isUnverified -> StatusPendingContainer
            isDone -> StatusSuccessContainer
            isCurrent -> StatusCyanInfoContainer
            else -> AppleCardSecondary
        },
        border = BorderStroke(
            1.dp,
            when {
                isFailed -> StatusCancelled.copy(alpha = 0.6f)
                isUnverified -> StatusPending.copy(alpha = 0.7f)
                isDone -> StatusSuccess.copy(alpha = 0.6f)
                isCurrent -> AppleTeal
                else -> AppleSeparator
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            // أيقونة داكنة فوق النيون السماوي، وبيضاء فوق الأخضر/الأحمر/الكهرماني
            val stepIconTint = if (isDone || isFailed || isUnverified) Color.White else AppleTextPrimary
            Surface(
                shape = CircleShape,
                color = when {
                    isFailed -> StatusCancelled
                    isUnverified -> StatusPending
                    isDone -> StatusSuccess
                    isCurrent -> AppleTeal
                    else -> AppleTeal
                }
            ) {
                Box(
                    modifier = Modifier.size(30.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isDone) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = stepIconTint,
                            modifier = Modifier.size(17.dp)
                        )
                    } else if (isFailed) {
                        Icon(
                            imageVector = Icons.Filled.Cancel,
                            contentDescription = null,
                            tint = stepIconTint,
                            modifier = Modifier.size(17.dp)
                        )
                    } else if (isUnverified) {
                        Icon(
                            imageVector = Icons.Outlined.PendingActions,
                            contentDescription = null,
                            tint = stepIconTint,
                            modifier = Modifier.size(17.dp)
                        )
                    } else {
                        Icon(
                            imageVector = stepIcon,
                            contentDescription = null,
                            tint = stepIconTint,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${step.stepNumber}. ${step.titleAr}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = AppleTextPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = step.descriptionAr,
                    style = MaterialTheme.typography.bodySmall,
                    color = AppleTextSecondary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "الحالة: ${step.status.labelAr}",
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        isFailed -> StatusCancelled
                        isUnverified -> StatusPending
                        isDone -> StatusSuccess
                        else -> AppleTealSoft
                    }
                )
                if (!step.verificationResultAr.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = step.verificationResultAr,
                        style = MaterialTheme.typography.labelSmall,
                        color = AppleTextSecondary
                    )
                }
                if (step.requiresApproval) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "يتطلب موافقتك الصريحة قبل التنفيذ",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = StatusPending
                    )
                }
            }
        }
    }
}

@Composable
fun SensitiveStepApprovalDialog(
    step: AgentPlanStep,
    fullPlan: AgentPlan?,
    nextStep: AgentPlanStep? = fullPlan?.steps?.firstOrNull { it.stepNumber > step.stepNumber },
    onApprove: () -> Unit,
    onReject: () -> Unit,
    // v1.0.27 (117): graduated consent — shown only when the gate
    // offered it for this step (low-risk class only). The plain
    // confirm button below is the «مرة» (once) choice.
    showGraduatedOptions: Boolean = false,
    onApproveForSession: () -> Unit = {},
    onApproveAlways: () -> Unit = {}
) {
    val resolvedNextStep = nextStep ?: fullPlan?.steps?.firstOrNull { it.stepNumber > step.stepNumber }
    AlertDialog(
        onDismissRequest = onReject,
        containerColor = AppleCardSurface,
        titleContentColor = StatusPending,
        textContentColor = AppleTextPrimary,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = StatusPending
            )
        },
        title = {
            Text(
                text = "موافقة صريحة على إجراء حساس",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "الخطوة ${step.stepNumber}: ${step.titleAr}",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = AppleTextPrimary
                )
                Text(
                    text = step.descriptionAr,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (step.safetyReasonAr.isNotBlank()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = StatusPendingContainer,
                        border = BorderStroke(1.dp, StatusPending.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = "سبب طلب الموافقة: ${step.safetyReasonAr}",
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusPending,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                if (resolvedNextStep != null) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("approval_next_step_preview"),
                        shape = MaterialTheme.shapes.small,
                        color = StatusCyanInfoContainer,
                        border = BorderStroke(1.dp, AppleTeal.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "الخطوة التالية في الخطة: ${resolvedNextStep.stepNumber}. ${resolvedNextStep.titleAr}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = AppleTextPrimary
                            )
                            if (resolvedNextStep.descriptionAr.isNotBlank()) {
                                Text(
                                    text = resolvedNextStep.descriptionAr,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AppleTextSecondary
                                )
                            }
                        }
                    }
                } else if (fullPlan != null && fullPlan.steps.isNotEmpty()) {
                    Text(
                        text = "هذه هي الخطوة الأخيرة في الخطة الحالية.",
                        style = MaterialTheme.typography.labelMedium,
                        color = AppleTealSoft,
                        modifier = Modifier.testTag("approval_next_step_preview")
                    )
                }
                if (fullPlan != null && fullPlan.steps.isNotEmpty()) {
                    Text(
                        text = "ملخص الخطة الكاملة (${fullPlan.steps.size} خطوات):",
                        style = MaterialTheme.typography.labelLarge,
                        color = AppleTealSoft
                    )
                    fullPlan.steps.forEach { s ->
                        Text(
                            text = "${s.stepNumber}. ${s.titleAr}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (s.stepNumber == step.stepNumber) AppleTeal else AppleTextSecondary,
                            fontWeight = if (s.stepNumber == step.stepNumber) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
                // v1.0.27 (117): graduated consent for this low-risk
                // repeated action — «مرة» is the confirm button below;
                // these two grant more. Sensitive actions never reach
                // this block (the gate offers it for OPEN_APP only).
                if (showGraduatedOptions) {
                    Text(
                        text = "هذا الإجراء منخفض الخطر ويتكرر — يمكنك السماح به دون سؤال في كل مرة:",
                        style = MaterialTheme.typography.labelMedium,
                        color = AppleTextSecondary
                    )
                    OutlinedButton(
                        onClick = onApproveForSession,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("approve_session_button"),
                        border = BorderStroke(1.dp, AppleTeal.copy(alpha = 0.6f))
                    ) {
                        Text(text = "اسمح لهذه المحادثة", color = AppleTeal)
                    }
                    OutlinedButton(
                        onClick = onApproveAlways,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("approve_always_button"),
                        border = BorderStroke(1.dp, AppleTeal.copy(alpha = 0.6f))
                    ) {
                        Text(text = "اسمح دائماً", color = AppleTeal)
                    }
                    Text(
                        text = "يمكنك إلغاء المنح من زر التراجع في سجل الأفعال.",
                        style = MaterialTheme.typography.labelSmall,
                        color = AppleTextSecondary
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onApprove,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("approve_sensitive_step_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppleTeal,
                    contentColor = AppleTextPrimary
                )
            ) {
                Text(
                    text = if (showGraduatedOptions) "مرة واحدة" else "موافق، نفّذ الآن",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onReject,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("reject_sensitive_step_button"),
                border = BorderStroke(1.dp, StatusCancelled)
            ) {
                Text(text = "إلغاء الإجراء", color = StatusCancelled)
            }
        }
    )
}

@Composable
fun AppPickerForGameplayDialog(
    installedApps: List<InstalledAppInfo>,
    onDismiss: () -> Unit,
    onAppSelected: (InstalledAppInfo) -> Unit,
    // v1.0.31 (N10): الوضع الفرعي الحالي + مبدّل قبل اختيار اللعبة.
    playSubMode: com.example.game.PlaySubMode = com.example.game.PlaySubMode.DEFAULT,
    onSelectPlaySubMode: (com.example.game.PlaySubMode) -> Unit = {}
) {
    var searchQuery by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    val filtered = androidx.compose.runtime.remember(installedApps, searchQuery) {
        if (searchQuery.isBlank()) installedApps
        else installedApps.filter { it.label.contains(searchQuery, ignoreCase = true) || it.packageName.contains(searchQuery, ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppleCardSurface,
        shape = MaterialTheme.shapes.large,
        title = {
            Text("اختر التطبيق أو اللعبة ليبدأ الوكيل اللعب والتفاعل", color = AppleTeal, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // v1.0.31 (N10): اختر الوضع الفرعي قبل اللعبة —
                // الشريحة النشطة ملوّنة؛ الضغط على النشطة لا يفعل شيئاً.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    com.example.game.PlaySubMode.entries.forEach { mode ->
                        val active = mode == playSubMode
                        FilterChip(
                            selected = active,
                            onClick = { if (!active) onSelectPlaySubMode(mode) },
                            label = {
                                Text(
                                    text = mode.shortBadgeAr,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AppleTeal,
                                selectedLabelColor = AppleTextPrimary,
                                containerColor = AppleCardSecondary,
                                labelColor = AppleTextPrimary
                            ),
                            border = BorderStroke(0.75.dp, AppleSeparator.copy(alpha = 0.65f))
                        )
                    }
                }
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("بحث عن تطبيق...", color = AppleTextSecondary) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small
                )
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable { onAppSelected(app) },
                            color = AppleCardSecondary,
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, AppleSeparator)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = app.label, fontWeight = FontWeight.Bold, color = AppleTextPrimary)
                                    Text(text = app.folder.titleAr, style = MaterialTheme.typography.labelSmall, color = AppleTealSoft)
                                }
                                Button(
                                    onClick = { onAppSelected(app) },
                                    colors = ButtonDefaults.buttonColors(containerColor = AppleTeal, contentColor = AppleTextPrimary),
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Text("ابدأ اللعب")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء", color = AppleTeal)
            }
        }
    )
}

