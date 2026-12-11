package com.example.providers

import com.example.data.ai.ModelTokenUsage
import com.example.security.SensitiveDataScrubber
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * عميل مزوّد نصي OpenAI-compatible (1.0.71): POST
 * ‏{baseUrl}/chat/completions بمفتاح علي في ترويسة
 * Authorization لحظة النداء فقط — لا يُسجَّل ولا يُعرض.
 *
 * قابل للاستبدال: الاختبارات ببدائل وهمية، والنداء الحي
 * لمزوّد جديد يحتاج تحقق علي بمفتاحه على هاتفه (لا شبكة
 * حقيقية لمزوّدين خارجيين من آلة البناء).
 */
interface ProviderChatClient {
    suspend fun chat(
        config: FreeProviderConfig,
        apiKey: String,
        systemAr: String,
        userPrompt: String,
        maxOutputTokens: Int = 2048
    ): ProviderReply
}

class OpenAiCompatibleClient(
    private val connectTimeoutMs: Int = 15_000,
    private val readTimeoutMs: Int = 45_000
) : ProviderChatClient {

    override suspend fun chat(
        config: FreeProviderConfig,
        apiKey: String,
        systemAr: String,
        userPrompt: String,
        maxOutputTokens: Int
    ): ProviderReply = withContext(Dispatchers.IO) {
        val url = try {
            URL(
                FreeProviders.normalizeBaseUrl(config.baseUrl) +
                    "/chat/completions"
            )
        } catch (e: java.net.MalformedURLException) {
            throw ProviderCallException(
                kind = ProviderErrorKind.PERMANENT,
                providerNameAr = config.nameAr,
                httpStatus = null,
                messageAr = FreeProviders.diagnosis(
                    ProviderDiagnosisKind.BAD_URL, config.nameAr
                ).messageAr(),
                diagnosisKind = ProviderDiagnosisKind.BAD_URL
            )
        }
        val body = JSONObject()
            .put("model", config.model)
            .put("temperature", 0)
            .put("max_tokens", maxOutputTokens)
            .put(
                "messages",
                JSONArray()
                    .put(
                        JSONObject()
                            .put("role", "system")
                            .put("content", systemAr)
                    )
                    .put(
                        JSONObject()
                            .put("role", "user")
                            .put("content", userPrompt)
                    )
            )
            .toString()

        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $apiKey")
            // تعريف صادق بالتطبيق عند المزوّدات التي تطلبه
            // (OpenRouter يفضّله) — بلا أي بيانات عن علي.
            setRequestProperty("X-Title", "Wakeel Phone Agent")
        }
        try {
            connection.outputStream.use { stream ->
                stream.write(body.toByteArray(Charsets.UTF_8))
            }
            val status = connection.responseCode
            val responseText = runCatching {
                val stream = if (status in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }
                stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    .orEmpty()
            }.getOrDefault("")

            if (status !in 200..299) {
                val kind = FreeProviders.classifyHttp(status, responseText)
                // تشخيص دقيق من الرمز وكلمات الرد فقط —
                // الجسم الخام لا يُعرض ولا يُحفظ أبدًا.
                val diagnosisKind = FreeProviders
                    .diagnoseHttpKind(status, responseText)
                throw ProviderCallException(
                    kind = kind,
                    providerNameAr = config.nameAr,
                    httpStatus = status,
                    messageAr = SensitiveDataScrubber.scrub(
                        FreeProviders.diagnosis(
                            diagnosisKind, config.nameAr, config.model
                        ).messageAr() + " (HTTP $status)."
                    ),
                    diagnosisKind = diagnosisKind
                )
            }
            parseReply(config, responseText)
        } catch (e: ProviderCallException) {
            throw e
        } catch (e: IOException) {
            // مضيف لا يُحلّ: عنوان خاطئ غالبًا أو DNS؛ غيره
            // شبكة/مهلة مؤقتة يبدّل الموجه ولا يلوم المفتاح.
            val diagnosisKind =
                if (e is java.net.UnknownHostException) {
                    ProviderDiagnosisKind.BAD_URL
                } else {
                    ProviderDiagnosisKind.NETWORK
                }
            throw ProviderCallException(
                kind = ProviderErrorKind.TRANSIENT,
                providerNameAr = config.nameAr,
                httpStatus = null,
                messageAr = FreeProviders.diagnosis(
                    diagnosisKind, config.nameAr, config.model
                ).messageAr(),
                diagnosisKind = diagnosisKind
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun parseReply(
        config: FreeProviderConfig,
        responseText: String
    ): ProviderReply {
        val root = runCatching { JSONObject(responseText) }.getOrNull()
            ?: throw ProviderCallException(
                ProviderErrorKind.PERMANENT,
                config.nameAr,
                null,
                "ردّ مزوّد ${config.nameAr} بصيغة غير مفهومة."
            )
        val content = root.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            .orEmpty()
            .trim()
        if (content.isBlank()) {
            throw ProviderCallException(
                ProviderErrorKind.TRANSIENT,
                config.nameAr,
                null,
                "ردّ مزوّد ${config.nameAr} فارغًا — محاولة أخرى لاحقًا."
            )
        }
        val usage = root.optJSONObject("usage")
        val tokens = usage?.let {
            val prompt = it.optInt("prompt_tokens", -1)
            val total = it.optInt("total_tokens", -1)
            if (prompt < 0 || total < 0) {
                null
            } else {
                ModelTokenUsage(
                    promptTokens = prompt,
                    candidatesTokens = it
                        .optInt("completion_tokens", -1)
                        .takeIf { value -> value >= 0 },
                    totalTokens = total
                )
            }
        }
        return ProviderReply(
            providerId = config.id,
            providerNameAr = config.nameAr,
            model = root.optString("model").ifBlank { config.model },
            text = content,
            tokens = tokens
        )
    }

}
