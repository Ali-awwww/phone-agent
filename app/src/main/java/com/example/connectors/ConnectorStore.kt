package com.example.connectors

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.example.providers.AndroidKeystoreCipher
import com.example.providers.ProviderKeyCipher
import org.json.JSONArray
import org.json.JSONObject

/**
 * مخزن موصّلات MCP (1.0.79): إعدادات + أدوات مكتشفة
 * وتفعيلها + رموز علي مشفرة بـAndroid Keystore.
 *
 * ملف التفضيلات `wakeel_mcp_connectors` خارج قائمة سماح
 * النسخ الاحتياطي عمدًا وموثقًا في SettingsBackupCodec:
 * رموز الموصّلات لا تخرج في نسخة/تصدير/تقرير/بحث شامل
 * أبدًا. الرمز الخام لا يُحفظ ولا يُعرض: المشفّر في
 * التخزين، والمحجوب (آخر 4) في العرض، والخام في الذاكرة
 * لحظة النداء فقط. تعذّر التشفير رفض صريح لا حفظ مكشوف.
 */
class ConnectorStore(
    context: Context,
    private val cipher: ProviderKeyCipher = AndroidKeystoreCipher(),
    prefsName: String = PREFS
) {
    private val prefs: SharedPreferences =
        context.applicationContext
            .getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    fun configs(): List<McpConnectorConfig> = readConfigs()

    fun config(id: String): McpConnectorConfig? =
        readConfigs().firstOrNull { it.id == id }

    /** حفظ إعداد موصّل (جديد أو معدّل) مع تطبيع عنوانه. */
    fun saveConfig(config: McpConnectorConfig) {
        val normalized = config.copy(
            nameAr = config.nameAr.trim(),
            url = McpConnectors.normalizeUrl(config.url)
        )
        val all = readConfigs().filter { it.id != normalized.id } +
            normalized
        writeConfigs(all)
    }

    /** حذف موصّل كاملًا: إعداده وأدواته ورمزه المشفر. */
    fun delete(id: String) {
        writeConfigs(readConfigs().filter { it.id != id })
        writeTools(readAllTools() - id)
        prefs.edit {
            putString(KEY_TOKENS, JSONObject(readTokens() - id).toString())
        }
    }

    fun setEnabled(id: String, enabled: Boolean) {
        config(id)?.let { saveConfig(it.copy(enabled = enabled)) }
    }

    fun tools(id: String): List<McpConnectorTool> =
        readAllTools()[id].orEmpty()

    /**
     * حفظ أدوات مكتشفة حديثًا مع الحفاظ على تفعيل علي
     * السابق لكل أداة بقيت موجودة؛ أداة جديدة تبدأ معطّلة
     * حتى يفعّلها علي بنفسه، وأداة اختفت من الخادم تسقط.
     */
    fun saveDiscoveredTools(id: String, discovered: List<McpConnectorTool>) {
        val previous = tools(id).associateBy { it.name }
        val merged = discovered.map { tool ->
            tool.copy(enabled = previous[tool.name]?.enabled ?: false)
        }
        writeTools(readAllTools() + (id to merged))
        config(id)?.let {
            saveConfig(
                it.copy(
                    lastDiscoveredMs = System.currentTimeMillis(),
                    lastErrorAr = ""
                )
            )
        }
    }

    fun setToolEnabled(id: String, toolName: String, enabled: Boolean) {
        val updated = tools(id).map { tool ->
            if (tool.name == toolName) tool.copy(enabled = enabled)
            else tool
        }
        writeTools(readAllTools() + (id to updated))
    }

    fun recordError(id: String, errorAr: String) {
        config(id)?.let {
            saveConfig(it.copy(lastErrorAr = errorAr.take(300)))
        }
    }

    // ---------- الرموز ----------

    /** حفظ رمز علي مشفرًا؛ يرمي عند تعذر التشفير فلا يُحفظ مكشوفًا. */
    fun saveToken(id: String, token: String) {
        val trimmed = token.trim()
        require(trimmed.isNotEmpty()) { "الرمز فارغ." }
        val encrypted = cipher.encrypt(trimmed)
        prefs.edit {
            putString(
                KEY_TOKENS,
                JSONObject(readTokens() + (id to encrypted)).toString()
            )
        }
    }

    /** الرمز الخام لحظة النداء فقط، أو null إن غاب/تعذّر فكه. */
    fun tokenFor(id: String): String? =
        readTokens()[id]?.let { cipher.decrypt(it) }
            ?.takeIf { it.isNotBlank() }

    fun hasToken(id: String): Boolean = readTokens().containsKey(id)

    fun maskedToken(id: String): String =
        tokenFor(id)?.let { McpConnectors.maskToken(it) }.orEmpty()

    fun deleteToken(id: String) {
        prefs.edit {
            putString(KEY_TOKENS, JSONObject(readTokens() - id).toString())
        }
    }

    /** لقطات عرض كل الموصّلات بترتيب إضافتها. */
    fun uiStates(): List<McpConnectorUiState> = configs().map { config ->
        McpConnectorUiState(
            config = config,
            tools = tools(config.id),
            maskedToken = maskedToken(config.id)
        )
    }

    /** هل توجد أداة موصّل مفعّلة واحدة على الأقل؟ */
    fun hasEnabledTools(): Boolean = uiStates().any {
        it.enabledToolCount > 0
    }

    // ---------- تخزين داخلي ----------

    private fun readConfigs(): List<McpConnectorConfig> {
        val raw = prefs.getString(KEY_CONFIGS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val obj = array.optJSONObject(index) ?: return@mapNotNull null
                val id = obj.optString("id")
                if (id.isBlank()) return@mapNotNull null
                McpConnectorConfig(
                    id = id,
                    nameAr = obj.optString("name"),
                    url = obj.optString("url"),
                    enabled = obj.optBoolean("enabled", true),
                    lastDiscoveredMs = obj.optLong("lastDiscoveredMs"),
                    lastErrorAr = obj.optString("lastErrorAr")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun writeConfigs(configs: List<McpConnectorConfig>) {
        val array = JSONArray()
        configs.forEach { config ->
            array.put(
                JSONObject()
                    .put("id", config.id)
                    .put("name", config.nameAr)
                    .put("url", config.url)
                    .put("enabled", config.enabled)
                    .put("lastDiscoveredMs", config.lastDiscoveredMs)
                    .put("lastErrorAr", config.lastErrorAr)
            )
        }
        prefs.edit { putString(KEY_CONFIGS, array.toString()) }
    }

    private fun readAllTools(): Map<String, List<McpConnectorTool>> {
        val raw = prefs.getString(KEY_TOOLS, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            obj.keys().asSequence().associateWith { id ->
                val array = obj.optJSONArray(id) ?: JSONArray()
                (0 until array.length()).mapNotNull { index ->
                    val tool = array.optJSONObject(index)
                        ?: return@mapNotNull null
                    val name = tool.optString("name")
                    if (name.isBlank()) return@mapNotNull null
                    McpConnectorTool(
                        name = name,
                        description = tool.optString("description"),
                        inputSchemaJson = tool.optString(
                            "inputSchema", "{}"
                        ),
                        enabled = tool.optBoolean("enabled", false),
                        readOnlyHint = tool.optBoolean(
                            "readOnlyHint", false
                        ),
                        destructiveHint = tool.optBoolean(
                            "destructiveHint", false
                        )
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun writeTools(all: Map<String, List<McpConnectorTool>>) {
        val obj = JSONObject()
        all.forEach { (id, tools) ->
            val array = JSONArray()
            tools.forEach { tool ->
                array.put(
                    JSONObject()
                        .put("name", tool.name)
                        .put("description", tool.description)
                        .put("inputSchema", tool.inputSchemaJson)
                        .put("enabled", tool.enabled)
                        .put("readOnlyHint", tool.readOnlyHint)
                        .put("destructiveHint", tool.destructiveHint)
                )
            }
            obj.put(id, array)
        }
        prefs.edit { putString(KEY_TOOLS, obj.toString()) }
    }

    private fun readTokens(): Map<String, String> {
        val raw = prefs.getString(KEY_TOKENS, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            obj.keys().asSequence()
                .associateWith { obj.optString(it) }
                .filterValues { it.isNotBlank() }
        }.getOrDefault(emptyMap())
    }

    companion object {
        /**
         * ملف خاص خارج قائمة سماح النسخ الاحتياطي عمدًا:
         * رموز موصّلات علي المشفرة لا تخرج أبدًا.
         */
        const val PREFS = "wakeel_mcp_connectors"
        private const val KEY_CONFIGS = "configs"
        private const val KEY_TOOLS = "tools"
        private const val KEY_TOKENS = "tokens_encrypted"
    }
}
