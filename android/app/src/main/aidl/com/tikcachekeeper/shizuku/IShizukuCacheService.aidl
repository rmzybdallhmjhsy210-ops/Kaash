package com.tikcachekeeper.shizuku;

interface IShizukuCacheService {
    /**
     * Lists candidate media files and segment folders inside TikTok cache directories.
     * Each returned string is formatted as:
     * "TYPE|PATH|SIZE_BYTES|LAST_MODIFIED_MS"
     * where TYPE is "FILE" or "SEG_DIR".
     */
    List<String> scanCacheEntries(in List<String> rootPaths, long minSizeBytes);

    /**
     * Reads first [length] bytes of a file for header inspection (MP4/fMP4/WebM/TS).
     */
    byte[] readFileHeader(String path, int length);

    /**
     * Copies a privileged cache file (or assembles sequential segments from a directory)
     * into a readable destination path inside the app's external files vault.
     * Returns the SHA-256 hex digest on success, or null on failure.
     */
    String copyEntryToVault(String sourcePath, boolean isSegmentDir, String destinationPath);

    void destroy();
}
