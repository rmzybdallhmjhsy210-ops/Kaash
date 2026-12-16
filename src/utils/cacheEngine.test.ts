import test from 'node:test';
import assert from 'node:assert/strict';
import {
  applyAccessibilityDwell,
  inspectVideoHeader,
  playVideoAndTransition,
  runAutoCleanup,
  saveVideoPermanently,
  scanAndImportCandidates,
  toggleVideoTab,
  type CachedVideo,
  type ScanCandidate,
} from './cacheEngine';

const NOW = 1_765_000_000_000;
const DAY_MS = 24 * 60 * 60 * 1000;

function makeVideo(overrides: Partial<CachedVideo> = {}): CachedVideo {
  return {
    id: 'vid_1',
    contentHash: 'hash_1',
    title: 'مقطع تجريبي',
    sourceFileName: 'cache_01.mp4',
    sourcePackage: 'com.zhiliaoapp.musically',
    localFilePath: '/vault/tik_1.mp4',
    thumbnailUrl: '/thumb.jpg',
    capturedAtEpochMs: NOW,
    fileSizeBytes: 3_500_000,
    durationSec: 24,
    watchStatus: 'UNWATCHED',
    watchedAtEpochMs: null,
    savedPermanently: false,
    permanentPublicPath: null,
    ...overrides,
  };
}

test('inspectVideoHeader detects MP4 ftyp, WebM, zeroed .mdl, and rejects invalid headers', () => {
  const mp4 = [0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70, 0x6d, 0x70, 0x34, 0x32];
  const webm = [0x1a, 0x45, 0xdf, 0xa3, 0x9f, 0x42, 0x86, 0x81, 0x01, 0x42, 0xf7, 0x81];
  const zeroedMdl = [
    ...new Array(32).fill(0),
    0x00, 0x00, 0x04, 0x00, 0x6d, 0x6f, 0x6f, 0x76,
  ];
  const junk = [0x7b, 0x22, 0x65, 0x72, 0x72, 0x6f, 0x72, 0x22, 0x3a, 0x31, 0x7d, 0x0a];

  assert.equal(inspectVideoHeader(mp4), 'MP4_OR_FMP4');
  assert.equal(inspectVideoHeader(webm), 'WEBM_MATROSKA');
  assert.equal(inspectVideoHeader(zeroedMdl), 'PATCHABLE_MDL');
  assert.equal(inspectVideoHeader(junk), 'UNKNOWN');
});

test('scanAndImportCandidates deduplicates hashes and safely skips unplayable blobs', () => {
  const existing = [makeVideo({ contentHash: 'dup_hash' })];
  const mp4Header = [0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70, 0x69, 0x73, 0x6f, 0x6d];
  const candidates: ScanCandidate[] = [
    {
      sourcePath: '/cache/a.mp4',
      sourceFileName: 'a.mp4',
      sourcePackage: 'com.zhiliaoapp.musically',
      fileSizeBytes: 2_100_000,
      modifiedEpochMs: NOW,
      contentHash: 'dup_hash',
      headerBytes: mp4Header,
      durationSec: 15,
      isPlayable: true,
      title: 'مكرر',
      thumbnailUrl: '/t1.jpg',
    },
    {
      sourcePath: '/cache/bad.dat',
      sourceFileName: 'bad.dat',
      sourcePackage: 'com.zhiliaoapp.musically',
      fileSizeBytes: 500_000,
      modifiedEpochMs: NOW,
      contentHash: 'bad_hash',
      headerBytes: [0x00, 0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08, 0x09, 0x0a, 0x0b],
      durationSec: 0,
      isPlayable: false,
      title: 'معطوب',
      thumbnailUrl: '/t2.jpg',
    },
    {
      sourcePath: '/cache/good.mdl',
      sourceFileName: 'good.mdl',
      sourcePackage: 'com.zhiliaoapp.musically',
      fileSizeBytes: 4_200_000,
      modifiedEpochMs: NOW,
      contentHash: 'fresh_hash',
      headerBytes: mp4Header,
      durationSec: 32,
      isPlayable: true,
      title: 'جديد',
      thumbnailUrl: '/t3.jpg',
    },
  ];

  const result = scanAndImportCandidates(candidates, existing, new Set(), NOW);
  assert.equal(result.summary.newlyImported, 1);
  assert.equal(result.summary.skippedDuplicates, 1);
  assert.equal(result.summary.skippedUnplayable, 1);
  assert.equal(result.videos.length, 2);
  assert.equal(result.videos[0].watchStatus, 'UNWATCHED');
});

test('playing an UNWATCHED video automatically moves it to WATCHED_TODAY', () => {
  const list = [makeVideo({ id: 'v1', watchStatus: 'UNWATCHED' })];
  const updated = playVideoAndTransition(list, 'v1', NOW + 5000);
  assert.equal(updated[0].watchStatus, 'WATCHED_TODAY');
  assert.equal(updated[0].watchedAtEpochMs, NOW + 5000);

  const toggledBack = toggleVideoTab(updated, 'v1', NOW + 6000);
  assert.equal(toggledBack[0].watchStatus, 'UNWATCHED');
  assert.equal(toggledBack[0].watchedAtEpochMs, null);
});

test('accessibility dwell only marks watched when inside TikTok >= thresholdSeconds', () => {
  const list = [makeVideo({ id: 'v1', watchStatus: 'UNWATCHED' })];

  const exitedEarly = applyAccessibilityDwell(list, false, 3, 2, NOW);
  assert.equal(exitedEarly.markedCount, 0);
  assert.equal(exitedEarly.videos[0].watchStatus, 'UNWATCHED');

  const tooShort = applyAccessibilityDwell(list, true, 1, 2, NOW);
  assert.equal(tooShort.markedCount, 0);

  const watched = applyAccessibilityDwell(list, true, 2, 2, NOW + 2000);
  assert.equal(watched.markedCount, 1);
  assert.equal(watched.videos[0].watchStatus, 'WATCHED_TODAY');
});

test('auto-cleanup deletes expired non-permanent videos and preserves SAVED_PERMANENTLY', () => {
  const oldTemp = makeVideo({
    id: 'old_temp',
    capturedAtEpochMs: NOW - 4 * DAY_MS,
    fileSizeBytes: 5_000_000,
    savedPermanently: false,
  });
  const oldSaved = saveVideoPermanently(
    [makeVideo({ id: 'old_saved', capturedAtEpochMs: NOW - 10 * DAY_MS, fileSizeBytes: 8_000_000 })],
    'old_saved'
  )[0];
  const freshTemp = makeVideo({
    id: 'fresh_temp',
    capturedAtEpochMs: NOW - 1 * DAY_MS,
    fileSizeBytes: 3_000_000,
  });

  const cleanup = runAutoCleanup([oldTemp, oldSaved, freshTemp], 3, NOW);
  assert.equal(cleanup.deletedCount, 1);
  assert.equal(cleanup.freedBytes, 5_000_000);
  assert.deepEqual(
    cleanup.remainingVideos.map((v) => v.id),
    ['old_saved', 'fresh_temp']
  );

  const disabledCleanup = runAutoCleanup([oldTemp, oldSaved], -1, NOW);
  assert.equal(disabledCleanup.deletedCount, 0);
  assert.equal(disabledCleanup.remainingVideos.length, 2);
});
