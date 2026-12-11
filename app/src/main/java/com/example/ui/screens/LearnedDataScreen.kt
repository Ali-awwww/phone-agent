// شاشة «ما تعلّمه الوكيل» (1.0.59، والعادات 1.0.60): شفافية
// وإدارة لما حفظه الوكيل عن علي — حقائق متذكرة، عادات
// مستنتجة، إجراءات متعلمة، ذاكرة ألعاب.
// يرى علي كل شيء محفوظ ويحذف ما يشاء؛ لا يُعرض سر أبدًا:
// الحقائق نُقّيت عند الحفظ وتُعاد تنقيتها عند العرض دفاعًا
// مزدوجًا. الحذف الجماعي وإجراءات/ألعاب بتأكيد صريح.
package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ali.theme.aliButtonShape
import com.example.data.local.HabitLogEntity
import com.example.data.local.LearnedProcedureDao
import com.example.data.local.LearnedProcedureEntity
import com.example.data.local.PhoneAgentDatabase
import com.example.data.local.UserMemoryEntity
import com.example.data.local.UserMemoryRepository
import com.example.game.GameMemoryStore
import com.example.game.LearnedGameMemory
import com.example.habits.HabitLearningEngine
import com.example.security.SensitiveDataScrubber
import com.example.teach.LearnedProcedure
import com.example.ui.components.ApplePanelCard
import com.example.ui.components.GroupDivider
import com.example.ui.components.GroupedContainer
import com.example.ui.components.ScreenIntro
import com.example.ui.components.SettingRow
import com.example.ui.components.uiNumber
import com.example.ui.theme.AppleRed
import com.example.ui.theme.AppleTeal
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.ui.components.DialogSecondaryAction
import com.example.ui.components.DialogDangerAction

/** نص حقيقة كما يُعرض: منقّى دائمًا، والفارغ بعد التنقية محجوب. */
internal fun factDisplayText(fact: String): String {
    val clean = SensitiveDataScrubber.scrub(fact).trim()
    return clean.ifBlank { "حقيقة محجوبة — محتواها يشبه سرًا فلا يُعرض" }
}

/** مصدر الحقيقة بلغة بسيطة. */
internal fun factSourceAr(source: String): String = when (source) {
    UserMemoryRepository.SOURCE_CONVERSATION -> "من محادثة"
    UserMemoryRepository.SOURCE_PREFERENCE -> "تفضيل صريح"
    UserMemoryRepository.SOURCE_PERIODIC_SUMMARY,
    UserMemoryRepository.SOURCE_CONVERSATION_SUMMARY -> "ملخص محادثة"
    else -> "مصدر آخر"
}

/**
 * عدد خطوات إجراء متعلم من JSON المحفوظ؛ null إن تعذّر فكّه
 * (لا نخترع رقمًا لبيانات تالفة).
 */
internal fun procedureStepCount(stepsJson: String): Int? =
    LearnedProcedure.fromJson(stepsJson)?.steps?.size

/** حالة الإجراء المتعلم بلغة بسيطة. */
internal fun procedureStatusAr(status: String): String = when (status) {
    "ACTIVE" -> "نشط — جاهز للاستدعاء باسمه"
    "STALE" -> "قديم — تغيّرت واجهة ما فلم تُحلّ خطوة"
    else -> "حالة غير معروفة ($status)"
}

/** عنوان ذاكرة لعبة: الاسم إن عُرف وإلا الحزمة، منقّى دائمًا. */
internal fun gameTitleAr(memory: LearnedGameMemory): String {
    val label = SensitiveDataScrubber.scrub(memory.label).trim()
    if (label.isNotBlank()) return label
    return SensitiveDataScrubber.scrub(memory.packageName).trim()
        .ifBlank { "لعبة بلا اسم معروف" }
}

/** عنوان عادة مستنتجة: منقّى دائمًا كالحقائق. */
internal fun habitTitleAr(habit: HabitLogEntity): String =
    SensitiveDataScrubber.scrub(habit.actionName).trim()
        .ifBlank { "عادة بلا اسم" }

/** اسم اليوم بلغة بسيطة (1=الاثنين … 7=الأحد كما يُحفظ). */
internal fun habitDayAr(dayOfWeek: Int): String = when (dayOfWeek) {
    1 -> "الاثنين"
    2 -> "الثلاثاء"
    3 -> "الأربعاء"
    4 -> "الخميس"
    5 -> "الجمعة"
    6 -> "السبت"
    7 -> "الأحد"
    else -> "يوم غير معروف"
}

/** تفاصيل عادة بلغة بسيطة: تكرار ويوم وساعة تقريبية. */
internal fun habitDetailAr(habit: HabitLogEntity): String {
    val hour12 = ((habit.hourOfDay.coerceIn(0, 23) + 11) % 12) + 1
    val bucket = HabitLearningEngine.timeBucketArabic(habit.hourOfDay)
    return "تكررت ${habit.frequencyCount} مرة — غالبًا يوم " +
        "${habitDayAr(habit.dayOfWeek)} حوالي الساعة $hour12 $bucket"
}

private data class LearnedLoad(
    val facts: List<UserMemoryEntity>?,
    val habits: List<HabitLogEntity>?,
    val procedures: List<LearnedProcedureEntity>?,
    val games: List<LearnedGameMemory>?
)

private sealed interface PendingDelete {
    data object AllFacts : PendingDelete
    data object AllHabits : PendingDelete
    data class Procedure(val entity: LearnedProcedureEntity) : PendingDelete
    data class Game(val memory: LearnedGameMemory) : PendingDelete
}

@Composable
fun LearnedDataScreen(
    // اختيارية كشاشة «حول»: التنقّل يمرّر الحقيقية من الحاوية،
    // واللقطات/المعاينات تنشئها من السياق مباشرة.
    userMemoryRepository: UserMemoryRepository? = null,
    learnedProcedureDao: LearnedProcedureDao? = null,
    gameMemoryStore: GameMemoryStore? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember(userMemoryRepository) {
        userMemoryRepository ?: run {
            val db = PhoneAgentDatabase.getInstance(context)
            UserMemoryRepository(
                memoryDao = db.userMemoryDao(),
                habitDao = db.habitLogDao(),
                summaryDao = db.conversationSummaryDao()
            )
        }
    }
    val procedureDao = remember(learnedProcedureDao) {
        learnedProcedureDao
            ?: PhoneAgentDatabase.getInstance(context).learnedProcedureDao()
    }
    val gameStore = remember(gameMemoryStore) {
        gameMemoryStore ?: GameMemoryStore(context)
    }

    var facts by remember { mutableStateOf<List<UserMemoryEntity>?>(null) }
    var habits by remember { mutableStateOf<List<HabitLogEntity>?>(null) }
    var procedures by remember {
        mutableStateOf<List<LearnedProcedureEntity>?>(null)
    }
    var games by remember { mutableStateOf<List<LearnedGameMemory>?>(null) }
    var statusAr by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<PendingDelete?>(null) }
    var reloadTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadTick) {
        val loaded = withContext(Dispatchers.IO) {
            LearnedLoad(
                facts = runCatching { repository.getAllMemories() }
                    .getOrNull(),
                habits = runCatching { repository.getAllHabits() }
                    .getOrNull(),
                procedures = runCatching { procedureDao.getAll() }
                    .getOrNull(),
                games = runCatching { gameStore.listAll() }.getOrNull()
            )
        }
        facts = loaded.facts
        habits = loaded.habits
        procedures = loaded.procedures
        games = loaded.games
    }

    fun deleteFact(fact: UserMemoryEntity) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { repository.forgetFact(fact.id) }.isSuccess
            }
            statusAr = if (ok) {
                "حُذفت الحقيقة — لن يستخدمها الوكيل بعد الآن."
            } else {
                "تعذّر حذف الحقيقة — أعد المحاولة."
            }
            reloadTick++
        }
    }

    fun deleteHabit(habit: HabitLogEntity) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { repository.forgetHabit(habit.id) }.isSuccess
            }
            statusAr = if (ok) {
                "حُذفت العادة — لن يقترحها الوكيل بعد الآن."
            } else {
                "تعذّر حذف العادة — أعد المحاولة."
            }
            reloadTick++
        }
    }

    pendingDelete?.let { pending ->
        val (title, body) = when (pending) {
            PendingDelete.AllFacts ->
                "مسح كل الحقائق المتذكرة؟" to
                    "سيُحذف ${facts?.size ?: 0} حقيقة وملخصات " +
                    "المحادثة نهائيًا ولن يتذكرها الوكيل. " +
                    "لا يمكن التراجع."
            PendingDelete.AllHabits ->
                "مسح كل العادات المستنتجة؟" to
                    "ستُحذف ${habits?.size ?: 0} عادة نهائيًا ولن " +
                    "يقترحها الوكيل. قد تُستنتج من جديد إن تكرر " +
                    "الفعل. لا يمكن التراجع."
            is PendingDelete.Procedure ->
                "حذف الإجراء المتعلم؟" to
                    "سيُحذف «${SensitiveDataScrubber.scrub(pending.entity.name)}» " +
                    "بخطواته نهائيًا. لا يمكن التراجع."
            is PendingDelete.Game ->
                "حذف ذاكرة اللعبة؟" to
                    "ستُحذف ذاكرة «${gameTitleAr(pending.memory)}» " +
                    "(${pending.memory.sessions} جلسة) نهائيًا. " +
                    "لا يمكن التراجع."
        }
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(title) },
            text = { Text(body) },
            confirmButton = {
                DialogDangerAction(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("learned_delete_confirm"),
                    onClick = {
                        pendingDelete = null
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                runCatching {
                                    when (pending) {
                                        PendingDelete.AllFacts ->
                                            repository.clearMemory()
                                        PendingDelete.AllHabits ->
                                            repository.clearHabits()
                                        is PendingDelete.Procedure ->
                                            procedureDao.deleteById(
                                                pending.entity.id
                                            )
                                        is PendingDelete.Game ->
                                            gameStore.delete(
                                                pending.memory.packageName
                                            )
                                    }
                                }.isSuccess
                            }
                            statusAr = if (ok) {
                                when (pending) {
                                    PendingDelete.AllFacts ->
                                        "مُسحت كل الحقائق المتذكرة."
                                    PendingDelete.AllHabits ->
                                        "مُسحت كل العادات المستنتجة."
                                    is PendingDelete.Procedure ->
                                        "حُذف الإجراء المتعلم."
                                    is PendingDelete.Game ->
                                        "حُذفت ذاكرة اللعبة."
                                }
                            } else {
                                "تعذّر الحذف — أعد المحاولة."
                            }
                            reloadTick++
                        }
                    }
                ) { Text("حذف", color = AppleRed) }
            },
            dismissButton = {
                DialogSecondaryAction(
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = { pendingDelete = null }
                ) { Text("إلغاء") }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("learned_data_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ScreenIntro(
                    title = "ما تعلّمه الوكيل",
                    shortLine = "كل ما حفظه الوكيل عنك في مكان واحد — " +
                        "احذف ما تشاء، ولا يُعرض أي سر هنا أبدًا",
                    why = "حقائق متذكرة، عادات مستنتجة من تكرار " +
                        "أفعالك، إجراءات علّمته إياها، وذاكرة ألعاب " +
                        "من جلسات اللعب. الحذف نهائي."
                )
                statusAr?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppleTeal,
                        modifier = Modifier.testTag("learned_status")
                    )
                }
            }
        }

        item {
            LearnedSectionCard(
                icon = Icons.Rounded.Psychology,
                title = "حقائق متذكرة" +
                    (facts?.let { " (" + uiNumber(it.size) + ")" } ?: "")
            ) {
                when {
                    facts == null -> LearnedEmptyText("جارٍ قراءة الحقائق…")
                    facts!!.isEmpty() -> LearnedEmptyText(
                        "لا حقائق محفوظة بعد. قل «تذكّر أن…» في " +
                            "المحادثة وستظهر هنا."
                    )
                    else -> {
                        facts!!.forEachIndexed { index, fact ->
                            if (index > 0) HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement =
                                        Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        factDisplayText(fact.fact),
                                        style = MaterialTheme.typography
                                            .bodyMedium,
                                        color = AppleTextPrimary
                                    )
                                    Text(
                                        factSourceAr(fact.source) +
                                            dateSuffixAr(fact.createdAt),
                                        style = MaterialTheme.typography
                                            .bodySmall,
                                        color = AppleTextSecondary
                                    )
                                }
                                IconButton(
                                    onClick = { deleteFact(fact) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("learned_fact_delete_${fact.id}")
                                ) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "حذف الحقيقة: " +
                                            factDisplayText(fact.fact)
                                                .take(40),
                                        tint = AppleRed
                                    )
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                pendingDelete = PendingDelete.AllFacts
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("learned_facts_clear_all"),
                            shape = aliButtonShape()
                        ) {
                            Text(
                                "مسح كل الحقائق المتذكرة",
                                color = AppleRed,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        item {
            LearnedSectionCard(
                icon = Icons.Rounded.Repeat,
                title = "عادات مستنتجة" +
                    (habits?.let { " (" + uiNumber(it.size) + ")" } ?: "")
            ) {
                when {
                    habits == null -> LearnedEmptyText("جارٍ قراءة العادات…")
                    habits!!.isEmpty() -> LearnedEmptyText(
                        "لا عادات مستنتجة بعد. عندما تكرر فعلًا في " +
                            "وقت معين (كفتح تطبيق صباحًا) سيلاحظه " +
                            "الوكيل ويظهر هنا — يقترحه فقط ولا " +
                            "ينفّذه تلقائيًا أبدًا."
                    )
                    else -> {
                        habits!!.forEachIndexed { index, habit ->
                            if (index > 0) HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement =
                                        Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        habitTitleAr(habit),
                                        style = MaterialTheme.typography
                                            .bodyMedium,
                                        color = AppleTextPrimary
                                    )
                                    Text(
                                        habitDetailAr(habit) +
                                            dateSuffixAr(habit.lastTimestamp),
                                        style = MaterialTheme.typography
                                            .bodySmall,
                                        color = AppleTextSecondary
                                    )
                                }
                                IconButton(
                                    onClick = { deleteHabit(habit) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag(
                                            "learned_habit_delete_${habit.id}"
                                        )
                                ) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "حذف العادة: " +
                                            habitTitleAr(habit).take(40),
                                        tint = AppleRed
                                    )
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                pendingDelete = PendingDelete.AllHabits
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("learned_habits_clear_all"),
                            shape = aliButtonShape()
                        ) {
                            Text(
                                "مسح كل العادات المستنتجة",
                                color = AppleRed,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        item {
            LearnedSectionCard(
                icon = Icons.Rounded.TouchApp,
                title = "إجراءات متعلمة" +
                    (procedures?.let { " (" + uiNumber(it.size) + ")" } ?: "")
            ) {
                when {
                    procedures == null ->
                        LearnedEmptyText("جارٍ قراءة الإجراءات…")
                    procedures!!.isEmpty() -> LearnedEmptyText(
                        "لا إجراءات متعلمة بعد. علّم الوكيل إجراءً " +
                            "من «اختبر وبلّغ» وسيظهر هنا باسمه."
                    )
                    else -> procedures!!.forEachIndexed { index, procedure ->
                        if (index > 0) HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement =
                                    Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    SensitiveDataScrubber
                                        .scrub(procedure.name)
                                        .ifBlank { "إجراء بلا اسم" },
                                    style = MaterialTheme.typography
                                        .bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = AppleTextPrimary
                                )
                                val steps = procedureStepCount(
                                    procedure.stepsJson
                                )
                                Text(
                                    (if (steps != null) {
                                        "$steps خطوة"
                                    } else {
                                        "عدد خطوات غير معروف " +
                                            "(بيانات تالفة)"
                                    }) + " — " +
                                        procedureStatusAr(procedure.status) +
                                        dateSuffixAr(procedure.createdAtMs),
                                    style = MaterialTheme.typography
                                        .bodySmall,
                                    color = AppleTextSecondary
                                )
                            }
                            IconButton(
                                onClick = {
                                    pendingDelete =
                                        PendingDelete.Procedure(procedure)
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag(
                                        "learned_procedure_delete_" +
                                            procedure.id
                                    )
                            ) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "حذف الإجراء: " +
                                        SensitiveDataScrubber
                                            .scrub(procedure.name)
                                            .take(40),
                                    tint = AppleRed
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            LearnedSectionCard(
                icon = Icons.Rounded.SportsEsports,
                title = "ذاكرة ألعاب" +
                    (games?.let { " (${it.size})" } ?: "")
            ) {
                when {
                    games == null ->
                        LearnedEmptyText("جارٍ قراءة ذاكرة الألعاب…")
                    games!!.isEmpty() -> LearnedEmptyText(
                        "لا ذاكرة ألعاب بعد. بعد أول جلسة لعب " +
                            "سيتذكر الوكيل أزرار اللعبة وحركاتها هنا."
                    )
                    else -> games!!.forEachIndexed { index, game ->
                        if (index > 0) HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement =
                                    Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    gameTitleAr(game),
                                    style = MaterialTheme.typography
                                        .bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = AppleTextPrimary
                                )
                                Text(
                                    "${game.sessions} جلسة، " +
                                        "${game.totalActions} حركة، " +
                                        "نوعها ${game.genre.titleAr}" +
                                        dateSuffixAr(game.updatedAtMs),
                                    style = MaterialTheme.typography
                                        .bodySmall,
                                    color = AppleTextSecondary
                                )
                                if (game.lastGoalAr.isNotBlank()) {
                                    Text(
                                        "آخر هدف: " +
                                            SensitiveDataScrubber
                                                .scrub(game.lastGoalAr),
                                        style = MaterialTheme.typography
                                            .bodySmall,
                                        color = AppleTextSecondary
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    pendingDelete = PendingDelete.Game(game)
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag(
                                        "learned_game_delete_" +
                                            game.packageName
                                    )
                            ) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "حذف ذاكرة لعبة: " +
                                        gameTitleAr(game).take(40),
                                    tint = AppleRed
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LearnedSectionCard(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    GroupedContainer {
        SettingRow(title = title, icon = icon)
        GroupDivider()
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun LearnedEmptyText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = AppleTextSecondary
    )
}

private fun dateSuffixAr(ms: Long): String {
    if (ms <= 0L) return ""
    val formatted = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
        .format(Date(ms))
    return " — " + uiNumber(formatted)
}
