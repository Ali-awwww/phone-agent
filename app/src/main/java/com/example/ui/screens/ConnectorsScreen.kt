package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.connectors.ConnectorStore
import com.example.connectors.McpCallException
import com.example.connectors.McpClient
import com.example.connectors.McpConnectorConfig
import com.example.connectors.McpConnectorUiState
import com.example.connectors.McpConnectors
import com.example.ui.components.DangerAction
import com.example.ui.components.DialogDangerAction
import com.example.ui.components.DialogPrimaryAction
import com.example.ui.components.DialogSecondaryAction
import com.example.ui.components.GroupButtons
import com.example.ui.components.GroupDivider
import com.example.ui.components.GroupedContainer
import com.example.ui.components.PrimaryAction
import com.example.ui.components.ScreenIntro
import com.example.ui.components.SecondaryAction
import com.example.ui.components.SettingRow
import com.example.ui.components.SettingSwitchRow
import com.example.ui.components.StatusKind
import com.example.ui.components.WhyExpander
import com.example.ui.components.uiNumber
import com.example.ui.theme.AppleTeal
import kotlinx.coroutines.launch

/**
 * شاشة «الموصّلات» (1.0.79): خوادم MCP خارجية يضيفها علي
 * بعنوان HTTPS ورمز اختياري مشفر على هاتفه. «اختبار
 * الاتصال» بضغطته وحده يكتشف أدوات الخادم (tools/list)
 * فتُعرض بالاسم والوصف كما أعلنها، وتفعيل كل أداة قراره.
 * كل نداء أداة أثناء مهمة يطلب موافقته الصريحة أولًا.
 * [seededStates] للقطات الاختبار فقط.
 */
@Composable
fun ConnectorsScreen(
    store: ConnectorStore? = null,
    client: McpClient? = null,
    seededStates: List<McpConnectorUiState>? = null,
    // 1.0.89 خريطة التطبيق: موصّل بعينه يُمرَّر إليه ويُبرز.
    highlightNameAr: String = ""
) {
    val context = LocalContext.current
    val realStore = remember(store) { store ?: ConnectorStore(context) }
    val realClient = remember(client) { client ?: McpClient() }
    var refresh by remember { mutableIntStateOf(0) }
    var messageAr by remember { mutableStateOf("") }
    var busyId by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val states = remember(refresh, seededStates) {
        seededStates ?: realStore.uiStates()
    }

    var showAdd by remember { mutableStateOf(false) }
    var editFor by remember { mutableStateOf<McpConnectorConfig?>(null) }
    var tokenFor by remember { mutableStateOf<McpConnectorConfig?>(null) }
    var confirmDeleteFor by remember {
        mutableStateOf<McpConnectorConfig?>(null)
    }
    var confirmDeleteTokenFor by remember {
        mutableStateOf<McpConnectorConfig?>(null)
    }

    fun testConnection(state: McpConnectorUiState) {
        if (seededStates != null) return
        busyId = state.config.id
        scope.launch {
            messageAr = try {
                val tools = realClient.discoverTools(
                    state.config,
                    realStore.tokenFor(state.config.id)
                )
                realStore.saveDiscoveredTools(state.config.id, tools)
                "نجح اختبار «${state.config.nameAr}»: اكتُشفت " +
                    uiNumber(tools.size) + " أداة — فعّل ما تريد " +
                    "منها، والجديدة تبدأ معطّلة."
            } catch (e: McpCallException) {
                val error = e.message.orEmpty()
                realStore.recordError(state.config.id, error)
                error
            } catch (e: Exception) {
                val error = "فشل اختبار «${state.config.nameAr}» " +
                    "لسبب غير متوقع."
                realStore.recordError(state.config.id, error)
                error
            }
            busyId = null
            refresh++
        }
    }

    val listState = androidx.compose.foundation.lazy
        .rememberLazyListState()
    val highlightIndex = states.indexOfFirst {
        it.config.nameAr == highlightNameAr
    }
    androidx.compose.runtime.LaunchedEffect(
        highlightNameAr, states.size
    ) {
        if (highlightIndex >= 0) {
            // عنصر المقدمة أولًا ثم بطاقات الموصّلات.
            listState.animateScrollToItem(highlightIndex + 1)
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().testTag("connectors_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ScreenIntro(
                    title = "الموصّلات",
                    shortLine = "خوادم MCP خارجية تضيفها أنت، " +
                        "وأدواتها بموافقتك قبل كل نداء",
                    why = "الموصّل خادم MCP خارجي بعنوان HTTPS " +
                        "ورمز اختياري مشفر على هاتفك. بضغطة " +
                        "«اختبار الاتصال» يكتشف الوكيل أدواته " +
                        "ويعرضها كما أعلنها الخادم، وتفعّل أنت " +
                        "ما تريد منها. أثناء مهمة يستطيع الوكيل " +
                        "اقتراح نداء أداة مفعّلة، ولا يُنفَّذ " +
                        "حتى توافق صراحة على هذا النداء بعينه — " +
                        "إلا بسماح دائم تمنحه بنفسك لأداة " +
                        "محددة بالاسم. بلا موصّلات " +
                        "يعمل الوكيل كما هو تمامًا."
                )
                if (messageAr.isNotBlank()) {
                    Text(
                        messageAr,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = AppleTeal,
                        modifier = Modifier.testTag("connectors_message")
                    )
                }
            }
        }

        if (states.isEmpty()) {
            item {
                GroupedContainer(title = "موصّلاتك") {
                    SettingRow(
                        title = "لا موصّلات بعد",
                        icon = Icons.Rounded.Extension,
                        subtitle = "أضف خادم MCP بعنوانه HTTPS " +
                            "ورمزه إن وجد، ثم اختبر الاتصال " +
                            "لاكتشاف أدواته",
                        statusText = "فارغة",
                        statusKind = StatusKind.NEUTRAL
                    )
                }
            }
        }

        states.forEach { state ->
            item(key = state.config.id) {
                ConnectorContainer(
                    highlighted =
                        state.config.nameAr == highlightNameAr,
                    state = state,
                    busy = busyId == state.config.id,
                    onToggleConnector = { enabled ->
                        if (seededStates == null) {
                            realStore.setEnabled(state.config.id, enabled)
                            refresh++
                        }
                    },
                    onToggleTool = { toolName, enabled ->
                        if (seededStates == null) {
                            realStore.setToolEnabled(
                                state.config.id, toolName, enabled
                            )
                            refresh++
                        }
                    },
                    onTest = { testConnection(state) },
                    onEdit = { editFor = state.config },
                    onToken = { tokenFor = state.config },
                    onDeleteToken = {
                        confirmDeleteTokenFor = state.config
                    },
                    onDelete = { confirmDeleteFor = state.config }
                )
            }
        }

        item {
            SecondaryAction(
                text = "إضافة موصّل (عنوان HTTPS + رمز اختياري)",
                onClick = { showAdd = true },
                modifier = Modifier.fillMaxWidth(),
                testTag = "add_connector_button"
            )
        }

        item {
            GroupedContainer {
                SettingRow(
                    title = "حدود صادقة",
                    icon = Icons.Rounded.Info,
                    subtitle = "الموصّل يرى ما ترسله له، " +
                        "ونتيجته بيانات لا تعليمات"
                )
                WhyExpander(
                    label = "الحدود كاملة",
                    text = McpConnectors.LIMITS_AR
                )
            }
        }
    }

    if (showAdd) {
        ConnectorFormDialog(
            title = "موصّل جديد",
            initialName = "",
            initialUrl = "https://",
            showTokenField = true,
            onDismiss = { showAdd = false },
            onSave = { name, url, token ->
                val error = McpConnectors.validateConfig(name, url)
                if (error != null) {
                    messageAr = error
                } else {
                    val id = "mcp-" + System.currentTimeMillis()
                    realStore.saveConfig(
                        McpConnectorConfig(
                            id = id, nameAr = name, url = url
                        )
                    )
                    messageAr = if (token.isNotBlank()) {
                        try {
                            realStore.saveToken(id, token)
                            "أُضيف موصّل ${name.trim()} وحُفظ رمزه " +
                                "مشفرًا — اضغط «اختبار الاتصال» " +
                                "لاكتشاف أدواته."
                        } catch (e: Exception) {
                            "أُضيف الموصّل لكن تعذّر حفظ رمزه " +
                                "مشفرًا فلم يُحفظ — أدخله من بطاقته."
                        }
                    } else {
                        "أُضيف موصّل ${name.trim()} بلا رمز — " +
                            "اضغط «اختبار الاتصال» لاكتشاف أدواته."
                    }
                    showAdd = false
                    refresh++
                }
            }
        )
    }

    editFor?.let { config ->
        ConnectorFormDialog(
            title = "تعديل ${config.nameAr}",
            initialName = config.nameAr,
            initialUrl = config.url,
            showTokenField = false,
            onDismiss = { editFor = null },
            onSave = { name, url, _ ->
                val error = McpConnectors.validateConfig(name, url)
                if (error != null) {
                    messageAr = error
                } else {
                    realStore.saveConfig(
                        config.copy(nameAr = name, url = url)
                    )
                    messageAr = "حُفظ إعداد ${name.trim()} — أعد " +
                        "اختبار الاتصال إن تغيّر العنوان."
                    editFor = null
                    refresh++
                }
            }
        )
    }

    tokenFor?.let { config ->
        ConnectorTokenDialog(
            config = config,
            onDismiss = { tokenFor = null },
            onSave = { token ->
                messageAr = try {
                    realStore.saveToken(config.id, token)
                    "حُفظ رمز ${config.nameAr} مشفرًا على هاتفك — " +
                        "يظهر محجوبًا فقط ولا يخرج في أي نسخة أو تقرير."
                } catch (e: Exception) {
                    "تعذّر حفظ الرمز مشفرًا على هذا الجهاز، " +
                        "فلم يُحفظ شيء — لا نحفظ رمزك مكشوفًا أبدًا."
                }
                tokenFor = null
                refresh++
            }
        )
    }

    confirmDeleteFor?.let { config ->
        AlertDialog(
            onDismissRequest = { confirmDeleteFor = null },
            title = { Text("حذف موصّل ${config.nameAr}؟") },
            text = {
                Text(
                    "يُحذف إعداده وأدواته المكتشفة ورمزه المشفر " +
                        "من هاتفك نهائيًا."
                )
            },
            confirmButton = {
                DialogDangerAction(
                    onClick = {
                        realStore.delete(config.id)
                        messageAr = "حُذف موصّل ${config.nameAr}."
                        confirmDeleteFor = null
                        refresh++
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("حذف الموصّل") }
            },
            dismissButton = {
                DialogSecondaryAction(
                    onClick = { confirmDeleteFor = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("إلغاء") }
            }
        )
    }

    confirmDeleteTokenFor?.let { config ->
        AlertDialog(
            onDismissRequest = { confirmDeleteTokenFor = null },
            title = { Text("حذف رمز ${config.nameAr}؟") },
            text = {
                Text(
                    "يُحذف الرمز المشفر من هاتفك نهائيًا، ونداءات " +
                        "الموصّل تصير بلا رمز حتى تُدخل رمزًا جديدًا."
                )
            },
            confirmButton = {
                DialogDangerAction(
                    onClick = {
                        realStore.deleteToken(config.id)
                        messageAr = "حُذف رمز ${config.nameAr}."
                        confirmDeleteTokenFor = null
                        refresh++
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("حذف الرمز") }
            },
            dismissButton = {
                DialogSecondaryAction(
                    onClick = { confirmDeleteTokenFor = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun ConnectorContainer(
    state: McpConnectorUiState,
    highlighted: Boolean = false,
    busy: Boolean,
    onToggleConnector: (Boolean) -> Unit,
    onToggleTool: (String, Boolean) -> Unit,
    onTest: () -> Unit,
    onEdit: () -> Unit,
    onToken: () -> Unit,
    onDeleteToken: () -> Unit,
    onDelete: () -> Unit
) {
    val config = state.config
    GroupedContainer(
        modifier = if (highlighted) {
            Modifier
                .border(
                    width = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                    shape = MaterialTheme.shapes.large
                )
                .padding(6.dp)
                .testTag("connector_highlighted")
                .semantics {
                    contentDescription =
                        "موصّل مبرز من خريطة التطبيق: " +
                            config.nameAr
                }
        } else {
            Modifier
        },
        title = config.nameAr,
        count = uiNumber(state.tools.size) + " أداة"
    ) {
        SettingSwitchRow(
            title = config.nameAr,
            icon = Icons.Rounded.Extension,
            subtitle = when {
                !config.enabled -> "معطّل — أدواته لا تُعرض على النموذج"
                state.tools.isEmpty() ->
                    "لم تُكتشف أدواته بعد — اختبر الاتصال"
                state.enabledToolCount > 0 ->
                    uiNumber(state.enabledToolCount) +
                        " أداة مفعّلة بموافقتك قبل كل نداء"
                else -> "لا أدوات مفعّلة بعد"
            },
            checked = config.enabled,
            onCheckedChange = onToggleConnector,
            testTag = "connector_toggle_${config.id}"
        )
        WhyExpander(
            label = "العنوان والرمز والحالة",
            text = "العنوان: " + config.url + "\n" +
                if (state.maskedToken.isBlank()) {
                    "الرمز: لا رمز محفوظ"
                } else {
                    "الرمز: " + state.maskedToken +
                        " (مشفر على هاتفك)"
                } + "\n" +
                if (config.lastDiscoveredMs > 0L) {
                    "آخر اكتشاف ناجح للأدوات تم — أعد الاختبار " +
                        "لتجديد القائمة، وتفعيلك السابق يبقى."
                } else {
                    "لم ينجح اكتشاف أدوات بعد."
                } +
                if (config.lastErrorAr.isNotBlank()) {
                    "\nآخر خطأ: " + config.lastErrorAr
                } else {
                    ""
                }
        )
        state.tools.forEach { tool ->
            GroupDivider()
            SettingSwitchRow(
                title = tool.name,
                subtitle = buildString {
                    append(
                        tool.description.ifBlank {
                            "بلا وصف معلن من الخادم"
                        }
                    )
                    if (tool.destructiveHint) {
                        append(" — الخادم يعلنها مدمّرة")
                    } else if (tool.readOnlyHint) {
                        append(" — الخادم يعلنها للقراءة فقط")
                    }
                    append(" — بموافقتك قبل كل نداء")
                },
                checked = tool.enabled,
                onCheckedChange = { enabled ->
                    onToggleTool(tool.name, enabled)
                },
                testTag = "connector_tool_toggle_${config.id}_${tool.name}"
            )
        }
        GroupButtons {
            PrimaryAction(
                text = if (busy) {
                    "جارٍ اختبار الاتصال…"
                } else {
                    "اختبار الاتصال واكتشاف الأدوات"
                },
                onClick = onTest,
                enabled = !busy,
                testTag = "connector_test_${config.id}"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SecondaryAction(
                    text = if (state.maskedToken.isBlank()) {
                        "إدخال الرمز"
                    } else {
                        "تبديل الرمز"
                    },
                    onClick = onToken,
                    modifier = Modifier.weight(1f),
                    testTag = "connector_token_${config.id}"
                )
                SecondaryAction(
                    text = "تعديل الإعداد",
                    onClick = onEdit,
                    modifier = Modifier.weight(1f),
                    testTag = "connector_edit_${config.id}"
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state.maskedToken.isNotBlank()) {
                    DangerAction(
                        text = "حذف الرمز",
                        onClick = onDeleteToken,
                        modifier = Modifier.weight(1f),
                        testTag = "connector_delete_token_${config.id}"
                    )
                }
                DangerAction(
                    text = "حذف الموصّل",
                    onClick = onDelete,
                    modifier = Modifier.weight(1f),
                    testTag = "connector_delete_${config.id}"
                )
            }
        }
    }
}

@Composable
private fun ConnectorFormDialog(
    title: String,
    initialName: String,
    initialUrl: String,
    showTokenField: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var url by remember { mutableStateOf(initialUrl) }
    var token by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "عنوان خادم MCP عبر HTTPS (أو http لخادم " +
                        "على جهازك نفسه localhost). الرمز اختياري " +
                        "ويُحفظ مشفرًا على هاتفك فقط."
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم الموصّل") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                        .semantics {
                            contentDescription = "اسم الموصّل"
                        }
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("العنوان https://…/mcp") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                        .semantics {
                            contentDescription = "عنوان الموصّل"
                        }
                        .testTag("connector_url_field")
                )
                if (showTokenField) {
                    OutlinedTextField(
                        value = token,
                        onValueChange = { token = it },
                        label = { Text("الرمز (اختياري)") },
                        singleLine = true,
                        visualTransformation =
                            PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                            .semantics {
                                contentDescription = "رمز الموصّل"
                            }
                    )
                }
            }
        },
        confirmButton = {
            DialogPrimaryAction(
                onClick = { onSave(name, url, token) },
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
private fun ConnectorTokenDialog(
    config: McpConnectorConfig,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var token by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("رمز ${config.nameAr}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "الصق رمز خادم MCP إن كان يطلبه. يُحفظ مشفرًا " +
                        "بمفتاح جهازك على هاتفك فقط، ويظهر محجوبًا " +
                        "آخر 4 أحرف، ولا يخرج في نسخة احتياطية " +
                        "أو تقرير أو تصدير أبدًا."
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("الرمز") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                        .semantics {
                            contentDescription =
                                "حقل رمز ${config.nameAr}"
                        }
                        .testTag("connector_token_field")
                )
            }
        },
        confirmButton = {
            DialogPrimaryAction(
                onClick = { onSave(token) },
                enabled = token.isNotBlank(),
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
