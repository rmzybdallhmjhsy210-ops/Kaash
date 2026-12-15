package com.tikcachekeeper.shizuku

import android.annotation.SuppressLint
import androidx.annotation.Keep
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.system.exitProcess

/**
 * Runs inside Shizuku's privileged process (ADB Shell / Root UID)
 * allowing read access to /sdcard/Android/data/com.zhiliaoapp.musically/cache on Android 11+.
 */
@Keep
class ShizukuCacheUserService : IShizukuCacheService.Stub() {

    override fun scanCacheEntries(rootPaths: MutableList<String>?, minSizeBytes: Long): MutableList<String> {
        val results = mutableListOf<String>()
        if (rootPaths.isNullOrEmpty()) return results

        for (root in rootPaths) {
            val dir = File(root)
            if (!dir.exists() || !dir.isDirectory) continue
            walkCacheDirectory(dir, minSizeBytes, results, depth = 0)
        }
        return results
    }

    private fun walkCacheDirectory(
        dir: File,
        minSizeBytes: Long,
        out: MutableList<String>,
        depth: Int
    ) {
        if (depth > 4) return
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

        for (child in children) {
            if (child.isDirectory) {
                walkCacheDirectory(child, minSizeBytes, out, depth + 1)
            } else if (child.isFile) {
                val len = child.length()
                if (len >= minSizeBytes) {
                    out.add("FILE|${child.absolutePath}|$len|${child.lastModified()}")
                }
            }
        }
    }

    private fun isSegmentFileName(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".exo") ||
            lower.endsWith(".ts") ||
            Regex("""^.*\.(v|seg|part|chunk)?\d+$""").matches(lower)
    }

    override fun readFileHeader(path: String?, length: Int): ByteArray {
        if (path.isNullOrBlank() || length <= 0) return ByteArray(0)
        val file = File(path)
        if (!file.exists() || !file.isFile) return ByteArray(0)
        return runCatching {
            FileInputStream(file).use { input ->
                val buf = ByteArray(length.coerceAtMost(4096))
                val read = input.read(buf)
                if (read <= 0) ByteArray(0) else buf.copyOf(read)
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
                    FileInputStream(src).use { input ->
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

    private fun extractNumericOrder(fileName: String): Int {
        val match = Regex("""(\d+)""").findAll(fileName).lastOrNull()
        return match?.value?.toIntOrNull() ?: Int.MAX_VALUE
    }

    override fun destroy() {
        exitProcess(0)
    }
}
