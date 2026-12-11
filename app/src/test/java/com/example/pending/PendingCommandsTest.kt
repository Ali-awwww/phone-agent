package com.example.pending

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PhoneAgentDatabase
import com.example.data.local.QueuedCommandEntity
import com.example.data.local.QueuedCommandStatus
import com.example.executor.QueuePolicy
import com.example.ui.screens.PendingCommandState
import com.example.ui.screens.expiredPendingIds
import com.example.ui.screens.pendingAgeAr
import com.example.ui.screens.pendingCommandDisplayText
import com.example.ui.screens.pendingCommandState
import com.example.ui.screens.pendingStateExplanationAr
import com.example.ui.screens.pendingStateTitleAr
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 1.0.65 — شاشة «الأوامر المعلقة»: تصنيف الحالة من العمر عند
 * حدّي الساعتين واليوم، تنقية العرض، والإلغاء يحذف المقصود
 * فقط من الطابور الحقيقي.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PendingCommandsTest {

    private lateinit var context: Context
    private lateinit var db: PhoneAgentDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, PhoneAgentDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun stateClassificationAtTwoHourAndDayBoundaries() {
        val now = 1_800_000_000_000L
        val pending = QueuedCommandStatus.PENDING.name
        // حديث: بانتظار الشبكة، وعند حد الساعتين تمامًا ما زال
        // كذلك (القاعدة القائمة: «أكثر من» ساعتين).
        assertEquals(
            PendingCommandState.WAITING,
            pendingCommandState(pending, now - 60_000L, now)
        )
        assertEquals(
            PendingCommandState.WAITING,
            pendingCommandState(pending, now - QueuePolicy.RECONFIRM_AFTER_MS, now)
        )
        // بعد الساعتين بميلي ثانية: يحتاج تأكيدًا، وعند حد
        // اليوم تمامًا ما زال يحتاج تأكيدًا لا منتهيًا.
        assertEquals(
            PendingCommandState.NEEDS_CONFIRM,
            pendingCommandState(
                pending, now - QueuePolicy.RECONFIRM_AFTER_MS - 1, now
            )
        )
        assertEquals(
            PendingCommandState.NEEDS_CONFIRM,
            pendingCommandState(pending, now - QueuePolicy.EXPIRE_AFTER_MS, now)
        )
        // بعد اليوم: منتهٍ.
        assertEquals(
            PendingCommandState.EXPIRED,
            pendingCommandState(
                pending, now - QueuePolicy.EXPIRE_AFTER_MS - 1, now
            )
        )
        // الجاري تنفيذه يبقى جاريًا مهما كان عمره.
        assertEquals(
            PendingCommandState.RUNNING,
            pendingCommandState(
                QueuedCommandStatus.RUNNING.name,
                now - QueuePolicy.EXPIRE_AFTER_MS - 1, now
            )
        )
        // ساعة جهاز راجعة (إضافة في المستقبل): لا يُصنّف منتهيًا.
        assertEquals(
            PendingCommandState.WAITING,
            pendingCommandState(pending, now + 3_600_000L, now)
        )
    }

    @Test
    fun stateTitlesAndExplanationsAreHonest() {
        assertTrue(
            pendingStateTitleAr(PendingCommandState.WAITING)
                .contains("بانتظار الشبكة")
        )
        assertTrue(
            pendingStateExplanationAr(PendingCommandState.WAITING)
                .contains("عند عودة الشبكة")
        )
        assertTrue(
            pendingStateExplanationAr(PendingCommandState.NEEDS_CONFIRM)
                .contains("لن يُنفّذ تلقائيًا")
        )
        assertTrue(
            pendingStateExplanationAr(PendingCommandState.EXPIRED)
                .contains("لن يُنفّذ")
        )
        // الجاري: الإلغاء من الشاشة لا يوقفه — مصرّح به.
        assertTrue(
            pendingStateExplanationAr(PendingCommandState.RUNNING)
                .contains("لا يوقفه")
        )
    }

    @Test
    fun ageWordingIsPlainAndHonest() {
        val now = 1_800_000_000_000L
        assertEquals("أُضيف الآن", pendingAgeAr(now - 30_000L, now))
        assertEquals("منذ دقيقة واحدة", pendingAgeAr(now - 60_000L, now))
        assertEquals("منذ 5 دقائق", pendingAgeAr(now - 5 * 60_000L, now))
        assertEquals("منذ ساعة واحدة", pendingAgeAr(now - 3_600_000L, now))
        assertEquals("منذ ساعتين", pendingAgeAr(now - 2 * 3_600_000L, now))
        assertEquals("منذ يوم واحد", pendingAgeAr(now - 24 * 3_600_000L, now))
        assertEquals("منذ 3 أيام", pendingAgeAr(now - 3 * 24 * 3_600_000L, now))
        assertTrue(pendingAgeAr(now + 60_000L, now).contains("المستقبل"))
    }

    @Test
    fun displayTextIsScrubbed() {
        val shown = pendingCommandDisplayText(
            "ابعث لمعاذ على ali@example.com كلمة المرور: secret123"
        )
        assertFalse(shown.contains("ali@example.com"))
        assertFalse(shown.contains("secret123"))
        assertTrue(pendingCommandDisplayText("   ").contains("محجوب"))
        assertEquals(
            "افتح واتساب",
            pendingCommandDisplayText("افتح واتساب")
        )
    }

    @Test
    fun cancelDeletesOnlyTheIntendedCommand() = runBlocking {
        val dao = db.queuedCommandDao()
        val now = System.currentTimeMillis()
        val first = dao.enqueue(
            QueuedCommandEntity(
                commandText = "افتح واتساب", createdAt = now - 60_000L
            )
        )
        val middle = dao.enqueue(
            QueuedCommandEntity(
                commandText = "شغّل المنبه", createdAt = now - 30_000L
            )
        )
        val last = dao.enqueue(
            QueuedCommandEntity(
                commandText = "افتح الكاميرا", createdAt = now
            )
        )
        // منتهٍ/فاشل سابق لا يظهر في قائمة الشاشة أصلًا.
        dao.enqueue(
            QueuedCommandEntity(
                commandText = "أمر قديم منفّذ",
                status = QueuedCommandStatus.COMPLETED.name,
                createdAt = now - 2 * 24 * 3_600_000L
            )
        )
        assertEquals(
            listOf(first, middle, last),
            dao.observeActiveCommands().first().map { it.id }
        )

        dao.deleteById(middle)
        assertEquals(
            listOf(first, last),
            dao.observeActiveCommands().first().map { it.id }
        )
    }

    @Test
    fun clearExpiredTargetsOnlyExpired() = runBlocking {
        val dao = db.queuedCommandDao()
        val now = System.currentTimeMillis()
        val fresh = dao.enqueue(
            QueuedCommandEntity(
                commandText = "حديث", createdAt = now - 60_000L
            )
        )
        val stale = dao.enqueue(
            QueuedCommandEntity(
                commandText = "قديم يحتاج تأكيدًا",
                createdAt = now - 3 * 3_600_000L
            )
        )
        val expired = dao.enqueue(
            QueuedCommandEntity(
                commandText = "منتهٍ",
                createdAt = now - 25 * 3_600_000L
            )
        )
        val runningOld = dao.enqueue(
            QueuedCommandEntity(
                commandText = "جارٍ رغم قدمه",
                status = QueuedCommandStatus.RUNNING.name,
                createdAt = now - 25 * 3_600_000L
            )
        )
        val active = dao.observeActiveCommands().first()
        // المنتهي فقط — لا القديم المحتاج تأكيدًا ولا الجاري.
        assertEquals(listOf(expired), expiredPendingIds(active, now))

        expiredPendingIds(active, now).forEach { dao.deleteById(it) }
        assertEquals(
            listOf(stale, fresh, runningOld).sorted(),
            dao.observeActiveCommands().first().map { it.id }.sorted()
        )
    }
}
