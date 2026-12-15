package com.tikcachekeeper.data.repository

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.tikcachekeeper.data.local.CachedVideoDao
import com.tikcachekeeper.data.local.CachedVideoEntity
import com.tikcachekeeper.data.local.SkippedCacheDao
import com.tikcachekeeper.data.local.WatchStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

class VideoRepository(
    private val context: Context,
    private val videoDao: CachedVideoDao,
    private val skippedDao: SkippedCacheDao
) {
    fun observeUnwatched(): Flow<List<CachedVideoEntity>> =
        videoDao.observeByStatus(WatchStatus.UNWATCHED)

    fun observeWatchedToday(): Flow<List<CachedVideoEntity>> =
        videoDao.observeByStatus(WatchStatus.WATCHED_TODAY)

    fun observeUnwatchedCount(): Flow<Int> =
        videoDao.observeCountByStatus(WatchStatus.UNWATCHED)

    fun observeWatchedTodayCount(): Flow<Int> =
        videoDao.observeCountByStatus(WatchStatus.WATCHED_TODAY)

    fun observeSkippedCount(): Flow<Int> =
        skippedDao.observeSkippedCount()

    fun getVaultDir(): File {
        val base = context.getExternalFilesDir("tiktok_cache_vault")
            ?: File(context.filesDir, "tiktok_cache_vault")
        if (!base.exists()) base.mkdirs()
        return base
    }

    fun getThumbsDir(): File {
        val base = context.getExternalFilesDir("tiktok_cache_thumbs")
            ?: File(context.filesDir, "tiktok_cache_thumbs")
        if (!base.exists()) base.mkdirs()
        return base
    }

    suspend fun markWatchedNow(videoId: String) = withContext(Dispatchers.IO) {
        videoDao.updateWatchStatus(
            id = videoId,
            newStatus = WatchStatus.WATCHED_TODAY,
            watchedAt = System.currentTimeMillis()
        )
    }

    suspend fun toggleWatchStatus(video: CachedVideoEntity) = withContext(Dispatchers.IO) {
        val target = if (video.watchStatus == WatchStatus.UNWATCHED) {
            WatchStatus.WATCHED_TODAY
        } else {
            WatchStatus.UNWATCHED
        }
        val watchedAt = if (target == WatchStatus.WATCHED_TODAY) System.currentTimeMillis() else null
        videoDao.updateWatchStatus(video.id, target, watchedAt)
    }

    suspend fun markLatestUnwatchedAsWatched(count: Int = 1): Int = withContext(Dispatchers.IO) {
        val recent = videoDao.getRecentUnwatched(limit = count)
        val now = System.currentTimeMillis()
        recent.forEach { video ->
            videoDao.updateWatchStatus(video.id, WatchStatus.WATCHED_TODAY, now)
        }
        recent.size
    }

    /**
     * Copies the cached video into public storage: Movies/TikCacheKeeper
     * so it appears in the device gallery and is excluded from auto-cleanup.
     */
    suspend fun saveVideoPermanently(video: CachedVideoEntity): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val sourceFile = File(video.localFilePath)
            require(sourceFile.exists() && sourceFile.length() > 0L) {
                "ملف الفيديو غير موجود في الخزنة المحلية"
            }

            val displayName = "TikCache_${video.id.take(8)}_${video.capturedAtEpochMs}.mp4"
            val savedLocation: String

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(
                        MediaStore.Video.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_MOVIES}/TikCacheKeeper"
                    )
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }

                val itemUri: Uri = resolver.insert(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    values
                ) ?: error("تعذر إنشاء سجل MediaStore")

                resolver.openOutputStream(itemUri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                    }
                } ?: error("تعذر فتح مجرى الكتابة للاستوديو")

                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
                savedLocation = itemUri.toString()
            } else {
                @Suppress("DEPRECATION")
                val moviesDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                    "TikCacheKeeper"
                )
                if (!moviesDir.exists()) moviesDir.mkdirs()
                val dest = File(moviesDir, displayName)
                sourceFile.copyTo(dest, overwrite = true)
                savedLocation = dest.absolutePath
            }

            videoDao.markSavedPermanently(video.id, savedLocation)
            savedLocation
        }
    }

    /**
     * Soft delete helper: stages file or deletes immediately with optional restore snapshot.
     */
    suspend fun deleteVideoNow(video: CachedVideoEntity): Boolean = withContext(Dispatchers.IO) {
        val deleted = videoDao.deleteById(video.id) > 0
        if (deleted) {
            runCatching { File(video.localFilePath).delete() }
            video.thumbnailPath?.let { path -> runCatching { File(path).delete() } }
        }
        deleted
    }

    /**
     * Stages a video to a temporary trash folder so user can undo quickly via Snackbar.
     */
    suspend fun softDeleteForUndo(video: CachedVideoEntity): CachedVideoEntity? = withContext(Dispatchers.IO) {
        val trashDir = File(context.cacheDir, "undo_trash").apply { mkdirs() }
        val src = File(video.localFilePath)
        val backedUpVideo = if (src.exists()) {
            val backup = File(trashDir, src.name)
            runCatching { src.copyTo(backup, overwrite = true) }
            backup
        } else null

        val thumbBackup = video.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }?.let { thumb ->
            val dst = File(trashDir, thumb.name)
            runCatching { thumb.copyTo(dst, overwrite = true) }
            dst
        }

        val removed = videoDao.deleteById(video.id) > 0
        if (!removed) return@withContext null

        runCatching { src.delete() }
        video.thumbnailPath?.let { runCatching { File(it).delete() } }

        video.copy(
            localFilePath = backedUpVideo?.absolutePath ?: video.localFilePath,
            thumbnailPath = thumbBackup?.absolutePath ?: video.thumbnailPath
        )
    }

    suspend fun restoreFromUndo(stagedVideo: CachedVideoEntity): Boolean = withContext(Dispatchers.IO) {
        val vaultFile = File(getVaultDir(), File(stagedVideo.localFilePath).name)
        val trashFile = File(stagedVideo.localFilePath)
        if (trashFile.exists()) {
            trashFile.copyTo(vaultFile, overwrite = true)
            runCatching { trashFile.delete() }
        }

        val restoredThumbPath = stagedVideo.thumbnailPath?.let { stagedThumb ->
            val srcThumb = File(stagedThumb)
            val dstThumb = File(getThumbsDir(), srcThumb.name)
            if (srcThumb.exists()) {
                srcThumb.copyTo(dstThumb, overwrite = true)
                runCatching { srcThumb.delete() }
                dstThumb.absolutePath
            } else null
        }

        val restored = stagedVideo.copy(
            localFilePath = vaultFile.absolutePath,
            thumbnailPath = restoredThumbPath
        )
        videoDao.insert(restored) != -1L
    }

    suspend fun runAutoCleanup(retentionDays: Int): Pair<Int, Long> = withContext(Dispatchers.IO) {
        if (retentionDays <= 0) return@withContext (0 to 0L)

        val cutoff = System.currentTimeMillis() - (retentionDays.toLong() * 24L * 60L * 60L * 1000L)
        val expired = videoDao.getExpiredNonPermanentVideos(cutoff)
        if (expired.isEmpty()) return@withContext (0 to 0L)

        var freedBytes = 0L
        val idsToDelete = mutableListOf<String>()

        for (video in expired) {
            if (video.savedPermanently) continue
            val file = File(video.localFilePath)
            if (file.exists()) {
                freedBytes += file.length()
                file.delete()
            } else {
                freedBytes += video.fileSizeBytes
            }
            video.thumbnailPath?.let { thumbPath ->
                val thumb = File(thumbPath)
                if (thumb.exists()) thumb.delete()
            }
            idsToDelete.add(video.id)
        }

        if (idsToDelete.isNotEmpty()) {
            videoDao.deleteByIds(idsToDelete)
        }
        idsToDelete.size to freedBytes
    }
}
