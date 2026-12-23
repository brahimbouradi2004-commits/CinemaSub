package com.cinemasub.livetranslate.translate

import com.cinemasub.livetranslate.model.SmartTranslationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.ArrayDeque

class SmartContextTranslator(
    private val httpClient: OkHttpClient
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val recentLines = ArrayDeque<Pair<String, String>>(6)

    private fun buildSystemPrompt(styleHint: String): String {
        val hintLine = if (styleHint.isNotBlank()) "السياق: $styleHint." else ""
        return """أنت مترجم أفلام ومسلسلات محترف إلى العربية الفصحى المعاصرة الطبيعية والسلسة.
$hintLine
القواعد الصارمة:
1. افهم السياق والتعابير الاصطلاحية واللهجات العامية، وقدم ترجمة طبيعية كما تظهر في الترجمات السينمائية الاحترافية وليست ترجمة حرفية.
2. حافظ على قصر الجملة ووضوحها لتناسب سطرين أسفل الشاشة.
3. أرجع الترجمة العربية فقط دون أي شرح أو علامات تنصيص أو نصوص إضافية."""
    }

    private fun buildUserPrompt(currentLine: String, sourceLang: String): String {
        val sb = StringBuilder()
        synchronized(recentLines) {
            if (recentLines.isNotEmpty()) {
                sb.append("الحوار السابق للفهم فقط:\n")
                for ((src, ar) in recentLines) {
                    sb.append("- ").append(src).append(" => ").append(ar).append('\n')
                }
                sb.append('\n')
            }
        }
        val langLabel = if (sourceLang.isNotBlank()) " ($sourceLang)" else ""
        sb.append("ترجم هذا السطر الجديد فقط").append(langLabel).append(":\n").append(currentLine)
        return sb.toString()
    }

    suspend fun translateWithContext(
        provider: SmartTranslationProvider,
        apiKey: String,
        model: String,
        baseUrl: String,
        styleHint: String,
        sourceText: String,
        sourceLang: String,
        timeoutMs: Long = 2800L
    ): Result<String> {
        if (provider == SmartTranslationProvider.NONE || apiKey.isBlank()) {
            return Result.failure(IllegalStateException("المترجم الذكي غير مفعّل"))
        }

        return try {
            withTimeout(timeoutMs) {
                val result = when (provider) {
                    SmartTranslationProvider.GEMINI -> callGemini(
                        apiKey = apiKey,
                        model = model.ifBlank { "gemini-2.0-flash" },
                        systemPrompt = buildSystemPrompt(styleHint),
                        userPrompt = buildUserPrompt(sourceText, sourceLang)
                    )
                    SmartTranslationProvider.OPENAI_COMPATIBLE -> callOpenAiCompatible(
                        apiKey = apiKey,
                        baseUrl = baseUrl.ifBlank { "https://api.openai.com/v1" },
                        model = model.ifBlank { "gpt-4o-mini" },
                        systemPrompt = buildSystemPrompt(styleHint),
                        userPrompt = buildUserPrompt(sourceText, sourceLang)
                    )
                    SmartTranslationProvider.NONE -> error("Unreachable")
                }

                val cleaned = SubtitleFormatter.cleanText(result)
                    .trim('"', '«', '»', '\'')
                if (cleaned.isNotBlank()) {
                    recordContext(sourceText, cleaned)
                    Result.success(cleaned)
                } else {
                    Result.failure(IllegalStateException("رد فارغ من نموذج الترجمة"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun testConnection(
        provider: SmartTranslationProvider,
        apiKey: String,
        model: String,
        baseUrl: String
    ): Result<String> = translateWithContext(
        provider = provider,
        apiKey = apiKey,
        model = model,
        baseUrl = baseUrl,
        styleHint = "اختبار اتصال",
        sourceText = "Break a leg tonight, you've got this!",
        sourceLang = "en",
        timeoutMs = 10000L
    )

    fun recordContext(source: String, arabic: String) {
        synchronized(recentLines) {
            if (recentLines.size >= 4) recentLines.removeFirst()
            recentLines.addLast(source.take(120) to arabic.take(120))
        }
    }

    fun clearContext() {
        synchronized(recentLines) {
            recentLines.clear()
        }
    }

    private suspend fun callGemini(
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String
    ): String = withContext(Dispatchers.IO) {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/${model.trim()}:generateContent"
        val bodyJson = buildJsonObject {
            put("systemInstruction", buildJsonObject {
                put("parts", buildJsonArray {
                    add(buildJsonObject { put("text", systemPrompt) })
                })
            })
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", userPrompt) })
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("temperature", 0.2)
                put("maxOutputTokens", 120)
            })
        }.toString()

        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey.trim())
            .post(bodyJson.toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("خطأ Gemini (${resp.code})")
            }
            val root = json.parseToJsonElement(raw).jsonObject
            root["candidates"]?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("content")?.jsonObject?.get("parts")
                ?.jsonArray?.firstOrNull()?.jsonObject?.get("text")
                ?.jsonPrimitive?.content.orEmpty()
        }
    }

    private suspend fun callOpenAiCompatible(
        apiKey: String,
        baseUrl: String,
        model: String,
        systemPrompt: String,
        userPrompt: String
    ): String = withContext(Dispatchers.IO) {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val endpoint = if (cleanBase.endsWith("/chat/completions")) cleanBase else "$cleanBase/chat/completions"

        val bodyJson = buildJsonObject {
            put("model", model.trim())
            put("temperature", 0.2)
            put("max_tokens", 120)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", systemPrompt)
                })
                add(buildJsonObject {
                    put("role", "user")
                    put("content", userPrompt)
                })
            })
        }.toString()

        val request = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer ${apiKey.trim()}")
            .post(bodyJson.toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("خطأ الخادم (${resp.code})")
            }
            val root = json.parseToJsonElement(raw).jsonObject
            root["choices"]?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("message")?.jsonObject?.get("content")
                ?.jsonPrimitive?.content.orEmpty()
        }
    }
}
