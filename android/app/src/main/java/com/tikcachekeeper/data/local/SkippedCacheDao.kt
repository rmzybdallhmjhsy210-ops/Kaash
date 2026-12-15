package com.tikcachekeeper.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SkippedCacheDao {
    @Query("SELECT EXISTS(SELECT 1 FROM skipped_cache_entries WHERE sourceFingerprint = :fingerprint)")
    suspend fun isSkipped(fingerprint: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entry: SkippedCacheEntity)

    @Query("SELECT COUNT(*) FROM skipped_cache_entries")
    fun observeSkippedCount(): Flow<Int>

    @Query("DELETE FROM skipped_cache_entries WHERE loggedAtEpochMs < :cutoffEpochMs")
    suspend fun pruneOldLogs(cutoffEpochMs: Long)
}
