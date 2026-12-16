package com.tikcachekeeper.scanner

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import com.tikcachekeeper.data.local.CachedVideoDao
import com.tikcachekeeper.data.local.CachedVideoEntity
import com.tikcachekeeper.data.local.SkippedCacheDao
import com.tikcachekeeper.data.local.SkippedCacheEntity
import com.tikcachekeeper.data.local.WatchStatus
import com.tikcachekeeper.data.repository.VideoRepository
import com.tikcachekeeper.shizuku.ShizukuManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID

data class ScanReport(
    val totalCandidates: Int,
    val newlyImported: Int,
    val skippedDuplicates: Int,
    val skippedUnplayable: Int,
    val accessibleDirs: Int = 0,
    val blockedDirs: Int = 0,
    val sourcesUsed: List<String> = emptyList(),
    val discoveredFolders: List<String> = emptyList(),
    val diagnosticSummary: String = "",
    val errorMessage: String? = null
)

private data class SafDocItem(
    val docId: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long
)

class ShizukuCacheScanner(
    private val context: Context,
    private val shizukuManager: ShizukuManager,
    private val repository: VideoRepository,
    private val videoDao: CachedVideoDao,
    private val skippedDao: SkippedCacheDao
) {
    companion object {
        private const val MIN_MEDIA_SIZE_BYTES = 64_000L // 64 KB minimum to skip tiny icons/JSON

        val TIKTOK_PACKAGES = listOf(
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill",
            "com.zhiliaoapp.musically.go",
            "com.ss.android.ugc.aweme"
        )

        private val SKIP_DIR_NAMES = setOf(
            "fresco", "frescocache", "fresco_cache", "image", "images", "img_cache",
            "avatar", "sticker", "stickers", "effect", "effects", "lottie",
            "webview", "cronet", "log", "logs", "crash", "gecko", "pangle_res",
            "anr", "tombstones", "shared_prefs", "code_cache"
        )

        private val SKIP_EXTENSIONS = setOf(
            "mdlnodeconf", "nodeconf", "json", "xml", "txt", "log", "db",
            "db-wal", "db-shm", "nomedia", "jpg", "jpeg", "png", "webp", "gif",
            "svg", "ttf", "otf", "js", "css", "html", "so", "dex", "apk"
        )

        private val KNOWN_MEDIA_EXTENSIONS = setOf(
            "mp4", "m4v", "webm", "ts", "exo", "mdl", "mov", "mkv"
        )

        fun buildShizukuRoots(isRoot: Boolean): List<String> {
            val extRoot = runCatching { Environment.getExternalStorageDirectory().absolutePath }
                .getOrDefault("/storage/emulated/0")
            val roots = mutableListOf<String>()

            for (pkg in TIKTOK_PACKAGES) {
                roots.add("$extRoot/Android/data/$pkg/cache")
                roots.add("$extRoot/Android/data/$pkg/files")
                roots.add("$extRoot/Android/media/$pkg")
                if (isRoot) {
                    roots.add("/data/user/0/$pkg/cache")
                    roots.add("/data/user/0/$pkg/files")
                }
            }
            roots.addAll(buildPublicMediaRoots(extRoot))
            return roots.distinct()
        }

        fun buildDirectReadableRoots(): List<String> {
            val extRoot = runCatching { Environment.getExternalStorageDirectory().absolutePath }
                .getOrDefault("/storage/emulated/0")
            val roots = mutableListOf<String>()
            for (pkg in TIKTOK_PACKAGES) {
                roots.add("$extRoot/Android/media/$pkg")
                // Works on Android 8-10 or permissive OEMs without Shizuku
                roots.add("$extRoot/Android/data/$pkg/cache")
                roots.add("$extRoot/Android/data/$pkg/files")
            }
            roots.addAll(buildPublicMediaRoots(extRoot))
            return roots.distinct()
        }

        private fun buildPublicMediaRoots(extRoot: String): List<String> = listOf(
            "$extRoot/Movies/TikTok",
            "$extRoot/DCIM/TikTok",
            "$extRoot/Pictures/TikTok",
            "$extRoot/Download/TikTok",
            "$extRoot/Movies/Snaptik"
        )
    }

    suspend fun scanAndImport(safTreeUriString: String? = null): ScanReport = withContext(Dispatchers.IO) {
        val sourcesUsed = mutableListOf<String>()
        val discoveredFolders = mutableListOf<String>()
        var accessibleDirs = 0
        var blockedDirs = 0
        var totalCandidates = 0
        var newlyImported = 0
        var skippedDuplicates = 0
        var skippedUnplayable = 0

        val shizukuService = shizukuManager.getOrBindUserService()

        // Tier 1: Shizuku Privileged Scan (ADB Shell or Root)
        if (shizukuService != null) {
            val isRoot = runCatching { shizukuService.processUid == 0 }.getOrDefault(false)
            sourcesUsed.add(if (isRoot) "Shizuku (Root)" else "Shizuku")

            val entries = runCatching {
                shizukuService.scanCacheEntries(buildShizukuRoots(isRoot), MIN_MEDIA_SIZE_BYTES)
            }.getOrElse { emptyList() }

            for (raw in entries) {
                val parts = raw.split("|")
                if (parts.isEmpty()) continue
                if (parts[0] == "DIAG") {
                    when (parts.getOrNull(1)) {
                        "OK" -> accessibleDirs++
                        "BLOCKED" -> blockedDirs++
                        "FOLDER" -> {
                            val folderPath = parts.getOrNull(2)
                            val count = parts.getOrNull(3) ?: "0"
                            if (!folderPath.isNullOrBlank()) {
                                discoveredFolders.add("$folderPath ($count)")
                            }
                        }
                    }
                    continue
                }
                if (parts.size < 4) continue

                totalCandidates++
                val type = parts[0]
                val path = parts[1]
                val sizeBytes = parts[2].toLongOrNull() ?: 0L
                val modifiedMs = parts[3].toLongOrNull() ?: System.currentTimeMillis()
                val isSegmentDir = type == "SEG_DIR"

                val outcome = processShizukuCandidate(
                    service = shizukuService,
                    path = path,
                    sizeBytes = sizeBytes,
                    modifiedMs = modifiedMs,
                    isSegmentDir = isSegmentDir
                )
                when (outcome) {
                    ImportOutcome.IMPORTED -> newlyImported++
                    ImportOutcome.DUPLICATE -> skippedDuplicates++
                    ImportOutcome.UNPLAYABLE -> skippedUnplayable++
                }
            }
        }

        // Tier 2: SAF Folder Picker Scan (user-picked folder via ACTION_OPEN_DOCUMENT_TREE)
        if (!safTreeUriString.isNullOrBlank()) {
            val treeUri = runCatching { Uri.parse(safTreeUriString) }.getOrNull()
            if (treeUri != null) {
                sourcesUsed.add("مجلد النظام (SAF)")
                val safResult = scanSafTree(treeUri)
                accessibleDirs += safResult.accessibleDirs
                totalCandidates += safResult.totalCandidates
                newlyImported += safResult.newlyImported
                skippedDuplicates += safResult.skippedDuplicates
                skippedUnplayable += safResult.skippedUnplayable
            }
        }

        // Tier 3: Direct Public/Legacy Storage Scan (Android 8-10 + Android/media + Movies/TikTok)
        // Always run for public TikTok folders, or if Shizuku wasn't bound.
        val directRoots = buildDirectReadableRoots()
        var foundDirectDir = false
        for (root in directRoots) {
            val dir = File(root)
            if (!dir.exists()) continue
            val list = dir.listFiles()
            if (list == null) {
                if (shizukuService == null) blockedDirs++
                continue
            }
            if (!foundDirectDir) {
                sourcesUsed.add("التخزين المباشر")
                foundDirectDir = true
            }
            accessibleDirs++
            val directFiles = mutableListOf<File>()
            walkDirectFiles(dir, directFiles, HashSet(), depth = 0)
            for (file in directFiles) {
                totalCandidates++
                val outcome = processDirectFile(file)
                when (outcome) {
                    ImportOutcome.IMPORTED -> newlyImported++
                    ImportOutcome.DUPLICATE -> skippedDuplicates++
                    ImportOutcome.UNPLAYABLE -> skippedUnplayable++
                }
            }
        }

        val diagText = buildDiagnosticSummary(
            sourcesUsed = sourcesUsed,
            accessibleDirs = accessibleDirs,
            blockedDirs = blockedDirs,
            totalCandidates = totalCandidates,
            newlyImported = newlyImported,
            skippedDuplicates = skippedDuplicates,
            skippedUnplayable = skippedUnplayable
        )

        val errMsg = if (sourcesUsed.isEmpty() && blockedDirs > 0 && totalCandidates == 0) {
            "النظام يحظر قراءة مجلد Android/data. فعّل Shizuku أو اختر المجلد عبر زر «اختيار مجلد الكاش»."
        } else null

        ScanReport(
            totalCandidates = totalCandidates,
            newlyImported = newlyImported,
            skippedDuplicates = skippedDuplicates,
            skippedUnplayable = skippedUnplayable,
            accessibleDirs = accessibleDirs,
            blockedDirs = blockedDirs,
            sourcesUsed = sourcesUsed,
            discoveredFolders = discoveredFolders.distinct(),
            diagnosticSummary = diagText,
            errorMessage = errMsg
        )
    }

    private enum class ImportOutcome { IMPORTED, DUPLICATE, UNPLAYABLE }

    private suspend fun processShizukuCandidate(
        service: com.tikcachekeeper.shizuku.IShizukuCacheService,
        path: String,
        sizeBytes: Long,
        modifiedMs: Long,
        isSegmentDir: Boolean
    ): ImportOutcome {
        val sourceFingerprint = "$path:$sizeBytes:$modifiedMs"
        if (skippedDao.isSkipped(sourceFingerprint)) return ImportOutcome.DUPLICATE

        if (!isSegmentDir) {
            val header = runCatching { service.readFileHeader(path, 4096) }.getOrDefault(ByteArray(0))
            if (!isPotentialVideoCandidate(File(path).name, sizeBytes, header)) {
                recordSkipped(sourceFingerprint, path, "ليس ملف فيديو أو ترويسة مدعومة")
                return ImportOutcome.UNPLAYABLE
            }
        }

        val videoId = UUID.randomUUID().toString()
        val vaultFile = File(repository.getVaultDir(), "tik_${videoId.take(12)}.mp4")
        val sha256 = runCatching {
            service.copyEntryToVault(path, isSegmentDir, vaultFile.absolutePath)
        }.getOrNull()

        return finalizeCopiedVaultFile(
            videoId = videoId,
            vaultFile = vaultFile,
            sha256 = sha256,
            sourceFingerprint = sourceFingerprint,
            sourcePath = path,
            modifiedMs = modifiedMs
        )
    }

    private fun walkDirectFiles(
        dir: File,
        out: MutableList<File>,
        visited: MutableSet<String>,
        depth: Int
    ) {
        if (depth > 8) return
        if (depth > 0 && dir.name.lowercase() in SKIP_DIR_NAMES) return
        val canonical = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
        if (!visited.add(canonical)) return

        val children = dir.listFiles() ?: return
        for (child in children) {
            if (child.isDirectory) {
                walkDirectFiles(child, out, visited, depth + 1)
            } else if (child.isFile) {
                val ext = child.extension.lowercase()
                if (ext in SKIP_EXTENSIONS) continue
                if (child.length() >= MIN_MEDIA_SIZE_BYTES) {
                    out.add(child)
                }
            }
        }
    }

    private suspend fun processDirectFile(file: File): ImportOutcome {
        val path = file.absolutePath
        val sizeBytes = file.length()
        val modifiedMs = file.lastModified()
        val sourceFingerprint = "direct:$path:$sizeBytes:$modifiedMs"
        if (skippedDao.isSkipped(sourceFingerprint)) return ImportOutcome.DUPLICATE

        val headBuf = runCatching {
            FileInputStream(file).use { readUpTo(it, 8192) }
        }.getOrDefault(ByteArray(0))

        if (!isPotentialVideoCandidate(file.name, sizeBytes, headBuf)) {
            recordSkipped(sourceFingerprint, path, "ملف كاش غير مرئي كفيديو")
            return ImportOutcome.UNPLAYABLE
        }

        val nodeConf = readDirectCompanionNodeConf(file)
        val videoId = UUID.randomUUID().toString()
        val vaultFile = File(repository.getVaultDir(), "tik_${videoId.take(12)}.mp4")

        val sha256 = runCatching {
            FileInputStream(file).use { input ->
                copyStreamWithRepair(input, nodeConf, vaultFile)
            }
        }.getOrNull()

        return finalizeCopiedVaultFile(
            videoId = videoId,
            vaultFile = vaultFile,
            sha256 = sha256,
            sourceFingerprint = sourceFingerprint,
            sourcePath = path,
            modifiedMs = modifiedMs
        )
    }

    private data class SafScanStats(
        val accessibleDirs: Int,
        val totalCandidates: Int,
        val newlyImported: Int,
        val skippedDuplicates: Int,
        val skippedUnplayable: Int
    )

    private suspend fun scanSafTree(treeUri: Uri): SafScanStats {
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return SafScanStats(0, 0, 0, 0, 0)

        var accessible = 0
        var total = 0
        var imported = 0
        var dupes = 0
        var unplayable = 0

        suspend fun walkSaf(docId: String, depth: Int) {
            if (depth > 8) return
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val items = mutableListOf<SafDocItem>()

            runCatching {
                context.contentResolver.query(
                    childrenUri,
                    arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE,
                        DocumentsContract.Document.COLUMN_SIZE,
                        DocumentsContract.Document.COLUMN_LAST_MODIFIED
                    ),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    accessible++
                    val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                    val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                    while (cursor.moveToNext()) {
                        val cId = if (idCol >= 0) cursor.getString(idCol) else continue
                        val cName = if (nameCol >= 0) cursor.getString(nameCol) ?: "" else ""
                        val cMime = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "" else ""
                        val cSize = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                        val cMod = if (modCol >= 0) cursor.getLong(modCol) else 0L
                        items.add(SafDocItem(cId, cName, cMime, cSize, cMod))
                    }
                }
            }

            val nodeConfByBase = HashMap<String, SafDocItem>()
            for (item in items) {
                val lower = item.name.lowercase()
                if (lower.endsWith(".mdlnodeconf") || lower.endsWith(".mdl.nodeconf") || lower.endsWith(".nodeconf")) {
                    val base = lower
                        .removeSuffix(".mdlnodeconf")
                        .removeSuffix(".mdl.nodeconf")
                        .removeSuffix(".nodeconf")
                        .removeSuffix(".mdl")
                    nodeConfByBase[base] = item
                }
            }

            for (item in items) {
                if (item.mimeType == DocumentsContract.Document.MIME_TYPE_DIR) {
                    if (item.name.lowercase() !in SKIP_DIR_NAMES) {
                        walkSaf(item.docId, depth + 1)
                    }
                    continue
                }

                val ext = item.name.substringAfterLast('.', "").lowercase()
                if (ext in SKIP_EXTENSIONS) continue
                if (item.sizeBytes in 1 until MIN_MEDIA_SIZE_BYTES) continue

                total++
                val fp = "saf:${item.docId}:${item.sizeBytes}:${item.lastModifiedMs}"
                if (skippedDao.isSkipped(fp)) {
                    dupes++
                    continue
                }

                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, item.docId)
                val headBuf = runCatching {
                    context.contentResolver.openInputStream(docUri)?.use { readUpTo(it, 8192) }
                }.getOrNull() ?: ByteArray(0)

                if (!isPotentialVideoCandidate(item.name, item.sizeBytes, headBuf)) {
                    recordSkipped(fp, item.name, "ملف كاش غير مرئي كفيديو")
                    unplayable++
                    continue
                }

                val baseKey = item.name.lowercase().removeSuffix(".mdl")
                val confDoc = nodeConfByBase[baseKey]
                val confBytes = confDoc?.let { conf ->
                    val confUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, conf.docId)
                    runCatching {
                        context.contentResolver.openInputStream(confUri)?.use { readUpTo(it, 8192) }
                    }.getOrNull()
                }

                val videoId = UUID.randomUUID().toString()
                val vaultFile = File(repository.getVaultDir(), "tik_${videoId.take(12)}.mp4")
                val sha256 = runCatching {
                    context.contentResolver.openInputStream(docUri)?.use { input ->
                        copyStreamWithRepair(input, confBytes, vaultFile)
                    }
                }.getOrNull()

                when (
                    finalizeCopiedVaultFile(
                        videoId = videoId,
                        vaultFile = vaultFile,
                        sha256 = sha256,
                        sourceFingerprint = fp,
                        sourcePath = item.name,
                        modifiedMs = item.lastModifiedMs
                    )
                ) {
                    ImportOutcome.IMPORTED -> imported++
                    ImportOutcome.DUPLICATE -> dupes++
                    ImportOutcome.UNPLAYABLE -> unplayable++
                }
            }
        }

        walkSaf(rootDocId, depth = 0)
        return SafScanStats(accessible, total, imported, dupes, unplayable)
    }

    private suspend fun finalizeCopiedVaultFile(
        videoId: String,
        vaultFile: File,
        sha256: String?,
        sourceFingerprint: String,
        sourcePath: String,
        modifiedMs: Long
    ): ImportOutcome {
        if (sha256.isNullOrBlank() || !vaultFile.exists() || vaultFile.length() == 0L) {
            runCatching { vaultFile.delete() }
            recordSkipped(sourceFingerprint, sourcePath, "تعذر قراءة أو نسخ الملف من الكاش")
            return ImportOutcome.UNPLAYABLE
        }

        if (videoDao.existsByHash(sha256)) {
            runCatching { vaultFile.delete() }
            return ImportOutcome.DUPLICATE
        }

        val validation = validateAndExtractMeta(vaultFile, videoId)
        if (!validation.isPlayable) {
            runCatching { vaultFile.delete() }
            recordSkipped(sourceFingerprint, sourcePath, validation.errorNote ?: "ملف مشفر أو غير صالح للتشغيل")
            return ImportOutcome.UNPLAYABLE
        }

        val detectedPkg = TIKTOK_PACKAGES.firstOrNull { sourcePath.contains(it) }
            ?: "com.zhiliaoapp.musically"

        val entity = CachedVideoEntity(
            id = videoId,
            contentHash = sha256,
            localFilePath = vaultFile.absolutePath,
            thumbnailPath = validation.thumbnailPath,
            sourceFileName = File(sourcePath).name,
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
        return ImportOutcome.IMPORTED
    }

    private suspend fun recordSkipped(fingerprint: String, path: String, reason: String) {
        skippedDao.insert(
            SkippedCacheEntity(
                sourceFingerprint = fingerprint,
                sourcePath = path,
                reason = reason,
                loggedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    private fun isPotentialVideoCandidate(fileName: String, sizeBytes: Long, header: ByteArray): Boolean {
        val detected = VideoHeaderInspector.inspectMagicBytes(header)
        if (detected != VideoHeaderInspector.DetectedFormat.UNKNOWN) return true

        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext in KNOWN_MEDIA_EXTENSIONS) return true

        // Extensionless TikTok cache blobs (or .0 / .tmp / .dat) >= 120 KB deserve MediaMetadataRetriever probing
        if (sizeBytes >= 120_000L && (ext.isEmpty() || ext == "0" || ext == "tmp" || ext == "dat" || ext == "cache")) {
            return true
        }
        return false
    }

    private fun readDirectCompanionNodeConf(file: File): ByteArray? {
        val parent = file.parentFile ?: return null
        val name = file.name
        val base = name.removeSuffix(".mdl").removeSuffix(".MDL")
        val candidates = listOf(
            File(parent, "$base.mdlnodeconf"),
            File(parent, "$base.mdl.nodeconf"),
            File(parent, "$name.nodeconf"),
            File(parent, "$name.mdlnodeconf")
        )
        for (cand in candidates) {
            if (cand.exists() && cand.isFile && cand.length() in 16..8192) {
                return runCatching { cand.readBytes() }.getOrNull()
            }
        }
        return null
    }

    private fun copyStreamWithRepair(
        input: InputStream,
        nodeConfBytes: ByteArray?,
        dst: File
    ): String {
        dst.parentFile?.mkdirs()
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)

        FileOutputStream(dst).use { out ->
            val headBuf = readUpTo(input, 8192)
            val plan = VideoHeaderInspector.createPatchPlan(headBuf, nodeConfBytes)

            if (plan.overridePrefix != null && plan.overrideReplaceLength in 1..headBuf.size) {
                val prefix = plan.overridePrefix
                digest.update(prefix)
                out.write(prefix)

                val restStart = plan.overrideReplaceLength
                if (restStart < headBuf.size) {
                    val remLen = headBuf.size - restStart
                    digest.update(headBuf, restStart, remLen)
                    out.write(headBuf, restStart, remLen)
                }
            } else if (plan.skipInputBytes > 0 && plan.skipInputBytes < headBuf.size) {
                val remLen = headBuf.size - plan.skipInputBytes
                digest.update(headBuf, plan.skipInputBytes, remLen)
                out.write(headBuf, plan.skipInputBytes, remLen)
            } else if (headBuf.isNotEmpty()) {
                digest.update(headBuf)
                out.write(headBuf)
            }

            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
                out.write(buffer, 0, read)
            }
        }

        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun readUpTo(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArray(maxBytes)
        var total = 0
        while (total < maxBytes) {
            val n = input.read(out, total, maxBytes - total)
            if (n <= 0) break
            total += n
        }
        return if (total == maxBytes) out else out.copyOf(total)
    }

    private data class ValidationResult(
        val isPlayable: Boolean,
        val durationMs: Long? = null,
        val thumbnailPath: String? = null,
        val errorNote: String? = null
    )

    private fun validateAndExtractMeta(
        videoFile: File,
        videoId: String
    ): ValidationResult {
        val retriever = MediaMetadataRetriever()
        var durationMs: Long? = null
        var thumbPath: String? = null
        var hasVideoTrack = false
        var extractedFrame = false

        try {
            retriever.setDataSource(videoFile.absolutePath)
            val hasVideoStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
            hasVideoTrack = hasVideoStr.equals("yes", ignoreCase = true)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()

            val frameTimeUs = ((durationMs ?: 1000L).coerceIn(0L, 1200L) / 2L) * 1000L
            val bitmap = retriever.getFrameAtTime(
                frameTimeUs,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            ) ?: retriever.getFrameAtTime(0L)

            if (bitmap != null) {
                extractedFrame = true
                val thumbFile = File(repository.getThumbsDir(), "thumb_${videoId.take(12)}.jpg")
                FileOutputStream(thumbFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
                }
                bitmap.recycle()
                thumbPath = thumbFile.absolutePath
            }
        } catch (t: Throwable) {
            return ValidationResult(
                isPlayable = false,
                errorNote = "تعذر فك ترميز الفيديو: ${t.message}"
            )
        } finally {
            runCatching { retriever.release() }
        }

        val valid = hasVideoTrack || extractedFrame || (durationMs != null && durationMs >= 500L)
        if (!valid) {
            thumbPath?.let { runCatching { File(it).delete() } }
            return ValidationResult(isPlayable = false, errorNote = "الملف لا يحتوي على مسار فيديو صالح")
        }

        return ValidationResult(
            isPlayable = true,
            durationMs = durationMs,
            thumbnailPath = thumbPath
        )
    }

    private fun buildDiagnosticSummary(
        sourcesUsed: List<String>,
        accessibleDirs: Int,
        blockedDirs: Int,
        totalCandidates: Int,
        newlyImported: Int,
        skippedDuplicates: Int,
        skippedUnplayable: Int
    ): String {
        val srcLabel = if (sourcesUsed.isEmpty()) "لا يوجد مصدر متاح" else sourcesUsed.joinToString(" + ")
        return "المصادر: $srcLabel · مجلدات مفتوحة: $accessibleDirs" +
            (if (blockedDirs > 0) " · محظورة: $blockedDirs" else "") +
            " · ملفات مفحوصة: $totalCandidates · جديد: $newlyImported · مكرر: $skippedDuplicates · مستبعد: $skippedUnplayable"
    }
}
