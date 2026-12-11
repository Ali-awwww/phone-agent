package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.HabitLogEntity
import com.example.data.local.UserMemoryEntity
import com.example.habits.HabitLearningEngine
import com.example.habits.PredictiveSuggestion
import com.example.ui.theme.AppleBgNavy
import com.example.ui.theme.AppleSeparator
import com.example.ui.theme.AppleTeal
import com.example.ui.theme.AppleOnTeal
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleCardSecondary
import com.example.ui.theme.AppleCardSurface
import com.example.ui.theme.AppleTextSecondary
import com.example.ui.theme.StatusCancelled
import com.example.ui.theme.StatusCancelledContainer
import com.example.ui.theme.StatusCyanInfoContainer
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusPendingContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.ali.theme.aliButtonShape
import com.ali.theme.aliCardBorderStroke
import com.ali.theme.aliPersonalityShape
import com.ali.theme.aliAccentBorder
import com.example.ui.components.uiNumber

@Composable
fun PredictiveSuggestionCard(
    suggestion: PredictiveSuggestion,
    onPrepareCommand: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("predictive_suggestion_card"),
        shape = aliPersonalityShape(16.dp),
        color = StatusCyanInfoContainer,
        border = aliCardBorderStroke() ?: (BorderStroke(1.dp, AppleTeal.copy(alpha = 0.55f)))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lightbulb,
                        contentDescription = null,
                        tint = AppleTeal,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = suggestion.titleAr,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = AppleTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("dismiss_predictive_suggestion_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "تجاهل الاقتراح",
                        tint = AppleTextSecondary
                    )
                }
            }

            Text(
                text = suggestion.reasonAr,
                style = MaterialTheme.typography.labelSmall,
                color = AppleTextPrimary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    border = aliAccentBorder(),
                    onClick = onPrepareCommand,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("apply_predictive_suggestion_button"),
                    shape = aliButtonShape(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppleTeal,
                        contentColor = AppleOnTeal
                    )
                ) {
                    Text(
                        text = "تجهيز الأمر",
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("ignore_predictive_suggestion_button"),
                    shape = aliButtonShape(),
                    border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleSeparator))
                ) {
                    Text(
                        text = "تجاهل",
                        color = AppleTextSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun MorningRoutineApprovalDialog(
    onApprove: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("morning_routine_approval_dialog"),
        containerColor = AppleCardSurface,
        shape = aliPersonalityShape(28.dp),
        titleContentColor = AppleTeal,
        textContentColor = AppleTextPrimary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WbSunny,
                    contentDescription = null,
                    tint = AppleTeal
                )
                Text(
                    text = "تفعيل اختصار «الروتين الصباحي»",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "تُطلب موافقتك هذه لمرة واحدة فقط لتشغيل «الروتين الصباحي» مستقبلاً بأمر واحد:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppleTextPrimary
                )
                Surface(
                    shape = aliPersonalityShape(12.dp),
                    color = AppleBgNavy,
                    border = aliCardBorderStroke() ?: (BorderStroke(0.75.dp, AppleSeparator))
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "• عرض مهامك ومنبهاتك الصباحية النشطة.",
                            style = MaterialTheme.typography.labelSmall,
                            color = AppleTextSecondary
                        )
                        Text(
                            text = "• مزامنة عادات الاستخدام محلياً وفتح تطبيقك الصباحي المعتاد إن وُجد.",
                            style = MaterialTheme.typography.labelSmall,
                            color = AppleTextSecondary
                        )
                        Text(
                            text = "• تبقى جميع خطوات الأمان والخصوصية مفعّلة بالكامل.",
                            style = MaterialTheme.typography.labelSmall,
                            color = AppleTextSecondary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                border = aliAccentBorder(),
                onClick = onApprove,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("approve_morning_routine_button"),
                shape = aliButtonShape(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppleTeal,
                    contentColor = AppleOnTeal
                )
            ) {
                Text("موافق، اعتمد الروتين", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("cancel_morning_routine_button"),
                shape = aliButtonShape(),
                border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleSeparator))
            ) {
                Text("إلغاء", color = AppleTextSecondary)
            }
        }
    )
}

@Composable
fun MemoryAndHabitsDialog(
    memories: List<UserMemoryEntity>,
    habits: List<HabitLogEntity>,
    isPrivacyModeEnabled: Boolean,
    predictiveLearningEnabled: Boolean,
    morningRoutineApproved: Boolean,
    onTogglePredictiveLearning: (Boolean) -> Unit,
    onResetMorningRoutineApproval: () -> Unit,
    onForgetMemoryFact: (Long) -> Unit,
    onClearAllMemory: () -> Unit,
    onClearAllHabits: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("memory_and_habits_dialog"),
        containerColor = AppleCardSurface,
        shape = aliPersonalityShape(28.dp),
        titleContentColor = AppleTeal,
        textContentColor = AppleTextPrimary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Psychology,
                    contentDescription = null,
                    tint = AppleTeal
                )
                Text(
                    text = "الذاكرة الدائمة والعادات",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                MemoryAndHabitsManagementSection(
                    memories = memories,
                    habits = habits,
                    isPrivacyModeEnabled = isPrivacyModeEnabled,
                    predictiveLearningEnabled = predictiveLearningEnabled,
                    morningRoutineApproved = morningRoutineApproved,
                    onTogglePredictiveLearning = onTogglePredictiveLearning,
                    onResetMorningRoutineApproval = onResetMorningRoutineApproval,
                    onForgetMemoryFact = onForgetMemoryFact,
                    onClearAllMemory = onClearAllMemory,
                    onClearAllHabits = onClearAllHabits
                )
            }
        },
        confirmButton = {
            DialogPrimaryAction(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("close_memory_habits_dialog_button")
            ) {
                Text("إغلاق", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun MemoryAndHabitsManagementSection(
    memories: List<UserMemoryEntity>,
    habits: List<HabitLogEntity>,
    isPrivacyModeEnabled: Boolean,
    predictiveLearningEnabled: Boolean,
    morningRoutineApproved: Boolean,
    onTogglePredictiveLearning: (Boolean) -> Unit,
    onResetMorningRoutineApproval: () -> Unit,
    onForgetMemoryFact: (Long) -> Unit,
    onClearAllMemory: () -> Unit,
    onClearAllHabits: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showClearMemoryConfirmDialog by remember { mutableStateOf(false) }

    GroupedContainer(
        title = "الذاكرة الدائمة والتعلّم من العادات",
        count = uiNumber(memories.size) + " حقيقة",
        modifier = modifier.testTag("memory_habits_management_section")
    ) {
        SettingRow(
            title = "ذاكرتك لك وحدك على جهازك",
            icon = Icons.Rounded.Psychology,
            subtitle = "محفوظة محليًا ومستثناة من النسخ السحابي، " +
                "ولا شيء مما ترسله يُستخدم لتدريب نموذج",
            statusText = if (isPrivacyModeEnabled) {
                "الخصوصية مفعّلة"
            } else {
                null
            },
            statusKind = StatusKind.WARN
        )
        if (isPrivacyModeEnabled) {
            WhyExpander(
                label = "أثر وضع الخصوصية",
                text = "وضع الخصوصية مفعّل حاليًا: يتم إيقاف حفظ " +
                    "الذاكرة الجديدة ومزامنة العادات والتعلّم التنبؤي."
            )
        }
        GroupDivider()
        SettingSwitchRow(
            title = "التعلّم التنبؤي العميق (على الجهاز)",
            icon = Icons.Rounded.AutoAwesome,
            subtitle = "يلاحظ الأنماط ويقترح الخطوة التالية كرسالة " +
                "قابلة للإغلاق فقط، دون تنفيذ تلقائي",
            checked = predictiveLearningEnabled,
            enabled = !isPrivacyModeEnabled,
            onCheckedChange = onTogglePredictiveLearning,
            testTag = "predictive_learning_switch"
        )
        GroupDivider()
        SettingRow(
            title = if (morningRoutineApproved) {
                "الروتين الصباحي: معتمد بأمر واحد"
            } else {
                "الروتين الصباحي: بانتظار موافقة أول مرة"
            },
            icon = Icons.Rounded.WbSunny,
            subtitle = "العادات المسجلة محليًا: " + uiNumber(habits.size),
            statusText = if (morningRoutineApproved) "معتمد" else null,
            statusKind = StatusKind.OK
        )
        if (habits.isNotEmpty()) {
            WhyExpander(
                label = "العادات المسجلة",
                text = habits.joinToString("\n") { habit ->
                    "• " + habit.actionName + " (" +
                        HabitLearningEngine.timeBucketArabic(
                            habit.hourOfDay
                        ) + " • " + uiNumber(habit.frequencyCount) +
                        " مرات)"
                }
            )
        }
        if (morningRoutineApproved || habits.isNotEmpty()) {
            GroupButtons {
                if (morningRoutineApproved) {
                    SecondaryAction(
                        text = "إلغاء اعتماد الروتين الصباحي",
                        onClick = onResetMorningRoutineApproval,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "reset_morning_routine_button"
                    )
                }
                if (habits.isNotEmpty()) {
                    DangerAction(
                        text = "مسح العادات",
                        onClick = onClearAllHabits,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "clear_habits_button"
                    )
                }
            }
        }
        GroupDivider()
        SettingRow(
            title = "الحقائق والملخصات المحفوظة",
            icon = Icons.Rounded.BookmarkRemove,
            subtitle = if (memories.isEmpty()) {
                "لا توجد حقائق محفوظة في ذاكرة الوكيل حاليًا"
            } else {
                uiNumber(memories.size) + " حقيقة — انسَ أيًا منها متى شئت"
            }
        )
        memories.forEach { item ->
            GroupDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("memory_fact_card_${item.id}")
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.fact,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppleTextPrimary
                    )
                    Text(
                        text = translateMemorySource(item.source),
                        style = MaterialTheme.typography.labelSmall,
                        color = AppleTextSecondary
                    )
                }
                DangerAction(
                    text = "انسَ هذه الحقيقة",
                    onClick = { onForgetMemoryFact(item.id) },
                    testTag = "forget_fact_button_${item.id}"
                )
            }
        }
        GroupButtons {
            DangerAction(
                text = "امسح ذاكرتي",
                onClick = { showClearMemoryConfirmDialog = true },
                enabled = memories.isNotEmpty(),
                icon = Icons.Rounded.DeleteForever,
                modifier = Modifier.fillMaxWidth(),
                testTag = "clear_all_memory_button"
            )
        }
    }

    if (showClearMemoryConfirmDialog) {
        AlertDialog(
            shape = aliPersonalityShape(28.dp),
            onDismissRequest = { showClearMemoryConfirmDialog = false },
            containerColor = AppleCardSurface,
            titleContentColor = StatusCancelled,
            textContentColor = AppleTextPrimary,
            title = {
                Text(
                    text = "تأكيد مسح الذاكرة الدائمة",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "سيتم حذف جميع الحقائق والملخصات المحفوظة في ذاكرة الوكيل على جهازك نهائياً. هل تريد المتابعة؟",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    border = aliAccentBorder(),
                    shape = aliButtonShape(),
                    onClick = {
                        showClearMemoryConfirmDialog = false
                        onClearAllMemory()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_clear_memory_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StatusCancelled,
                        contentColor = Color.White
                    )
                ) {
                    Text("نعم، امسح ذاكرتي", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    shape = aliButtonShape(),
                    onClick = { showClearMemoryConfirmDialog = false },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cancel_clear_memory_button"),
                    border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleSeparator))
                ) {
                    Text("إلغاء", color = AppleTextPrimary)
                }
            }
        )
    }
}

private fun translateMemorySource(source: String): String = when (source.uppercase()) {
    "PERIODIC_LITE_SUMMARY" -> "ملخص دوري (Lite)"
    "LITE_ARCHIVE_SUMMARY" -> "أرشيف محادثة (Lite)"
    "PREFERENCE" -> "تفضيل محفوظ"
    "CONVERSATION" -> "من المحادثة"
    else -> source
}
