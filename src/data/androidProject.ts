import type { CachedVideo, ScanCandidate } from '../utils/cacheEngine';

const rawModules = {
  ...import.meta.glob('/android/**/*', {
    query: '?raw',
    import: 'default',
    eager: true,
  }),
  ...import.meta.glob('/android/.github/**/*', {
    query: '?raw',
    import: 'default',
    eager: true,
  }),
  ...import.meta.glob('/android/.gitignore', {
    query: '?raw',
    import: 'default',
    eager: true,
  }),
} as Record<string, string>;

export interface AndroidSourceFile {
  path: string;
  name: string;
  category:
    | 'Gradle والإعدادات'
    | 'Manifest والموارد'
    | 'Room والتخزين المحلي'
    | 'Shizuku وماسح الكاش'
    | 'Accessibility و WorkManager'
    | 'واجهات Jetpack Compose';
  language: string;
  content: string;
}

function classifyCategory(path: string): AndroidSourceFile['category'] {
  if (
    path.endsWith('.gradle.kts') ||
    path.endsWith('.toml') ||
    path.endsWith('.properties') ||
    path.endsWith('.pro') ||
    path.endsWith('.md') ||
    path.endsWith('.yml') ||
    path.endsWith('.gitignore')
  ) {
    return 'Gradle والإعدادات';
  }
  if (path.includes('/res/') || path.endsWith('AndroidManifest.xml')) {
    return 'Manifest والموارد';
  }
  if (path.includes('/data/')) {
    return 'Room والتخزين المحلي';
  }
  if (path.includes('/shizuku/') || path.includes('/scanner/')) {
    return 'Shizuku وماسح الكاش';
  }
  if (path.includes('/accessibility/') || path.includes('/worker/')) {
    return 'Accessibility و WorkManager';
  }
  return 'واجهات Jetpack Compose';
}

function detectLanguage(path: string): string {
  if (path.endsWith('.kt')) return 'kotlin';
  if (path.endsWith('.kts')) return 'kotlin';
  if (path.endsWith('.xml')) return 'xml';
  if (path.endsWith('.aidl')) return 'aidl';
  if (path.endsWith('.toml')) return 'toml';
  if (path.endsWith('.md')) return 'markdown';
  return 'text';
}

export const ANDROID_PROJECT_FILES: AndroidSourceFile[] = Object.entries(rawModules)
  .map(([fullPath, content]) => {
    const cleanPath = fullPath.replace(/^\/android\//, '');
    const parts = cleanPath.split('/');
    return {
      path: cleanPath,
      name: parts[parts.length - 1],
      category: classifyCategory(cleanPath),
      language: detectLanguage(cleanPath),
      content,
    };
  })
  .sort((a, b) => a.path.localeCompare(b.path));

const NOW = Date.now();
const HOUR = 60 * 60 * 1000;
const DAY = 24 * HOUR;

export const INITIAL_VIDEOS: CachedVideo[] = [
  {
    id: 'vid_unwatched_1',
    contentHash: '9f8e7d6c5b4a3210fedcba9876543210',
    title: 'وصفة باستا بالثوم والريحان',
    sourceFileName: '0a9f2d8e4b1c.mdl',
    sourcePackage: 'com.zhiliaoapp.musically',
    localFilePath: '/Android/data/com.tikcachekeeper/files/tiktok_cache_vault/tik_9f8e7d6c5b.mp4',
    thumbnailUrl: '/src/assets/images/thumb_cooking_clip_1797373097537.jpg',
    capturedAtEpochMs: NOW - 2 * HOUR,
    fileSizeBytes: 6_420_000,
    durationSec: 34,
    watchStatus: 'UNWATCHED',
    watchedAtEpochMs: null,
    savedPermanently: false,
    permanentPublicPath: null,
  },
  {
    id: 'vid_unwatched_2',
    contentHash: '3a4b5c6d7e8f90123456789abcdef012',
    title: 'مسار جبلي عند شروق الشمس',
    sourceFileName: 'seg_dir_alpine_04',
    sourcePackage: 'com.zhiliaoapp.musically',
    localFilePath: '/Android/data/com.tikcachekeeper/files/tiktok_cache_vault/tik_3a4b5c6d7e.mp4',
    thumbnailUrl: '/src/assets/images/thumb_nature_hike_1797373098131.jpg',
    capturedAtEpochMs: NOW - 3 * DAY - 4 * HOUR, // Older than 3 days -> eligible for auto-cleanup!
    fileSizeBytes: 9_150_000,
    durationSec: 47,
    watchStatus: 'UNWATCHED',
    watchedAtEpochMs: null,
    savedPermanently: false,
    permanentPublicPath: null,
  },
  {
    id: 'vid_watched_1',
    contentHash: '7c8d9e0f1a2b3c4d5e6f7a8b9c0d1e2f',
    title: 'تجهيز مكتب برمجة هادئ',
    sourceFileName: '44bc19a0e3d1.exo',
    sourcePackage: 'com.ss.android.ugc.trill',
    localFilePath: '/Android/data/com.tikcachekeeper/files/tiktok_cache_vault/tik_7c8d9e0f1a.mp4',
    thumbnailUrl: '/src/assets/images/thumb_tech_desk_1797373098121.jpg',
    capturedAtEpochMs: NOW - 5 * HOUR,
    fileSizeBytes: 5_280_000,
    durationSec: 26,
    watchStatus: 'WATCHED_TODAY',
    watchedAtEpochMs: NOW - 1 * HOUR,
    savedPermanently: true,
    permanentPublicPath: 'Movies/TikCacheKeeper/TikCache_vid_watched.mp4',
  },
];

export const SIMULATED_CACHE_CANDIDATES: ScanCandidate[] = [
  {
    sourcePath: '/sdcard/Android/data/com.zhiliaoapp.musically/cache/video/88e1f02a.mdl',
    sourceFileName: '88e1f02a.mdl',
    sourcePackage: 'com.zhiliaoapp.musically',
    fileSizeBytes: 4_850_000,
    modifiedEpochMs: NOW - 15 * 60 * 1000,
    contentHash: 'e1f02a99887766554433221100ffeedd',
    headerBytes: [0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70, 0x6d, 0x70, 0x34, 0x32],
    durationSec: 21,
    isPlayable: true,
    title: 'تحضير قهوة لاتيه صباحية',
    thumbnailUrl: '/src/assets/images/thumb_coffee_pour_1797373097750.jpg',
  },
  {
    sourcePath: '/sdcard/Android/data/com.zhiliaoapp.musically/cache/video/0a9f2d8e4b1c.mdl',
    sourceFileName: '0a9f2d8e4b1c.mdl',
    sourcePackage: 'com.zhiliaoapp.musically',
    fileSizeBytes: 6_420_000,
    modifiedEpochMs: NOW - 2 * HOUR,
    contentHash: '9f8e7d6c5b4a3210fedcba9876543210', // Duplicate hash
    headerBytes: [0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70, 0x69, 0x73, 0x6f, 0x6d],
    durationSec: 34,
    isPlayable: true,
    title: 'وصفة باستا بالثوم والريحان',
    thumbnailUrl: '/src/assets/images/thumb_cooking_clip_1797373097537.jpg',
  },
  {
    sourcePath: '/sdcard/Android/data/com.zhiliaoapp.musically/cache/cache/corrupt_chunk.tmp',
    sourceFileName: 'corrupt_chunk.tmp',
    sourcePackage: 'com.zhiliaoapp.musically',
    fileSizeBytes: 310_000,
    modifiedEpochMs: NOW - 30 * 60 * 1000,
    contentHash: 'bad000111222333444',
    headerBytes: [0x7b, 0x22, 0x63, 0x6f, 0x64, 0x65, 0x22, 0x3a, 0x34, 0x30, 0x34, 0x7d],
    durationSec: 0,
    isPlayable: false,
    title: 'جزء تالف',
    thumbnailUrl: '',
  },
];
