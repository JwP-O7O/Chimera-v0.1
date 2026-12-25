package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.data.local.AiBackend
import com.example.data.local.ArtifactEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChecklistItemEntity
import com.example.data.local.ChecklistStatus
import com.example.data.local.ChimeraDao
import com.example.data.local.ChimeraSettings
import com.example.data.local.EvidenceRecordEntity
import com.example.data.local.ExecutionMode
import com.example.data.local.ExecutionStepEntity
import com.example.data.local.MemoryFactEntity
import com.example.data.local.SettingsStore
import com.example.data.local.ThemeMode
import com.example.data.remote.ChimeraHealthStatus
import com.example.data.remote.ChimeraServerClient
import com.example.data.remote.GeminiAiClient
import com.example.data.remote.OpenAiCompatibleClient
import com.example.data.remote.RemoteChecklistStep
import com.example.data.remote.RemoteEventRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

data class CachedAttachment(
    val filePath: String,
    val bitmap: Bitmap
)

class ChimeraRepository(
    private val appContext: Context,
    private val dao: ChimeraDao,
    private val settingsStore: SettingsStore,
    private val geminiClient: GeminiAiClient,
    private val openAiClient: OpenAiCompatibleClient,
    private val chimeraServerClient: ChimeraServerClient
) {
    val messagesFlow: Flow<List<ChatMessageEntity>> = dao.observeMessages()
    val stepsFlow: Flow<List<ExecutionStepEntity>> = dao.observeSteps()
    val checklistFlow: Flow<List<ChecklistItemEntity>> = dao.observeChecklist()
    val evidenceFlow: Flow<List<EvidenceRecordEntity>> = dao.observeEvidence()
    val artifactsFlow: Flow<List<ArtifactEntity>> = dao.observeArtifacts()
    val memoryFlow: Flow<List<MemoryFactEntity>> = dao.observeMemoryFacts()
    val settingsFlow: Flow<ChimeraSettings> = settingsStore.settingsFlow

    suspend fun currentSettings(): ChimeraSettings = settingsStore.current()
    suspend fun setThemeMode(mode: ThemeMode) = settingsStore.setThemeMode(mode)
    suspend fun setActiveBackend(backend: AiBackend) = settingsStore.setActiveBackend(backend)
    suspend fun setExecutionMode(mode: ExecutionMode) = settingsStore.setExecutionMode(mode)

    suspend fun saveCustomEndpoint(baseUrl: String, model: String, apiKey: String) =
        settingsStore.saveCustomEndpoint(baseUrl, model, apiKey)

    suspend fun saveChimeraSync(serverUrl: String, authToken: String) =
        settingsStore.saveChimeraSync(serverUrl, authToken)

    suspend fun setChimeraSseEnabled(enabled: Boolean) = settingsStore.setChimeraSseEnabled(enabled)
    suspend fun saveCustomInstructions(instructions: String) =
        settingsStore.saveCustomInstructions(instructions)

    suspend fun addChecklistItem(title: String, status: ChecklistStatus = ChecklistStatus.PENDING) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return
        val existing = dao.getChecklistSnapshot()
        dao.insertChecklistItem(
            ChecklistItemEntity(
                title = trimmed,
                status = status.wireValue,
                sortOrder = existing.size
            )
        )
    }

    suspend fun updateChecklistItemStatus(id: Long, status: ChecklistStatus) {
        dao.updateChecklistStatus(id, status.wireValue)
    }

    suspend fun cycleChecklistItem(item: ChecklistItemEntity) {
        val next = ChecklistStatus.fromWire(item.status).next()
        dao.updateChecklistStatus(item.id, next.wireValue)
    }

    suspend fun deleteChecklistItem(id: Long) = dao.deleteChecklistItem(id)
    suspend fun clearCompletedChecklist() = dao.clearCompletedChecklist()
    suspend fun clearSteps() = dao.clearSteps()
    suspend fun clearEvidence() = dao.clearEvidence()

    suspend fun saveArtifact(name: String, content: String, source: String = "local"): ArtifactEntity {
        val cleanName = name.trim().ifBlank { "report_${System.currentTimeMillis() / 1000}.md" }
        val finalName = if (cleanName.endsWith(".md") || cleanName.contains('.')) cleanName else "$cleanName.md"
        val digest = computeEvidenceId("artifact|$finalName|$content")
        val existing = dao.findArtifactByName(finalName)
        val entity = ArtifactEntity(
            id = existing?.id ?: 0,
            name = finalName,
            content = content,
            evidenceId = digest,
            source = source,
            updatedAtMs = System.currentTimeMillis()
        )
        dao.upsertArtifact(entity)
        dao.upsertEvidence(
            EvidenceRecordEntity(
                evidenceId = digest,
                summary = "Artifact saved · $finalName",
                payloadPreview = content.take(900),
                category = "artifact",
                source = source
            )
        )
        return entity
    }

    suspend fun deleteArtifact(id: Long) = dao.deleteArtifact(id)

    suspend fun saveMemoryFact(
        key: String,
        value: String,
        provenance: String = "user_direct"
    ): MemoryFactEntity {
        val cleanKey = key.trim()
        val cleanValue = value.trim()
        require(cleanKey.isNotEmpty() && cleanValue.isNotEmpty()) { "Key and value are required." }
        val quarantined = provenance.equals("untrusted_tainted", ignoreCase = true)
        val digest = computeEvidenceId("memory|$cleanKey|$cleanValue|$provenance")
        val existing = dao.findMemoryByKey(cleanKey)
        val entity = MemoryFactEntity(
            id = existing?.id ?: 0,
            factKey = cleanKey,
            factValue = cleanValue,
            provenance = provenance,
            quarantined = quarantined,
            evidenceId = digest,
            updatedAtMs = System.currentTimeMillis()
        )
        dao.upsertMemoryFact(entity)
        dao.upsertEvidence(
            EvidenceRecordEntity(
                evidenceId = digest,
                summary = "Memory fact · $cleanKey",
                payloadPreview = "$cleanKey = $cleanValue\nprovenance: $provenance",
                category = "memory",
                source = if (provenance == "remote_sync") "remote" else "local"
            )
        )
        val settings = settingsStore.current()
        if (!quarantined && settings.chimeraServerUrl.isNotBlank() && provenance == "user_direct") {
            runCatching {
                chimeraServerClient.pushMemoryFact(
                    settings.chimeraServerUrl,
                    settings.chimeraAuthToken,
                    cleanKey,
                    cleanValue
                )
            }
        }
        return entity
    }

    suspend fun deleteMemoryFact(id: Long) = dao.deleteMemoryFact(id)

    suspend fun insertSystemNote(content: String) {
        dao.insertMessage(
            ChatMessageEntity(
                role = "assistant",
                content = content,
                providerLabel = "Chimera Console",
                modelLabel = "command",
                domainTag = "console",
                source = "local"
            )
        )
    }

    suspend fun latestAssistantMessage(): ChatMessageEntity? {
        return dao.getAllMessages().lastOrNull { it.role == "assistant" }
    }

    suspend fun cacheImageAttachment(uri: Uri): CachedAttachment = withContext(Dispatchers.IO) {
        val inputStream = appContext.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to open selected image.")
        val rawBitmap = inputStream.use { BitmapFactory.decodeStream(it) }
            ?: throw IllegalStateException("Unsupported or corrupted image file.")

        // Downscale to max 1440px edge so inline multimodal payloads stay fast & well under 20MB
        val maxEdge = 1440
        val width = rawBitmap.width
        val height = rawBitmap.height
        val scaledBitmap = if (width > maxEdge || height > maxEdge) {
            val scale = maxEdge.toFloat() / maxOf(width, height).toFloat()
            val targetW = (width * scale).toInt().coerceAtLeast(1)
            val targetH = (height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(rawBitmap, targetW, targetH, true).also {
                if (it !== rawBitmap) rawBitmap.recycle()
            }
        } else {
            rawBitmap
        }

        val dir = File(appContext.filesDir, "chimera_attachments").apply { mkdirs() }
        val file = File(dir, "att_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
        FileOutputStream(file).use { out ->
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 86, out)
        }
        CachedAttachment(filePath = file.absolutePath, bitmap = scaledBitmap)
    }

    suspend fun resetConversation() {
        dao.clearMessages()
        dao.clearSteps()
        val settings = settingsStore.current()
        if (settings.activeBackend == AiBackend.CHIMERA_SERVER && settings.chimeraServerUrl.isNotBlank()) {
            runCatching {
                chimeraServerClient.resetRemoteChat(settings.chimeraServerUrl, settings.chimeraAuthToken)
            }
        }
    }

    suspend fun replaceChecklist(steps: List<RemoteChecklistStep>) {
        dao.clearChecklist()
        if (steps.isNotEmpty()) {
            val entities = steps.mapIndexed { idx, step ->
                ChecklistItemEntity(
                    title = step.title,
                    status = ChecklistStatus.fromWire(step.status).wireValue,
                    sortOrder = idx
                )
            }
            dao.insertChecklistItems(entities)
        }
    }

    suspend fun generateChecklistWithGemini(goal: String): Int {
        val turnId = "plan_${UUID.randomUUID().toString().take(8)}"
        val stepId = dao.insertStep(
            ExecutionStepEntity(
                turnId = turnId,
                eventType = "checklist_plan",
                title = "Gemini Structured Plan Synthesis",
                detail = "Goal: ${goal.take(160)}",
                status = "running"
            )
        )
        return try {
            val generated = geminiClient.generateChecklistPlan(goal)
            replaceChecklist(generated.map { RemoteChecklistStep(it.title, it.status) })
            val digest = computeEvidenceId("$turnId|${generated.joinToString { it.title }}")
            dao.updateStep(
                id = stepId,
                status = "done",
                detail = "Synthesized ${generated.size} structured steps via Schema.obj JSON.",
                evidenceId = digest
            )
            dao.upsertEvidence(
                EvidenceRecordEntity(
                    evidenceId = digest,
                    summary = "Checklist plan · ${goal.take(48)}",
                    payloadPreview = generated.mapIndexed { i, s -> "${i + 1}. [${s.status}] ${s.title}" }.joinToString("\n"),
                    category = "turn_output"
                )
            )
            generated.size
        } catch (e: Exception) {
            dao.updateStep(
                id = stepId,
                status = "error",
                detail = e.localizedMessage ?: "Checklist generation failed.",
                evidenceId = ""
            )
            throw e
        }
    }

    suspend fun executeChatTurn(
        prompt: String,
        attachment: CachedAttachment? = null,
        onActiveStepChanged: (String) -> Unit,
        onStreamChunk: (String) -> Unit
    ) {
        val settings = settingsStore.current()
        val turnId = "turn_${UUID.randomUUID().toString().take(8)}"
        val effectivePrompt = prompt.ifBlank { "Analyze this screenshot in technical detail." }
        val domain = if (attachment != null) "vision" else classifyDomain(effectivePrompt)
        val historyBefore = dao.getAllMessages().map { it.role to it.content }

        dao.insertMessage(
            ChatMessageEntity(
                role = "user",
                content = effectivePrompt,
                domainTag = domain,
                source = if (settings.activeBackend == AiBackend.CHIMERA_SERVER) "remote" else "local",
                attachmentPath = attachment?.filePath.orEmpty()
            )
        )

        // Gate G0: Layer 1 Ingress & AutoTune
        onActiveStepChanged("G0 · Ingress AutoTune ($domain)")
        dao.insertStep(
            ExecutionStepEntity(
                turnId = turnId,
                eventType = "gate_g0",
                title = "G0 Ingress · Domain: $domain",
                detail = buildString {
                    append("Prompt length: ${effectivePrompt.length} chars | Mode: ${settings.executionMode.label}")
                    if (attachment != null) {
                        append("\nVision attachment: ${attachment.bitmap.width}x${attachment.bitmap.height} JPEG")
                    }
                },
                status = "done"
            )
        )

        // Gate G1: Context & Frozen Prefix
        onActiveStepChanged("G1 · Context Assembly (${historyBefore.size} msgs)")
        dao.insertStep(
            ExecutionStepEntity(
                turnId = turnId,
                eventType = "gate_g1",
                title = "G1 Context · ${historyBefore.size} historical turns",
                detail = "Engine: ${if (attachment != null) "Built-in Gemini Vision" else settings.activeBackend.label}",
                status = "done"
            )
        )

        val useGeminiVision = attachment != null
        val execStepId = dao.insertStep(
            ExecutionStepEntity(
                turnId = turnId,
                eventType = if (useGeminiVision) "vision_analysis" else "llm_execution",
                title = if (useGeminiVision) {
                    "L3 Vision · Gemini 4 Multimodal"
                } else {
                    "L3 Execution · ${settings.activeBackend.shortBadge}"
                },
                detail = "Dispatching streaming request…",
                status = "running"
            )
        )

        try {
            val replyText: String
            val providerLabel: String
            val modelLabel: String
            val evidenceId: String
            val sourceTag: String

            if (useGeminiVision || settings.activeBackend == AiBackend.GEMINI) {
                onActiveStepChanged(if (useGeminiVision) "L3 · Analyzing image with Gemini 4" else "L3 · Streaming Gemini 4 Hydrogen")
                val res = geminiClient.streamChatTurn(
                    historyPairs = historyBefore,
                    userPrompt = effectivePrompt,
                    customInstructions = settings.customInstructions,
                    attachedBitmap = attachment?.bitmap,
                    onChunk = onStreamChunk
                )
                replyText = res.text.ifBlank { "Model returned an empty response." }
                providerLabel = if (useGeminiVision) "Gemini Vision" else "Firebase AI Logic"
                modelLabel = res.modelUsed
                evidenceId = computeEvidenceId("$turnId|$effectivePrompt|$replyText")
                sourceTag = "local"
            } else if (settings.activeBackend == AiBackend.CUSTOM_OPENAI) {
                onActiveStepChanged("L3 · Streaming ${settings.customModel}")
                val res = openAiClient.streamChatCompletion(
                    baseUrl = settings.customBaseUrl,
                    apiKey = settings.customApiKey,
                    model = settings.customModel,
                    historyPairs = historyBefore,
                    userPrompt = effectivePrompt,
                    customInstructions = settings.customInstructions,
                    onChunk = onStreamChunk
                )
                replyText = res.text.ifBlank { "Endpoint returned an empty response." }
                providerLabel = "Custom API"
                modelLabel = res.modelUsed
                evidenceId = computeEvidenceId("$turnId|$effectivePrompt|$replyText")
                sourceTag = "local"
            } else {
                onActiveStepChanged("L3 · Dispatching to Chimera Node")
                val res = chimeraServerClient.sendChat(
                    baseUrl = settings.chimeraServerUrl,
                    token = settings.chimeraAuthToken,
                    prompt = effectivePrompt
                )
                replyText = res.answer.ifBlank { "Chimera node returned an empty response." }
                onStreamChunk(replyText)
                providerLabel = "Chimera · ${res.provider}"
                modelLabel = res.model
                evidenceId = res.evidenceIds.firstOrNull() ?: computeEvidenceId("$turnId|$replyText")
                sourceTag = "remote"
                if (res.checklist.isNotEmpty()) {
                    replaceChecklist(res.checklist)
                }
                if (res.toolCallsCount > 0) {
                    dao.insertStep(
                        ExecutionStepEntity(
                            turnId = turnId,
                            eventType = "tool_call",
                            title = "L5 Remote Tool Calls (${res.toolCallsCount})",
                            detail = "Executed on remote Chimera server with ${res.evidenceIds.size} evidence bundles.",
                            status = "done",
                            evidenceId = evidenceId,
                            source = "remote"
                        )
                    )
                }
            }

            dao.updateStep(
                id = execStepId,
                status = "done",
                detail = "Completed via $providerLabel ($modelLabel) · ${replyText.length} chars",
                evidenceId = evidenceId
            )

            // Gate G3: Evidence Seal + persist into Vault
            onActiveStepChanged("G3 · Sealing SHA-256 Evidence")
            dao.insertStep(
                ExecutionStepEntity(
                    turnId = turnId,
                    eventType = "evidence_seal",
                    title = "G3 Evidence Sealed",
                    detail = "Canonical SHA-256 digest stored in Vault.",
                    status = "done",
                    evidenceId = evidenceId,
                    source = sourceTag
                )
            )
            dao.upsertEvidence(
                EvidenceRecordEntity(
                    evidenceId = evidenceId,
                    summary = "${if (useGeminiVision) "Vision" else domain.replaceFirstChar { it.uppercase() }} · ${effectivePrompt.take(56)}",
                    payloadPreview = replyText.take(1200),
                    category = if (useGeminiVision) "vision" else "turn_output",
                    source = sourceTag
                )
            )

            dao.insertMessage(
                ChatMessageEntity(
                    role = "assistant",
                    content = replyText,
                    providerLabel = providerLabel,
                    modelLabel = modelLabel,
                    evidenceId = evidenceId,
                    domainTag = domain,
                    source = sourceTag
                )
            )

            // In Structured Agent mode on Gemini, synthesize a live mission checklist for planning/build prompts
            if (!useGeminiVision &&
                settings.activeBackend == AiBackend.GEMINI &&
                settings.executionMode == ExecutionMode.STRUCTURED_AGENT &&
                shouldSynthesizeChecklist(effectivePrompt)
            ) {
                onActiveStepChanged("L6 · Updating Mission Checklist")
                runCatching {
                    val plan = geminiClient.generateChecklistPlan(effectivePrompt)
                    if (plan.isNotEmpty()) {
                        replaceChecklist(plan.map { RemoteChecklistStep(it.title, it.status) })
                        dao.insertStep(
                            ExecutionStepEntity(
                                turnId = turnId,
                                eventType = "steps_updated",
                                title = "Checklist Synced (${plan.size} steps)",
                                detail = plan.joinToString("\n") { "• [${it.status}] ${it.title}" },
                                status = "done",
                                evidenceId = evidenceId
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            dao.updateStep(
                id = execStepId,
                status = "error",
                detail = e.localizedMessage ?: e.javaClass.simpleName,
                evidenceId = ""
            )
            throw e
        }
    }

    suspend fun testChimeraHealth(): ChimeraHealthStatus {
        val settings = settingsStore.current()
        return chimeraServerClient.fetchHealth(settings.chimeraServerUrl, settings.chimeraAuthToken)
    }

    suspend fun pullFromChimeraServer(): String {
        val settings = settingsStore.current()
        val baseUrl = settings.chimeraServerUrl
        val token = settings.chimeraAuthToken

        val remoteChecklist = chimeraServerClient.fetchChecklist(baseUrl, token)
        if (remoteChecklist.isNotEmpty()) {
            replaceChecklist(remoteChecklist)
        }

        val remoteEvents = chimeraServerClient.fetchEventsHistory(baseUrl, token)
        remoteEvents.takeLast(25).forEach { ev ->
            dao.insertStep(
                ExecutionStepEntity(
                    turnId = "remote_sync",
                    eventType = ev.eventType,
                    title = ev.title,
                    detail = ev.detail,
                    status = ev.status,
                    evidenceId = ev.evidenceId,
                    source = "remote"
                )
            )
        }

        val remoteMessages = chimeraServerClient.fetchChatHistory(baseUrl, token)
        if (remoteMessages.isNotEmpty() && dao.getAllMessages().isEmpty()) {
            remoteMessages.forEach { (role, content) ->
                dao.insertMessage(
                    ChatMessageEntity(
                        role = role,
                        content = content,
                        providerLabel = "Chimera Sync",
                        source = "remote"
                    )
                )
            }
        }

        val remoteEvidence = runCatching { chimeraServerClient.fetchEvidence(baseUrl, token) }.getOrDefault(emptyList())
        if (remoteEvidence.isNotEmpty()) {
            dao.upsertEvidenceList(
                remoteEvidence.map {
                    EvidenceRecordEntity(
                        evidenceId = it.evidenceId,
                        summary = it.summary,
                        payloadPreview = it.payloadPreview,
                        category = "remote",
                        source = "remote"
                    )
                }
            )
        }

        val remoteArtifacts = runCatching { chimeraServerClient.fetchArtifacts(baseUrl, token) }.getOrDefault(emptyList())
        remoteArtifacts.forEach { art ->
            saveArtifact(art.name, art.content, source = "remote")
        }

        val remoteMemory = runCatching { chimeraServerClient.fetchMemoryFacts(baseUrl, token) }.getOrDefault(emptyList())
        remoteMemory.forEach { fact ->
            runCatching { saveMemoryFact(fact.key, fact.value, provenance = fact.provenance.ifBlank { "remote_sync" }) }
        }

        return "Synced ${remoteChecklist.size} steps, ${remoteEvidence.size} evidence, ${remoteArtifacts.size} artifacts, ${remoteMemory.size} memory"
    }

    suspend fun recordRemoteSseEvent(event: RemoteEventRecord) {
        if (!event.checklistUpdate.isNullOrEmpty()) {
            replaceChecklist(event.checklistUpdate)
        }
        dao.insertStep(
            ExecutionStepEntity(
                turnId = "sse_live",
                eventType = event.eventType,
                title = event.title,
                detail = event.detail,
                status = event.status,
                evidenceId = event.evidenceId,
                source = "remote"
            )
        )
        if (event.evidenceId.isNotBlank()) {
            dao.upsertEvidence(
                EvidenceRecordEntity(
                    evidenceId = event.evidenceId,
                    summary = "SSE · ${event.title}",
                    payloadPreview = event.detail,
                    category = "remote",
                    source = "remote"
                )
            )
        }
    }

    suspend fun streamRemoteSse(
        onConnected: () -> Unit,
        onEvent: suspend (RemoteEventRecord) -> Unit
    ) {
        val settings = settingsStore.current()
        chimeraServerClient.streamEvents(
            baseUrl = settings.chimeraServerUrl,
            token = settings.chimeraAuthToken,
            onConnected = onConnected,
            onEvent = onEvent
        )
    }

    suspend fun syncInstructionsToServer(instructions: String) {
        val settings = settingsStore.current()
        if (settings.chimeraServerUrl.isNotBlank()) {
            runCatching {
                chimeraServerClient.pushInstructions(
                    settings.chimeraServerUrl,
                    settings.chimeraAuthToken,
                    instructions
                )
            }
        }
    }

    private fun computeEvidenceId(payload: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        val hex = bytes.joinToString("") { "%02x".format(it) }
        return "ev_$hex"
    }

    private fun classifyDomain(prompt: String): String {
        val lower = prompt.lowercase()
        return when {
            listOf("elf", "binary", "apk", "disassembl", "reverse", "decompile", "relro", "pie").any { it in lower } ->
                "reverse-engineering"
            listOf("audit", "security", "vuln", "exploit", "cve", "hardening", "owasp").any { it in lower } ->
                "security"
            listOf("kotlin", "python", "compose", "refactor", "gradle", "bug", "test", "code").any { it in lower } ->
                "engineering"
            listOf("plan", "checklist", "roadmap", "steps", "architecture", "design").any { it in lower } ->
                "architecture"
            else -> "general"
        }
    }

    private fun shouldSynthesizeChecklist(prompt: String): Boolean {
        val lower = prompt.lowercase()
        val keywords = listOf("plan", "checklist", "audit", "steps", "roadmap", "build", "implement", "refactor", "migrate", "design")
        return prompt.length >= 24 && keywords.any { it in lower }
    }
}
