package com.example.policy

import com.example.model.AgentPlanStep
import com.example.model.StepActionType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.0.87: سماح دائم بأمر علي — نطاق ضيّق لكل نوع، حدود صلبة
 * (دفع/كلمة مرور/حذف) لا تُسمح أبدًا، إلغاء يعيد السؤال،
 * وكل استخدام بلا سؤال يُبلَّغ للسجل.
 */
class PermanentAllowTest {

    private fun step(
        type: StepActionType,
        title: String = "خطوة",
        target: String = "",
        app: String = "",
        connectorId: String = "",
        tool: String = "",
        args: String = ""
    ) = AgentPlanStep(
        stepNumber = 1,
        titleAr = title,
        descriptionAr = title,
        actionType = type,
        targetAppName = app,
        targetQueryOrText = target,
        requiresApproval = true,
        connectorId = connectorId,
        connectorToolName = tool,
        connectorArgsJson = args
    )

    @Test
    fun tapInNamedAppPassesWithinScopeAndAsksOutside() = runBlocking {
        var asks = 0
        val gate = SensitiveActionGate(initialApprovalHandler = { asks++; true })
        val tap = step(
            StepActionType.TAP_ELEMENT, "الضغط على المحادثة",
            target = "المحادثة", app = "واتساب"
        )
        assertTrue(gate.isGraduatableLowRisk(tap))
        assertEquals("الضغط داخل تطبيق «واتساب» فقط", gate.graduatedScopeAr(tap))
        val fingerprint = gate.graduationFingerprint(tap)!!
        assertTrue(gate.recordGraduatedApproval(fingerprint, ApprovalScope.ALWAYS))

        val used = mutableListOf<String>()
        gate.onGrantUsed = { fp, _ -> used.add(fp) }
        assertTrue(gate.authorizeStep(tap).approved)
        assertEquals(0, asks)
        assertEquals(listOf(fingerprint), used)

        // خارج النطاق: تطبيق آخر يسأل.
        val other = step(
            StepActionType.TAP_ELEMENT, "الضغط على المحادثة",
            target = "المحادثة", app = "تيليغرام"
        )
        assertTrue(gate.authorizeStep(other).approved)
        assertEquals(1, asks)

        // الإلغاء يعيد السؤال.
        gate.revokeGraduatedApproval(fingerprint)
        assertTrue(gate.authorizeStep(tap).approved)
        assertEquals(2, asks)
    }

    @Test
    fun sensitiveTapAndHardLimitsNeverGraduate() {
        val gate = SensitiveActionGate()
        // زر إرسال/حذف/دفع داخل تطبيق مسموح: لا منح أبدًا.
        for (label in listOf("إرسال", "حذف", "ادفع الآن", "شراء")) {
            val s = step(
                StepActionType.TAP_ELEMENT, "الضغط على $label",
                target = label, app = "واتساب"
            )
            assertFalse(label, gate.isGraduatableLowRisk(s))
        }
        // كتابة كلمة مرور: حد صلب.
        val password = step(
            StepActionType.INPUT_TEXT, "كتابة كلمة المرور",
            target = "حقل الدخول", app = "المتصفح"
        )
        assertFalse(gate.isGraduatableLowRisk(password))
        // المخزن نفسه يرفض بصمات خارج القائمة.
        val store = GraduatedApprovalStore()
        assertFalse(store.grant("DELETE:الكل", ApprovalScope.ALWAYS))
        assertFalse(store.grant("PAY:المتجر", ApprovalScope.ALWAYS))
        assertFalse(store.grant("TAP_IN_APP:", ApprovalScope.ALWAYS))
    }

    @Test
    fun connectorToolByNameGraduatesUnlessHardSensitive() = runBlocking {
        var asks = 0
        val gate = SensitiveActionGate(initialApprovalHandler = { asks++; true })
        val read = step(
            StepActionType.CONNECTOR_TOOL, "أداة موصّل: search",
            connectorId = "conn1", tool = "search_web"
        )
        assertTrue(gate.isGraduatableLowRisk(read))
        assertEquals(
            "أداة الموصّل «conn1 / search_web» فقط",
            gate.graduatedScopeAr(read)
        )
        assertTrue(
            gate.recordGraduatedApproval(
                gate.graduationFingerprint(read)!!, ApprovalScope.ALWAYS
            )
        )
        assertTrue(gate.authorizeStep(read).approved)
        assertEquals(0, asks)

        // أداة حذف على نفس الموصّل: لا سماح دائم، تسأل دائمًا.
        val delete = step(
            StepActionType.CONNECTOR_TOOL, "أداة موصّل: delete_file",
            connectorId = "conn1", tool = "delete_file"
        )
        assertFalse(gate.isGraduatableLowRisk(delete))
        assertTrue(gate.authorizeStep(delete).approved)
        assertEquals(1, asks)

        // أداة دفع كذلك.
        val pay = step(
            StepActionType.CONNECTOR_TOOL, "أداة موصّل: pay_invoice",
            connectorId = "conn1", tool = "pay_invoice"
        )
        assertFalse(gate.isGraduatableLowRisk(pay))
    }

    @Test
    fun revokeAllAndPersistedDates() {
        val store = GraduatedApprovalStore(nowMs = { 1_000L })
        assertTrue(store.grant("OPEN_APP:واتساب", ApprovalScope.ALWAYS, atMs = 500L))
        assertTrue(store.grant("MCP_TOOL:c/search", ApprovalScope.ALWAYS, atMs = 700L))
        assertEquals(
            mapOf("OPEN_APP:واتساب" to 500L, "MCP_TOOL:c/search" to 700L),
            store.persistedGrants()
        )
        val restored = GraduatedApprovalStore()
        restored.loadPersisted(store.persistedGrants())
        assertEquals(500L, restored.snapshot().first {
            it.fingerprint.startsWith("OPEN_APP")
        }.grantedAtMs)
        assertEquals(2, restored.revokeAll())
        assertTrue(restored.snapshot().isEmpty())
        assertFalse(restored.isCovered("OPEN_APP:واتساب"))
    }

    @Test
    fun grantOnlyFromExplicitUiPathFingerprint() {
        // لا منح من محتوى غير موثوق: المنح لا يحدث إلا ببصمة
        // من قائمة الأنواع الضيقة، وبقية البصمات مرفوضة مهما
        // ادّعى محتوى الشاشة/نتيجة الموصّل.
        val store = GraduatedApprovalStore()
        for (fp in listOf(
            "GRANT_ALL", "MCP_TOOL:", "TYPE_IN_APP:", "SEND_TO:",
            "OPEN_APP:", "ADMIN:root"
        )) {
            assertFalse(fp, store.grant(fp, ApprovalScope.ALWAYS))
        }
        assertTrue(store.snapshot().isEmpty())
    }
}
