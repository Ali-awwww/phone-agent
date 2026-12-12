package com.example.providers

import androidx.core.content.edit

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.data.ai.ModelTokenUsage
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONArray
import org.json.JSONObject

/**
 * مخزن المزوّدات المجانية (1.0.71): إعدادات + حالات +
 * عدّادات + مفاتيح علي مشفرة بـAndroid Keystore.
 *
 * ملف التفضيلات `wakeel_free_providers` خارج قائمة سماح
 * النسخ الاحتياطي عمدًا وموثقًا في SettingsBackupCodec:
 * مفاتيح علي لا تخرج في نسخة/تصدير/تقرير/ملخص/سجل/بحث
 * شامل أبدًا، واستيراد نسخة قديمة لا يبدّل مزوّداته.
 * المفتاح الخام لا يُحفظ ولا يُعرض: المشفّر في التخزين،
 * والمحجوب (آخر 4) في العرض، والخام في الذاكرة لحظة
 * النداء فقط.
 */

/** تشفير مفتاح قبل التخزين — قابل للاستبدال في الاختبارات. */
interface ProviderKeyCipher {
    /** يعيد نصًا مشفرًا قابلًا للحفظ، أو يرمي عند التعذر. */
    fun encrypt(plain: String): String

    /** يفك المشفّر، أو null إن تعذّر (مفتاح Keystore ضاع مثلًا). */
    fun decrypt(encrypted: String): String?
}

/**
 * AES-GCM بمفتاح داخل Android Keystore لا يغادر الجهاز.
 * إن تعذّر Keystore رفضنا الحفظ صراحة بدل حفظ مفتاح علي
 * مكشوفًا — لا تدهور صامت في الأسرار.
 */
class AndroidKeystoreCipher : ProviderKeyCipher {

    override fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(encrypted, Base64.NO_WRAP)
    }

    override fun decrypt(encrypted: String): String? = runCatching {
        val parts = encrypted.split(":", limit = 2)
        if (parts.size != 2) return null
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val bytes = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            secretKey(),
            GCMParameterSpec(GCM_TAG_BITS, iv)
        )
        String(cipher.doFinal(bytes), Charsets.UTF_8)
    }.getOrNull()

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)
            ?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            KEYSTORE
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or
                    KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(
                    KeyProperties.ENCRYPTION_PADDING_NONE
                )
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "wakeel_free_providers_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
    }
}

class ProviderStore(
    context: Context,
    private val cipher: ProviderKeyCipher = AndroidKeystoreCipher(),
    prefsName: String = PREFS
) {
    private val prefs: SharedPreferences =
        context.applicationContext
            .getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    // ---------- الإعدادات ----------

    /**
     * كل المزوّدات بترتيب السلسلة: الجاهزان أولًا (بتعديلات
     * علي المحفوظة إن وجدت) ثم المخصصون بترتيب إضافتهم.
     */
    fun configs(): List<FreeProviderConfig> {
        val saved = savedConfigs()
        val presets = FreeProviders.PRESETS.map { preset ->
            saved.firstOrNull { it.id == preset.id } ?: preset
        }
        val customs = saved.filter { savedConfig ->
            FreeProviders.PRESETS.none { it.id == savedConfig.id }
        }
        return presets + customs
    }

    fun config(id: String): FreeProviderConfig? =
        configs().firstOrNull { it.id == id }

    /** حفظ إعداد (جاهز معدّل أو مخصص جديد/معدّل). */
    fun saveConfig(config: FreeProviderConfig) {
        val normalized = config.copy(
            nameAr = config.nameAr.trim(),
            baseUrl = FreeProviders.normalizeBaseUrl(config.baseUrl),
            model = config.model.trim(),
            // صفحة مفتاح المخصص مع الإعداد لا مع المفتاح؛
            // غير الصالحة لا تُحفظ أصلًا (دفاع ثانٍ بعد الواجهة).
            keyPageUrl = config.keyPageUrl.trim()
                .takeIf { FreeProviders.isValidKeyPageUrl(it) }
                .orEmpty()
        )
        val all = savedConfigs().filter { it.id != normalized.id } +
            normalized
        // ترتيب الحفظ: الجاهزان بترتيبهما ثم المخصصون كما كانوا.
        val ordered = FreeProviders.PRESETS.mapNotNull { preset ->
            all.firstOrNull { it.id == preset.id }
        } + all.filter { savedConfig ->
            FreeProviders.PRESETS.none { it.id == savedConfig.id }
        }
        writeConfigs(ordered)
    }

    /** حذف مزوّد مخصص ومفتاحه وحالته. الجاهز لا يُحذف. */
    fun deleteCustom(id: String) {
        if (FreeProviders.PRESETS.any { it.id == id }) return
        writeConfigs(savedConfigs().filter { it.id != id })
        deleteKey(id)
        writeStates(readStates() - id)
    }

    fun setEnabled(id: String, enabled: Boolean) {
        config(id)?.let { saveConfig(it.copy(enabled = enabled)) }
    }

    // ---------- المفاتيح ----------

    /**
     * حفظ مفتاح علي مشفرًا. يرمي عند تعذر التشفير — الواجهة
     * تعرض الرفض صراحة ولا يُحفظ شيء مكشوفًا.
     * حفظ مفتاح جديد يمسح حالة «خطأ مفتاح» السابقة.
     */
    fun saveKey(id: String, key: String) {
        val trimmed = key.trim()
        require(trimmed.isNotEmpty()) { "المفتاح فارغ." }
        val encrypted = cipher.encrypt(trimmed)
        val keys = readKeys() + (id to encrypted)
        prefs.edit {
            putString(KEY_KEYS, JSONObject(keys).toString())
        }
        val state = state(id)
        if (state.authError) {
            writeState(id, state.copy(authError = false, lastErrorAr = ""))
        }
    }

    /** المفتاح الخام لحظة النداء فقط، أو null إن غاب/تعذّر فكه. */
    fun keyFor(id: String): String? =
        readKeys()[id]?.let { cipher.decrypt(it) }
            ?.takeIf { it.isNotBlank() }

    fun hasKey(id: String): Boolean = readKeys().containsKey(id)

    /** محجوب للعرض: آخر 4 كحد أقصى، بلا فك كامل في الواجهة. */
    fun maskedKey(id: String): String =
        keyFor(id)?.let { FreeProviders.maskKey(it) }.orEmpty()

    fun deleteKey(id: String) {
        prefs.edit {
            putString(KEY_KEYS, JSONObject(readKeys() - id).toString())
        }
        val state = state(id)
        if (state.authError) {
            writeState(id, state.copy(authError = false, lastErrorAr = ""))
        }
    }

    // ---------- الحالة والعدّادات ----------

    fun state(id: String): ProviderRuntimeState =
        readStates()[id] ?: ProviderRuntimeState()

    fun recordSuccess(id: String, tokens: ModelTokenUsage?, nowMs: Long) {
        writeState(id, state(id).recordSuccess(tokens, nowMs))
    }

    fun recordFailure(
        id: String,
        kind: ProviderErrorKind,
        errorAr: String,
        nowMs: Long
    ) {
        writeState(id, state(id).recordFailure(kind, errorAr, nowMs))
    }

    /** لقطات عرض كل المزوّدات بترتيب السلسلة. */
    fun uiStates(nowMs: Long = System.currentTimeMillis()):
        List<ProviderUiState> = configs().map { config ->
        val state = state(config.id)
        ProviderUiState(
            config = config,
            status = FreeProviders.statusOf(
                config, hasKey(config.id), state, nowMs
            ),
            maskedKey = maskedKey(config.id),
            state = state
        )
    }

    /** هل يوجد احتياطي جاهز للتجربة الآن؟ */
    fun hasReadyProvider(nowMs: Long): Boolean =
        FreeProviders.readyChain(
            configs(), ::hasKey, ::state, nowMs
        ).isNotEmpty()

    // ---------- تهدئة الأساسي Gemini ----------

    fun geminiCooldownUntilMs(): Long =
        prefs.getLong(KEY_GEMINI_COOLDOWN, 0L)

    fun setGeminiCooldown(untilMs: Long) {
        prefs.edit {
            putLong(KEY_GEMINI_COOLDOWN, untilMs)
        }
    }

    fun clearGeminiCooldown() {
        prefs.edit {
            remove(KEY_GEMINI_COOLDOWN)
        }
    }

    // ---------- شفافية حصة Gemini (1.1.13) ----------
    // أعداد وطوابع فقط في ملف المزوّدات نفسه: خارج النسخ
    // الاحتياطي، وتشملها «حذف كل بياناتي» مع الملف كله.

    /** نفاد حصة Gemini مسجل مع بدء تهدئته. */
    fun recordGeminiQuota(nowMs: Long) {
        prefs.edit {
            putLong(KEY_GEMINI_LAST_QUOTA, nowMs)
        }
    }

    /**
     * نداء منطقي أكمله Gemini اليوم — يُستدعى مرة واحدة
     * لكل نداء من مستمع عدّاد الاستهلاك، فلا عدّ مزدوج.
     */
    fun recordGeminiLogicalCall(nowMs: Long) {
        val today = com.example.data.ai.ModelUsageDaily
            .dayStartMs(nowMs)
        val sameDay = prefs.getLong(KEY_GEMINI_CALLS_DAY, 0L) ==
            today
        prefs.edit {
            putLong(KEY_GEMINI_CALLS_DAY, today)
            putInt(
                KEY_GEMINI_CALLS_TODAY,
                if (sameDay) {
                    prefs.getInt(KEY_GEMINI_CALLS_TODAY, 0) + 1
                } else {
                    1
                }
            )
        }
    }

    fun geminiQuotaState(nowMs: Long): GeminiQuotaState {
        val today = com.example.data.ai.ModelUsageDaily
            .dayStartMs(nowMs)
        return GeminiQuotaState(
            callsToday = if (
                prefs.getLong(KEY_GEMINI_CALLS_DAY, 0L) == today
            ) {
                prefs.getInt(KEY_GEMINI_CALLS_TODAY, 0)
            } else {
                0
            },
            lastQuotaMs = prefs.getLong(KEY_GEMINI_LAST_QUOTA, 0L),
            cooldownUntilMs = geminiCooldownUntilMs()
        )
    }

    // ---------- تخزين داخلي ----------

    private fun savedConfigs(): List<FreeProviderConfig> {
        val raw = prefs.getString(KEY_CONFIGS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val obj = array.optJSONObject(index) ?: return@mapNotNull null
                val id = obj.optString("id")
                if (id.isBlank()) return@mapNotNull null
                FreeProviderConfig(
                    id = id,
                    nameAr = obj.optString("name"),
                    baseUrl = obj.optString("baseUrl"),
                    model = obj.optString("model"),
                    preset = FreeProviders.PRESETS.any { it.id == id },
                    enabled = obj.optBoolean("enabled", true),
                    keyPageUrl = obj.optString("keyPageUrl")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun writeConfigs(configs: List<FreeProviderConfig>) {
        val array = JSONArray()
        configs.forEach { config ->
            array.put(
                JSONObject()
                    .put("id", config.id)
                    .put("name", config.nameAr)
                    .put("baseUrl", config.baseUrl)
                    .put("model", config.model)
                    .put("enabled", config.enabled)
                    .put("keyPageUrl", config.keyPageUrl)
            )
        }
        prefs.edit {
            putString(KEY_CONFIGS, array.toString())
        }
    }

    private fun readKeys(): Map<String, String> {
        val raw = prefs.getString(KEY_KEYS, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            obj.keys().asSequence()
                .associateWith { obj.optString(it) }
                .filterValues { it.isNotBlank() }
        }.getOrDefault(emptyMap())
    }

    private fun readStates(): Map<String, ProviderRuntimeState> {
        val raw = prefs.getString(KEY_STATES, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            obj.keys().asSequence().associateWith { id ->
                val state = obj.optJSONObject(id) ?: JSONObject()
                ProviderRuntimeState(
                    cooldownUntilMs = state.optLong("cooldownUntilMs"),
                    authError = state.optBoolean("authError"),
                    lastSuccessMs = state.optLong("lastSuccessMs"),
                    lastFailureMs = state.optLong("lastFailureMs"),
                    lastErrorAr = state.optString("lastErrorAr"),
                    calls = state.optInt("calls"),
                    callsWithTokens = state.optInt("callsWithTokens"),
                    promptTokens = state.optLong("promptTokens"),
                    candidatesTokens = state.optLong("candidatesTokens"),
                    totalTokens = state.optLong("totalTokens"),
                    attemptsToday = state.optInt("attemptsToday"),
                    attemptsDayStartMs =
                        state.optLong("attemptsDayStartMs"),
                    lastQuotaMs = state.optLong("lastQuotaMs")
                )
            }
        }.getOrDefault(emptyMap())
    }

    private fun writeStates(states: Map<String, ProviderRuntimeState>) {
        val obj = JSONObject()
        states.forEach { (id, state) ->
            obj.put(
                id,
                JSONObject()
                    .put("cooldownUntilMs", state.cooldownUntilMs)
                    .put("authError", state.authError)
                    .put("lastSuccessMs", state.lastSuccessMs)
                    .put("lastFailureMs", state.lastFailureMs)
                    .put("lastErrorAr", state.lastErrorAr)
                    .put("calls", state.calls)
                    .put("callsWithTokens", state.callsWithTokens)
                    .put("promptTokens", state.promptTokens)
                    .put("candidatesTokens", state.candidatesTokens)
                    .put("totalTokens", state.totalTokens)
                    .put("attemptsToday", state.attemptsToday)
                    .put(
                        "attemptsDayStartMs",
                        state.attemptsDayStartMs
                    )
                    .put("lastQuotaMs", state.lastQuotaMs)
            )
        }
        prefs.edit {
            putString(KEY_STATES, obj.toString())
        }
    }

    private fun writeState(id: String, state: ProviderRuntimeState) {
        writeStates(readStates() + (id to state))
    }

    companion object {
        /**
         * ملف خاص خارج قائمة سماح النسخ الاحتياطي عمدًا:
         * مفاتيح علي المشفرة وحالات مزوّداته لا تخرج أبدًا.
         */
        const val PREFS = "wakeel_free_providers"
        private const val KEY_CONFIGS = "configs"
        private const val KEY_KEYS = "keys_encrypted"
        private const val KEY_STATES = "states"
        private const val KEY_GEMINI_COOLDOWN = "gemini_cooldown_until"
        private const val KEY_GEMINI_LAST_QUOTA =
            "gemini_last_quota_ms"
        private const val KEY_GEMINI_CALLS_TODAY =
            "gemini_calls_today"
        private const val KEY_GEMINI_CALLS_DAY =
            "gemini_calls_day_start"
    }
}
