export type WatchStatus = 'UNWATCHED' | 'WATCHED_TODAY';

export type ShizukuStatus =
  | 'NOT_INSTALLED'
  | 'NOT_RUNNING'
  | 'PERMISSION_REQUIRED'
  | 'READY';

export type RetentionDays = 1 | 2 | 3 | 7 | -1;

export interface CachedVideo {
  id: string;
  contentHash: string;
  title: string;
  sourceFileName: string;
  sourcePackage: string;
  localFilePath: string;
  thumbnailUrl: string;
  capturedAtEpochMs: number;
  fileSizeBytes: number;
  durationSec: number;
  watchStatus: WatchStatus;
  watchedAtEpochMs: number | null;
  savedPermanently: boolean;
  permanentPublicPath: string | null;
}

export interface ScanCandidate {
  sourcePath: string;
  sourceFileName: string;
  sourcePackage: string;
  fileSizeBytes: number;
  modifiedEpochMs: number;
  contentHash: string;
  headerBytes: number[];
  durationSec: number;
  isPlayable: boolean;
  title: string;
  thumbnailUrl: string;
}

export interface ScanSummary {
  totalCandidates: number;
  newlyImported: number;
  skippedDuplicates: number;
  skippedUnplayable: number;
}

export interface CleanupResult {
  remainingVideos: CachedVideo[];
  deletedCount: number;
  freedBytes: number;
}

export type DetectedContainer =
  | 'MP4_OR_FMP4'
  | 'WEBM_MATROSKA'
  | 'MPEG_TS'
  | 'PATCHABLE_MDL'
  | 'UNKNOWN';

export function inspectVideoHeader(bytes: number[]): DetectedContainer {
  if (bytes.length < 12) return 'UNKNOWN';

  const ascii = (offset: number, len: number) =>
    String.fromCharCode(...bytes.slice(offset, offset + len));

  const boxType = ascii(4, 4);
  if (
    boxType === 'ftyp' ||
    boxType === 'styp' ||
    boxType === 'moof' ||
    boxType === 'mdat' ||
    boxType === 'free'
  ) {
    return 'MP4_OR_FMP4';
  }

  let leadingZeros = 0;
  for (const b of bytes) {
    if (b === 0) leadingZeros++;
    else break;
  }
  if (leadingZeros >= 28) {
    return 'PATCHABLE_MDL';
  }

  const scanLimit = Math.min(bytes.length - 4, 256);
  for (let i = 0; i <= scanLimit; i++) {
    const tag = ascii(i, 4);
    if (tag === 'ftyp' || tag === 'moof') {
      return 'MP4_OR_FMP4';
    }
  }

  if (
    bytes[0] === 0x1a &&
    bytes[1] === 0x45 &&
    bytes[2] === 0xdf &&
    bytes[3] === 0xa3
  ) {
    return 'WEBM_MATROSKA';
  }

  if (bytes[0] === 0x47 && (bytes.length < 189 || bytes[188] === 0x47)) {
    return 'MPEG_TS';
  }

  return 'UNKNOWN';
}

export function scanAndImportCandidates(
  candidates: ScanCandidate[],
  existingVideos: CachedVideo[],
  skippedFingerprints: Set<string>,
  nowMs: number
): {
  videos: CachedVideo[];
  skippedFingerprints: Set<string>;
  summary: ScanSummary;
} {
  const existingHashes = new Set(existingVideos.map((v) => v.contentHash));
  const nextSkipped = new Set(skippedFingerprints);
  const imported: CachedVideo[] = [];

  let skippedDuplicates = 0;
  let skippedUnplayable = 0;

  for (const item of candidates) {
    const fingerprint = `${item.sourcePath}:${item.fileSizeBytes}:${item.modifiedEpochMs}`;
    if (nextSkipped.has(fingerprint) || existingHashes.has(item.contentHash)) {
      skippedDuplicates++;
      continue;
    }

    const format = inspectVideoHeader(item.headerBytes);
    if (format === 'UNKNOWN' || !item.isPlayable || item.fileSizeBytes < 64_000) {
      nextSkipped.add(fingerprint);
      skippedUnplayable++;
      continue;
    }

    const id = `vid_${item.contentHash.slice(0, 8)}_${imported.length}`;
    existingHashes.add(item.contentHash);
    imported.push({
      id,
      contentHash: item.contentHash,
      title: item.title,
      sourceFileName: item.sourceFileName,
      sourcePackage: item.sourcePackage,
      localFilePath: `/Android/data/com.tikcachekeeper/files/tiktok_cache_vault/tik_${item.contentHash.slice(0, 10)}.mp4`,
      thumbnailUrl: item.thumbnailUrl,
      capturedAtEpochMs: item.modifiedEpochMs || nowMs,
      fileSizeBytes: item.fileSizeBytes,
      durationSec: item.durationSec,
      watchStatus: 'UNWATCHED',
      watchedAtEpochMs: null,
      savedPermanently: false,
      permanentPublicPath: null,
    });
  }

  return {
    videos: [...imported, ...existingVideos],
    skippedFingerprints: nextSkipped,
    summary: {
      totalCandidates: candidates.length,
      newlyImported: imported.length,
      skippedDuplicates,
      skippedUnplayable,
    },
  };
}

export function playVideoAndTransition(
  videos: CachedVideo[],
  videoId: string,
  nowMs: number
): CachedVideo[] {
  return videos.map((v) => {
    if (v.id !== videoId) return v;
    if (v.watchStatus === 'UNWATCHED') {
      return {
        ...v,
        watchStatus: 'WATCHED_TODAY',
        watchedAtEpochMs: nowMs,
      };
    }
    return v;
  });
}

export function toggleVideoTab(
  videos: CachedVideo[],
  videoId: string,
  nowMs: number
): CachedVideo[] {
  return videos.map((v) => {
    if (v.id !== videoId) return v;
    const nextStatus: WatchStatus =
      v.watchStatus === 'UNWATCHED' ? 'WATCHED_TODAY' : 'UNWATCHED';
    return {
      ...v,
      watchStatus: nextStatus,
      watchedAtEpochMs: nextStatus === 'WATCHED_TODAY' ? nowMs : null,
    };
  });
}

export function saveVideoPermanently(
  videos: CachedVideo[],
  videoId: string
): CachedVideo[] {
  return videos.map((v) => {
    if (v.id !== videoId) return v;
    return {
      ...v,
      savedPermanently: true,
      permanentPublicPath: `Movies/TikCacheKeeper/TikCache_${v.id.slice(0, 10)}.mp4`,
    };
  });
}

export function applyAccessibilityDwell(
  videos: CachedVideo[],
  isInTikTok: boolean,
  elapsedSeconds: number,
  thresholdSeconds: number,
  nowMs: number
): { videos: CachedVideo[]; markedCount: number } {
  if (!isInTikTok || elapsedSeconds < thresholdSeconds) {
    return { videos, markedCount: 0 };
  }

  const latestUnwatched = videos.find((v) => v.watchStatus === 'UNWATCHED');
  if (!latestUnwatched) {
    return { videos, markedCount: 0 };
  }

  return {
    videos: videos.map((v) =>
      v.id === latestUnwatched.id
        ? { ...v, watchStatus: 'WATCHED_TODAY', watchedAtEpochMs: nowMs }
        : v
    ),
    markedCount: 1,
  };
}

export function runAutoCleanup(
  videos: CachedVideo[],
  retentionDays: RetentionDays,
  nowMs: number
): CleanupResult {
  if (retentionDays <= 0) {
    return { remainingVideos: videos, deletedCount: 0, freedBytes: 0 };
  }

  const cutoffMs = nowMs - retentionDays * 24 * 60 * 60 * 1000;
  const remainingVideos: CachedVideo[] = [];
  let deletedCount = 0;
  let freedBytes = 0;

  for (const video of videos) {
    if (!video.savedPermanently && video.capturedAtEpochMs < cutoffMs) {
      deletedCount++;
      freedBytes += video.fileSizeBytes;
    } else {
      remainingVideos.push(video);
    }
  }

  return { remainingVideos, deletedCount, freedBytes };
}

export function formatBytesMb(bytes: number): string {
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

export function formatDurationSec(sec: number): string {
  const safe = Math.max(0, Math.floor(sec));
  const m = Math.floor(safe / 60);
  const s = safe % 60;
  return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
}
