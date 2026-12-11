package com.example.intents

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * تحليل الطلبات الواردة: مشاركة النص مسودة فقط (لا تنفيذ
 * تلقائي)، والرابط العميق/الإجراء الصريح أمر كما كان.
 */
class AgentIntentsTest {

    @Test
    fun sharedTextBecomesDraftNotCommand() {
        val request = AgentIntents.parse(
            action = "android.intent.action.SEND",
            dataUri = null,
            sharedText = "  افتح واتساب وأرسل مرحبا  "
        )
        assertTrue(request is InboundAgentRequest.SharedDraft)
        assertEquals(
            "افتح واتساب وأرسل مرحبا",
            (request as InboundAgentRequest.SharedDraft).text
        )
    }

    @Test
    fun blankSharedTextIsNone() {
        assertEquals(
            InboundAgentRequest.None,
            AgentIntents.parse("android.intent.action.SEND", null, "   ")
        )
        assertEquals(
            InboundAgentRequest.None,
            AgentIntents.parse("android.intent.action.SEND", null, null)
        )
    }

    @Test
    fun deepLinkCommandStillParses() {
        val request = AgentIntents.parse(
            action = "android.intent.action.VIEW",
            dataUri = "phoneagent://command?text=%D8%A7%D9%81%D8%AA%D8%AD%20%D8%A7%D9%84%D8%A5%D8%B9%D8%AF%D8%A7%D8%AF%D8%A7%D8%AA",
            sharedText = null
        )
        assertEquals(
            InboundAgentRequest.Command("افتح الإعدادات"),
            request
        )
    }

    @Test
    fun explicitCommandActionStillParses() {
        val request = AgentIntents.parse(
            action = AgentIntents.ACTION_AGENT_COMMAND,
            dataUri = null,
            sharedText = "شغّل المنبه"
        )
        assertEquals(InboundAgentRequest.Command("شغّل المنبه"), request)
    }

    @Test
    fun ordinaryLaunchIsNone() {
        assertEquals(
            InboundAgentRequest.None,
            AgentIntents.parse("android.intent.action.MAIN", null, null)
        )
    }
}
