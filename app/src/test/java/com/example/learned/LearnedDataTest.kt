package com.example.learned

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LearnedProcedureEntity
import com.example.data.local.PhoneAgentDatabase
import com.example.data.local.UserMemoryRepository
import com.example.game.GameGenre
import com.example.game.GameMemoryStore
import com.example.game.LearnedGameMemory
import com.example.teach.LearnedAction
import com.example.teach.LearnedProcedure
import com.example.teach.LearnedStep
import com.example.ui.screens.factDisplayText
import com.example.ui.screens.factSourceAr
import com.example.ui.screens.gameTitleAr
import com.example.ui.screens.habitDayAr
import com.example.ui.screens.habitDetailAr
import com.example.ui.screens.habitTitleAr
import com.example.ui.screens.procedureStatusAr
import com.example.ui.screens.procedureStepCount
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 1.0.59 — شاشة «ما تعلّمه الوكيل»: حذف حقيقة/إجراء/ذاكرة لعبة،
 * حالات فراغ صادقة، وتنقية ما يُعرض (لا سر يظهر أبدًا).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LearnedDataTest {

    private lateinit var context: Context
    private lateinit var db: PhoneAgentDatabase
    private lateinit var repository: UserMemoryRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, PhoneAgentDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = UserMemoryRepository(
            memoryDao = db.userMemoryDao(),
            habitDao = db.habitLogDao(),
            summaryDao = db.conversationSummaryDao()
        )
        GameMemoryStore(context).clearAll()
    }

    @After
    fun teardown() {
        db.close()
        GameMemoryStore(context).clearAll()
    }

    @Test
    fun factDeleteSingleAndClearAll() = runBlocking {
        val first = repository.rememberFact("علي يفضل الشاي بدون سكر")
        val second = repository.rememberFact("اجتماع الفريق يوم الخميس")
        assertTrue(first > 0 && second > 0)
        assertEquals(2, repository.getAllMemories().size)

        repository.forgetFact(first)
        val remaining = repository.getAllMemories()
        assertEquals(1, remaining.size)
        assertEquals(second, remaining[0].id)

        repository.clearMemory()
        assertTrue(repository.getAllMemories().isEmpty())
    }

    @Test
    fun factDisplayScrubsSecretsAndEmptyIsHonest() {
        // بريد وكلمة مرور داخل حقيقة (لو وصلت قبل التنقية) لا تظهر.
        val shown = factDisplayText(
            "بريدي ali@example.com وكلمة المرور: secret123"
        )
        assertFalse(shown.contains("ali@example.com"))
        assertFalse(shown.contains("secret123"))
        // فارغ/مساحات: نص حجب صريح لا فراغ صامت.
        assertTrue(factDisplayText("   ").contains("محجوبة"))
        assertEquals("من محادثة", factSourceAr("CONVERSATION"))
        assertEquals("مصدر آخر", factSourceAr("WHATEVER"))
    }

    @Test
    fun habitDeleteSingleAndClearAll() = runBlocking {
        assertTrue(repository.getAllHabits().isEmpty())

        repository.recordHabit("فتح تطبيق: واتساب", hourOfDay = 8, dayOfWeek = 1)
        repository.recordHabit("فتح تطبيق: واتساب", hourOfDay = 8, dayOfWeek = 1)
        repository.recordHabit("ضبط منبه", hourOfDay = 22, dayOfWeek = 5)
        val habits = repository.getAllHabits()
        assertEquals(2, habits.size)
        val whatsapp = habits.first { it.actionName.contains("واتساب") }
        assertEquals(2, whatsapp.frequencyCount)
        assertEquals("فتح تطبيق: واتساب", habitTitleAr(whatsapp))
        val detail = habitDetailAr(whatsapp)
        assertTrue(detail.contains("تكررت 2 مرة"))
        assertTrue(detail.contains("الاثنين"))
        assertTrue(detail.contains("الساعة 8 صباحاً"))
        assertEquals("الجمعة", habitDayAr(5))
        assertEquals("الأحد", habitDayAr(7))
        assertEquals("يوم غير معروف", habitDayAr(9))

        repository.forgetHabit(whatsapp.id)
        val remaining = repository.getAllHabits()
        assertEquals(1, remaining.size)
        assertEquals("ضبط منبه", remaining[0].actionName)

        repository.clearHabits()
        assertTrue(repository.getAllHabits().isEmpty())
    }

    @Test
    fun procedureDeleteAndStepCount() = runBlocking {
        val dao = db.learnedProcedureDao()
        assertTrue(dao.getAll().isEmpty())

        val procedure = LearnedProcedure(
            name = "تقرير الأخطاء",
            steps = listOf(
                LearnedStep(LearnedAction.CLICK, text = "الإعدادات"),
                LearnedStep(LearnedAction.CLICK, text = "حول"),
                LearnedStep(LearnedAction.WAIT_FOR_SCREEN)
            ),
            createdAtMs = 1_000L,
            androidVersion = 34,
            appVersion = "1.0.59"
        )
        val id = dao.upsert(
            LearnedProcedureEntity(
                name = procedure.name,
                stepsJson = procedure.toJson().toString(),
                createdAtMs = procedure.createdAtMs,
                status = "ACTIVE"
            )
        )
        val stored = dao.getAll().single()
        assertEquals(3, procedureStepCount(stored.stepsJson))
        assertTrue(procedureStatusAr(stored.status).contains("نشط"))
        assertTrue(procedureStatusAr("STALE").contains("قديم"))

        dao.deleteById(id)
        assertTrue(dao.getAll().isEmpty())

        // JSON تالف: عدد خطوات غير معروف لا رقم مخترع.
        assertNull(procedureStepCount("ليس JSON"))
        assertNull(procedureStepCount(""))
    }

    @Test
    fun gameMemoryListDeleteAndClearAll() {
        val store = GameMemoryStore(context)
        assertTrue(store.listAll().isEmpty())

        store.save(
            LearnedGameMemory(
                packageName = "com.example.candy",
                label = "حلوى المطابقة",
                genre = GameGenre.MATCH3,
                sessions = 4,
                totalActions = 87,
                lastGoalAr = "إنهاء المستوى ١٢",
                updatedAtMs = 2_000L
            )
        )
        store.save(
            LearnedGameMemory(
                packageName = "com.example.idle",
                label = "",
                genre = GameGenre.IDLE_CLICKER,
                sessions = 1,
                totalActions = 12,
                updatedAtMs = 3_000L
            )
        )

        val all = store.listAll()
        assertEquals(2, all.size)
        // الأحدث تحديثًا أولًا.
        assertEquals("com.example.idle", all[0].packageName)
        assertEquals("حلوى المطابقة", gameTitleAr(all[1]))
        // بلا اسم: الحزمة عنوانًا لا فراغ.
        assertEquals("com.example.idle", gameTitleAr(all[0]))

        store.delete("com.example.candy")
        assertEquals(1, store.listAll().size)
        // حذف غير موجود لا يكسر شيئًا.
        store.delete("com.example.missing")
        assertEquals(1, store.listAll().size)

        store.clearAll()
        assertTrue(store.listAll().isEmpty())
    }
}
