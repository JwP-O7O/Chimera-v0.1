package com.example.data.remote

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiAiClient"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class GeminiChatResult(
    val text: String,
    val modelUsed: String
)

data class GeneratedChecklistStep(
    val title: String,
    val status: String
)

class GeminiAiClient {

    private fun buildSystemPrompt(customInstructions: String): String {
        val base = """
            You are Chimera, an autonomous technical engineering console assistant.
            Core directives:
            - Zero conversational filler or pleasantries. Lead immediately with facts, code, commands, or structured steps.
            - Use crisp technical precision, markdown code fences for code/commands, and concise bullet lists.
            - Distinguish verified facts from hypotheses clearly.
        """.trimIndent()
        return if (customInstructions.isBlank()) base else "$base\n\nAdditional user directives:\n$customInstructions"
    }

    private fun createChatModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content { text(systemPrompt) }
    )

    private val checklistSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "steps" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "title" to Schema.string(description = "Short imperative step title (3-8 words)"),
                            "status" to Schema.enumeration(
                                values = listOf("pending", "in_progress", "done"),
                                description = "Current execution status of the step"
                            )
                        )
                    ),
                    description = "Ordered list of 3 to 7 concrete engineering steps"
                )
            )
        )
    }

    private fun checklistConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = checklistSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryChecklistModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = checklistConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackChecklistModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = checklistConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary, PRIMARY_MODEL) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback, FALLBACK_MODEL) }
    }

    suspend fun streamChatTurn(
        historyPairs: List<Pair<String, String>>,
        userPrompt: String,
        customInstructions: String,
        attachedBitmap: Bitmap? = null,
        onChunk: (String) -> Unit
    ): GeminiChatResult {
        val sysPrompt = buildSystemPrompt(customInstructions)
        val primary = createChatModel(PRIMARY_MODEL, ThinkingLevel.LOW, sysPrompt)
        val fallback = createChatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, sysPrompt)

        val sdkHistory: List<Content> = historyPairs
            .takeLast(16)
            .mapNotNull { (role, text) ->
                if (text.isBlank()) return@mapNotNull null
                val mappedRole = if (role == "user") "user" else "model"
                content(mappedRole) { text(text) }
            }

        val userContent = content("user") {
            if (attachedBitmap != null) {
                image(attachedBitmap)
            }
            text(userPrompt)
        }

        return runWithFallback(primary, fallback) { model, usedModel ->
            val chat = model.startChat(history = sdkHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(userContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            GeminiChatResult(text = buffer.toString(), modelUsed = usedModel)
        }
    }

    suspend fun generateChecklistPlan(goalOrContext: String): List<GeneratedChecklistStep> {
        val prompt = """
            Create an ordered 4-to-6 step technical execution checklist for this engineering task:
            $goalOrContext
            Return crisp imperative step titles (3-8 words each). Mark the first step as "in_progress" and remaining steps as "pending".
        """.trimIndent()

        val rawJson = runWithFallback(primaryChecklistModel, fallbackChecklistModel) { model, _ ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) return emptyList()
        val root = JSONObject(rawJson)
        val stepsArray = root.optJSONArray("steps") ?: return emptyList()
        val result = mutableListOf<GeneratedChecklistStep>()
        for (i in 0 until stepsArray.length()) {
            val item = stepsArray.optJSONObject(i) ?: continue
            val title = item.optString("title", "").trim()
            val status = item.optString("status", "pending").trim().lowercase()
            if (title.isNotEmpty()) {
                result.add(GeneratedChecklistStep(title = title, status = status))
            }
        }
        return result
    }
}
