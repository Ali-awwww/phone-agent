package com.example.mcp

import org.json.JSONObject

/**
 * On-demand MCP bridge (v1.0.30, item 145 — ON-DEMAND ONLY, decision D3).
 *
 * BUILD-1.0.29 §13 is explicit: an always-on MCP server is NOT to be
 * built («لا يُبنى») — a permanent foreground service holding a port on
 * 2G, under XOS's aggressive background killing, for a capability the
 * agent already performs locally through Accessibility. The only
 * in-scope reading is the on-demand bridge: it wakes on an explicit
 * user command, exposes the agent's EXISTING tools (reports 159 +
 * executor + gates), and stops on demand.
 *
 * This file is the pure dispatcher: JSON-RPC 2.0 over a string
 * transport (the transport — a localhost `ServerSocket` thread — lives
 * in `McpBridgeServer`, which the app starts/stops only from the UI
 * card; no manifest service, no autostart, no port held while idle).
 *
 * Methods: `initialize`, `tools/list`, `tools/call`, `ping`.
 * Errors: -32700 parse error, -32600 invalid request,
 * -32601 method/tool not found, -32602 invalid params,
 * -32001 unauthorized (missing/wrong session token).
 * The token is generated per session, shown in the UI, and required on
 * every tools call. The bridge binds 127.0.0.1 only — it never
 * listens on the network.
 */
class McpBridge(
    private val token: String,
    private val toolNames: List<String>,
    /** Executes one tool call; returns the result JSON string, or null
     * when the handler refuses. Arguments arrive as the raw `arguments`
     * object (or null when absent). */
    private val onCall: (name: String, args: JSONObject?) -> String?
) {
    companion object {
        const val PROTOCOL_VERSION = "2025-06-18"
        const val SERVER_NAME = "phone-agent-bridge"
        const val SERVER_VERSION = "1.0.30"
        const val ERROR_PARSE = -32700
        const val ERROR_INVALID_REQUEST = -32600
        const val ERROR_METHOD_NOT_FOUND = -32601
        const val ERROR_INVALID_PARAMS = -32602
        const val ERROR_UNAUTHORIZED = -32001
    }

    fun handle(requestJson: String): String {
        val request = try {
            JSONObject(requestJson)
        } catch (e: Exception) {
            return errorResponse(null, ERROR_PARSE, "Parse error")
        }
        val id = if (request.has("id")) request.optInt("id", 0) else 0
        val method = request.optString("method", "")
        val params = request.optJSONObject("params")
        return when (method) {
            "initialize" -> successResponse(
                id,
                JSONObject()
                    .put("protocolVersion", PROTOCOL_VERSION)
                    .put("serverInfo", JSONObject().put("name", SERVER_NAME).put("version", SERVER_VERSION))
            )
            "ping" -> successResponse(id, JSONObject().put("ok", true))
            "tools/list" -> {
                if (!authorized(params)) return errorResponse(id, ERROR_UNAUTHORIZED, "Unauthorized: missing or wrong token")
                val tools = org.json.JSONArray()
                for (name in toolNames) {
                    tools.put(JSONObject().put("name", name))
                }
                successResponse(id, JSONObject().put("tools", tools))
            }
            "tools/call" -> {
                if (!authorized(params)) return errorResponse(id, ERROR_UNAUTHORIZED, "Unauthorized: missing or wrong token")
                val name = params?.optString("name", "").orEmpty()
                if (name.isBlank()) return errorResponse(id, ERROR_INVALID_PARAMS, "Missing tool name")
                if (name !in toolNames) return errorResponse(id, ERROR_METHOD_NOT_FOUND, "Unknown tool: $name")
                val args = params?.optJSONObject("arguments")
                val result = runCatching { onCall(name, args) }.getOrNull()
                    ?: return errorResponse(id, ERROR_INVALID_PARAMS, "Tool call refused")
                val resultObj = try {
                    JSONObject(result)
                } catch (e: Exception) {
                    JSONObject().put("raw", result)
                }
                successResponse(id, resultObj)
            }
            else -> errorResponse(id, ERROR_METHOD_NOT_FOUND, "Unknown method: $method")
        }
    }

    private fun authorized(params: JSONObject?): Boolean {
        if (params == null) return false
        return params.optString("auth", "") == token
    }

    private fun successResponse(id: Int, result: JSONObject): String =
        JSONObject().put("jsonrpc", "2.0").put("id", id).put("result", result).toString()

    private fun errorResponse(id: Int?, code: Int, message: String): String {
        val obj = JSONObject().put("jsonrpc", "2.0").put("error", JSONObject().put("code", code).put("message", message))
        if (id != null) obj.put("id", id)
        return obj.toString()
    }
}
