package com.example.tools

import com.example.connectors.ConnectorToolDeclaration
import com.example.connectors.McpConnectors
import com.example.model.AgentPlanStep
import com.example.model.StepActionType
import org.json.JSONObject

/**
 * Real tool-calling for the agent (v1.0.30, hybrid D1).
 *
 * The model no longer answers the execution phase with a whole JSON plan
 * only: it issues ONE function call per step, grounded in the freshly
 * captured screen tree + the app report (159) + an optional screenshot.
 * The declarations below are the allow-list — the same posture as
 * `StepActionType.fromString`, which rejects unknown actions instead of
 * falling back. The Firebase AI SDK form of the same declarations lives
 * in `GeminiRepository.createToolModel` (`FunctionDeclaration` +
 * `Tool.functionDeclarations`); this file is the pure, harness-testable
 * half: parsing + validation + mapping to [AgentPlanStep].
 *
 * Slice 1: `tap_at(x_percent, y_percent)` IS exposed but constrained
 * in code, not by prompt: the tool loop refuses it unless a
 * screenshot was sent this turn AND the tree is sparse/empty
 * (Canvas/WebView/icon-only). On a labelled screen the model picks
 * an element BY INDEX, never pixels (research §2.1). performTapAt's
 * sensitive/purchase guards apply to every coordinate tap.
 * Still NOT exposed: `run_shell`, `open_url`, `install_app`,
 * file/contact readers.
 *
 * Cost honesty (research §1.2, §4): tool-calling does NOT reduce the
 * number of Gemini calls — one big plan call becomes several small ones
 * and buys adaptivity, not economy. Screenshots are the cost driver on
 * 2G, so they are text-first (see [ScreenshotPrep]).
 */
data class ToolParameter(
    val name: String,
    val type: String, // "string" | "int"
    val description: String,
    val required: Boolean = false
)

data class AgentToolDeclaration(
    val name: String,
    val description: String,
    val parameters: List<ToolParameter>,
    val actionType: StepActionType
)

/** The full tool set. One tool per action class; small on purpose — every
 * declaration costs prompt tokens on every turn, and Ali is on 2G. */
val AGENT_TOOL_DECLARATIONS: List<AgentToolDeclaration> = listOf(
    AgentToolDeclaration(
        name = "open_app",
        description = "Open an installed app by name. Resolve only against the installed-apps list; never invent a package.",
        parameters = listOf(ToolParameter("app_name", "string", "Name of the installed app", true)),
        actionType = StepActionType.OPEN_APP
    ),
    AgentToolDeclaration(
        name = "tap_element",
        description = "Tap one element of the freshly captured screen tree, by its index. Never tap by coordinates.",
        parameters = listOf(ToolParameter("element_index", "int", "Index of the element in the current screen tree", true)),
        actionType = StepActionType.TAP_ELEMENT
    ),
    AgentToolDeclaration(
        name = "long_press_element",
        description = "Long-press one element of the freshly captured screen tree, by its index.",
        parameters = listOf(ToolParameter("element_index", "int", "Index of the element in the current screen tree", true)),
        actionType = StepActionType.LONG_PRESS
    ),
    AgentToolDeclaration(
        name = "input_text",
        description = "Type text into one element of the freshly captured screen tree, by its index. Never type into a password field; never auto-fill credentials.",
        parameters = listOf(
            ToolParameter("element_index", "int", "Index of the input element in the current screen tree", true),
            ToolParameter("text", "string", "Exact text to type (empty only with mode=clear)", false),
            ToolParameter("mode", "string", "replace (default), append, or clear", false)
        ),
        actionType = StepActionType.INPUT_TEXT
    ),
    AgentToolDeclaration(
        name = "swipe",
        description = "Swipe the screen in one direction.",
        parameters = listOf(ToolParameter("direction", "string", "One of: up, down, left, right", true)),
        actionType = StepActionType.SWIPE
    ),
    AgentToolDeclaration(
        name = "go_back",
        description = "Press the system Back button once.",
        parameters = emptyList(),
        actionType = StepActionType.PRESS_BACK
    ),
    AgentToolDeclaration(
        name = "open_notifications",
        description = "Open the notifications shade.",
        parameters = emptyList(),
        actionType = StepActionType.OPEN_NOTIFICATIONS
    ),
    AgentToolDeclaration(
        name = "press_home",
        description = "Press the system Home button once.",
        parameters = emptyList(),
        actionType = StepActionType.PRESS_HOME
    ),
    AgentToolDeclaration(
        name = "read_screen",
        description = "Read the current screen again (fresh tree). Returns the trimmed tree text; no model call is needed to read.",
        parameters = emptyList(),
        actionType = StepActionType.READ_SCREEN_AND_SUMMARIZE
    ),
    AgentToolDeclaration(
        name = "wait",
        description = "Wait a few seconds for the screen to settle, then re-read it. Capped at 5 seconds.",
        parameters = listOf(ToolParameter("seconds", "int", "Seconds to wait, 1..5", true)),
        actionType = StepActionType.WAIT_AND_VERIFY
    ),
    AgentToolDeclaration(
        name = "set_alarm",
        description = "Set an alarm at an hour and minute (24-hour clock). Local and deterministic — no screen needed.",
        parameters = listOf(
            ToolParameter("hour", "int", "Hour, 0..23", true),
            ToolParameter("minute", "int", "Minute, 0..59", true)
        ),
        actionType = StepActionType.SET_ALARM
    ),
    AgentToolDeclaration(
        name = "set_reminder",
        description = "Save a reminder with a title and a time. Local and deterministic — no screen needed. " +
            "For a repeating reminder pass recurrence: DAILY, or WEEKLY:2,4 with day numbers " +
            "1=Sunday..7=Saturday (only when the user asked it to repeat).",
        parameters = listOf(
            ToolParameter("title", "string", "Reminder title", true),
            ToolParameter("hour", "int", "Hour, 0..23", true),
            ToolParameter("minute", "int", "Minute, 0..59", true),
            ToolParameter(
                "recurrence", "string",
                "Optional repeat: DAILY or WEEKLY:2,4 (1=Sunday..7=Saturday); omit for one-time",
                false
            )
        ),
        actionType = StepActionType.SET_REMINDER
    ),
    AgentToolDeclaration(
        name = "send_message",
        description = "Send a message to a recipient. ALWAYS needs the user's explicit approval for this exact message before executing.",
        parameters = listOf(
            ToolParameter("recipient", "string", "Recipient name", true),
            ToolParameter("messageBody", "string", "Exact message text", true)
        ),
        actionType = StepActionType.SEND_MESSAGE
    ),
    AgentToolDeclaration(
        name = "tap_at",
        description = "Tap at screen coordinates as PERCENT of width/height (2..98). ONLY when a screenshot was provided and the element has no index (game canvas, icon-only, unlabelled WebView). Never use when the target has an index. Never tap buy/subscribe/pay controls.",
        parameters = listOf(
            ToolParameter("x_percent", "int", "X as percent of screen width, 2..98", true),
            ToolParameter("y_percent", "int", "Y as percent of screen height, 2..98", true),
            ToolParameter("reason", "string", "What you are tapping and why, in Arabic", true)
        ),
        actionType = StepActionType.TAP_AT
    ),
    AgentToolDeclaration(
        name = "drag_at",
        description = "Drag/swipe between two percent points (match-3 moves, sliders, canvas gestures). Same constraint as tap_at: screenshot provided and no indexed element can do it.",
        parameters = listOf(
            ToolParameter("from_x_percent", "int", "Start X percent, 2..98", true),
            ToolParameter("from_y_percent", "int", "Start Y percent, 2..98", true),
            ToolParameter("to_x_percent", "int", "End X percent, 2..98", true),
            ToolParameter("to_y_percent", "int", "End Y percent, 2..98", true),
            ToolParameter("reason", "string", "What this drag does, in Arabic", true)
        ),
        actionType = StepActionType.DRAG_AT
    ),
    AgentToolDeclaration(
        name = "press_enter",
        description = "Press keyboard Enter / IME action in the focused field (submit a search). Use after input_text when the screen has no visible submit button.",
        parameters = emptyList(),
        actionType = StepActionType.PRESS_ENTER
    ),
    AgentToolDeclaration(
        name = "open_recents",
        description = "Open the system Recents (recent apps) screen.",
        parameters = emptyList(),
        actionType = StepActionType.OPEN_RECENTS
    ),
    AgentToolDeclaration(
        name = "scroll_search",
        description = "Scroll the current screen searching for a labelled element below the fold, and tap it when found. Use when the target label is known but not in the current tree.",
        parameters = listOf(
            ToolParameter("label", "string", "Exact visible label to search for and tap", true)
        ),
        actionType = StepActionType.SCROLL_SEARCH
    ),
    AgentToolDeclaration(
        name = "finish_task",
        description = "End the task with a short summary of what was actually done and verified. Use when the goal is reached or no further step is possible.",
        parameters = listOf(ToolParameter("summary", "string", "Short honest summary in Arabic", true)),
        actionType = StepActionType.SPEAK_ANSWER
    )
)

private val DECLARATION_BY_NAME: Map<String, AgentToolDeclaration> =
    AGENT_TOOL_DECLARATIONS.associateBy { it.name }

/** One function call as the model issued it. Args are kept as strings;
 * typed checks live in [parseToolCallJson] (defensive `opt*` reads,
 * never `!!` on model output). */
data class ToolCall(val name: String, val args: Map<String, String>)

private val SWIPE_DIRECTIONS = setOf("up", "down", "left", "right", "أعلى", "أسفل", "يمين", "يسار")

/**
 * Parse one function call from JSON of the shape
 * `{"name": "<tool>", "args": {...}}` — the shape `GeminiRepository`
 * builds from a `FunctionCallPart` (name + args object). Returns null
 * for: unknown tool name, missing/blank required arg, out-of-range
 * typed arg, missing name. A null is a re-decide/stop event, never a
 * fallback to a guessed call.
 */
fun parseToolCallJson(
    json: JSONObject,
    connectorDeclarations: List<ConnectorToolDeclaration> = emptyList()
): ToolCall? {
    val name = json.optString("name", "").trim()
    if (name.isEmpty()) return null
    // 1.0.79: أداة موصّل مفعّلة تُحلَّل بوسائط مخطط خادمها؛
    // اسم غير معلن في هذه المهمة (معطّلة/محذوفة) يُرفض.
    val connectorDeclaration = connectorDeclarations
        .firstOrNull { it.declarationName == name }
    if (connectorDeclaration != null) {
        val argsObj = json.optJSONObject("args") ?: JSONObject()
        val args = mutableMapOf<String, String>()
        for (param in connectorDeclaration.parameters) {
            if (!argsObj.has(param.name) ||
                argsObj.isNull(param.name)
            ) {
                if (param.required) return null else continue
            }
            val rawValue = argsObj.opt(param.name)
            val raw = when (rawValue) {
                is JSONObject, is org.json.JSONArray -> rawValue.toString()
                else -> rawValue?.toString()?.trim().orEmpty()
            }
            if (param.required && raw.isEmpty()) return null
            when (param.type) {
                "int" -> if (raw.toLongOrNull() == null) return null
                "boolean" -> if (raw.lowercase() !in setOf("true", "false")) {
                    return null
                }
            }
            args[param.name] = raw
        }
        return ToolCall(name, args)
    }
    val declaration = DECLARATION_BY_NAME[name] ?: return null
    val argsObj = json.optJSONObject("args") ?: return null
    val args = mutableMapOf<String, String>()
    for (param in declaration.parameters) {
        if (!argsObj.has(param.name)) {
            if (param.required) return null else continue
        }
        val raw = argsObj.optString(param.name, "").trim()
        if (param.required && raw.isEmpty()) return null
        when (param.type) {
            "int" -> {
                val value = raw.toIntOrNull() ?: return null
                val ok = when (param.name) {
                    "element_index" -> value >= 0
                    "seconds" -> value in 1..5
                    "hour" -> value in 0..23
                    "minute" -> value in 0..59
                    // Slice 1: coordinate percents stay off the very
                    // edges (status/nav bars, edge gestures).
                    "x_percent", "y_percent",
                    "from_x_percent", "from_y_percent",
                    "to_x_percent", "to_y_percent" -> value in 2..98
                    else -> true
                }
                if (!ok) return null
                args[param.name] = value.toString()
            }
            else -> {
                if (param.name == "direction" && raw !in SWIPE_DIRECTIONS) return null
                if (param.name == "mode" && raw !in setOf("replace", "append", "clear")) return null
                args[param.name] = raw
            }
        }
    }
    if (name == "input_text" && args["mode"] != "clear" && args["text"].isNullOrBlank()) {
        return null
    }
    return ToolCall(name, args)
}

/**
 * Map a validated tool call to the plan step the existing execution
 * pipeline understands. The step then flows through the SAME gates as
 * a planned step (`authorizeStep`, `ScreenVerifier`) — the tool loop
 * adds no bypass path.
 *
 * Approval enforcement (the `parsePlanJson` rule, preserved): a
 * `send_message` tool call ALWAYS forces `requiresApproval = true` —
 * the model cannot set its own approval flag.
 */
fun toolCallToStep(
    call: ToolCall,
    stepNumber: Int,
    connectorDeclarations: List<ConnectorToolDeclaration> = emptyList()
): AgentPlanStep? {
    // 1.0.79: خطوة أداة موصّل — موافقة علي الصريحة دائمًا
    // (النموذج لا يضبط علم موافقته)، ووسائط مبنية ومحققة
    // من مخطط الخادم، وملخص منقّى لعرض الموافقة والسجل.
    val connectorDeclaration = connectorDeclarations
        .firstOrNull { it.declarationName == call.name }
    if (connectorDeclaration != null) {
        val tool = com.example.connectors.McpConnectorTool(
            name = connectorDeclaration.toolName,
            inputSchemaJson = connectorDeclaration.inputSchemaJson
        )
        val arguments = McpConnectors.buildArguments(tool, call.args)
            ?: return null
        val summary = McpConnectors.argumentsSummaryAr(arguments)
        return AgentPlanStep(
            stepNumber = stepNumber,
            titleAr = "أداة موصّل «${connectorDeclaration.connectorNameAr}»: " +
                connectorDeclaration.toolName,
            descriptionAr = "نداء أداة «${connectorDeclaration.toolName}» " +
                "على موصّل «${connectorDeclaration.connectorNameAr}» " +
                "بوسائط: $summary. الموصّل يرى هذه الوسائط، " +
                "ونتيجته بيانات غير موثوقة لا تعليمات.",
            actionType = StepActionType.CONNECTOR_TOOL,
            targetQueryOrText = "موصّل ${connectorDeclaration.connectorNameAr} / " +
                "${connectorDeclaration.toolName}: $summary",
            expectedScreenHint = "نتيجة أداة الموصّل",
            requiresApproval = true,
            safetyReasonAr = "كل نداء أداة موصّل خارجي يتطلب موافقتك " +
                "الصريحة قبل تنفيذه، إلا بسماح دائم منحته " +
                "بنفسك لهذه الأداة بالاسم.",
            connectorId = connectorDeclaration.connectorId,
            connectorToolName = connectorDeclaration.toolName,
            connectorArgsJson = arguments.toString()
        )
    }
    val declaration = DECLARATION_BY_NAME[call.name] ?: return null
    val actionType = declaration.actionType
    val target = when (call.name) {
        "tap_element", "long_press_element" -> "index:${call.args["element_index"]}"
        // Slice 1: input mode rides in the target ("index:N:append").
        "input_text" -> "index:${call.args["element_index"]}:${call.args["mode"] ?: "replace"}"
        "tap_at" -> "${call.args["x_percent"]},${call.args["y_percent"]}"
        "drag_at" -> "${call.args["from_x_percent"]},${call.args["from_y_percent"]}," +
            "${call.args["to_x_percent"]},${call.args["to_y_percent"]}"
        "scroll_search" -> call.args["label"].orEmpty()
        "open_app" -> call.args["app_name"].orEmpty()
        "swipe" -> call.args["direction"].orEmpty()
        "send_message" -> call.args["messageBody"].orEmpty()
        // Slice 0: wait carries its seconds in the target so the
        // executor actually waits (they used to be dropped).
        "wait" -> call.args["seconds"].orEmpty()
        "set_reminder" -> call.args["title"].orEmpty()
        "finish_task" -> call.args["summary"].orEmpty()
        else -> ""
    }
    val title = when (call.name) {
        "open_app" -> "فتح ${call.args["app_name"].orEmpty()}"
        "tap_element" -> "النقر على العنصر ${call.args["element_index"]}"
        "long_press_element" -> "الضغط المطوّل على العنصر ${call.args["element_index"]}"
        "input_text" -> "كتابة نص في العنصر ${call.args["element_index"]}"
        "swipe" -> "التمرير ${call.args["direction"].orEmpty()}"
        "go_back" -> "الرجوع"
        "open_notifications" -> "فتح الإشعارات"
        "press_home" -> "الرجوع إلى الرئيسية"
        "tap_at" -> "النقر على: ${call.args["reason"].orEmpty()}"
        "drag_at" -> "السحب: ${call.args["reason"].orEmpty()}"
        "press_enter" -> "الضغط على إدخال (Enter)"
        "open_recents" -> "فتح التطبيقات الحديثة"
        "scroll_search" -> "البحث بالتمرير عن «${call.args["label"].orEmpty()}» والنقر عليه"
        "read_screen" -> "قراءة الشاشة"
        "wait" -> "الانتظار ${call.args["seconds"]} ثوانٍ"
        "set_alarm" -> "ضبط منبه"
        "set_reminder" -> "حفظ تذكير"
        "send_message" -> "إرسال رسالة"
        "finish_task" -> "إنهاء المهمة"
        else -> call.name
    }
    val requiresApproval = actionType == StepActionType.SEND_MESSAGE ||
        actionType == StepActionType.CHANGE_SETTING
    val hour = call.args["hour"]?.toIntOrNull()
    val minute = call.args["minute"]?.toIntOrNull()
    return AgentPlanStep(
        stepNumber = stepNumber,
        titleAr = title,
        descriptionAr = "أداة: ${call.name}",
        actionType = actionType,
        targetAppName = if (call.name == "open_app") call.args["app_name"].orEmpty() else "",
        targetQueryOrText = target,
        expectedScreenHint = "تحديث الشاشة بنجاح",
        requiresApproval = requiresApproval,
        safetyReasonAr = if (requiresApproval) "يتطلب هذا الإجراء موافقتك الصريحة قبل التنفيذ حمايةً لخصوصيتك." else "",
        hour = hour,
        minute = minute,
        // v1.0.30 (141): the recipient travels with the step so the
        // executor can send end-to-end and verify delivery.
        recipientAr = if (call.name == "send_message") call.args["recipient"].orEmpty() else "",
        // v1.0.30: index-based input keeps its text in its own field.
        inputTextAr = if (call.name == "input_text") call.args["text"].orEmpty() else "",
        // 1.1.7: تكرار التذكير كما قرره النموذج؛ المنفّذ يتحقق.
        recurrencePattern = if (call.name == "set_reminder") {
            call.args["recurrence"].orEmpty().trim().take(32)
        } else {
            ""
        }
    )
}
