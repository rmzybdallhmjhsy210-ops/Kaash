package com.tikcachekeeper.shizuku

import android.annotation.SuppressLint
import android.os.Process
import androidx.annotation.Keep
import com.tikcachekeeper.scanner.VideoHeaderInspector
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.system.exitProcess

/**
 * Runs inside Shizuku's privileged process (ADB Shell UID 2000 or Root UID 0)
 * allowing read access to /storage/emulated/0/Android/data/com.zhiliaoapp.musically/cache on Android 11+.
 */
@Keep
class ShizukuCacheUserService : IShizukuCacheService.Stub() {

    companion object {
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

        private val TIKTOK_KEYWORDS = listOf("musically", "trill", "tiktok", "aweme")
    }

    override fun getProcessUid(): Int = Process.myUid()

    override fun scanCacheEntries(rootPaths: List<String>?, minSizeBytes: Long): List<String> {
        val results = mutableListOf<String>()
        val combinedRoots = LinkedHashSet<String>()
        if (!rootPaths.isNullOrEmpty()) {
            combinedRoots.addAll(rootPaths)
        }

        // Dynamically discover any TikTok-related package folder in Android/data
        for (androidDataBase in listOf("/storage/emulated/0/Android/data", "/sdcard/Android/data")) {
            val baseDir = File(androidDataBase)
            val pkgDirs = baseDir.listFiles() ?: continue
            for (pkgDir in pkgDirs) {
                if (!pkgDir.isDirectory) continue
                val nameLower = pkgDir.name.lowercase()
                if (TIKTOK_KEYWORDS.any { kw -> nameLower.contains(kw) }) {
                    combinedRoots.add("${pkgDir.absolutePath}/cache")
                    combinedRoots.add("${pkgDir.absolutePath}/files")
                }
            }
        }

        val visitedCanonical = HashSet<String>()

        for (root in combinedRoots) {
            val dir = File(root)
            if (!dir.exists()) continue

            val canonical = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
            if (!visitedCanonical.add(canonical)) continue

            val topChildren = dir.listFiles()
            if (topChildren == null) {
                results.add("DIAG|BLOCKED|$root")
                continue
            }

            results.add("DIAG|OK|$root|${topChildren.size}")
            walkCacheDirectory(dir, minSizeBytes, results, visitedCanonical, depth = 0)
        }
        return results
    }

    private fun walkCacheDirectory(
        dir: File,
        minSizeBytes: Long,
        out: MutableList<String>,
        visitedCanonical: MutableSet<String>,
        depth: Int
    ) {
        if (depth > 8) return
        val dirNameLower = dir.name.lowercase()
        if (depth > 0 && dirNameLower in SKIP_DIR_NAMES) return

        val children = dir.listFiles() ?: return

        // Detect ExoPlayer / TTVideoEngine split-segment folders (e.g. numbered .exo or .v0/.v1 parts)
        val segmentFiles = children.filter { it.isFile && isSegmentFileName(it.name) }
        if (segmentFiles.size >= 2) {
            val totalSize = segmentFiles.sumOf { it.length() }
            val newestMod = segmentFiles.maxOfOrNull { it.lastModified() } ?: dir.lastModified()
            if (totalSize >= minSizeBytes) {
                out.add("SEG_DIR|${dir.absolutePath}|$totalSize|$newestMod")
            }
            return
        }

        var localCandidateCount = 0
        for (child in children) {
            if (child.isDirectory) {
                val childCanonical = runCatching { child.canonicalPath }.getOrDefault(child.absolutePath)
                if (visitedCanonical.add(childCanonical)) {
                    walkCacheDirectory(child, minSizeBytes, out, visitedCanonical, depth + 1)
                }
            } else if (child.isFile) {
                val ext = child.extension.lowercase()
                if (ext in SKIP_EXTENSIONS) continue

                val len = child.length()
                if (len >= minSizeBytes) {
                    localCandidateCount++
                    out.add("FILE|${child.absolutePath}|$len|${child.lastModified()}")
                }
            }
        }
        if (localCandidateCount > 0) {
            out.add("DIAG|FOLDER|${dir.absolutePath}|$localCandidateCount")
        }
    }

    private fun isSegmentFileName(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".exo") ||
            lower.endsWith(".ts") ||
            Regex("""^.*\.(v|seg|part|chunk)\d+$""").matches(lower)
    }

    override fun readFileHeader(path: String?, length: Int): ByteArray {
        if (path.isNullOrBlank() || length <= 0) return ByteArray(0)
        val file = File(path)
        if (!file.exists() || !file.isFile) return ByteArray(0)
        return runCatching {
            FileInputStream(file).use { input ->
                readUpTo(input, length.coerceAtMost(8192))
            }
        }.getOrDefault(ByteArray(0))
    }

    @SuppressLint("SetWorldReadable")
    override fun copyEntryToVault(
        sourcePath: String?,
        isSegmentDir: Boolean,
        destinationPath: String?
    ): String? {
        if (sourcePath.isNullOrBlank() || destinationPath.isNullOrBlank()) return null
        val src = File(sourcePath)
        val dst = File(destinationPath)
        dst.parentFile?.mkdirs()

        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)

            FileOutputStream(dst).use { out ->
                if (!isSegmentDir) {
                    val nodeConfBytes = readCompanionNodeConf(src)
                    FileInputStream(src).use { input ->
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
                } else {
                    val parts = (src.listFiles()?.filter { it.isFile } ?: emptyList())
                        .sortedWith(compareBy({ extractNumericOrder(it.name) }, { it.name }))
                    for (part in parts) {
                        FileInputStream(part).use { input ->
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                digest.update(buffer, 0, read)
                                out.write(buffer, 0, read)
                            }
                        }
                    }
                }
            }

            dst.setReadable(true, false)
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    private fun readCompanionNodeConf(mdlFile: File): ByteArray? {
        val parent = mdlFile.parentFile ?: return null
        val name = mdlFile.name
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

    private fun readUpTo(input: FileInputStream, maxBytes: Int): ByteArray {
        val out = ByteArray(maxBytes)
        var total = 0
        while (total < maxBytes) {
            val n = input.read(out, total, maxBytes - total)
            if (n <= 0) break
            total += n
        }
        return if (total == maxBytes) out else out.copyOf(total)
    }

    private fun extractNumericOrder(fileName: String): Int {
        val match = Regex("""(\d+)""").findAll(fileName).lastOrNull()
        return match?.value?.toIntOrNull() ?: Int.MAX_VALUE
    }

    override fun destroy() {
        exitProcess(0)
    }
}
