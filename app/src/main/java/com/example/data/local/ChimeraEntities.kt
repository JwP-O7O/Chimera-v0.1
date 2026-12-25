package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class ThemeMode(val key: String, val label: String) {
    OLED("oled", "OLED Black"),
    CHARCOAL("charcoal", "Charcoal"),
    LIGHT("light", "Light");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: OLED
    }
}

enum class AiBackend(val key: String, val label: String, val shortBadge: String) {
    GEMINI("gemini", "Built-in Gemini", "Gemini 4"),
    CUSTOM_OPENAI("custom_openai", "Custom API Endpoint", "Custom API"),
    CHIMERA_SERVER("chimera_server", "Chimera Server", "Chimera Node");

    companion object {
        fun fromKey(key: String?): AiBackend =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: GEMINI
    }
}

enum class ExecutionMode(val key: String, val label: String) {
    SOLO_FAST("solo_fast", "Solo Fast"),
    STRUCTURED_AGENT("structured_agent", "Structured Agent");

    companion object {
        fun fromKey(key: String?): ExecutionMode =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: STRUCTURED_AGENT
    }
}

enum class ChecklistStatus(val wireValue: String, val label: String) {
    PENDING("pending", "Pending"),
    IN_PROGRESS("in_progress", "Running"),
    DONE("done", "Done"),
    SKIPPED("skipped", "Skipped"),
    FAILED("failed", "Failed");

    fun next(): ChecklistStatus = when (this) {
        PENDING -> IN_PROGRESS
        IN_PROGRESS -> DONE
        DONE -> SKIPPED
        SKIPPED -> FAILED
        FAILED -> PENDING
    }

    companion object {
        fun fromWire(value: String?): ChecklistStatus =
            entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: PENDING
    }
}

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String, // "user" | "assistant" | "system"
    val content: String,
    val providerLabel: String = "",
    val modelLabel: String = "",
    val evidenceId: String = "",
    val domainTag: String = "",
    val source: String = "local", // "local" | "remote"
    val attachmentPath: String = "", // Local cached image file path for multimodal vision turns
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "execution_steps")
data class ExecutionStepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val turnId: String,
    val eventType: String, // e.g., "gate_g0", "gate_g1", "llm_stream", "tool_call", "evidence_seal", "steps_updated"
    val title: String,
    val detail: String = "",
    val status: String = "done", // "running" | "done" | "warn" | "error"
    val evidenceId: String = "",
    val source: String = "local", // "local" | "remote"
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "checklist_items")
data class ChecklistItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val status: String = ChecklistStatus.PENDING.wireValue,
    val sortOrder: Int = 0,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "evidence_records")
data class EvidenceRecordEntity(
    @PrimaryKey val evidenceId: String,
    val summary: String,
    val payloadPreview: String,
    val category: String = "turn_output", // "turn_output" | "vision" | "artifact" | "remote"
    val source: String = "local",
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "artifacts")
data class ArtifactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val content: String,
    val evidenceId: String = "",
    val source: String = "local",
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "memory_facts")
data class MemoryFactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val factKey: String,
    val factValue: String,
    val provenance: String = "user_direct", // "user_direct" | "agent_verified" | "remote_sync" | "untrusted_tainted"
    val quarantined: Boolean = false,
    val evidenceId: String = "",
    val updatedAtMs: Long = System.currentTimeMillis()
)
