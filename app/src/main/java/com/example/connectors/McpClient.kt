package com.example.connectors

import com.example.security.SensitiveDataScrubber
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

/**
 * عميل MCP عبر HTTP القابل للبث (Streamable HTTP) — النقل
 * الرسمي الحالي لخوادم MCP البعيدة: POST JSON-RPC 2.0 إلى
 * عنوان واحد، والرد JSON أو تدفق SSE، وجلسة اختيارية
 * بترويسة Mcp-Session-Id يعيدها العميل كما هي.
 *
 * التسلسل لكل عملية: initialize ← notifications/initialized
 * ← tools/list أو tools/call، بلا اتصال خلفي ولا جلسة
 * محفوظة بين العمليات — الاتصال يحدث فقط بضغطة علي
 * («اختبار الاتصال») أو بنداء أداة وافق عليه صراحة.
 *
 * النقل قابل للاستبدال ([McpTransport]) فتُختبر الجلسة
 * والتحليل ببدائل وهمية بلا شبكة حقيقية من آلة البناء؛
 * النداء الحي يحتاج تحقق علي بخادمه على هاتفه.
 * مهلة كل نداء وحد حجم الرد من [McpConnectors] مصرّح
 * بهما، وتجاوزهما خطأ مصرّح لا تعليق ولا قصّ صامت.
 */

data class McpHttpResponse(
    val statusCode: Int,
    val body: String,
    val sessionId: String? = null
)

/** نقل واحد: POST جسم JSON إلى العنوان مع رمز اختياري. */
interface McpTransport {
    suspend fun post(
        url: String,
        token: String?,
        sessionId: String?,
        jsonBody: String,
        timeoutMs: Long
    ): McpHttpResponse
}

/**
 * النقل الحقيقي HttpURLConnection: لا إعادة توجيه صامتة
 * (عنوان يحوّل لغيره خطأ مصرّح)، وقراءة محدودة الحجم،
 * ومهلتا اتصال وقراءة من حد النداء نفسه.
 */
class HttpMcpTransport : McpTransport {
    override suspend fun post(
        url: String,
        token: String?,
        sessionId: String?,
        jsonBody: String,
        timeoutMs: Long
    ): McpHttpResponse = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = timeoutMs.toInt()
            connection.readTimeout = timeoutMs.toInt()
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty(
                "Accept", "application/json, text/event-stream"
            )
            connection.setRequestProperty(
                "MCP-Protocol-Version", McpClient.PROTOCOL_VERSION
            )
            if (!token.isNullOrBlank()) {
                connection.setRequestProperty(
                    "Authorization", "Bearer ${token.trim()}"
                )
            }
            if (!sessionId.isNullOrBlank()) {
                connection.setRequestProperty("Mcp-Session-Id", sessionId)
            }
            connection.outputStream.use { out ->
                out.write(jsonBody.toByteArray(Charsets.UTF_8))
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }
            val body = stream?.use { input ->
                val buffer = ByteArray(McpConnectors.MAX_RESPONSE_BYTES + 1)
                var total = 0
                while (total < buffer.size) {
                    val read = input.read(buffer, total, buffer.size - total)
                    if (read < 0) break
                    total += read
                }
                if (total > McpConnectors.MAX_RESPONSE_BYTES) {
                    throw McpCallException(
                        "رد الخادم أكبر من حد " +
                            "${McpConnectors.MAX_RESPONSE_BYTES / 1024} " +
                            "كيلوبايت المصرّح به — رُفض بدل قصّه صامتًا."
                    )
                }
                String(buffer, 0, total, Charsets.UTF_8)
            }.orEmpty()
            McpHttpResponse(
                statusCode = status,
                body = body,
                sessionId = connection.getHeaderField("Mcp-Session-Id")
            )
        } finally {
            connection.disconnect()
        }
    }
}

/** خطأ نداء موصّل برسالة عربية مصرّحة منقّاة من الأسرار. */
class McpCallException(messageAr: String) : Exception(messageAr)

data class McpToolCallResult(
    val text: String,
    val isError: Boolean
)

class McpClient(
    private val transport: McpTransport = HttpMcpTransport(),
    private val timeoutMs: Long = McpConnectors.CALL_TIMEOUT_MS
) {
    companion object {
        const val PROTOCOL_VERSION = "2025-06-18"
        private const val CLIENT_NAME = "phone-agent"
        private const val CLIENT_VERSION = "1.0.79"
        private const val MAX_TOOL_PAGES = 10
    }

    private var nextId = 1

    /**
     * اكتشاف أدوات الخادم: initialize ثم tools/list مع
     * ترقيم cursor حتى ينتهي أو حد صفحات مصرّح. الأدوات
     * تعود بلا تفعيل — التفعيل قرار علي في الشاشة.
     */
    suspend fun discoverTools(
        config: McpConnectorConfig,
        token: String?
    ): List<McpConnectorTool> {
        val sessionId = initialize(config, token)
        val tools = mutableListOf<McpConnectorTool>()
        var cursor: String? = null
        var pages = 0
        do {
            val params = JSONObject()
            if (!cursor.isNullOrBlank()) params.put("cursor", cursor)
            val result = rpc(config, token, sessionId, "tools/list", params)
            val array = result.optJSONArray("tools") ?: JSONArray()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val name = obj.optString("name").trim()
                if (name.isBlank()) continue
                val annotations = obj.optJSONObject("annotations")
                tools += McpConnectorTool(
                    name = name,
                    description = obj.optString("description").trim(),
                    inputSchemaJson = obj.optJSONObject("inputSchema")
                        ?.toString() ?: "{}",
                    enabled = false,
                    readOnlyHint = annotations
                        ?.optBoolean("readOnlyHint", false) ?: false,
                    destructiveHint = annotations
                        ?.optBoolean("destructiveHint", false) ?: false
                )
            }
            cursor = result.optString("nextCursor").trim()
                .takeIf { it.isNotBlank() }
            pages++
        } while (cursor != null && pages < MAX_TOOL_PAGES)
        return tools
    }

    /**
     * نداء أداة واحدة بوسائط مبنية سلفًا. نتيجة الخادم
     * (content نصي + structuredContent إن وجد) تُجمع نصًا
     * واحدًا؛ isError من الخادم يبقى مصرّحًا لا نجاحًا.
     */
    suspend fun callTool(
        config: McpConnectorConfig,
        token: String?,
        toolName: String,
        arguments: JSONObject
    ): McpToolCallResult {
        val sessionId = initialize(config, token)
        val params = JSONObject()
            .put("name", toolName)
            .put("arguments", arguments)
        val result = rpc(config, token, sessionId, "tools/call", params)
        val parts = mutableListOf<String>()
        val content = result.optJSONArray("content")
        if (content != null) {
            for (i in 0 until content.length()) {
                val item = content.optJSONObject(i) ?: continue
                when (item.optString("type")) {
                    "text" -> item.optString("text")
                        .takeIf { it.isNotBlank() }?.let { parts += it }
                    else -> parts +=
                        "[محتوى ${item.optString("type", "غير نصي")} " +
                        "من الخادم — لا يُعرض نصيًا]"
                }
            }
        }
        result.optJSONObject("structuredContent")?.let {
            parts += it.toString()
        }
        return McpToolCallResult(
            text = parts.joinToString("\n"),
            isError = result.optBoolean("isError", false)
        )
    }

    /** initialize + إشعار الجاهزية؛ يعيد معرّف جلسة الخادم إن أعاده. */
    private suspend fun initialize(
        config: McpConnectorConfig,
        token: String?
    ): String? {
        val params = JSONObject()
            .put("protocolVersion", PROTOCOL_VERSION)
            .put("capabilities", JSONObject())
            .put(
                "clientInfo",
                JSONObject()
                    .put("name", CLIENT_NAME)
                    .put("version", CLIENT_VERSION)
            )
        val response = post(config, token, null, requestJson("initialize", params))
        parseResult(config, response)
        val sessionId = response.sessionId
        // إشعار بلا رد متوقع (202 عادة) — فشله لا يلغي جلسة
        // قبلها الخادم، لكنه لا يُبتلع إن رفضه صراحة بخطأ HTTP.
        val notification = JSONObject()
            .put("jsonrpc", "2.0")
            .put("method", "notifications/initialized")
            .toString()
        runCatching { post(config, token, sessionId, notification) }
        return sessionId
    }

    private suspend fun rpc(
        config: McpConnectorConfig,
        token: String?,
        sessionId: String?,
        method: String,
        params: JSONObject
    ): JSONObject {
        val response = post(
            config, token, sessionId, requestJson(method, params)
        )
        return parseResult(config, response)
    }

    private fun requestJson(method: String, params: JSONObject): String =
        JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", nextId++)
            .put("method", method)
            .put("params", params)
            .toString()

    private suspend fun post(
        config: McpConnectorConfig,
        token: String?,
        sessionId: String?,
        jsonBody: String
    ): McpHttpResponse {
        val response = try {
            withTimeoutOrNull(timeoutMs) {
                transport.post(
                    McpConnectors.normalizeUrl(config.url),
                    token, sessionId, jsonBody, timeoutMs
                )
            }
        } catch (e: McpCallException) {
            throw e
        } catch (e: IOException) {
            throw McpCallException(
                "تعذّر الوصول لموصّل «${config.nameAr}» — " +
                    "تحقق من العنوان والاتصال. " +
                    SensitiveDataScrubber.scrub(e.message.orEmpty())
                        .take(160)
            )
        }
        return response ?: throw McpCallException(
            "انتهت مهلة ${timeoutMs / 1000} ثانية بلا رد من " +
                "موصّل «${config.nameAr}» — أُلغي النداء."
        )
    }

    /**
     * تحليل رد JSON-RPC: جسم JSON مباشر أو تدفق SSE
     * (أسطر data:) يُؤخذ منه آخر كائن يحمل result/error.
     * خطأ HTTP أو JSON-RPC يصير رسالة عربية مصرّحة منقّاة،
     * والرمز لا يظهر فيها أبدًا.
     */
    private fun parseResult(
        config: McpConnectorConfig,
        response: McpHttpResponse
    ): JSONObject {
        if (response.statusCode !in 200..299) {
            val hint = when (response.statusCode) {
                401, 403 -> "الرمز مرفوض أو ناقص الصلاحية"
                404 -> "العنوان لا يقود لخادم MCP"
                in 300..399 -> "الخادم يحوّل لعنوان آخر — ضع العنوان النهائي مباشرة"
                else -> "خطأ من الخادم"
            }
            throw McpCallException(
                "موصّل «${config.nameAr}» رد بـ" +
                    "${response.statusCode}: $hint."
            )
        }
        val payload = extractJsonRpcPayload(response.body)
            ?: throw McpCallException(
                "رد موصّل «${config.nameAr}» ليس JSON-RPC مفهومًا — " +
                    "تحقق أن العنوان خادم MCP عبر HTTP."
            )
        payload.optJSONObject("error")?.let { error ->
            val message = SensitiveDataScrubber
                .scrub(error.optString("message", "خطأ غير موصوف"))
                .take(300)
            throw McpCallException(
                "موصّل «${config.nameAr}» أبلغ خطأ: $message"
            )
        }
        return payload.optJSONObject("result") ?: JSONObject()
    }

    private fun extractJsonRpcPayload(body: String): JSONObject? {
        val trimmed = body.trim()
        if (trimmed.isBlank()) return null
        runCatching { JSONObject(trimmed) }.getOrNull()?.let { return it }
        // SSE: كل حدث أسطر data: — آخر كائن JSON-RPC هو الرد.
        var last: JSONObject? = null
        for (line in trimmed.lineSequence()) {
            val data = line.trim()
                .removePrefix("data:")
                .trim()
            if (data.isBlank() || data == "[DONE]") continue
            runCatching { JSONObject(data) }.getOrNull()?.let { last = it }
        }
        return last
    }
}
