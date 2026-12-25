package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChimeraDao {
    // Chat messages
    @Query("SELECT * FROM chat_messages ORDER BY createdAtMs ASC, id ASC")
    fun observeMessages(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY createdAtMs ASC, id ASC")
    suspend fun getAllMessages(): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages")
    suspend fun clearMessages()

    // Execution steps
    @Query("SELECT * FROM execution_steps ORDER BY timestampMs DESC, id DESC LIMIT 250")
    fun observeSteps(): Flow<List<ExecutionStepEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStep(step: ExecutionStepEntity): Long

    @Query("UPDATE execution_steps SET status = :status, detail = :detail, evidenceId = :evidenceId WHERE id = :id")
    suspend fun updateStep(id: Long, status: String, detail: String, evidenceId: String)

    @Query("DELETE FROM execution_steps")
    suspend fun clearSteps()

    // Checklist items
    @Query("SELECT * FROM checklist_items ORDER BY sortOrder ASC, id ASC")
    fun observeChecklist(): Flow<List<ChecklistItemEntity>>

    @Query("SELECT * FROM checklist_items ORDER BY sortOrder ASC, id ASC")
    suspend fun getChecklistSnapshot(): List<ChecklistItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChecklistItem(item: ChecklistItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChecklistItems(items: List<ChecklistItemEntity>)

    @Query("UPDATE checklist_items SET status = :status, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun updateChecklistStatus(id: Long, status: String, updatedAtMs: Long = System.currentTimeMillis())

    @Query("DELETE FROM checklist_items WHERE id = :id")
    suspend fun deleteChecklistItem(id: Long)

    @Query("DELETE FROM checklist_items WHERE status = 'done'")
    suspend fun clearCompletedChecklist()

    @Query("DELETE FROM checklist_items")
    suspend fun clearChecklist()

    // Evidence records
    @Query("SELECT * FROM evidence_records ORDER BY createdAtMs DESC LIMIT 200")
    fun observeEvidence(): Flow<List<EvidenceRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEvidence(record: EvidenceRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEvidenceList(records: List<EvidenceRecordEntity>)

    @Query("DELETE FROM evidence_records")
    suspend fun clearEvidence()

    // Artifacts
    @Query("SELECT * FROM artifacts ORDER BY updatedAtMs DESC")
    fun observeArtifacts(): Flow<List<ArtifactEntity>>

    @Query("SELECT * FROM artifacts WHERE name = :name LIMIT 1")
    suspend fun findArtifactByName(name: String): ArtifactEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertArtifact(artifact: ArtifactEntity): Long

    @Query("DELETE FROM artifacts WHERE id = :id")
    suspend fun deleteArtifact(id: Long)

    // Memory facts
    @Query("SELECT * FROM memory_facts ORDER BY updatedAtMs DESC")
    fun observeMemoryFacts(): Flow<List<MemoryFactEntity>>

    @Query("SELECT * FROM memory_facts WHERE factKey = :key LIMIT 1")
    suspend fun findMemoryByKey(key: String): MemoryFactEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMemoryFact(fact: MemoryFactEntity): Long

    @Query("DELETE FROM memory_facts WHERE id = :id")
    suspend fun deleteMemoryFact(id: Long)
}
