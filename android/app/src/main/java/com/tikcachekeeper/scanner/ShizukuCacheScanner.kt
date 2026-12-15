package com.tikcachekeeper.scanner

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.tikcachekeeper.data.local.CachedVideoDao
import com.tikcachekeeper.data.local.CachedVideoEntity
import com.tikcachekeeper.data.local.SkippedCacheDao
import com.tikcachekeeper.data.local.SkippedCacheEntity
import com.tikcachekeeper.data.local.WatchStatus
import com.tikcachekeeper.data.repository.VideoRepository
import com.tikcachekeeper.shizuku.ShizukuManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.coroutines.resume

data class ScanReport(
    val totalCandidates: Int,
    val newlyImported: Int,
    val skippedDuplicates: Int,
    val skippedUnplayable: Int,
    val errorMessage: String? = null
)

class ShizukuCacheScanner(
    private val context: Context,
    private val shizukuManager: ShizukuManager,
    private val repository: VideoRepository,
    private val videoDao: CachedVideoDao,
    private val skippedDao: SkippedCacheDao
) {
    companion object {
        private const val MIN_MEDIA_SIZE_BYTES = 180_000L // ~180 KB minimum to skip tiny UI icons/audio stubs

        val TIKTOK_PACKAGES = listOf(
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill",
            "com.zhiliaoapp.musically.go",
            "com.ss.android.ugc.aweme"
        )

        fun buildCandidateCacheRoots(): List<String> {
            val roots = mutableListOf<String>()
            val baseDirs = listOf("/storage/emulated/0/Android/data", "/sdcard/Android/data")
            val subPaths = listOf(
                "cache/video",
                "cache/cache",
                "cache/feed",
                "files/video_cache",
                "files/cache"
            )
            for (base in baseDirs) {
                for (pkg in TIKTOK_PACKAGES) {
                    for (sub in subPaths) {
                        roots.add("$base/$pkg/$sub")
                    }
                }
            }
            return roots.distinct()
        }
    }

    suspend fun scanAndImport(): ScanReport = withContext(Dispatchers.IO) {
        val service = shizukuManager.getOrBindUserService()
            ?: return@withContext ScanReport(
                totalCandidates = 0,
                newlyImported = 0,
                skippedDuplicates = 0,
                skippedUnplayable = 0,
                errorMessage = "خدمة Shizuku غير متاحة أو لم تُمنح الصلاحية بعد"
            )

        val entries = runCatching {
            service.scanCacheEntries(buildCandidateCacheRoots(), MIN_MEDIA_SIZE_BYTES)
        }.getOrElse { err ->
            return@withContext ScanReport(
                0, 0, 0, 0,
                errorMessage = "فشل قراءة مجلدات الكاش عبر Shizuku: ${err.message}"
            )
        }

        var imported = 0
        var duplicates = 0
        var unplayable = 0

        for (raw in entries) {
            val parts = raw.split("|")
            if (parts.size < 4) continue

            val type = parts[0]
            val path = parts[1]
            val sizeBytes = parts[2].toLongOrNull() ?: 0L
            val modifiedMs = parts[3].toLongOrNull() ?: System.currentTimeMillis()
            val isSegmentDir = type == "SEG_DIR"

            val sourceFingerprint = "$path:$sizeBytes:$modifiedMs"
            if (skippedDao.isSkipped(sourceFingerprint)) {
                duplicates++
                continue
            }

            if (!isSegmentDir) {
                val header = runCatching { service.readFileHeader(path, 256) }.getOrDefault(ByteArray(0))
                val format = VideoHeaderInspector.inspectMagicBytes(header)
                val looksLikeVideoExt = path.lowercase().let {
                    it.endsWith(".mp4") || it.endsWith(".exo") || it.endsWith(".mdl")
                }
                if (format == VideoHeaderInspector.DetectedFormat.UNKNOWN && !looksLikeVideoExt) {
                    skippedDao.insert(
                        SkippedCacheEntity(
                            sourceFingerprint = sourceFingerprint,
                            sourcePath = path,
                            reason = "ترويسة ملف غير فيديو (ليست MP4/fMP4/WebM)",
                            loggedAtEpochMs = System.currentTimeMillis()
                        )
                    )
                    unplayable++
                    continue
                }
            }

            val videoId = UUID.randomUUID().toString()
            val vaultFile = File(repository.getVaultDir(), "tik_${videoId.take(12)}.mp4")

            val sha256 = runCatching {
                service.copyEntryToVault(path, isSegmentDir, vaultFile.absolutePath)
            }.getOrNull()

            if (sha256.isNullOrBlank() || !vaultFile.exists() || vaultFile.length() == 0L) {
                runCatching { vaultFile.delete() }
                skippedDao.insert(
                    SkippedCacheEntity(
                        sourceFingerprint = sourceFingerprint,
                        sourcePath = path,
                        reason = "تعذر نسخ أو تجميع أجزاء الفيديو من الكاش",
                        loggedAtEpochMs = System.currentTimeMillis()
                    )
                )
                unplayable++
                continue
            }

            if (videoDao.existsByHash(sha256)) {
                runCatching { vaultFile.delete() }
                duplicates++
                continue
            }

            val validation = validatePlayableAndExtractMeta(vaultFile, videoId)
            if (!validation.isPlayable) {
                runCatching { vaultFile.delete() }
                skippedDao.insert(
                    SkippedCacheEntity(
                        sourceFingerprint = sourceFingerprint,
                        sourcePath = path,
                        reason = validation.errorNote ?: "ملف غير قابل للتشغيل عبر Media3",
                        loggedAtEpochMs = System.currentTimeMillis()
                    )
                )
                unplayable++
                continue
            }

            val detectedPkg = TIKTOK_PACKAGES.firstOrNull { path.contains(it) }
                ?: "com.zhiliaoapp.musically"

            val entity = CachedVideoEntity(
                id = videoId,
                contentHash = sha256,
                localFilePath = vaultFile.absolutePath,
                thumbnailPath = validation.thumbnailPath,
                sourceFileName = File(path).name,
                sourcePackage = detectedPkg,
                capturedAtEpochMs = if (modifiedMs > 0L) modifiedMs else System.currentTimeMillis(),
                fileSizeBytes = vaultFile.length(),
                durationMs = validation.durationMs,
                watchStatus = WatchStatus.UNWATCHED,
                watchedAtEpochMs = null,
                savedPermanently = false,
                isPlayable = true
            )

            videoDao.insert(entity)
            imported++
        }

        ScanReport(
            totalCandidates = entries.size,
            newlyImported = imported,
            skippedDuplicates = duplicates,
            skippedUnplayable = unplayable
        )
    }

    private data class ValidationResult(
        val isPlayable: Boolean,
        val durationMs: Long? = null,
        val thumbnailPath: String? = null,
        val errorNote: String? = null
    )

    private suspend fun validatePlayableAndExtractMeta(
        videoFile: File,
        videoId: String
    ): ValidationResult {
        val retriever = MediaMetadataRetriever()
        var durationMs: Long? = null
        var thumbPath: String? = null
        var hasVideoTrack = false

        try {
            retriever.setDataSource(videoFile.absolutePath)
            val hasVideoStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
            hasVideoTrack = hasVideoStr.equals("yes", ignoreCase = true)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()

            if (hasVideoTrack) {
                val frameTimeUs = ((durationMs ?: 2000L).coerceAtMost(1500L) / 2L) * 1000L
                val bitmap = retriever.getFrameAtTime(
                    frameTimeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                )
                if (bitmap != null) {
                    val thumbFile = File(repository.getThumbsDir(), "thumb_${videoId.take(12)}.jpg")
                    FileOutputStream(thumbFile).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    }
                    bitmap.recycle()
                    thumbPath = thumbFile.absolutePath
                }
            }
        } catch (t: Throwable) {
            return ValidationResult(
                isPlayable = false,
                errorNote = "فشل MediaMetadataRetriever: ${t.message}"
            )
        } finally {
            runCatching { retriever.release() }
        }

        if (!hasVideoTrack) {
            return ValidationResult(isPlayable = false, errorNote = "لا يحتوي على مسار فيديو")
        }

        // Secondary verification via Media3 ExoPlayer prepare probe on Main thread
        val exoPlayable = probeWithExoPlayer(videoFile)
        if (!exoPlayable) {
            thumbPath?.let { runCatching { File(it).delete() } }
            return ValidationResult(
                isPlayable = false,
                errorNote = "تعذر تجهيز الفيديو في Media3 ExoPlayer"
            )
        }

        return ValidationResult(
            isPlayable = true,
            durationMs = durationMs,
            thumbnailPath = thumbPath
        )
    }

    private suspend fun probeWithExoPlayer(file: File): Boolean =
        withTimeoutOrNull(4_000L) {
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine { cont ->
                    val player = ExoPlayer.Builder(context).build()
                    val listener = object : androidx.media3.common.Player.Listener {
                        override fun onPlaybackStateChanged(playbackState: Int) {
                            if (playbackState == androidx.media3.common.Player.STATE_READY) {
                                player.removeListener(this)
                                player.release()
                                if (cont.isActive) cont.resume(true)
                            }
                        }

                        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                            player.removeListener(this)
                            player.release()
                            if (cont.isActive) cont.resume(false)
                        }
                    }

                    player.addListener(listener)
                    player.setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(file)))
                    player.prepare()

                    cont.invokeOnCancellation {
                        player.removeListener(listener)
                        player.release()
                    }
                }
            }
        } ?: false
}
