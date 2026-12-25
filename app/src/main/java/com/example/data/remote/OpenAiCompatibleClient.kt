package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class OpenAiChatResult(
    val text: String,
    val modelUsed: String
)

class OpenAiCompatibleClient {
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun streamChatCompletion(
        baseUrl: String,
        apiKey: String,
        model: String,
        historyPairs: List<Pair<String, String>>,
        userPrompt: String,
        customInstructions: String,
        onChunk: (String) -> Unit
    ): OpenAiChatResult = withContext(Dispatchers.IO) {
        val cleanBase = baseUrl.trim().trimEnd('/')
        if (cleanBase.isBlank()) {
            throw IllegalArgumentException("Custom API Base URL is empty. Configure it in Settings.")
        }
        val cleanModel = model.trim()
        if (cleanModel.isBlank()) {
            throw IllegalArgumentException("Custom API Model ID is empty. Configure it in Settings.")
        }
        val endpoint = if (cleanBase.endsWith("/chat/completions")) {
            cleanBase
        } else {
            "$cleanBase/chat/completions"
        }

        val messagesArray = JSONArray()
        val systemText = buildString {
            append("You are Chimera, an autonomous technical engineering console. Be direct, zero-filler, and precise.")
            if (customInstructions.isNotBlank()) {
                append("\n\n")
                append(customInstructions)
            }
        }
        messagesArray.put(JSONObject().put("role", "system").put("content", systemText))
        historyPairs.takeLast(14).forEach { (role, content) ->
            if (content.isNotBlank()) {
                val mapped = if (role == "user") "user" else "assistant"
                messagesArray.put(JSONObject().put("role", mapped).put("content", content))
            }
        }
        messagesArray.put(JSONObject().put("role", "user").put("content", userPrompt))

        val payload = JSONObject()
            .put("model", cleanModel)
            .put("messages", messagesArray)
            .put("stream", true)

        val requestBuilder = Request.Builder()
            .url(endpoint)
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream, application/json")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))

        if (apiKey.isNotBlank()) {
            requestBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
        }

        httpClient.newCall(requestBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                val errBody = response.body?.string()?.take(320).orEmpty()
                throw IOException("Endpoint HTTP ${response.code}: ${errBody.ifBlank { response.message }}")
            }

            val body = response.body ?: throw IOException("Empty response body from custom endpoint.")
            val contentType = response.header("Content-Type").orEmpty().lowercase()

            if (!contentType.contains("text/event-stream")) {
                val raw = body.string()
                val json = JSONObject(raw)
                val text = json.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content", "")
                    .orEmpty()
                if (text.isNotBlank()) {
                    onChunk(text)
                }
                return@withContext OpenAiChatResult(text = text, modelUsed = cleanModel)
            }

            val accumulated = StringBuilder()
            val reader = body.charStream().buffered()
            var line = reader.readLine()
            while (line != null) {
                currentCoroutineContext().ensureActive()
                val trimmed = line.trim()
                if (trimmed.startsWith("data:")) {
                    val data = trimmed.removePrefix("data:").trim()
                    if (data == "[DONE]") break
                    if (data.startsWith("{")) {
                        try {
                            val obj = JSONObject(data)
                            val delta = obj.optJSONArray("choices")
                                ?.optJSONObject(0)
                                ?.optJSONObject("delta")
                                ?.optString("content", "")
                                .orEmpty()
                            if (delta.isNotEmpty()) {
                                accumulated.append(delta)
                                onChunk(accumulated.toString())
                            }
                        } catch (_: Exception) {
                            // Ignore keep-alive or partial metadata chunks
                        }
                    }
                }
                line = reader.readLine()
            }
            OpenAiChatResult(text = accumulated.toString(), modelUsed = cleanModel)
        }
    }
}
