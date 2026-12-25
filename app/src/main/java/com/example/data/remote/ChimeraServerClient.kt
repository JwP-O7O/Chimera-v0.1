package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class ChimeraHealthStatus(
    val ok: Boolean,
    val provider: String,
    val model: String,
    val routeMode: String,
    val rssMb: Double,
    val maxRssMb: Double,
    val authRequired: Boolean,
    val error: String? = null
)

data class RemoteChecklistStep(
    val title: String,
    val status: String
)

data class RemoteEventRecord(
    val eventType: String,
    val title: String,
    val detail: String,
    val status: String,
    val evidenceId: String,
    val checklistUpdate: List<RemoteChecklistStep>? = null
)

data class RemoteChatTurnResponse(
    val turnId: String,
    val answer: String,
    val provider: String,
    val model: String,
    val evidenceIds: List<String>,
    val checklist: List<RemoteChecklistStep>,
    val toolCallsCount: Int
)

data class RemoteEvidenceRecord(
    val evidenceId: String,
    val summary: String,
    val payloadPreview: String
)

data class RemoteArtifactRecord(
    val name: String,
    val content: String,
    val evidenceId: String
)

data class RemoteMemoryFact(
    val key: String,
    val value: String,
    val provenance: String
)

class ChimeraServerClient {
    private val jsonClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val sseClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private fun normalizeBase(baseUrl: String): String {
        val clean = baseUrl.trim().trimEnd('/')
        if (clean.isBlank()) throw IllegalArgumentException("Chimera Server URL is empty.")
        return clean
    }

    private fun Request.Builder.withAuth(token: String): Request.Builder {
        if (token.isNotBlank()) {
            header("Authorization", "Bearer ${token.trim()}")
        }
        return this
    }

    suspend fun fetchHealth(baseUrl: String, token: String): ChimeraHealthStatus =
        withContext(Dispatchers.IO) {
            val url = "${normalizeBase(baseUrl)}/api/health"
            val req = Request.Builder().url(url).get().withAuth(token).build()
            jsonClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = if (raw.startsWith("{")) JSONObject(raw) else JSONObject()
                if (!resp.isSuccessful && !json.has("ok")) {
                    throw IOException("Chimera server HTTP ${resp.code}: ${resp.message}")
                }
                ChimeraHealthStatus(
                    ok = json.optBoolean("ok", resp.isSuccessful),
                    provider = json.optString("provider", "unknown"),
                    model = json.optString("model", "unknown"),
                    routeMode = json.optString("route_mode", "auto"),
                    rssMb = json.optDouble("rss_mb", 0.0),
                    maxRssMb = json.optDouble("max_rss_mb", 250.0),
                    authRequired = json.optBoolean("auth_required", false),
                    error = json.optString("error", "").ifBlank { null }
                )
            }
        }

    suspend fun sendChat(
        baseUrl: String,
        token: String,
        prompt: String
    ): RemoteChatTurnResponse = withContext(Dispatchers.IO) {
        val url = "${normalizeBase(baseUrl)}/api/chat"
        val body = JSONObject().put("prompt", prompt).toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        val req = Request.Builder().url(url).post(body).withAuth(token).build()
        jsonClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            val json = if (raw.startsWith("{")) JSONObject(raw) else JSONObject()
            if (!resp.isSuccessful || !json.optBoolean("ok", false)) {
                val err = json.optString("error", "HTTP ${resp.code}: ${resp.message}")
                throw IOException(err)
            }
            val evidenceArr = json.optJSONArray("evidence_ids")
            val evidenceIds = buildList {
                if (evidenceArr != null) {
                    for (i in 0 until evidenceArr.length()) {
                        val id = evidenceArr.optString(i, "")
                        if (id.isNotBlank()) add(id)
                    }
                }
            }
            val checklistArr = json.optJSONArray("checklist")
            val checklist = parseChecklistArray(checklistArr)
            RemoteChatTurnResponse(
                turnId = json.optString("turn_id", "remote_turn"),
                answer = json.optString("answer", json.optString("output", "")),
                provider = json.optString("provider", "chimera"),
                model = json.optString("model", "remote"),
                evidenceIds = evidenceIds,
                checklist = checklist,
                toolCallsCount = json.optInt("tool_calls_count", 0)
            )
        }
    }

    suspend fun resetRemoteChat(baseUrl: String, token: String) = withContext(Dispatchers.IO) {
        val url = "${normalizeBase(baseUrl)}/api/chat/reset"
        val body = "{}".toRequestBody("application/json; charset=utf-8".toMediaType())
        val req = Request.Builder().url(url).post(body).withAuth(token).build()
        jsonClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Reset failed with HTTP ${resp.code}")
            }
        }
    }

    suspend fun pushInstructions(baseUrl: String, token: String, instructions: String) =
        withContext(Dispatchers.IO) {
            val url = "${normalizeBase(baseUrl)}/api/instructions"
            val body = JSONObject().put("instructions", instructions).toString()
                .toRequestBody("application/json; charset=utf-8".toMediaType())
            val req = Request.Builder().url(url).post(body).withAuth(token).build()
            jsonClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Failed to sync instructions (HTTP ${resp.code})")
                }
            }
        }

    suspend fun fetchChecklist(baseUrl: String, token: String): List<RemoteChecklistStep> =
        withContext(Dispatchers.IO) {
            val url = "${normalizeBase(baseUrl)}/api/checklist"
            val req = Request.Builder().url(url).get().withAuth(token).build()
            jsonClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Checklist HTTP ${resp.code}")
                val json = JSONObject(resp.body?.string().orEmpty())
                parseChecklistArray(json.optJSONArray("steps"))
            }
        }

    suspend fun fetchEventsHistory(baseUrl: String, token: String): List<RemoteEventRecord> =
        withContext(Dispatchers.IO) {
            val url = "${normalizeBase(baseUrl)}/api/events/history"
            val req = Request.Builder().url(url).get().withAuth(token).build()
            jsonClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Events HTTP ${resp.code}")
                val json = JSONObject(resp.body?.string().orEmpty())
                val arr = json.optJSONArray("events") ?: return@withContext emptyList()
                buildList {
                    for (i in 0 until arr.length()) {
                        val ev = arr.optJSONObject(i) ?: continue
                        val type = ev.optString("type", "event")
                        val data = ev.optJSONObject("data") ?: ev
                        add(parseEventObject(type, data))
                    }
                }
            }
        }

    suspend fun fetchChatHistory(baseUrl: String, token: String): List<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            val url = "${normalizeBase(baseUrl)}/api/chat/history"
            val req = Request.Builder().url(url).get().withAuth(token).build()
            jsonClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Chat history HTTP ${resp.code}")
                val json = JSONObject(resp.body?.string().orEmpty())
                val msgs = json.optJSONArray("messages") ?: return@withContext emptyList()
                buildList {
                    for (i in 0 until msgs.length()) {
                        val m = msgs.optJSONObject(i) ?: continue
                        val role = m.optString("role", "")
                        val content = m.optString("content", "")
                        if ((role == "user" || role == "assistant") && content.isNotBlank()) {
                            add(role to content)
                        }
                    }
                }
            }
        }

    suspend fun fetchEvidence(baseUrl: String, token: String): List<RemoteEvidenceRecord> =
        withContext(Dispatchers.IO) {
            val url = "${normalizeBase(baseUrl)}/api/evidence"
            val req = Request.Builder().url(url).get().withAuth(token).build()
            jsonClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Evidence HTTP ${resp.code}")
                val json = JSONObject(resp.body?.string().orEmpty())
                val arr = json.optJSONArray("evidence") ?: return@withContext emptyList()
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val evId = obj.optString("evidence_id", "").trim()
                        if (evId.isEmpty()) continue
                        val tool = obj.optString("tool_name", obj.optString("source", "remote"))
                        val summary = obj.optString("summary", "Remote evidence · $tool")
                        val preview = obj.optString("preview", obj.toString(2)).take(1200)
                        add(RemoteEvidenceRecord(evId, summary, preview))
                    }
                }
            }
        }

    suspend fun fetchArtifacts(baseUrl: String, token: String): List<RemoteArtifactRecord> =
        withContext(Dispatchers.IO) {
            val cleanBase = normalizeBase(baseUrl)
            val listReq = Request.Builder().url("$cleanBase/api/artifacts").get().withAuth(token).build()
            val names = jsonClient.newCall(listReq).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Artifacts HTTP ${resp.code}")
                val json = JSONObject(resp.body?.string().orEmpty())
                val arr = json.optJSONArray("artifacts") ?: return@withContext emptyList()
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val name = obj.optString("name", "").trim()
                        if (name.isNotEmpty()) add(name)
                    }
                }
            }
            names.take(20).mapNotNull { name ->
                runCatching {
                    val encoded = URLEncoder.encode(name, "UTF-8").replace("+", "%20")
                    val req = Request.Builder().url("$cleanBase/api/artifacts/$encoded").get().withAuth(token).build()
                    jsonClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        val obj = JSONObject(resp.body?.string().orEmpty())
                        RemoteArtifactRecord(
                            name = obj.optString("name", name),
                            content = obj.optString("content", ""),
                            evidenceId = obj.optString("evidence_id", obj.optString("sha256", ""))
                        )
                    }
                }.getOrNull()
            }
        }

    suspend fun fetchMemoryFacts(baseUrl: String, token: String): List<RemoteMemoryFact> =
        withContext(Dispatchers.IO) {
            val url = "${normalizeBase(baseUrl)}/api/memory"
            val req = Request.Builder().url(url).get().withAuth(token).build()
            jsonClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Memory HTTP ${resp.code}")
                val json = JSONObject(resp.body?.string().orEmpty())
                val arr = json.optJSONArray("facts") ?: return@withContext emptyList()
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val k = obj.optString("key", obj.optString("fact_key", "")).trim()
                        val v = obj.optString("value", obj.optString("fact_value", "")).trim()
                        val prov = obj.optString("provenance", "remote_sync").trim()
                        if (k.isNotEmpty() && v.isNotEmpty()) {
                            add(RemoteMemoryFact(k, v, prov))
                        }
                    }
                }
            }
        }

    suspend fun pushMemoryFact(baseUrl: String, token: String, key: String, value: String) =
        withContext(Dispatchers.IO) {
            val url = "${normalizeBase(baseUrl)}/api/memory"
            val body = JSONObject().put("key", key).put("value", value).toString()
                .toRequestBody("application/json; charset=utf-8".toMediaType())
            val req = Request.Builder().url(url).post(body).withAuth(token).build()
            jsonClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Memory push HTTP ${resp.code}")
                }
            }
        }

    suspend fun streamEvents(
        baseUrl: String,
        token: String,
        onConnected: () -> Unit,
        onEvent: suspend (RemoteEventRecord) -> Unit
    ) = withContext(Dispatchers.IO) {
        val cleanBase = normalizeBase(baseUrl)
        val url = if (token.isNotBlank()) {
            "$cleanBase/api/events?token=${URLEncoder.encode(token.trim(), "UTF-8")}"
        } else {
            "$cleanBase/api/events"
        }
        val req = Request.Builder()
            .url(url)
            .header("Accept", "text/event-stream")
            .withAuth(token)
            .build()

        val call = sseClient.newCall(req)
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("SSE HTTP ${resp.code}: ${resp.message}")
                }
                onConnected()
                val reader = resp.body?.charStream()?.buffered() ?: return@withContext
                var currentEventType = "message"
                val dataBuffer = StringBuilder()

                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = reader.readLine() ?: break
                    when {
                        line.startsWith("event:") -> {
                            currentEventType = line.removePrefix("event:").trim()
                        }
                        line.startsWith("data:") -> {
                            if (dataBuffer.isNotEmpty()) dataBuffer.append('\n')
                            dataBuffer.append(line.removePrefix("data:").trim())
                        }
                        line.isBlank() -> {
                            if (dataBuffer.isNotEmpty()) {
                                val rawData = dataBuffer.toString()
                                dataBuffer.clear()
                                val obj = runCatching { JSONObject(rawData) }.getOrNull()
                                if (obj != null) {
                                    val parsed = parseEventObject(currentEventType, obj)
                                    onEvent(parsed)
                                }
                                currentEventType = "message"
                            }
                        }
                    }
                }
            }
        } finally {
            call.cancel()
        }
    }

    private fun parseChecklistArray(arr: org.json.JSONArray?): List<RemoteChecklistStep> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val title = obj.optString("title", "").trim()
                val status = obj.optString("status", "pending").trim().lowercase()
                if (title.isNotEmpty()) {
                    add(RemoteChecklistStep(title = title, status = status))
                }
            }
        }
    }

    private fun parseEventObject(type: String, data: JSONObject): RemoteEventRecord {
        val effectiveType = data.optString("type", type).ifBlank { type }
        val toolName = data.optString("tool", data.optString("name", ""))
        val evidenceId = data.optString("evidence_id", "")
        val errorText = data.optString("error", "")
        val checklistSteps = if (effectiveType == "steps_updated") {
            parseChecklistArray(data.optJSONArray("steps"))
        } else {
            null
        }

        val title = when {
            toolName.isNotBlank() -> "$effectiveType · $toolName"
            effectiveType == "steps_updated" -> "Checklist updated (${checklistSteps?.size ?: 0} steps)"
            effectiveType == "chat_error" -> "Remote turn error"
            else -> effectiveType.replace('_', ' ').replaceFirstChar { it.uppercase() }
        }
        val status = when {
            errorText.isNotBlank() || effectiveType.contains("error") -> "error"
            effectiveType.contains("start") || effectiveType == "tool_call" -> "running"
            else -> "done"
        }
        val detail = when {
            errorText.isNotBlank() -> errorText
            else -> data.toString(2).take(1200)
        }
        return RemoteEventRecord(
            eventType = effectiveType,
            title = title,
            detail = detail,
            status = status,
            evidenceId = evidenceId,
            checklistUpdate = checklistSteps
        )
    }
}
