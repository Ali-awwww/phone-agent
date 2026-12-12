package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FolderDelete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.files.FileCleanupBatch
import com.example.files.TrashItemRecord
import com.example.files.formatFileSize
import com.example.ui.theme.AppleBgNavy
import com.example.ui.theme.AppleSeparator
import com.example.ui.theme.AppleTeal
import com.example.ui.theme.AppleOnTeal
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTealSoft
import com.example.ui.theme.AppleCardSecondary
import com.example.ui.theme.AppleCardSurface
import com.example.ui.theme.AppleTextSecondary
import com.example.ui.theme.StatusCancelled
import com.example.ui.theme.StatusCancelledContainer
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusPendingContainer
import com.ali.theme.aliPersonalityShape
import com.ali.theme.aliAccentBorder
import com.ali.theme.aliButtonShape
import com.ali.theme.aliCardBorderStroke

@Composable
fun FilePermissionExplanationDialog(
    onRequestAllFilesPermission: () -> Unit,
    onContinueScopedStorage: () -> Unit,
    onDismiss: () -> Unit,
    // نسخة Play (1.0.99): بلا إذن كل الملفات أصلًا،
    // فالخيار الأول اختيار مجلد بـ SAF للفحص والتقرير.
    isPlayFlavor: Boolean = com.example.distribution.DistributionFlavor.isPlay,
    onPickSafFolder: () -> Unit = {}
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppleCardSurface,
        shape = aliPersonalityShape(28.dp),
        icon = {
            Icon(
                imageVector = Icons.Rounded.FolderOpen,
                contentDescription = null,
                tint = AppleTeal
            )
        },
        title = {
            Text(
                text = "صلاحية فحص ملفات الهاتف",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = AppleTextPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isPlayFlavor) {
                        "هذه نسخة Google Play أضيق أذونات: لا تطلب " +
                            "إذن «الوصول إلى كل الملفات». اختر مجلدًا " +
                            "بنفسك من منتقي النظام (SAF) فيفحصه الوكيل " +
                            "ويعرض تقريره قراءةً فقط — بلا حذف منه في " +
                            "هذه النسخة — أو تابع الفحص داخل المجلدات " +
                            "المتاحة بالتخزين المحدود."
                    } else {
                        "لفحص تخزين الهاتف بالكامل والعثور على المجلدات الفارغة والملفات المؤقتة والمكررة والكبيرة، يحتاج الوكيل إلى إذن «الوصول إلى كل الملفات» (MANAGE_EXTERNAL_STORAGE)."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppleTextPrimary
                )
                Surface(
                    shape = aliPersonalityShape(14.dp),
                    color = StatusPendingContainer,
                    border = BorderStroke(0.8.dp, StatusPending.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "ضمانات الأمان الصارمة:",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = StatusPending
                        )
                        Text(
                            text = "• يُستبعد مجلد Android/ ومجلدات النظام تلقائياً.\n" +
                                "• لن يُحذف أي عنصر دون موافقتك الصريحة على كل دفعة.\n" +
                                "• المحذوفات تُنقل إلى سلة المهملات لمدة 7 أيام ويمكنك استعادتها.",
                            style = MaterialTheme.typography.labelSmall,
                            color = AppleTextPrimary
                        )
                    }
                }
                Text(
                    text = "إذا رفضت الصلاحية، سيتابع الوكيل الفحص داخل المجلدات المتاحة بالتخزين المحدود (التنزيلات والمستندات والوسائط).",
                    style = MaterialTheme.typography.labelSmall,
                    color = AppleTextSecondary
                )
            }
        },
        confirmButton = {
            Button(
                border = aliAccentBorder(),
                onClick = if (isPlayFlavor) onPickSafFolder
                    else onRequestAllFilesPermission,
                modifier = Modifier
                    .height(48.dp)
                    .testTag(
                        if (isPlayFlavor) "pick_saf_folder_button"
                        else "grant_all_files_permission_button"
                    ),
                shape = aliButtonShape(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppleTeal,
                    contentColor = AppleOnTeal
                )
            ) {
                Text(
                    if (isPlayFlavor) "اختر مجلدًا للفحص"
                    else "منح صلاحية كل الملفات",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onContinueScopedStorage,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("fallback_scoped_storage_button"),
                shape = aliButtonShape(),
                border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleSeparator))
            ) {
                Text("متابعة بالتخزين المحدود", color = AppleTextPrimary)
            }
        }
    )
}

@Composable
fun FileCleanupBatchApprovalDialog(
    batch: FileCleanupBatch,
    onConfirmBatch: () -> Unit,
    onCancelBatch: () -> Unit
) {
    val totalSizeLabel = if (batch.items.all { it.isDirectory }) {
        "0 B (مجلدات فارغة)"
    } else {
        formatFileSize(batch.totalBytes)
    }

    AlertDialog(
        onDismissRequest = onCancelBatch,
        containerColor = AppleCardSurface,
        shape = aliPersonalityShape(28.dp),
        icon = {
            Icon(
                imageVector = Icons.Rounded.FolderDelete,
                contentDescription = null,
                tint = StatusPending
            )
        },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "موافقة على حذف ${batch.titleAr}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = AppleTextPrimary
                )
                Text(
                    text = "عدد العناصر: ${batch.items.size} • الحجم الإجمالي: $totalSizeLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = AppleTealSoft
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = aliPersonalityShape(12.dp),
                    color = StatusPendingContainer,
                    border = BorderStroke(0.8.dp, StatusPending.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = StatusPending,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "ستُنقل العناصر الموافَق عليها إلى سلة المهملات لمدة 7 أيام، مع التحقق من فراغ المجلدات لحظة الحذف.",
                            style = MaterialTheme.typography.labelSmall,
                            color = AppleTextPrimary
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(batch.items, key = { it.path }) { item ->
                        Surface(
                            shape = aliPersonalityShape(12.dp),
                            color = AppleCardSecondary,
                            border = aliCardBorderStroke() ?: (BorderStroke(0.75.dp, AppleSeparator.copy(alpha = 0.65f)))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = AppleTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = if (item.isDirectory) "مجلد فارغ" else formatFileSize(item.sizeBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AppleTeal,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = item.path,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AppleTextSecondary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                border = aliAccentBorder(),
                onClick = onConfirmBatch,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("confirm_file_batch_button"),
                shape = aliButtonShape(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = StatusCancelled,
                    contentColor = Color.White
                )
            ) {
                Text("تأكيد حذف الدفعة", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onCancelBatch,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("cancel_file_batch_button"),
                shape = aliButtonShape(),
                border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleSeparator))
            ) {
                Text("إلغاء الدفعة", color = AppleTextPrimary)
            }
        }
    )
}

@Composable
fun TrashBinContent(
    items: List<TrashItemRecord>,
    onRestoreItem: (String) -> Unit,
    onPermanentDeleteItem: (String) -> Unit,
    onRestoreAll: (() -> Unit)? = null,
    onEmptyTrash: (() -> Unit)? = null,
    listMaxHeight: Dp = 380.dp,
    modifier: Modifier = Modifier
) {
    var confirmEmptyTrash by remember { mutableStateOf(false) }
    val totalBytes = remember(items) { items.sumOf { it.sizeBytes } }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = aliPersonalityShape(12.dp),
            color = AppleCardSecondary,
            border = aliCardBorderStroke() ?: (BorderStroke(0.75.dp, AppleSeparator.copy(alpha = 0.65f)))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (items.isEmpty()) {
                        "سلة المهملات فارغة حالياً"
                    } else {
                        "العناصر في السلة: ${items.size} • المساحة المحفوظة: ${formatFileSize(totalBytes)}"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = AppleTeal
                )
                Text(
                    text = "تُحفظ العناصر المحذوفة محلياً لمدة 7 أيام مع إمكانية التراجع والاستعادة، ثم تُحذف نهائياً تلقائياً عند انتهاء المدة.",
                    style = MaterialTheme.typography.labelSmall,
                    color = AppleTextSecondary
                )
            }
        }

        if (items.isNotEmpty() && (onRestoreAll != null || onEmptyTrash != null)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onRestoreAll != null) {
                    Button(
                        border = aliAccentBorder(),
                        onClick = {
                            confirmEmptyTrash = false
                            onRestoreAll()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("restore_all_trash_button"),
                        shape = aliButtonShape(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppleTeal,
                            contentColor = AppleOnTeal
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestoreFromTrash,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("استعادة الكل", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (onEmptyTrash != null) {
                    OutlinedButton(
                        onClick = {
                            if (confirmEmptyTrash) {
                                confirmEmptyTrash = false
                                onEmptyTrash()
                            } else {
                                confirmEmptyTrash = true
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("empty_trash_button"),
                        shape = aliButtonShape(),
                        border = BorderStroke(1.dp, StatusCancelled),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = StatusCancelledContainer,
                            contentColor = StatusCancelled
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteForever,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (confirmEmptyTrash) "تأكيد الإفراغ" else "إفراغ السلة",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (items.isEmpty()) {
            Text(
                text = "لا توجد ملفات أو مجلدات في سلة المهملات.",
                style = MaterialTheme.typography.bodyMedium,
                color = AppleTextSecondary,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = listMaxHeight),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    Surface(
                        modifier = Modifier.testTag("trash_item_card_${item.id}"),
                        shape = aliPersonalityShape(14.dp),
                        color = AppleBgNavy,
                        border = aliCardBorderStroke() ?: (BorderStroke(0.8.dp, AppleSeparator.copy(alpha = 0.7f)))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = AppleTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = item.remainingDurationAr(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StatusPending,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "${if (item.isDirectory) "مجلد فارغ" else formatFileSize(item.sizeBytes)} • ${item.originalPath}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AppleTextSecondary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    border = aliAccentBorder(),
                                    onClick = { onRestoreItem(item.id) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("restore_trash_item_${item.id}"),
                                    shape = aliButtonShape(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AppleTeal,
                                        contentColor = AppleOnTeal
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.RestoreFromTrash,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("استعادة", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { onPermanentDeleteItem(item.id) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("delete_trash_item_${item.id}"),
                                    shape = aliButtonShape(),
                                    border = BorderStroke(1.dp, StatusCancelled),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = StatusCancelledContainer,
                                        contentColor = StatusCancelled
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteForever,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("حذف نهائي", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FileTrashDialog(
    items: List<TrashItemRecord>,
    onRestoreItem: (String) -> Unit,
    onPermanentDeleteItem: (String) -> Unit,
    onRestoreAll: (() -> Unit)? = null,
    onEmptyTrash: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("file_trash_dialog"),
        containerColor = AppleCardSurface,
        shape = aliPersonalityShape(28.dp),
        icon = {
            Icon(
                imageVector = Icons.Rounded.DeleteSweep,
                contentDescription = null,
                tint = AppleTeal
            )
        },
        title = {
            Text(
                text = "سلة المهملات المحلية (7 أيام)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = AppleTextPrimary
            )
        },
        text = {
            TrashBinContent(
                items = items,
                onRestoreItem = onRestoreItem,
                onPermanentDeleteItem = onPermanentDeleteItem,
                onRestoreAll = onRestoreAll,
                onEmptyTrash = onEmptyTrash
            )
        },
        confirmButton = {
            DialogPrimaryAction(
                onClick = onDismiss,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("close_trash_dialog_button")
            ) {
                Text("إغلاق", fontWeight = FontWeight.Bold)
            }
        }
    )
}
