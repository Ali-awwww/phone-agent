package com.example.mcp

import android.content.Context
import android.content.Intent
import com.example.executor.ToolRegistry
import com.example.organizer.AppNameMatcher
import com.example.organizer.AppMatchResult
import com.example.service.ScreenStateBridge
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/**
 * On-demand MCP bridge transport (v1.0.30, item 145 — ON-DEMAND ONLY,
 * decision D3).
 *
 * BUILD-1.0.29 §13 is explicit: an always-on MCP server is NOT to be
 * built («لا يُبنى»). This server holds NO port while idle: it is
 * created only when the user taps «تشغيل الجسر» on the Permissions
 * screen, binds 127.0.0.1 on an ephemeral port, and dies completely
 * on «إيقاف الجسر» (or when the process dies — no manifest service,
 * no autostart, no foreground service, no wake lock).
 *
 * Transport: newline-delimited JSON-RPC 2.0 over TCP on localhost.
 * Each connection gets one thread; each line is one request handled
 * by [McpBridge] (pure dispatcher). The per-session token is a fresh
 * UUID generated at start, shown in the UI, and required on every
 * tools call — a client without the token shown on THIS phone
 * cannot call tools, even from localhost.
 */

/**
 * What the bridge can do from the outside (v1.0.30). The handler maps
 * every call through [ToolRegistry] first: unknown tools are refused,
 * and any tool that needs the user's approval (`requiresApproval`) is
 * refused over the bridge — an external client cannot sit in front of
 * the app's approval dialog, so approval-gated tools (send_message,
 * file_management, …) are never exposed here. Only the read-only /
 * low-risk tools the bridge can execute truthfully are implemented:
 * `read_screen` (live accessibility snapshot) and `open_app`
 * (opening an app changes nothing by itself — the same low-risk class
 * as graduated consent in 1.0.27). Everything else returns null
 * (dispatcher answers "Tool call refused").
 */
class McpBridgeHandler(private val context: Context) {
    fun call(name: String, args: org.json.JSONObject?): String? {
        val definition = ToolRegistry.getTool(name) ?: return null
        if (definition.requiresApproval) return null
        return when (name) {
            "read_screen" -> {
                val snapshot = ScreenStateBridge.getService()?.captureCurrentScreen()
                    ?: return org.json.JSONObject().put("ok", false)
                        .put("error", "accessibility service not active").toString()
                org.json.JSONObject()
                    .put("ok", true)
                    .put("packageName", snapshot.packageName)
                    .put("summary", snapshot.toCompactPromptText())
                    .toString()
            }
            "open_app" -> {
                val appName = args?.optString("appName", "").orEmpty().trim()
                if (appName.isBlank()) return null
                // فتح تطبيق يحتاج القابلة للفتح فقط: استعلام
                // MAIN/LAUNCHER المعلن في <queries> يعمل في
                // نسختي GitHub وPlay بلا QUERY_ALL_PACKAGES
                // (1.0.99).
                val installed = runCatching {
                    val pm = context.packageManager
                    val launcherIntent = Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_LAUNCHER)
                    pm.queryIntentActivities(launcherIntent, 0)
                        .distinctBy { it.activityInfo.packageName }
                        .map {
                            com.example.organizer.InstalledAppInfo(
                                packageName = it.activityInfo.packageName,
                                label = runCatching {
                                    it.loadLabel(pm).toString()
                                }.getOrDefault(it.activityInfo.packageName)
                            )
                        }
                }.getOrNull() ?: return null
                val match = AppNameMatcher.match(appName, installed)
                val target = (match as? AppMatchResult.SingleMatch)?.app ?: return null
                val intent = context.packageManager.getLaunchIntentForPackage(target.packageName)
                    ?: return null
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(intent) }.getOrNull()
                    ?: return null
                org.json.JSONObject().put("ok", true).put("packageName", target.packageName).toString()
            }
            else -> null
        }
    }
}

class McpBridgeServer(
    private val handler: McpBridgeHandler,
    /** Tools the bridge lists. Defaults to exactly what the handler implements. */
    private val toolNames: List<String> = listOf("read_screen", "open_app")
) {
    @Volatile
    var isRunning: Boolean = false
        private set

    @Volatile
    var port: Int = -1
        private set

    @Volatile
    var token: String = ""
        private set

    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private val stopped = AtomicBoolean(false)

    /**
     * Start the bridge. Binds 127.0.0.1 on an ephemeral port (0 = the
     * OS picks a free one — no fixed-port collision, no port held while
     * idle). Returns true when listening. A second start while running
     * is a no-op returning true.
     */
    @Synchronized
    fun start(): Boolean {
        if (isRunning) return true
        stopped.set(false)
        val freshToken = UUID.randomUUID().toString()
        val bridge = McpBridge(freshToken, toolNames) { name, args ->
            handler.call(name, args)
        }
        val socket = runCatching {
            ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        }.getOrNull() ?: return false
        token = freshToken
        port = socket.localPort
        serverSocket = socket
        isRunning = true
        val thread = Thread({
            while (!stopped.get()) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                Thread({ serveClient(client, bridge) }, "mcp-bridge-client").apply {
                    isDaemon = true
                    start()
                }
            }
        }, "mcp-bridge-accept").apply {
            isDaemon = true
            start()
        }
        acceptThread = thread
        return true
    }

    /** Stop the bridge completely: no socket, no thread, token dead. */
    @Synchronized
    fun stop() {
        stopped.set(true)
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptThread = null
        isRunning = false
        port = -1
        token = ""
    }

    private fun serveClient(client: Socket, bridge: McpBridge) {
        runCatching {
            client.use { socket ->
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                // PrintWriter(OutputStream, Boolean, Charset) من API 33
                // على أندرويد؛ هذا الشكل يعمل على كل الإصدارات.
                val writer = PrintWriter(
                    java.io.BufferedWriter(
                        java.io.OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8)
                    ),
                    true
                )
                var line: String? = null
                while (!stopped.get() && reader.readLine().also { line = it } != null) {
                    val request = line?.trim().orEmpty()
                    if (request.isEmpty()) continue
                    val response = bridge.handle(request)
                    writer.println(response)
                }
            }
        }
    }
}
