package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.ali.theme.aliAccentBorder
import com.ali.theme.aliButtonShape
import com.example.overlay.AgentFloatingControlManager
import com.example.overlay.FloatingControlCallbacks
import com.example.providers.FreeProviderConfig
import com.example.providers.FreeProviders
import com.example.providers.GuidedKeyFetch
import com.example.providers.ProviderCallException
import com.example.providers.ProviderDiagnosis
import com.example.providers.ProviderDiagnosisKind
import com.example.providers.ProviderRouter
import com.example.providers.ProviderStatus
import com.example.providers.ProviderStore
import com.example.providers.ProviderUiState
import com.example.ui.components.ApplePanelCard
import com.example.ui.components.DangerAction
import com.example.ui.components.GroupButtons
import com.example.ui.components.GroupDivider
import com.example.ui.components.GroupedContainer
import com.example.ui.components.ScreenIntro
import com.example.ui.components.SecondaryAction
import com.example.ui.components.SettingRow
import com.example.ui.components.SettingSwitchRow
import com.example.ui.components.StatusKind
import com.example.ui.components.WhyExpander
import com.example.ui.components.uiNumber
import com.example.ui.theme.AppleSeparator
import com.example.ui.theme.AppleTeal
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import com.example.ui.components.DialogPrimaryAction
import com.example.ui.components.DialogSecondaryAction
import com.example.ui.components.DialogDangerAction

/**
 * شاشة «المزوّدات المجانية» (1.0.71): سلسلة احتياطية نصية
 * بمفاتيح علي المشفرة على هاتفه — Gemini أساسي يرى الشاشة،
 * وعند نفاد حصته يبدّل الوكيل تلقائيًا مع إخبار علي.
 * المفتاح الخام لا يُعرض أبدًا: محجوب آخر 4 فقط، وإدخاله
 * بحقل كلمة مرور، وحذفه ممكن، واختباره نداء حي صغير
 * يُسجَّل في حالته وعدّاده كأي نداء حقيقي.
 * [seededStates] للقطات الاختبار فقط؛ في التطبيق الحقيقي
 * تُقرأ الحالة من المخزن الفعلي.
 */
@Composable
fun ProvidersScreen(
    store: ProviderStore? = null,
    router: ProviderRouter? = null,
    seededStates: List<ProviderUiState>? = null,
    seededGeminiCooldownUntilMs: Long = 0L,
    // 1.0.89 خريطة التطبيق: إبراز جلب المفتاح أو مزوّد مسمّى.
    appMapHighlightId: String? = null,
    appMapHighlightNameAr: String = "",
    // 1.0.91: تشخيص اختبار مزروع للقطات فقط.
    seededDiagnosis: ProviderDiagnosis? = null
) {
    val context = LocalContext.current
    val realStore = remember(store) { store ?: ProviderStore(context) }
    val realRouter = remember(router, realStore) {
        router ?: ProviderRouter(realStore)
    }
    var refresh by remember { mutableIntStateOf(0) }
    var messageAr by remember { mutableStateOf("") }
    var diagnosis by remember(seededDiagnosis) {
        mutableStateOf(seededDiagnosis)
    }
    var busyId by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val states = remember(refresh, seededStates) {
        seededStates ?: realStore.uiStates()
    }
    val geminiCooldownUntil = remember(refresh, seededStates) {
        if (seededStates != null) {
            seededGeminiCooldownUntilMs
        } else {
            realStore.geminiCooldownUntilMs()
        }
    }
    val now = System.currentTimeMillis()

    var keyDialogFor by remember {
        mutableStateOf<FreeProviderConfig?>(null)
    }
    var guidedFetchFor by remember {
        mutableStateOf<FreeProviderConfig?>(null)
    }
    var editDialogFor by remember {
        mutableStateOf<FreeProviderConfig?>(null)
    }
    var showAddCustom by remember { mutableStateOf(false) }
    var confirmDeleteKeyFor by remember {
        mutableStateOf<FreeProviderConfig?>(null)
    }
    var confirmDeleteCustomFor by remember {
        mutableStateOf<FreeProviderConfig?>(null)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("providers_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ScreenIntro(
                    title = "المزوّدات المجانية",
                    shortLine = "Gemini أساسي، واحتياطي مجاني نصي " +
                        "يبدّل تلقائيًا عند نفاد الحصة",
                    why = "Gemini أساسي لأنه يرى الشاشة ويستدعي " +
                        "الأدوات. إن نفدت حصته يبدّل الوكيل تلقائيًا " +
                        "لاحتياطي مجاني نصي بمفتاحك ويخبرك بالتبديل " +
                        "وسببه، ويعود للأساسي بعد تهدئة ربع ساعة، " +
                        "وبلا مفاتيح يعمل كما اليوم تمامًا."
                )
                if (messageAr.isNotBlank()) {
                    Text(
                        messageAr,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = AppleTeal,
                        modifier = Modifier.testTag("providers_message")
                    )
                }
            }
        }

        diagnosis?.let { current ->
            item { ProviderDiagnosisCard(current) }
        }

        item {
            GroupedContainer(
                title = "سلسلة المزوّدات",
                count = uiNumber(states.size + 1) + " مزوّد"
            ) {
                SettingRow(
                    title = "Gemini (الأساسي)",
                    icon = Icons.Rounded.AutoAwesome,
                    subtitle = if (geminiCooldownUntil > now) {
                        "نفدت حصته — النداءات النصية تذهب للاحتياطي " +
                            "أولًا حتى " +
                            uiNumber(providerTimeAr(geminiCooldownUntil))
                    } else {
                        "يرى صور الشاشة ويستدعي الأدوات، ومهام " +
                            "الرؤية والصوت عليه حصرًا"
                    },
                    statusText = if (geminiCooldownUntil > now) {
                        "في تهدئة"
                    } else {
                        "جاهز"
                    },
                    statusKind = if (geminiCooldownUntil > now) {
                        StatusKind.WARN
                    } else {
                        StatusKind.OK
                    }
                )
                states.forEach { uiState ->
                    GroupDivider()
                    ProviderRow(
                        highlighted =
                            appMapHighlightId ==
                                "guided-key-fetch" &&
                                FreeProviders.keyPageUrl(
                                    uiState.config
                                ) != null ||
                                (appMapHighlightNameAr
                                    .isNotBlank() &&
                                    uiState.config.nameAr
                                        .contains(
                                            appMapHighlightNameAr,
                                            ignoreCase = true
                                        )),
                        uiState = uiState,
                        busy = busyId == uiState.config.id,
                        onToggleEnabled = { enabled ->
                            if (seededStates == null) {
                                realStore.setEnabled(
                                    uiState.config.id, enabled
                                )
                                refresh++
                            }
                        },
                        onEnterKey = { keyDialogFor = uiState.config },
                        onGuidedFetch = {
                            guidedFetchFor = uiState.config
                        },
                        onEdit = { editDialogFor = uiState.config },
                        onTest = {
                            if (seededStates == null) {
                                busyId = uiState.config.id
                                scope.launch {
                                    diagnosis = try {
                                        val reply = realRouter
                                            .testProvider(uiState.config)
                                        FreeProviders.diagnosis(
                                            ProviderDiagnosisKind
                                                .SUCCESS,
                                            reply.providerNameAr,
                                            reply.model
                                        )
                                    } catch (e: ProviderCallException) {
                                        FreeProviders.diagnosis(
                                            e.diagnosisKind
                                                ?: ProviderDiagnosisKind
                                                    .UNKNOWN,
                                            uiState.config.nameAr,
                                            uiState.config.model
                                        )
                                    } catch (e: Exception) {
                                        FreeProviders.diagnosis(
                                            ProviderDiagnosisKind
                                                .UNKNOWN,
                                            uiState.config.nameAr,
                                            uiState.config.model
                                        )
                                    }
                                    busyId = null
                                    refresh++
                                }
                            }
                        },
                        onDeleteKey = {
                            confirmDeleteKeyFor = uiState.config
                        },
                        onDeleteCustom = {
                            confirmDeleteCustomFor = uiState.config
                        }
                    )
                }
            }
        }

        item {
            SecondaryAction(
                text = "إضافة مزوّد مجاني آخر (عنوان + نموذج + مفتاح)",
                onClick = { showAddCustom = true },
                modifier = Modifier.fillMaxWidth(),
                testTag = "add_custom_provider_button"
            )
        }

        item {
            GroupedContainer {
                SettingRow(
                    title = "حدود صادقة",
                    icon = Icons.Rounded.Info,
                    subtitle = "حصص المجاني تتغير وتُخنق، والاحتياطي " +
                        "النصي لا يرى الشاشة"
                )
                WhyExpander(
                    label = "الحدود كاملة",
                    text = FreeProviders.LIMITS_AR
                )
            }
        }
    }

    guidedFetchFor?.let { config ->
        GuidedKeyFetchDialog(
            config = config,
            onDismiss = { guidedFetchFor = null },
            onStarted = {
                guidedFetchFor = null
                messageAr = "بدأ جلب مفتاح ${config.nameAr} " +
                    "بمساعدتي: سجّل وأنشئ وانسخ بنفسك في " +
                    "المتصفح، ثم ارجع والصقه هنا — الوكيل لا " +
                    "يقرأ شاشتك ولا مفتاحك أبدًا."
            }
        )
    }

    keyDialogFor?.let { config ->
        ProviderKeyDialog(
            config = config,
            onDismiss = { keyDialogFor = null },
            onSave = { key ->
                messageAr = try {
                    realStore.saveKey(config.id, key)
                    "حُفظ مفتاح ${config.nameAr} مشفرًا على هاتفك — " +
                        "يظهر محجوبًا فقط ولا يخرج في أي نسخة أو تقرير."
                } catch (e: Exception) {
                    "تعذّر حفظ المفتاح مشفرًا على هذا الجهاز، " +
                        "فلم يُحفظ شيء — لا نحفظ مفتاحك مكشوفًا أبدًا."
                }
                keyDialogFor = null
                refresh++
            }
        )
    }

    editDialogFor?.let { config ->
        ProviderEditDialog(
            config = config,
            onDismiss = { editDialogFor = null },
            onSave = { name, baseUrl, model, keyPageUrl ->
                val error = FreeProviders.validateConfig(
                    name, baseUrl, model, keyPageUrl
                )
                if (error != null) {
                    messageAr = error
                } else {
                    realStore.saveConfig(
                        config.copy(
                            nameAr = name,
                            baseUrl = baseUrl,
                            model = model,
                            keyPageUrl = keyPageUrl
                        )
                    )
                    messageAr = "حُفظ إعداد ${name.trim()}."
                    editDialogFor = null
                    refresh++
                }
            }
        )
    }

    if (showAddCustom) {
        ProviderAddDialog(
            onDismiss = { showAddCustom = false },
            onSave = { name, baseUrl, model, keyPageUrl, key ->
                val error = FreeProviders.validateConfig(
                    name, baseUrl, model, keyPageUrl
                )
                if (error != null) {
                    messageAr = error
                } else {
                    val id = "custom-" + System.currentTimeMillis()
                    realStore.saveConfig(
                        FreeProviderConfig(
                            id = id,
                            nameAr = name,
                            baseUrl = baseUrl,
                            model = model,
                            preset = false,
                            keyPageUrl = keyPageUrl
                        )
                    )
                    messageAr = if (key.isNotBlank()) {
                        try {
                            realStore.saveKey(id, key)
                            "أُضيف مزوّد ${name.trim()} وحُفظ مفتاحه " +
                                "مشفرًا — آخر السلسلة بعد الجاهزين."
                        } catch (e: Exception) {
                            "أُضيف المزوّد لكن تعذّر حفظ مفتاحه " +
                                "مشفرًا فلم يُحفظ — أدخله من بطاقته."
                        }
                    } else {
                        "أُضيف مزوّد ${name.trim()} بلا مفتاح بعد — " +
                            "أدخل مفتاحه من بطاقته ليصير جاهزًا."
                    }
                    showAddCustom = false
                    refresh++
                }
            }
        )
    }

    confirmDeleteKeyFor?.let { config ->
        AlertDialog(
            onDismissRequest = { confirmDeleteKeyFor = null },
            title = { Text("حذف مفتاح ${config.nameAr}؟") },
            text = {
                Text(
                    "يُحذف المفتاح المشفر من هاتفك نهائيًا ويصير " +
                        "المزوّد «بلا مفتاح» حتى تُدخل مفتاحًا جديدًا."
                )
            },
            confirmButton = {
                DialogDangerAction(
                    onClick = {
                        realStore.deleteKey(config.id)
                        messageAr = "حُذف مفتاح ${config.nameAr}."
                        confirmDeleteKeyFor = null
                        refresh++
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("حذف المفتاح") }
            },
            dismissButton = {
                DialogSecondaryAction(
                    onClick = { confirmDeleteKeyFor = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("إلغاء") }
            }
        )
    }

    confirmDeleteCustomFor?.let { config ->
        AlertDialog(
            onDismissRequest = { confirmDeleteCustomFor = null },
            title = { Text("حذف مزوّد ${config.nameAr}؟") },
            text = {
                Text(
                    "يُحذف إعداده ومفتاحه المشفر وحالته وعدّاده " +
                        "من هاتفك نهائيًا."
                )
            },
            confirmButton = {
                DialogDangerAction(
                    onClick = {
                        realStore.deleteCustom(config.id)
                        messageAr = "حُذف مزوّد ${config.nameAr}."
                        confirmDeleteCustomFor = null
                        refresh++
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("حذف المزوّد") }
            },
            dismissButton = {
                DialogSecondaryAction(
                    onClick = { confirmDeleteCustomFor = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun ProviderRow(
    uiState: ProviderUiState,
    highlighted: Boolean = false,
    busy: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onEnterKey: () -> Unit,
    onGuidedFetch: () -> Unit,
    onEdit: () -> Unit,
    onTest: () -> Unit,
    onDeleteKey: () -> Unit,
    onDeleteCustom: () -> Unit
) {
    val config = uiState.config
    val state = uiState.state
    if (highlighted) {
        Text(
            text = "مبرز من خريطة التطبيق: " + config.nameAr,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .testTag("provider_highlighted")
        )
    }
    SettingSwitchRow(
        title = config.nameAr +
            if (config.preset) " (احتياطي جاهز)" else " (مخصص)",
        icon = Icons.Rounded.Extension,
        subtitle = uiState.status.labelAr +
            if (uiState.status == ProviderStatus.QUOTA_COOLDOWN) {
                " حتى " + uiNumber(providerTimeAr(state.cooldownUntilMs))
            } else {
                ""
            } + " — " + if (config.enabled) {
                "مفعّل في السلسلة"
            } else {
                "معطّل"
            },
        checked = config.enabled,
        onCheckedChange = onToggleEnabled,
        testTag = "provider_toggle_${config.id}"
    )
    WhyExpander(
        label = "التفاصيل والعدّاد",
        text = "النموذج: " + config.model + "\n" +
            "العنوان: " + config.baseUrl + "\n" +
            (FreeProviders.keyPageUrl(config)?.let {
                "صفحة المفتاح: " + it + "\n"
            } ?: "") +
            if (uiState.maskedKey.isBlank()) {
                "المفتاح: لا مفتاح محفوظ بعد"
            } else {
                "المفتاح: " + uiState.maskedKey +
                    " (مشفر على هاتفك)"
            } + "\n" +
            "نداءات ناجحة عبره: " + uiNumber(state.calls) +
            " — مجاني بلا كلفة\n" +
            "توكنات: " + if (state.callsWithTokens == 0) {
                "غير مقاسة بعد"
            } else {
                uiNumber(state.totalTokens) + " من " +
                    uiNumber(state.callsWithTokens) + " نداءً أبلغها"
            } +
            if (state.lastErrorAr.isNotBlank()) {
                "\nآخر فشل: " + state.lastErrorAr
            } else {
                ""
            }
    )
    // زر «احصل على مفتاح»: يفتح صفحة المفتاح في المتصفح
    // فقط — رسمية ثابتة للجاهز، واختيارية أدخلها علي
    // للمخصص (1.0.91). علي ينشئ المفتاح هناك ويلصقه هنا،
    // ولا يُرسل أي مفتاح لأي مكان، وبلا صفحة صالحة لا زر.
    val keyPageUrl = FreeProviders.keyPageUrl(config)
    if (keyPageUrl != null) {
        val rowContext = LocalContext.current
        GroupButtons {
            SecondaryAction(
                text = "اجلب مفتاحي بمساعدتي",
                onClick = onGuidedFetch,
                modifier = Modifier.fillMaxWidth(),
                testTag = "provider_guided_key_${config.id}"
            )
            SecondaryAction(
                text = "احصل على مفتاح",
                onClick = {
                    com.example.permissions.PermissionHelper
                        .openExternalBrowser(rowContext, keyPageUrl)
                },
                modifier = Modifier.fillMaxWidth(),
                testTag = "provider_get_key_${config.id}"
            )
            Text(
                "أنشئ المفتاح في صفحة الحصول على مفتاح " +
                    "${config.nameAr} " +
                    "ثم الصقه هنا — ولا تشاركه مع أحد. " +
                    "بالمساعدة يرافقك الوكيل بخطوات وشريط عائم، " +
                    "ولا يقرأ شاشتك ولا مفتاحك أبدًا.",
                style = MaterialTheme.typography.bodySmall,
                color = AppleTextSecondary
            )
        }
    }
    GroupButtons {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SecondaryAction(
                text = if (uiState.maskedKey.isBlank()) {
                    "إدخال المفتاح"
                } else {
                    "تبديل المفتاح"
                },
                onClick = onEnterKey,
                modifier = Modifier.weight(1f),
                testTag = "provider_key_${config.id}"
            )
            SecondaryAction(
                text = if (busy) "جارٍ الاختبار…" else "اختبار المفتاح",
                onClick = onTest,
                enabled = !busy && uiState.maskedKey.isNotBlank(),
                modifier = Modifier.weight(1f),
                testTag = "provider_test_${config.id}"
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SecondaryAction(
                text = "تعديل الإعداد",
                onClick = onEdit,
                modifier = Modifier.weight(1f),
                testTag = "provider_edit_${config.id}"
            )
            if (uiState.maskedKey.isNotBlank()) {
                DangerAction(
                    text = "حذف المفتاح",
                    onClick = onDeleteKey,
                    modifier = Modifier.weight(1f),
                    testTag = "provider_delete_key_${config.id}"
                )
            }
        }
        if (!config.preset) {
            DangerAction(
                text = "حذف هذا المزوّد المخصص",
                onClick = onDeleteCustom,
                modifier = Modifier.fillMaxWidth(),
                testTag = "provider_delete_${config.id}"
            )
        }
    }
}


/**
 * بطاقة تشخيص اختبار المفتاح (1.0.91): عنوان واضح وسبب
 * وخطوة إصلاح، بحاوية مرتبة — بلا مفتاح وبلا رد خام.
 */
@Composable
internal fun ProviderDiagnosisCard(diagnosis: ProviderDiagnosis) {
    GroupedContainer(
        title = "تشخيص اختبار المفتاح",
        modifier = Modifier.testTag("provider_diagnosis_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                (if (diagnosis.kind ==
                        ProviderDiagnosisKind.SUCCESS
                    ) "✓ " else "✗ ") + diagnosis.titleAr,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = AppleTextPrimary
            )
            Text(
                diagnosis.detailAr,
                style = MaterialTheme.typography.bodySmall,
                color = AppleTextSecondary
            )
            Text(
                "الإصلاح: " + diagnosis.fixAr,
                style = MaterialTheme.typography.bodySmall,
                color = AppleTextPrimary
            )
        }
    }
}

/**
 * بطاقة خطوات جلب المفتاح الموجَّه (1.0.88): تعرض الخطوات
 * الأربع قبل فتح المتصفح، والبدء يفتح الصفحة الرسمية فقط
 * مع الشريط العائم القائم مرافقًا (إيقافه يلغي الإرشاد في
 * أي لحظة). لا قراءة لشاشة المتصفح في هذا المسار أصلًا —
 * علي يسجّل وينشئ وينسخ بنفسه ويلصق في الحقل المشفر.
 */
@Composable
private fun GuidedKeyFetchDialog(
    config: FreeProviderConfig,
    onDismiss: () -> Unit,
    onStarted: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val session = remember(config.id) {
        GuidedKeyFetch.Session(config.id)
    }
    AlertDialog(
        onDismissRequest = {
            session.cancel()
            onDismiss()
        },
        title = { Text("اجلب مفتاح ${config.nameAr} بمساعدتي") },
        text = { GuidedKeyFetchCard(config) },
        confirmButton = {
            DialogPrimaryAction(
                onClick = {
                    val url = GuidedKeyFetch.officialUrl(config)
                    if (url != null && session.active) {
                        val floating = AgentFloatingControlManager(
                            context.applicationContext
                        )
                        scope.launch {
                            floating.show(
                                GuidedKeyFetch.floatingStatusAr(
                                    config.nameAr
                                ),
                                isPaused = false,
                                callbacks =
                                object : FloatingControlCallbacks {
                                    override fun onStopImmediately() {
                                        session.cancel()
                                        scope.launch { floating.dismiss() }
                                    }

                                    override fun onTogglePause() {}

                                    override fun onTakeOverByUser() {
                                        session.cancel()
                                        scope.launch { floating.dismiss() }
                                    }
                                }
                            )
                        }
                        com.example.permissions.PermissionHelper
                            .openExternalBrowser(context, url)
                        onStarted()
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp)
                    .testTag("guided_key_fetch_start")
            ) { Text("افتح الصفحة الرسمية وابدأ") }
        },
        dismissButton = {
            DialogSecondaryAction(
                onClick = {
                    session.cancel()
                    onDismiss()
                },
                modifier = Modifier.heightIn(min = 48.dp)
                    .testTag("guided_key_fetch_cancel")
            ) { Text("إلغاء") }
        }
    )
}

/** بطاقة خطوات الجلب الموجَّه — تُعرض في الحوار وتُصوَّر مباشرة. */
@Composable
internal fun GuidedKeyFetchCard(config: FreeProviderConfig) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 12.dp)
            .testTag("guided_key_fetch_card")
    ) {
        GuidedKeyFetch.steps(config.nameAr)
            .forEachIndexed { index, step ->
                Text(
                    uiNumber(index + 1) + ". " + step.titleAr,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = AppleTextPrimary
                )
                Text(
                    step.detailAr,
                    style = MaterialTheme.typography.bodySmall,
                    color = AppleTextSecondary
                )
            }
    }
}

@Composable
private fun ProviderKeyDialog(
    config: FreeProviderConfig,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var key by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("مفتاح ${config.nameAr}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "الصق مفتاحك المجاني من حسابك عند المزوّد. " +
                        "يُحفظ مشفرًا بمفتاح جهازك على هاتفك فقط، " +
                        "ويظهر محجوبًا آخر 4 أحرف، ولا يخرج في " +
                        "نسخة احتياطية أو تقرير أو تصدير أبدًا."
                )
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text("المفتاح") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                        .semantics {
                            contentDescription =
                                "حقل مفتاح ${config.nameAr}"
                        }
                        .testTag("provider_key_field")
                )
            }
        },
        confirmButton = {
            DialogPrimaryAction(
                onClick = { onSave(key) },
                enabled = key.isNotBlank(),
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("حفظ مشفرًا") }
        },
        dismissButton = {
            DialogSecondaryAction(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("إلغاء") }
        }
    )
}

@Composable
private fun ProviderEditDialog(
    config: FreeProviderConfig,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit
) {
    var name by remember { mutableStateOf(config.nameAr) }
    var baseUrl by remember { mutableStateOf(config.baseUrl) }
    var model by remember { mutableStateOf(config.model) }
    var keyPageUrl by remember { mutableStateOf(config.keyPageUrl) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تعديل ${config.nameAr}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("الاسم") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                        .semantics {
                            contentDescription = "اسم المزوّد"
                        }
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("العنوان الأساسي https://…/v1") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                        .semantics {
                            contentDescription = "عنوان المزوّد"
                        }
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("اسم النموذج المجاني") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                        .semantics {
                            contentDescription = "اسم النموذج"
                        }
                )
                if (!config.preset) {
                    OutlinedTextField(
                        value = keyPageUrl,
                        onValueChange = { keyPageUrl = it },
                        label = {
                            Text(
                                "صفحة الحصول على المفتاح " +
                                    "(اختياري https://…)"
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                            .semantics {
                                contentDescription =
                                    "صفحة الحصول على المفتاح"
                            }
                            .testTag("provider_key_page_field")
                    )
                    Text(
                        "إن أضفتها ظهر زرّا «احصل على مفتاح» " +
                            "و«اجلب مفتاحي بمساعدتي» لبطاقته، " +
                            "بنفس حد عدم قراءة الشاشة."
                    )
                }
                Text(
                    "اختر نموذجًا مجانيًا عند المزوّد — الوكيل " +
                        "لا يدفع ولا يقترح مدفوعًا."
                )
            }
        },
        confirmButton = {
            DialogPrimaryAction(
                onClick = { onSave(name, baseUrl, model, keyPageUrl) },
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("حفظ") }
        },
        dismissButton = {
            DialogSecondaryAction(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("إلغاء") }
        }
    )
}

@Composable
private fun ProviderAddDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf("https://") }
    var model by remember { mutableStateOf("") }
    var keyPageUrl by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("مزوّد مجاني آخر") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "أي مزوّد مجاني بواجهة OpenAI-compatible " +
                        "يعمل بلا تحديث تطبيق: عنوانه ونموذجه " +
                        "المجاني ومفتاحك المشفر على هاتفك."
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("الاسم") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                        .semantics {
                            contentDescription = "اسم المزوّد الجديد"
                        }
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("العنوان الأساسي https://…/v1") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                        .semantics {
                            contentDescription =
                                "عنوان المزوّد الجديد"
                        }
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("اسم النموذج المجاني") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                        .semantics {
                            contentDescription =
                                "نموذج المزوّد الجديد"
                        }
                )
                OutlinedTextField(
                    value = keyPageUrl,
                    onValueChange = { keyPageUrl = it },
                    label = {
                        Text(
                            "صفحة الحصول على المفتاح " +
                                "(اختياري https://…)"
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                        .semantics {
                            contentDescription =
                                "صفحة مفتاح المزوّد الجديد"
                        }
                        .testTag("provider_new_key_page_field")
                )
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text("المفتاح (اختياري الآن)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                        .semantics {
                            contentDescription =
                                "مفتاح المزوّد الجديد"
                        }
                )
            }
        },
        confirmButton = {
            DialogPrimaryAction(
                onClick = { onSave(name, baseUrl, model, keyPageUrl, key) },
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("إضافة") }
        },
        dismissButton = {
            DialogSecondaryAction(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("إلغاء") }
        }
    )
}

/**
 * وقت التهدئة ساعةً فقط (ربع ساعة كحد أقصى فلا تاريخ
 * يلتبس) — أرقام لاتينية معزولة الاتجاه حتى لا تنعكس.
 */
private fun providerTimeAr(ms: Long): String =
    "\u2066" +
        SimpleDateFormat("HH:mm", Locale.US).format(Date(ms)) +
        "\u2069"
