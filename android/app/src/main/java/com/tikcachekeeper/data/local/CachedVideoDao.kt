package com.tikcachekeeper.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CachedVideoDao {

    @Query(
        """
        SELECT * FROM cached_videos 
        WHERE watchStatus = :status AND isPlayable = 1
        ORDER BY capturedAtEpochMs DESC
        """
    )
    fun observeByStatus(status: WatchStatus): Flow<List<CachedVideoEntity>>

    @Query("SELECT COUNT(*) FROM cached_videos WHERE watchStatus = :status AND isPlayable = 1")
    fun observeCountByStatus(status: WatchStatus): Flow<Int>

    @Query("SELECT * FROM cached_videos WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CachedVideoEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM cached_videos WHERE contentHash = :hash)")
    suspend fun existsByHash(hash: String): Boolean

    @Query(
        """
        SELECT * FROM cached_videos 
        WHERE watchStatus = 'UNWATCHED' AND isPlayable = 1
        ORDER BY capturedAtEpochMs DESC
        LIMIT :limit
        """
    )
    suspend fun getRecentUnwatched(limit: Int = 3): List<CachedVideoEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(video: CachedVideoEntity): Long

    @Update
    suspend fun update(video: CachedVideoEntity)

    @Query(
        """
        UPDATE cached_videos 
        SET watchStatus = :newStatus, watchedAtEpochMs = :watchedAt 
        WHERE id = :id
        """
    )
    suspend fun updateWatchStatus(id: String, newStatus: WatchStatus, watchedAt: Long?)

    @Query(
        """
        UPDATE cached_videos 
        SET savedPermanently = 1, permanentPublicUri = :publicUri 
        WHERE id = :id
        """
    )
    suspend fun markSavedPermanently(id: String, publicUri: String)

    @Query(
        """
        SELECT * FROM cached_videos 
        WHERE savedPermanently = 0 AND capturedAtEpochMs < :cutoffEpochMs
        """
    )
    suspend fun getExpiredNonPermanentVideos(cutoffEpochMs: Long): List<CachedVideoEntity>

    @Query("DELETE FROM cached_videos WHERE id = :id")
    suspend fun deleteById(id: String): Int

    @Query("DELETE FROM cached_videos WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>): Int
}
