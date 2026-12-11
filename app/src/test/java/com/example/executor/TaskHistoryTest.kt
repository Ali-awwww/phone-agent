package com.example.executor

import com.example.data.local.ActionLogEntity
import com.example.data.local.ActionStatus
import com.example.data.local.TaskRunEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * سجل المهام المجمّع (1.0.57): تجميع الخطوات المربوطة فقط،
 * نتيجة إجمالية من حالات الخطوات، وتقرير مشاركة منقّى.
 */
class TaskHistoryTest {

    private fun log(
        id: Long,
        ts: Long,
        status: ActionStatus,
        taskId: String?,
        title: String = "خطوة $id",
        details: String = "تفاصيل $id"
    ) = ActionLogEntity(
        id = id,
        timestamp = ts,
        title = title,
        details = details,
        status = status.name,
        taskId = taskId
    )

    @Test
    fun `grouping links steps to their run and ignores unlinked logs`() {
        val logs = listOf(
            log(3, 3000, ActionStatus.SUCCESS, "t1"),
            log(1, 1000, ActionStatus.SUCCESS, "t1"),
            log(2, 2000, ActionStatus.SUCCESS, "t1"),
            log(4, 4000, ActionStatus.SUCCESS, null),
            log(5, 5000, ActionStatus.SUCCESS, "  "),
            log(6, 6000, ActionStatus.FAILED, "t2")
        )
        val runs = listOf(
            TaskRunEntity("t1", "افتح واتساب وأرسل لمعاذ", 900),
            TaskRunEntity("t2", "اضبط منبهًا", 5900),
            // رأس بلا خطوات محمّلة لا يظهر كمهمة فارغة.
            TaskRunEntity("t3", "مهمة بلا خطوات", 7000)
        )
        val tasks = TaskHistory.group(logs, runs)
        assertEquals(2, tasks.size)
        // الأحدث بدءًا أولًا.
        assertEquals("t2", tasks[0].taskId)
        assertEquals("t1", tasks[1].taskId)
        assertEquals("افتح واتساب وأرسل لمعاذ", tasks[1].commandAr)
        assertEquals(900L, tasks[1].startedAtMs)
        // الخطوات بترتيب التنفيذ لا ترتيب الإدخال.
        assertEquals(listOf(1L, 2L, 3L), tasks[1].steps.map { it.id })
        assertEquals(2000L, tasks[1].durationMs)
    }

    @Test
    fun `task without run header has unrecorded command not invented`() {
        val tasks = TaskHistory.group(
            listOf(log(1, 1000, ActionStatus.SUCCESS, "old")),
            emptyList()
        )
        assertEquals(1, tasks.size)
        assertNull(tasks[0].commandAr)
        assertEquals(1000L, tasks[0].startedAtMs)
        assertNull(tasks[0].durationMs)
    }

    @Test
    fun `overall outcome from step statuses`() {
        fun outcome(vararg statuses: ActionStatus): TaskOutcome =
            TaskHistory.outcomeOf(
                statuses.mapIndexed { i, s -> log(i.toLong(), i * 1000L, s, "t") }
            )
        assertEquals(
            TaskOutcome.SUCCESS,
            outcome(ActionStatus.SUCCESS, ActionStatus.SUCCESS)
        )
        assertEquals(
            TaskOutcome.PARTIAL,
            outcome(ActionStatus.SUCCESS, ActionStatus.FAILED)
        )
        assertEquals(
            TaskOutcome.FAILED,
            outcome(ActionStatus.FAILED, ActionStatus.FAILED)
        )
        assertEquals(
            TaskOutcome.CANCELLED,
            outcome(ActionStatus.CANCELLED)
        )
        assertEquals(
            TaskOutcome.PARTIAL,
            outcome(ActionStatus.SUCCESS, ActionStatus.CANCELLED)
        )
        assertEquals(
            TaskOutcome.UNVERIFIED,
            outcome(ActionStatus.UNVERIFIED)
        )
        assertEquals(
            TaskOutcome.PARTIAL,
            outcome(ActionStatus.SUCCESS, ActionStatus.UNVERIFIED)
        )
        // انتظار الموافقة يعلو الكل: المهمة لم تُحسم بعد.
        assertEquals(
            TaskOutcome.PENDING_APPROVAL,
            outcome(ActionStatus.SUCCESS, ActionStatus.PENDING_APPROVAL)
        )
        assertEquals(
            TaskOutcome.UNDONE,
            outcome(ActionStatus.UNDONE, ActionStatus.UNDONE)
        )
        assertEquals(TaskOutcome.UNVERIFIED, outcome())
    }

    @Test
    fun `report contains command steps outcome and scrubs secrets`() {
        val entry = TaskHistory.group(
            listOf(
                log(
                    1, 1000, ActionStatus.SUCCESS, "t1",
                    title = "إدخال كلمة المرور: secret123",
                    details = "راسلني على ali@example.com"
                ),
                log(2, 61_000, ActionStatus.FAILED, "t1", title = "إرسال")
            ),
            listOf(TaskRunEntity("t1", "سجّل دخولي بكلمة المرور: hunter2pass", 500))
        ).single()
        val report = TaskHistory.reportAr(entry) { "وقت-$it" }
        assertTrue(report.contains("تقرير مهمة"))
        assertTrue(report.contains("اكتملت جزئيًا"))
        assertTrue(report.contains("2 خطوة"))
        assertTrue(report.contains("1 دقيقة و0 ثانية"))
        assertTrue(report.contains("[نجح]"))
        assertTrue(report.contains("[فشل]"))
        // لا أسرار في نص يخرج من التطبيق.
        assertFalse(report.contains("secret123"))
        assertFalse(report.contains("hunter2pass"))
        assertFalse(report.contains("ali@example.com"))
    }

    private fun entry(
        taskId: String,
        command: String?,
        startedAtMs: Long,
        vararg statuses: ActionStatus
    ): TaskHistoryEntry {
        val logs = statuses.mapIndexed { i, s ->
            log(
                id = startedAtMs + i,
                ts = startedAtMs + i * 1000L,
                status = s,
                taskId = taskId,
                title = "خطوة $taskId-$i",
                details = "تفاصيل $taskId"
            )
        }
        val runs = if (command == null) {
            emptyList()
        } else {
            listOf(TaskRunEntity(taskId, command, startedAtMs))
        }
        return TaskHistory.group(logs, runs).single()
    }

    @Test
    fun `search matches command and steps with tolerant arabic`() {
        val whatsapp = entry(
            "w", "افتح واتساب وأرسل لمعاذ", 1000, ActionStatus.SUCCESS
        )
        val alarm = entry(
            "a", "اضبط منبهًا", 2000, ActionStatus.SUCCESS
        )
        val tasks = listOf(whatsapp, alarm)
        // ة/ه وتشكيل: «المنبه» يجد «منبهًا» عبر عنوان الخطوة؟ لا —
        // الأمر «اضبط منبهًا» بعد التوحيد يحمل «منبها»؛ البحث
        // بـ«منبه» جزء منه.
        assertEquals(
            listOf("a"),
            TaskHistory.filter(tasks, "منبه", TaskOutcomeFilter.ALL)
                .map { it.taskId }
        )
        assertEquals(
            listOf("w"),
            TaskHistory.filter(tasks, "واتساب معاذ", TaskOutcomeFilter.ALL)
                .map { it.taskId }
        )
        // كلمة في تفاصيل خطوة.
        assertEquals(
            listOf("w"),
            TaskHistory.filter(tasks, "تفاصيل w", TaskOutcomeFilter.ALL)
                .map { it.taskId }
        )
        assertTrue(
            TaskHistory.filter(tasks, "يوتيوب", TaskOutcomeFilter.ALL)
                .isEmpty()
        )
        assertEquals(
            2,
            TaskHistory.filter(tasks, "  ", TaskOutcomeFilter.ALL).size
        )
    }

    @Test
    fun `outcome filter success failed includes partial cancelled`() {
        val tasks = listOf(
            entry("ok", "أ", 1000, ActionStatus.SUCCESS),
            entry(
                "part", "ب", 2000,
                ActionStatus.SUCCESS, ActionStatus.FAILED
            ),
            entry("bad", "ج", 3000, ActionStatus.FAILED),
            entry("stop", "د", 4000, ActionStatus.CANCELLED),
            entry("wait", "هـ", 5000, ActionStatus.PENDING_APPROVAL)
        )
        fun ids(filter: TaskOutcomeFilter) =
            TaskHistory.filter(tasks, "", filter).map { it.taskId }.toSet()
        assertEquals(setOf("ok"), ids(TaskOutcomeFilter.SUCCESS))
        assertEquals(setOf("part", "bad"), ids(TaskOutcomeFilter.FAILED))
        assertEquals(setOf("stop"), ids(TaskOutcomeFilter.CANCELLED))
        assertEquals(5, ids(TaskOutcomeFilter.ALL).size)
        // بحث + فلتر معًا.
        assertEquals(
            setOf("bad"),
            TaskHistory.filter(tasks, "ج", TaskOutcomeFilter.FAILED)
                .map { it.taskId }.toSet()
        )
    }

    @Test
    fun `success stats counts headed tasks in window only`() {
        val day = 86_400_000L
        val now = 100 * day
        val tasks = listOf(
            entry("s1", "أ", now - day, ActionStatus.SUCCESS),
            entry("s2", "ب", now - 2 * day, ActionStatus.SUCCESS),
            entry(
                "p1", "ج", now - 3 * day,
                ActionStatus.SUCCESS, ActionStatus.FAILED
            ),
            entry("f1", "د", now - 4 * day, ActionStatus.FAILED),
            entry("c1", "هـ", now - 5 * day, ActionStatus.CANCELLED),
            // بلا رأس: لا تُحسب ولو داخل النافذة.
            entry("old", null, now - day, ActionStatus.SUCCESS),
            // خارج نافذة ٣٠ يومًا: لا تُحسب.
            entry("ancient", "و", now - 31 * day, ActionStatus.SUCCESS)
        )
        val stats = TaskHistory.successStats(tasks, now)
        assertEquals(5, stats.totalTasks)
        assertEquals(2, stats.succeeded)
        assertEquals(1, stats.partial)
        assertEquals(1, stats.failed)
        assertEquals(1, stats.cancelled)
        assertEquals(0, stats.other)
        assertEquals(40, stats.successRatePercent)
    }

    @Test
    fun `success rate hidden when data too little`() {
        val day = 86_400_000L
        val now = 100 * day
        val two = listOf(
            entry("s1", "أ", now - day, ActionStatus.SUCCESS),
            entry("s2", "ب", now - day, ActionStatus.SUCCESS)
        )
        val stats = TaskHistory.successStats(two, now)
        assertEquals(2, stats.totalTasks)
        assertNull(stats.successRatePercent)
        // بلا أي مهمة محسوبة.
        val empty = TaskHistory.successStats(emptyList(), now)
        assertEquals(0, empty.totalTasks)
        assertNull(empty.successRatePercent)
        // غير المحسومة تُعدّ other ولا تُحسب نجاحًا.
        val pending = TaskHistory.successStats(
            listOf(
                entry("w1", "أ", now - day, ActionStatus.PENDING_APPROVAL),
                entry("w2", "ب", now - day, ActionStatus.UNVERIFIED),
                entry("s1", "ج", now - day, ActionStatus.SUCCESS)
            ),
            now
        )
        assertEquals(2, pending.other)
        assertEquals(33, pending.successRatePercent)
    }

    @Test
    fun `report for unrecorded command says so honestly`() {
        val entry = TaskHistory.group(
            listOf(log(1, 1000, ActionStatus.SUCCESS, "old")),
            emptyList()
        ).single()
        val report = TaskHistory.reportAr(entry) { "وقت" }
        assertTrue(report.contains("غير مسجل (مهمة قبل 1.0.57)"))
        assertFalse(report.contains("المدة"))
    }
}
