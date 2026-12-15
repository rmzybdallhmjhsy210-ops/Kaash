package com.tikcachekeeper.scanner

object VideoHeaderInspector {

    enum class DetectedFormat {
        MP4_OR_FMP4,
        WEBM_MATROSKA,
        MPEG_TS,
        UNKNOWN
    }

    fun inspectMagicBytes(header: ByteArray): DetectedFormat {
        if (header.size < 12) return DetectedFormat.UNKNOWN

        // ISO Base Media File Format: box size (4 bytes) + "ftyp" / "styp" / "moof" / "mdat"
        val boxType = String(header, 4, 4, Charsets.US_ASCII)
        if (boxType == "ftyp" || boxType == "styp" || boxType == "moof" || boxType == "mdat" || boxType == "free") {
            return DetectedFormat.MP4_OR_FMP4
        }

        // Scan first 64 bytes for an ftyp/moof signature in case of short cache header offset
        val limit = (header.size - 4).coerceAtMost(64)
        for (i in 0..limit) {
            val tag = String(header, i, 4, Charsets.US_ASCII)
            if (tag == "ftyp" || tag == "moof") {
                return DetectedFormat.MP4_OR_FMP4
            }
        }

        // WebM / Matroska EBML header: 0x1A 0x45 0xDF 0xA3
        if (header[0] == 0x1A.toByte() &&
            header[1] == 0x45.toByte() &&
            header[2] == 0xDF.toByte() &&
            header[3] == 0xA3.toByte()
        ) {
            return DetectedFormat.WEBM_MATROSKA
        }

        // MPEG-TS sync byte 0x47
        if (header[0] == 0x47.toByte() && (header.size < 189 || header[188] == 0x47.toByte())) {
            return DetectedFormat.MPEG_TS
        }

        return DetectedFormat.UNKNOWN
    }
}
