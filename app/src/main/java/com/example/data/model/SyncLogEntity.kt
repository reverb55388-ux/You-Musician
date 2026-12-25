package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sync_logs")
data class SyncLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val syncedAt: Long = System.currentTimeMillis(),
    val source: String, // "LOCAL_IMPORT" or "TELEGRAM_SYNC"
    val importedCount: Int,
    val skippedDuplicates: Int,
    val failedCount: Int,
    val status: String, // "SUCCESS", "PARTIAL", "ERROR"
    val message: String,
)
