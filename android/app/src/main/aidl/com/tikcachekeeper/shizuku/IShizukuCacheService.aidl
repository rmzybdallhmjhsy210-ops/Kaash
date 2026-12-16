package com.tikcachekeeper.shizuku;

interface IShizukuCacheService {
    /**
     * Returns UID of the Shizuku service process (0 = Root, 2000 = ADB Shell).
     */
    int getProcessUid();

    /**
     * Lists candidate media files and segment folders inside TikTok cache directories.
     * Automatically discovers TikTok package folders under Android/data as well.
     * Diagnostic entries use prefix "DIAG|..."
     * Media entries use "FILE|PATH|SIZE_BYTES|LAST_MODIFIED_MS" or "SEG_DIR|PATH|SIZE_BYTES|LAST_MODIFIED_MS".
     */
    List<String> scanCacheEntries(in List<String> rootPaths, long minSizeBytes);

    /**
     * Reads first [length] bytes of a file for header inspection (MP4/fMP4/WebM/TS/MDL).
     */
    byte[] readFileHeader(String path, int length);

    /**
     * Copies a privileged cache file (applying TikTok .mdl header repair when needed)
     * or assembles sequential segments from a directory into the app vault.
     * Returns the SHA-256 hex digest on success, or null on failure.
     */
    String copyEntryToVault(String sourcePath, boolean isSegmentDir, String destinationPath);

    void destroy();
}
