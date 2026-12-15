package com.tikcachekeeper.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "skipped_cache_entries",
    indices = [Index(value = ["sourceFingerprint"], unique = true)]
)
data class SkippedCacheEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val sourceFingerprint: String,
    val sourcePath: String,
    val reason: String,
    val loggedAtEpochMs: Long
)
