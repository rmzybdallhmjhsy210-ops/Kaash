package com.tikcachekeeper.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "cached_videos",
    indices = [
        Index(value = ["contentHash"], unique = true),
        Index(value = ["watchStatus"]),
        Index(value = ["capturedAtEpochMs"])
    ]
)
data class CachedVideoEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val contentHash: String,
    val localFilePath: String,
    val thumbnailPath: String? = null,
    val sourceFileName: String,
    val sourcePackage: String,
    val capturedAtEpochMs: Long,
    val fileSizeBytes: Long,
    val durationMs: Long? = null,
    val watchStatus: WatchStatus = WatchStatus.UNWATCHED,
    val watchedAtEpochMs: Long? = null,
    val savedPermanently: Boolean = false,
    val permanentPublicUri: String? = null,
    val isPlayable: Boolean = true,
    val errorNote: String? = null
)
