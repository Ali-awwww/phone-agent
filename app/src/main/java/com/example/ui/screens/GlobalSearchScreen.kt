// شاشة «بحث شامل داخل الوكيل» (1.0.67): حقل واحد بمطابقة عربية
// متسامحة يبحث في كل ما يعرفه الوكيل محليًا — مهام سابقة، حقائق،
// إجراءات متعلمة، عادات، مفضلة، ذاكرة ألعاب، دليل وإعدادات —
// بنتائج مصنفة وعدّادات صادقة. لا تنفيذ مباشر من البحث أبدًا
// ولا حذف منه: مسودة لحقل الإدخال أو انتقال لوجهة حقيقية فقط.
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ali.theme.aliAccentBorder
import com.ali.theme.aliButtonShape
import com.example.data.local.ActionLogRepository
import com.example.data.local.PhoneAgentDatabase
import com.example.data.local.UserMemoryRepository
import com.example.executor.TaskHistory
import com.example.game.GameMemoryStore
import com.example.search.GlobalSearch
import com.example.search.GlobalSearchAction
import com.example.search.GlobalSearchCategory
import com.example.search.GlobalSearchItem
import com.example.search.GlobalSearchResults
import com.example.ui.ChatUiPreferences
import com.example.ui.components.ApplePanelCard
import com.example.ui.components.GroupDivider
import com.example.ui.components.GroupedContainer
import com.example.ui.components.ScreenIntro
import com.example.ui.components.SettingRow
import com.example.ui.components.WhyExpander
import com.example.ui.components.uiNumber
import com.example.ui.components.EmptyState
import com.example.ui.components.LoadingState
import com.example.ui.theme.AppleSeparator
import com.example.ui.theme.AppleTeal
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** تاريخ قصير للسياق — نفس صيغة شاشة السجل حتى لا تنعكس في RTL. */
private fun globalSearchDateAr(ms: Long): String =
    if (ms <= 0L) "تاريخ غير مسجل"
    else SimpleDateFormat("HH:mm - dd/MM/yyyy", Locale.US).format(Date(ms))

/**
 * تحميل كل المصادر الحقيقية من التخزين المحلي وبناء عناصر البحث.
 * كل مصدر runCatching مستقل: تعذّر مصدر لا يسقط البحث كله،
 * والمهام من أحدث [GlobalSearch.TASK_LOG_LIMIT] سجل خطوة محمّل
 * (مصرّح به في الشاشة) لا من كل التاريخ.
 */
internal suspend fun loadGlobalSearchItems(
    context: android.content.Context
): List<GlobalSearchItem> = withContext(Dispatchers.IO) {
    val db = PhoneAgentDatabase.getInstance(context)
    val items = mutableListOf<GlobalSearchItem>()

    // مهام سابقة: تجميع قائم فوق رؤوس task_runs وخطواتها.
    runCatching {
        val repository = ActionLogRepository(
            dao = db.actionLogDao(),
            taskRunDao = db.taskRunDao()
        )
        val logs = repository
            .observePagedLogs(GlobalSearch.TASK_LOG_LIMIT).first()
        val runs = repository.observeTaskRuns().first()
        TaskHistory.group(logs, runs).forEach { task ->
            val command = task.commandAr
            items += GlobalSearch.item(
                category = GlobalSearchCategory.TASKS,
                titleRaw = command ?: "أمر غير مسجل (مهمة قبل 1.0.57)",
                contextRaw = "${task.outcome.labelAr} — " +
                    "${task.steps.size} خطوة — " +
                    globalSearchDateAr(task.startedAtMs),
                keywordsAr = task.steps.joinToString(" ") {
                    "${it.title} ${it.details}"
                },
                // بلا أمر مسجل لا مسودة مخترعة: الانتقال للسجل.
                action = if (command.isNullOrBlank()) {
                    GlobalSearchAction.Destination("logs")
                } else {
                    GlobalSearchAction.Draft(command)
                }
            )
        }
    }

    val memoryRepository = UserMemoryRepository(
        memoryDao = db.userMemoryDao(),
        habitDao = db.habitLogDao(),
        summaryDao = db.conversationSummaryDao()
    )
    // حقائق متذكرة.
    runCatching {
        memoryRepository.getAllMemories().forEach { fact ->
            items += GlobalSearch.item(
                category = GlobalSearchCategory.FACTS,
                titleRaw = factDisplayText(fact.fact),
                contextRaw = "${factSourceAr(fact.source)} — " +
                    globalSearchDateAr(fact.createdAt),
                action = GlobalSearchAction.Learned
            )
        }
    }
    // عادات مستنتجة.
    runCatching {
        memoryRepository.getAllHabits().forEach { habit ->
            items += GlobalSearch.item(
                category = GlobalSearchCategory.HABITS,
                titleRaw = habitTitleAr(habit),
                contextRaw = habitDetailAr(habit) + " — آخر مرة " +
                    globalSearchDateAr(habit.lastTimestamp),
                action = GlobalSearchAction.Learned
            )
        }
    }
    // إجراءات متعلمة: الاسم نفسه أمر استدعائها — مسودة لا تشغيل.
    runCatching {
        db.learnedProcedureDao().getAll().forEach { procedure ->
            val steps = procedureStepCount(procedure.stepsJson)
            items += GlobalSearch.item(
                category = GlobalSearchCategory.PROCEDURES,
                titleRaw = procedure.name,
                contextRaw = procedureStatusAr(procedure.status) +
                    (steps?.let { " — $it خطوة" }
                        ?: " — عدد الخطوات غير معروف") +
                    " — " + globalSearchDateAr(procedure.createdAtMs),
                action = GlobalSearchAction.Draft(procedure.name)
            )
        }
    }
    // أوامر مفضلة.
    runCatching {
        ChatUiPreferences(context).favoriteCommands().forEach { favorite ->
            items += GlobalSearch.item(
                category = GlobalSearchCategory.FAVORITES,
                titleRaw = favorite,
                contextRaw = "أمر مفضّل مثبّت فوق حقل الإدخال",
                action = GlobalSearchAction.Draft(favorite)
            )
        }
    }
    // ذاكرة ألعاب.
    runCatching {
        GameMemoryStore(context).listAll().forEach { game ->
            items += GlobalSearch.item(
                category = GlobalSearchCategory.GAMES,
                titleRaw = gameTitleAr(game),
                contextRaw = "${game.sessions} جلسة — " +
                    "${game.totalActions} حركة" +
                    (game.lastGoalAr.takeIf { it.isNotBlank() }
                        ?.let { " — آخر هدف: $it" } ?: ""),
                keywordsAr = game.packageName + " " + game.genre.titleAr,
                action = GlobalSearchAction.Learned
            )
        }
    }
    // أقسام الدليل (نصها الكامل قابل للبحث) + إعدادات بوجهات حقيقية.
    GUIDE_SECTIONS.forEach { section ->
        items += GlobalSearch.item(
            category = GlobalSearchCategory.GUIDE,
            titleRaw = section.titleAr,
            contextRaw = "قسم في دليل الاستخدام",
            keywordsAr = section.bodyAr,
            action = GlobalSearchAction.Destination("guide")
        )
    }
    items += GlobalSearch.settingsItems()
    items
}

@Composable
fun GlobalSearchScreen(
    // مسودة فقط كإعادة المهمة: حقل الإدخال + تركيز، بلا تنفيذ.
    onDraft: (String) -> Unit = {},
    onOpenLearned: () -> Unit = {},
    onOpenDestination: (String) -> Unit = {},
    // للقطات/التدقيق فقط: عناصر مزروعة واستعلام ابتدائي؛ في
    // التطبيق null فيُحمَّل الحقيقي من التخزين المحلي.
    seededItems: List<GlobalSearchItem>? = null,
    initialQuery: String = ""
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf(initialQuery) }
    var loadedItems by remember {
        mutableStateOf<List<GlobalSearchItem>?>(seededItems)
    }
    var results by remember {
        mutableStateOf<GlobalSearchResults?>(null)
    }

    LaunchedEffect(seededItems) {
        if (seededItems == null) {
            loadedItems = runCatching {
                loadGlobalSearchItems(context)
            }.getOrDefault(emptyList())
        }
    }
    // بحث غير متزامن على IO؛ كتابة جديدة تلغي السابق تلقائيًا
    // لأن LaunchedEffect يُلغى عند تغيّر الاستعلام/البيانات.
    LaunchedEffect(query, loadedItems) {
        val items = loadedItems ?: return@LaunchedEffect
        results = withContext(Dispatchers.Default) {
            GlobalSearch.search(query, items)
        }
    }

    fun open(item: GlobalSearchItem) {
        when (val action = item.action) {
            is GlobalSearchAction.Draft ->
                if (action.text.isNotBlank()) onDraft(action.text)
            GlobalSearchAction.Learned -> onOpenLearned()
            is GlobalSearchAction.Destination ->
                onOpenDestination(action.route)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("global_search_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenIntro(
                title = "بحث شامل داخل الوكيل",
                shortLine = "سؤال واحد يبحث في كل ما يعرفه الوكيل " +
                    "محليًا: مهام وحقائق وإجراءات وعادات ومفضلة " +
                    "وذاكرة ألعاب ودليل وإعدادات"
            )
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("global_search_field")
                    .semantics {
                        contentDescription = "حقل البحث الشامل"
                    },
                placeholder = {
                    Text("ابحث… مثال: واتساب، منبه، بطارية")
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = AppleTeal
                    )
                },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = { query = "" },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "مسح البحث",
                                tint = AppleTextSecondary
                            )
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                shape = aliButtonShape()
            )
        }
        item {
            WhyExpander(
                label = "الحدود بصراحة",
                horizontalPadding = 0.dp,
                text = "البحث في البيانات المحفوظة محليًا والمحمّلة " +
                    "فقط — المهام من أحدث " +
                    uiNumber(GlobalSearch.TASK_LOG_LIMIT) +
                    " سجل خطوة، ويُعرض " +
                    uiNumber(GlobalSearch.MAX_PER_SECTION) +
                    " نتائج كحد أقصى لكل قسم مع عدّاد المطابق " +
                    "الكلي. لا تنفيذ ولا حذف من هنا أبدًا: النتيجة " +
                    "مسودة في حقل الإدخال أو انتقال لوجهتها."
            )
        }

        val items = loadedItems
        val currentResults = results
        when {
            items == null -> item {
                LoadingState("جارٍ تحميل ما يعرفه الوكيل…")
            }
            query.isBlank() -> item {
                GroupedContainer {
                    SettingRow(
                        title = "ماذا يمكنك أن تبحث عنه؟",
                        subtitle = "كلمة من أمر سابق أو حقيقة أو إجراء، " +
                            "أو «بطارية» أو «هدوء» — المطابقة عربية " +
                            "متسامحة: «خصوصيه» تجد «الخصوصية»"
                    )
                }
            }
            currentResults == null -> item {
                LoadingState("جارٍ البحث…")
            }
            currentResults.isEmpty -> item {
                EmptyState(
                    icon = Icons.Rounded.SearchOff,
                    message = "لا نتيجة تطابق «${query.trim()}» في " +
                        "ما يعرفه الوكيل محليًا — جرّب كلمة أخرى " +
                        "أو امسح البحث."
                )
            }
            else -> {
                item {
                    SettingRow(
                        title = "النتائج: " +
                            uiNumber(currentResults.totalMatches) +
                            " في " + uiNumber(currentResults.sections.size) +
                            " قسم",
                        modifier = Modifier.testTag("global_search_count")
                    )
                }
                currentResults.sections.forEach { section ->
                    item(key = "section_${section.category.name}") {
                        GroupedContainer(
                            title = section.category.titleAr,
                            count = uiNumber(section.totalMatches) + " نتيجة"
                        ) {
                            if (section.truncated) {
                                SettingRow(
                                    title = "يُعرض أول " +
                                        uiNumber(section.shown.size) +
                                        " من " +
                                        uiNumber(section.totalMatches),
                                    subtitle = "ضيّق البحث بكلمة إضافية " +
                                        "لرؤية الباقي"
                                )
                                GroupDivider()
                            }
                            section.shown.forEachIndexed { index, result ->
                                if (index > 0) GroupDivider()
                                SettingRow(
                                    title = result.titleAr,
                                    subtitle = result.contextAr.ifBlank {
                                        null
                                    },
                                    statusText = result.actionLabelAr,
                                    onClick = { open(result) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
