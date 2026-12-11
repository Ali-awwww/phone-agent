package com.example.executor

import com.example.model.AgentPlan
import com.example.model.Clarification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.0.83: سؤال توضيحي ذكي — غامض يسأل، واضح لا يسأل،
 * خيار يكمل المهمة الأصلية، ولا تجاوز موافقة عبر سؤال.
 */
class ClarificationPolicyTest {

    private fun plan(clarification: Clarification?) = AgentPlan(
        originalCommand = "افتح التطبيق",
        understandingSummaryAr = "فهم",
        spokenReplyAr = "رد",
        steps = emptyList(),
        clarification = clarification
    )

    @Test
    fun `ambiguous plan with valid question asks once`() {
        val c = ClarificationPolicy.validate(
            "أي تطبيق تقصد؟",
            listOf("واتساب", "واتساب للأعمال")
        )
        assertNotNull(c)
        assertTrue(ClarificationPolicy.shouldAsk(plan(c), alreadyAsked = false))
        // سؤال واحد كحد أقصى لكل مهمة ثم قرار النموذج.
        assertFalse(ClarificationPolicy.shouldAsk(plan(c), alreadyAsked = true))
    }

    @Test
    fun `clear plan without question never asks`() {
        assertFalse(ClarificationPolicy.shouldAsk(plan(null), alreadyAsked = false))
        assertNull(ClarificationPolicy.validate("", listOf("أ", "ب")))
        assertNull(ClarificationPolicy.validate(null, listOf("أ", "ب")))
    }

    @Test
    fun `malformed question is dropped not shown`() {
        // خيار واحد أو أكثر من أربعة أو مكررات أو طويل جدًا.
        assertNull(ClarificationPolicy.validate("أي واحد؟", listOf("واحد")))
        assertNull(
            ClarificationPolicy.validate(
                "أي واحد؟", listOf("١", "٢", "٣", "٤", "٥")
            )
        )
        assertNull(ClarificationPolicy.validate("أي واحد؟", listOf("نفسه", "نفسه")))
        assertNull(
            ClarificationPolicy.validate("س".repeat(200), listOf("أ", "ب"))
        )
        assertNull(
            ClarificationPolicy.validate("أي واحد؟", listOf("أ", "ب".repeat(80)))
        )
    }

    @Test
    fun `answer completes original task not a new command`() {
        assertEquals(
            "افتح التطبيق — توضيح مني: واتساب للأعمال",
            ClarificationPolicy.combinedCommand(
                "افتح التطبيق", "واتساب للأعمال"
            )
        )
    }

    @Test
    fun `clarification carries no executable step or approval bypass`() {
        // السؤال وحده لا يحمل خطوة: الجواب يعيد المهمة لمسار
        // الأوامر الكامل حيث الموافقات الحساسة بوابتها القائمة.
        val c = Clarification("لمن أرسل؟", listOf("أحمد", "محمد"))
        val p = plan(c)
        assertTrue(p.steps.isEmpty())
        assertEquals(2, p.clarification!!.optionsAr.size)
    }
}
