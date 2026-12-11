package com.example.executor

import com.example.policy.ApprovalScope
import com.example.policy.GraduatedApprovalStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Slice 3 pure-logic tests (run in CI; offline deps absent locally). */
class TaskSurvivalTest {

    @Test fun queueFreshExecutes() {
        assertEquals(
            QueuePolicy.Decision.EXECUTE,
            QueuePolicy.decide(createdAtMs = 0, nowMs = 60_000)
        )
    }

    @Test fun queueStaleNeedsReconfirm() {
        assertEquals(
            QueuePolicy.Decision.NEEDS_RECONFIRM,
            QueuePolicy.decide(createdAtMs = 0, nowMs = QueuePolicy.RECONFIRM_AFTER_MS + 1)
        )
    }

    @Test fun queueOldExpires() {
        assertEquals(
            QueuePolicy.Decision.EXPIRED,
            QueuePolicy.decide(createdAtMs = 0, nowMs = QueuePolicy.EXPIRE_AFTER_MS + 1)
        )
    }

    @Test fun narrationThrottled() {
        assertFalse(NarrationPolicy.shouldNarrate(false, 0, 100_000))
        assertFalse(NarrationPolicy.shouldNarrate(true, 100_000, 101_000))
        assertTrue(NarrationPolicy.shouldNarrate(true, 0, 100_000))
    }

    @Test fun graduatedPrefixesBounded() {
        val store = GraduatedApprovalStore()
        assertTrue(store.grant("SEND_TO:أحمد", ApprovalScope.ALWAYS))
        assertTrue(store.grant("TOGGLE_SETTING:wifi", ApprovalScope.SESSION))
        assertTrue(store.grant("OPEN_APP:واتساب", ApprovalScope.ALWAYS))
        assertFalse(store.grant("DELETE:الكل", ApprovalScope.ALWAYS))
        assertFalse(store.grant("SEND_TO:", ApprovalScope.ALWAYS))
        assertTrue(store.isCovered("SEND_TO:أحمد"))
        assertFalse(store.isCovered("SEND_TO:سارة"))
    }

    @Test fun interruptedDescribesStep() {
        val task = InterruptedTask("افتح واتساب", 3, 5, 0, 0)
        assertTrue(task.describeAr().contains("3"))
        assertTrue(task.describeAr().contains("5"))
    }
}
