package com.example.ui

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.CachedAttachment
import com.example.data.ChimeraRepository
import com.example.data.local.AiBackend
import com.example.data.local.ArtifactEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChecklistItemEntity
import com.example.data.local.ChecklistStatus
import com.example.data.local.ChimeraSettings
import com.example.data.local.EvidenceRecordEntity
import com.example.data.local.ExecutionMode
import com.example.data.local.ExecutionStepEntity
import com.example.data.local.MemoryFactEntity
import com.example.data.local.ThemeMode
import com.example.data.remote.ChimeraHealthStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "ChimeraViewModel"

sealed interface ChatTurnState {
    data object Idle : ChatTurnState
    data class Running(val activeStep: String, val streamedText: String) : ChatTurnState
    data class Error(val message: String, val lastPrompt: String) : ChatTurnState
}

data class SyncUiState(
    val isTesting: Boolean = false,
    val isPulling: Boolean = false,
    val sseConnected: Boolean = false,
    val health: ChimeraHealthStatus? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class ChimeraViewModel(
    private val repository: ChimeraRepository
) : ViewModel() {

    val messages: StateFlow<List<ChatMessageEntity>> = repository.messagesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val steps: StateFlow<List<ExecutionStepEntity>> = repository.stepsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val checklist: StateFlow<List<ChecklistItemEntity>> = repository.checklistFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val evidence: StateFlow<List<EvidenceRecordEntity>> = repository.evidenceFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val artifacts: StateFlow<List<ArtifactEntity>> = repository.artifactsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memoryFacts: StateFlow<List<MemoryFactEntity>> = repository.memoryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<ChimeraSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ChimeraSettings())

    private val _chatState = MutableStateFlow<ChatTurnState>(ChatTurnState.Idle)
    val chatState: StateFlow<ChatTurnState> = _chatState.asStateFlow()

    private val _syncState = MutableStateFlow(SyncUiState())
    val syncState: StateFlow<SyncUiState> = _syncState.asStateFlow()

    private val _isGeneratingPlan = MutableStateFlow(false)
    val isGeneratingPlan: StateFlow<Boolean> = _isGeneratingPlan.asStateFlow()

    private val _planError = MutableStateFlow<String?>(null)
    val planError: StateFlow<String?> = _planError.asStateFlow()

    private val _pendingAttachment = MutableStateFlow<CachedAttachment?>(null)
    val pendingAttachment: StateFlow<CachedAttachment?> = _pendingAttachment.asStateFlow()

    private val _transientNotice = MutableStateFlow<String?>(null)
    val transientNotice: StateFlow<String?> = _transientNotice.asStateFlow()

    private var activeChatJob: Job? = null
    private var sseJob: Job? = null

    init {
        viewModelScope.launch {
            settings
                .map { Triple(it.chimeraSseEnabled, it.chimeraServerUrl, it.chimeraAuthToken) }
                .distinctUntilChanged()
                .collect { (enabled, url, _) ->
                    if (enabled && url.isNotBlank()) {
                        startSseStream()
                    } else {
                        stopSseStream()
                    }
                }
        }
    }

    fun attachImageUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val cached = repository.cacheImageAttachment(uri)
                _pendingAttachment.value = cached
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to attach image", e)
                _transientNotice.value = e.localizedMessage ?: "Failed to load selected image."
            }
        }
    }

    fun clearPendingAttachment() {
        _pendingAttachment.value = null
    }

    fun clearTransientNotice() {
        _transientNotice.value = null
    }

    fun sendMessage(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        val attachment = _pendingAttachment.value
        if (prompt.isEmpty() && attachment == null) return
        if (activeChatJob?.isActive == true) return

        // Handle slash commands when no image is attached
        if (attachment == null && prompt.startsWith("/")) {
            if (handleSlashCommand(prompt)) return
        }

        _pendingAttachment.value = null
        launchChatTurn(prompt = prompt, attachment = attachment, linkedChecklistItemId = null)
    }

    fun runChecklistItemInChat(item: ChecklistItemEntity) {
        if (activeChatJob?.isActive == true) {
            _transientNotice.value = "Wait for the active turn to finish or stop it first."
            return
        }
        viewModelScope.launch {
            repository.updateChecklistItemStatus(item.id, ChecklistStatus.IN_PROGRESS)
            val stepPrompt = "Execute mission checklist step: **${item.title}**\n\n" +
                "Provide concrete implementation steps, commands, or code needed to complete this item cleanly."
            launchChatTurn(prompt = stepPrompt, attachment = null, linkedChecklistItemId = item.id)
        }
    }

    private fun handleSlashCommand(input: String): Boolean {
        val parts = input.split(" ", limit = 2)
        val cmd = parts[0].lowercase()
        val arg = parts.getOrNull(1)?.trim().orEmpty()

        return when (cmd) {
            "/help" -> {
                viewModelScope.launch {
                    repository.insertSystemNote(
                        """
                        ### Chimera Slash Commands
                        - `/plan <goal>` — Synthesize a structured Gemini mission checklist
                        - `/audit <target>` — Run a focused security & architecture audit turn
                        - `/remember <key> = <value>` — Store a verified fact in Vault Memory
                        - `/artifact <name>` — Seal the latest agent output into Vault Artifacts
                        - `/sync` — Pull chat, steps, checklist, and Vault from Chimera server
                        - `/reset` — Clear current conversation and live steps
                        """.trimIndent()
                    )
                }
                true
            }

            "/reset" -> {
                resetConversation()
                _transientNotice.value = "Conversation and live steps reset."
                true
            }

            "/sync" -> {
                pullFromChimeraServer()
                _transientNotice.value = "Syncing with Chimera server…"
                true
            }

            "/plan" -> {
                if (arg.isBlank()) {
                    _transientNotice.value = "Usage: /plan <engineering goal>"
                } else {
                    viewModelScope.launch {
                        _isGeneratingPlan.value = true
                        try {
                            val count = repository.generateChecklistWithGemini(arg)
                            repository.insertSystemNote(
                                "### Plan Synthesized\nGenerated **$count** ordered steps in **Checklist** for: `$arg`"
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            _chatState.value = ChatTurnState.Error(
                                message = e.localizedMessage ?: "Plan generation failed.",
                                lastPrompt = input
                            )
                        } finally {
                            _isGeneratingPlan.value = false
                        }
                    }
                }
                true
            }

            "/remember" -> {
                val sep = arg.indexOf('=')
                if (sep <= 0 || sep >= arg.lastIndex) {
                    _transientNotice.value = "Usage: /remember key = value"
                } else {
                    val key = arg.substring(0, sep).trim()
                    val value = arg.substring(sep + 1).trim()
                    viewModelScope.launch {
                        val saved = repository.saveMemoryFact(key, value)
                        repository.insertSystemNote(
                            "### Memory Sealed\n- **Key:** `${saved.factKey}`\n- **Value:** ${saved.factValue}\n- **Digest:** `${saved.evidenceId.take(18)}…`"
                        )
                    }
                }
                true
            }

            "/artifact" -> {
                viewModelScope.launch {
                    val latest = repository.latestAssistantMessage()
                    if (latest == null) {
                        _transientNotice.value = "No agent reply to save as an artifact yet."
                    } else {
                        val name = arg.ifBlank { "chimera_report_${System.currentTimeMillis() / 1000}.md" }
                        val saved = repository.saveArtifact(name, latest.content)
                        _transientNotice.value = "Saved artifact ${saved.name} to Vault."
                    }
                }
                true
            }

            "/audit" -> {
                val target = arg.ifBlank { "the current system architecture and security posture" }
                launchChatTurn(
                    prompt = "Perform a zero-filler technical security & reliability audit of: $target. " +
                        "List concrete findings, risk levels, and actionable fixes.",
                    attachment = null,
                    linkedChecklistItemId = null
                )
                true
            }

            else -> false
        }
    }

    private fun launchChatTurn(
        prompt: String,
        attachment: CachedAttachment?,
        linkedChecklistItemId: Long?
    ) {
        activeChatJob = viewModelScope.launch {
            _chatState.value = ChatTurnState.Running(
                activeStep = if (attachment != null) "G0 · Preparing Vision Ingress" else "G0 · Preparing Ingress",
                streamedText = ""
            )
            try {
                repository.executeChatTurn(
                    prompt = prompt,
                    attachment = attachment,
                    onActiveStepChanged = { stepLabel ->
                        val currentText = (_chatState.value as? ChatTurnState.Running)?.streamedText.orEmpty()
                        _chatState.value = ChatTurnState.Running(
                            activeStep = stepLabel,
                            streamedText = currentText
                        )
                    },
                    onStreamChunk = { accumulated ->
                        val currentStep = (_chatState.value as? ChatTurnState.Running)?.activeStep
                            ?: "L3 · Streaming response"
                        _chatState.value = ChatTurnState.Running(
                            activeStep = currentStep,
                            streamedText = accumulated
                        )
                    }
                )
                if (linkedChecklistItemId != null) {
                    repository.updateChecklistItemStatus(linkedChecklistItemId, ChecklistStatus.DONE)
                }
                _chatState.value = ChatTurnState.Idle
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat turn timed out", e)
                if (linkedChecklistItemId != null) {
                    repository.updateChecklistItemStatus(linkedChecklistItemId, ChecklistStatus.FAILED)
                }
                _chatState.value = ChatTurnState.Error(
                    message = "Generation timed out. Check network connectivity or retry.",
                    lastPrompt = prompt
                )
            } catch (e: CancellationException) {
                _chatState.value = ChatTurnState.Idle
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat turn failed", e)
                if (linkedChecklistItemId != null) {
                    repository.updateChecklistItemStatus(linkedChecklistItemId, ChecklistStatus.FAILED)
                }
                _chatState.value = ChatTurnState.Error(
                    message = e.localizedMessage ?: "Execution failed.",
                    lastPrompt = prompt
                )
            }
        }
    }

    fun stopActiveTurn() {
        activeChatJob?.cancel()
        activeChatJob = null
        _chatState.value = ChatTurnState.Idle
    }

    fun dismissChatError() {
        if (_chatState.value is ChatTurnState.Error) {
            _chatState.value = ChatTurnState.Idle
        }
    }

    fun resetConversation() {
        stopActiveTurn()
        viewModelScope.launch {
            repository.resetConversation()
        }
    }

    fun saveMessageAsArtifact(message: ChatMessageEntity) {
        viewModelScope.launch {
            val slug = (message.domainTag.ifBlank { "note" }).replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val name = "${slug}_${message.id}.md"
            val saved = repository.saveArtifact(name, message.content)
            _transientNotice.value = "Saved ${saved.name} to Vault Artifacts."
        }
    }

    fun saveCustomArtifact(name: String, content: String) {
        if (content.isBlank()) return
        viewModelScope.launch {
            val saved = repository.saveArtifact(name, content)
            _transientNotice.value = "Saved ${saved.name} (${saved.evidenceId.take(12)}…)"
        }
    }

    fun deleteArtifact(id: Long) {
        viewModelScope.launch { repository.deleteArtifact(id) }
    }

    fun saveMemoryFact(key: String, value: String) {
        if (key.isBlank() || value.isBlank()) return
        viewModelScope.launch {
            repository.saveMemoryFact(key, value, provenance = "user_direct")
            _transientNotice.value = "Stored fact `$key` in Vault Memory."
        }
    }

    fun deleteMemoryFact(id: Long) {
        viewModelScope.launch { repository.deleteMemoryFact(id) }
    }

    fun clearEvidence() {
        viewModelScope.launch { repository.clearEvidence() }
    }

    fun addChecklistItem(title: String) {
        viewModelScope.launch { repository.addChecklistItem(title) }
    }

    fun cycleChecklistItem(item: ChecklistItemEntity) {
        viewModelScope.launch { repository.cycleChecklistItem(item) }
    }

    fun deleteChecklistItem(id: Long) {
        viewModelScope.launch { repository.deleteChecklistItem(id) }
    }

    fun clearCompletedChecklist() {
        viewModelScope.launch { repository.clearCompletedChecklist() }
    }

    fun clearSteps() {
        viewModelScope.launch { repository.clearSteps() }
    }

    fun generateChecklistPlan(goal: String) {
        val clean = goal.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            _isGeneratingPlan.value = true
            _planError.value = null
            try {
                val count = repository.generateChecklistWithGemini(clean)
                if (count == 0) {
                    _planError.value = "Gemini returned an empty checklist. Try a more specific goal."
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Checklist generation timed out", e)
                _planError.value = "Plan generation timed out. Please retry."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Checklist generation failed", e)
                _planError.value = e.localizedMessage ?: "Failed to generate checklist."
            } finally {
                _isGeneratingPlan.value = false
            }
        }
    }

    fun dismissPlanError() {
        _planError.value = null
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun setActiveBackend(backend: AiBackend) {
        viewModelScope.launch { repository.setActiveBackend(backend) }
    }

    fun setExecutionMode(mode: ExecutionMode) {
        viewModelScope.launch { repository.setExecutionMode(mode) }
    }

    fun saveCustomEndpoint(baseUrl: String, model: String, apiKey: String) {
        viewModelScope.launch {
            repository.saveCustomEndpoint(baseUrl, model, apiKey)
            _syncState.value = _syncState.value.copy(
                statusMessage = "Custom endpoint saved.",
                errorMessage = null
            )
        }
    }

    fun saveChimeraSync(serverUrl: String, authToken: String) {
        viewModelScope.launch {
            repository.saveChimeraSync(serverUrl, authToken)
            _syncState.value = _syncState.value.copy(
                statusMessage = "Chimera server settings saved.",
                errorMessage = null
            )
        }
    }

    fun setChimeraSseEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setChimeraSseEnabled(enabled) }
    }

    fun saveCustomInstructions(instructions: String) {
        viewModelScope.launch {
            repository.saveCustomInstructions(instructions)
            repository.syncInstructionsToServer(instructions)
            _syncState.value = _syncState.value.copy(
                statusMessage = "System instructions updated.",
                errorMessage = null
            )
        }
    }

    fun testChimeraServerHealth() {
        viewModelScope.launch {
            _syncState.value = _syncState.value.copy(
                isTesting = true,
                statusMessage = null,
                errorMessage = null
            )
            try {
                val health = repository.testChimeraHealth()
                _syncState.value = _syncState.value.copy(
                    isTesting = false,
                    health = health,
                    statusMessage = "Connected · ${health.provider} (${health.model}) · ${"%.1f".format(health.rssMb)} MB RSS",
                    errorMessage = health.error
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chimera health check failed", e)
                _syncState.value = _syncState.value.copy(
                    isTesting = false,
                    health = null,
                    errorMessage = e.localizedMessage ?: "Unable to reach Chimera server."
                )
            }
        }
    }

    fun pullFromChimeraServer() {
        viewModelScope.launch {
            _syncState.value = _syncState.value.copy(
                isPulling = true,
                statusMessage = null,
                errorMessage = null
            )
            try {
                val summary = repository.pullFromChimeraServer()
                _syncState.value = _syncState.value.copy(
                    isPulling = false,
                    statusMessage = summary,
                    errorMessage = null
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chimera pull failed", e)
                _syncState.value = _syncState.value.copy(
                    isPulling = false,
                    errorMessage = e.localizedMessage ?: "Sync pull failed."
                )
            }
        }
    }

    private fun startSseStream() {
        sseJob?.cancel()
        sseJob = viewModelScope.launch {
            try {
                repository.streamRemoteSse(
                    onConnected = {
                        _syncState.value = _syncState.value.copy(
                            sseConnected = true,
                            errorMessage = null
                        )
                    },
                    onEvent = { event ->
                        repository.recordRemoteSseEvent(event)
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "SSE stream disconnected", e)
                _syncState.value = _syncState.value.copy(
                    sseConnected = false,
                    errorMessage = "SSE disconnected: ${e.localizedMessage ?: "connection lost"}"
                )
            } finally {
                _syncState.value = _syncState.value.copy(sseConnected = false)
            }
        }
    }

    private fun stopSseStream() {
        sseJob?.cancel()
        sseJob = null
        _syncState.value = _syncState.value.copy(sseConnected = false)
    }

    override fun onCleared() {
        super.onCleared()
        stopActiveTurn()
        stopSseStream()
    }

    class Factory(private val repository: ChimeraRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ChimeraViewModel(repository) as T
        }
    }
}
