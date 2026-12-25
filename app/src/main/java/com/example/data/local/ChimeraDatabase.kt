package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ChatMessageEntity::class,
        ExecutionStepEntity::class,
        ChecklistItemEntity::class,
        EvidenceRecordEntity::class,
        ArtifactEntity::class,
        MemoryFactEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class ChimeraDatabase : RoomDatabase() {
    abstract fun chimeraDao(): ChimeraDao

    companion object {
        fun build(context: Context): ChimeraDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                ChimeraDatabase::class.java,
                "chimera_console.db"
            ).fallbackToDestructiveMigration(dropAllTables = true).build()
    }
}
