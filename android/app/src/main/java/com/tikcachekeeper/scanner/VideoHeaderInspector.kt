package com.tikcachekeeper.scanner

import java.nio.ByteBuffer
import java.nio.ByteOrder

object VideoHeaderInspector {

    enum class DetectedFormat {
        MP4_OR_FMP4,
        WEBM_MATROSKA,
        MPEG_TS,
        PATCHABLE_MDL,
        UNKNOWN
    }

    data class StreamPatchPlan(
        val format: DetectedFormat,
        val skipInputBytes: Int = 0,
        val overridePrefix: ByteArray? = null,
        val overrideReplaceLength: Int = 0
    )

    private val STANDARD_FTYP_BOX = byteArrayOf(
        0x00, 0x00, 0x00, 0x1C, // size = 28
        0x66, 0x74, 0x79, 0x70, // "ftyp"
        0x69, 0x73, 0x6F, 0x6D, // "isom"
        0x00, 0x00, 0x02, 0x00, // minor_version = 512
        0x69, 0x73, 0x6F, 0x6D, // "isom"
        0x69, 0x73, 0x6F, 0x32, // "iso2"
        0x6D, 0x70, 0x34, 0x31  // "mp41"
    )

    private val ISO_BOX_TAGS = setOf("ftyp", "styp", "moov", "moof", "mdat", "free", "wide", "sidx", "meta")

    fun inspectMagicBytes(header: ByteArray): DetectedFormat {
        return createPatchPlan(header, null).format
    }

    fun createPatchPlan(header: ByteArray, nodeConfBytes: ByteArray?): StreamPatchPlan {
        if (header.size < 12) {
            return StreamPatchPlan(DetectedFormat.UNKNOWN)
        }

        // 1. Standard MP4 / fMP4 at offset 0
        val topTag = String(header, 4, 4, Charsets.US_ASCII)
        if (topTag in ISO_BOX_TAGS) {
            return StreamPatchPlan(DetectedFormat.MP4_OR_FMP4)
        }

        // 2. WebM / Matroska EBML header
        if (header[0] == 0x1A.toByte() &&
            header[1] == 0x45.toByte() &&
            header[2] == 0xDF.toByte() &&
            header[3] == 0xA3.toByte()
        ) {
            return StreamPatchPlan(DetectedFormat.WEBM_MATROSKA)
        }

        // 3. MPEG-TS sync byte 0x47
        if (header[0] == 0x47.toByte() && (header.size < 189 || header[188] == 0x47.toByte())) {
            return StreamPatchPlan(DetectedFormat.MPEG_TS)
        }

        // 4. Detect TikTok .mdl files with leading zero-bytes (0x00 * N)
        val leadingZeros = countLeadingZeros(header)
        if (leadingZeros >= 16) {
            val nodeConfHeader = extractNodeConfMp4Header(nodeConfBytes)
            val nextBoxStart = findFirstIsoBoxStart(header, minOffset = 28)
            if (nextBoxStart != null && nextBoxStart >= 28) {
                val patched = buildInPlaceMp4Patch(nextBoxStart, nodeConfHeader)
                if (patched != null) {
                    return StreamPatchPlan(
                        format = DetectedFormat.PATCHABLE_MDL,
                        skipInputBytes = 0,
                        overridePrefix = patched,
                        overrideReplaceLength = nextBoxStart
                    )
                }
            }
            if (nodeConfHeader != null && leadingZeros >= 28) {
                val replaceLen = nodeConfHeader.size.coerceAtMost(leadingZeros)
                return StreamPatchPlan(
                    format = DetectedFormat.PATCHABLE_MDL,
                    skipInputBytes = 0,
                    overridePrefix = nodeConfHeader.copyOf(replaceLen),
                    overrideReplaceLength = replaceLen
                )
            }
            // Fallback: overwrite first 28 zero bytes with standard ftyp box
            if (leadingZeros >= 28) {
                return StreamPatchPlan(
                    format = DetectedFormat.PATCHABLE_MDL,
                    skipInputBytes = 0,
                    overridePrefix = STANDARD_FTYP_BOX.copyOf(),
                    overrideReplaceLength = STANDARD_FTYP_BOX.size
                )
            }
        }

        // 5. Wrapped container where valid [boxSize]ftyp/moof appears deeper in first 4 KB
        val maxSearch = (header.size - 8).coerceAtMost(4096)
        for (i in 4..maxSearch) {
            val tag = String(header, i, 4, Charsets.US_ASCII)
            if (tag == "ftyp" || tag == "styp") {
                val boxStart = i - 4
                val boxSize = readBigEndianInt(header, boxStart)
                if (boxSize in 16..256) {
                    return StreamPatchPlan(
                        format = DetectedFormat.MP4_OR_FMP4,
                        skipInputBytes = boxStart
                    )
                }
            }
        }

        return StreamPatchPlan(DetectedFormat.UNKNOWN)
    }

    private fun countLeadingZeros(bytes: ByteArray): Int {
        var count = 0
        for (b in bytes) {
            if (b.toInt() == 0) count++ else break
        }
        return count
    }

    private fun findFirstIsoBoxStart(header: ByteArray, minOffset: Int): Int? {
        val searchTags = setOf("moov", "mdat", "free", "wide", "sidx", "moof", "meta", "ftyp")
        val limit = (header.size - 4).coerceAtMost(4096)
        for (i in minOffset..limit) {
            val tag = String(header, i, 4, Charsets.US_ASCII)
            if (tag in searchTags) {
                val boxStart = i - 4
                val boxSize = readBigEndianInt(header, boxStart)
                if (boxStart >= 28 && boxSize >= 8 && boxSize < 512 * 1024 * 1024) {
                    return boxStart
                }
            }
        }
        return null
    }

    private fun extractNodeConfMp4Header(nodeConfBytes: ByteArray?): ByteArray? {
        if (nodeConfBytes == null || nodeConfBytes.size < 16) return null
        val limit = nodeConfBytes.size - 4
        for (i in 4..limit) {
            val tag = String(nodeConfBytes, i, 4, Charsets.US_ASCII)
            if (tag == "ftyp") {
                val start = i - 4
                val boxSize = readBigEndianInt(nodeConfBytes, start)
                if (boxSize in 16..128 && start + boxSize <= nodeConfBytes.size) {
                    return nodeConfBytes.copyOfRange(start, nodeConfBytes.size)
                }
            }
        }
        return null
    }

    private fun buildInPlaceMp4Patch(targetSize: Int, nodeConfHeader: ByteArray?): ByteArray? {
        if (targetSize < 28) return null
        val out = ByteArray(targetSize)

        if (nodeConfHeader != null && nodeConfHeader.size <= targetSize) {
            System.arraycopy(nodeConfHeader, 0, out, 0, nodeConfHeader.size)
            val remaining = targetSize - nodeConfHeader.size
            if (remaining >= 8) {
                writeFreeBox(out, nodeConfHeader.size, remaining)
                return out
            } else if (remaining == 0) {
                return out
            }
        }

        System.arraycopy(STANDARD_FTYP_BOX, 0, out, 0, STANDARD_FTYP_BOX.size)
        val remaining = targetSize - STANDARD_FTYP_BOX.size
        if (remaining == 0) return out
        if (remaining >= 8) {
            writeFreeBox(out, STANDARD_FTYP_BOX.size, remaining)
            return out
        }
        return null
    }

    private fun writeFreeBox(dest: ByteArray, offset: Int, boxSize: Int) {
        val sizeBytes = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(boxSize).array()
        System.arraycopy(sizeBytes, 0, dest, offset, 4)
        dest[offset + 4] = 'f'.code.toByte()
        dest[offset + 5] = 'r'.code.toByte()
        dest[offset + 6] = 'e'.code.toByte()
        dest[offset + 7] = 'e'.code.toByte()
    }

    private fun readBigEndianInt(bytes: ByteArray, offset: Int): Int {
        if (offset < 0 || offset + 4 > bytes.size) return -1
        return ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    }
}
