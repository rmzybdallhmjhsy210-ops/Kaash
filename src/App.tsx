import { useState } from 'react';
import { Download } from 'lucide-react';
import { ArchitectureGuide } from './components/ArchitectureGuide';
import { PhonePreview } from './components/PhonePreview';
import { SourceExplorer } from './components/SourceExplorer';
import {
  ANDROID_PROJECT_FILES,
  INITIAL_VIDEOS,
  SIMULATED_CACHE_CANDIDATES,
} from './data/androidProject';
import {
  applyAccessibilityDwell,
  formatBytesMb,
  playVideoAndTransition,
  runAutoCleanup,
  saveVideoPermanently,
  scanAndImportCandidates,
  toggleVideoTab,
  type CachedVideo,
  type RetentionDays,
  type ScanSummary,
  type ShizukuStatus,
} from './utils/cacheEngine';
import { buildZipArchive } from './utils/zipBuilder';

type WorkspaceSection = 'preview' | 'source' | 'architecture';

export default function App() {
  const [section, setSection] = useState<WorkspaceSection>('preview');
  const [videos, setVideos] = useState<CachedVideo[]>(INITIAL_VIDEOS);
  const [skippedFingerprints, setSkippedFingerprints] = useState<Set<string>>(
    () => new Set()
  );
  const [shizukuStatus, setShizukuStatus] = useState<ShizukuStatus>('PERMISSION_REQUIRED');
  const [accessibilityEnabled, setAccessibilityEnabled] = useState<boolean>(true);
  const [retentionDays, setRetentionDays] = useState<RetentionDays>(3);
  const [watchThresholdSec, setWatchThresholdSec] = useState<number>(2);
  const [lastScanSummary, setLastScanSummary] = useState<ScanSummary | null>(null);
  const [lastCleanupSummary, setLastCleanupSummary] = useState<{
    deletedCount: number;
    freedBytes: number;
    ranAt: number;
  } | null>(null);
  const [deletedUndoStack, setDeletedUndoStack] = useState<CachedVideo | null>(null);
  const [statusBanner, setStatusBanner] = useState<string | null>(null);

  const notify = (msg: string) => {
    setStatusBanner(msg);
  };

  const handleScanCache = () => {
    if (shizukuStatus !== 'READY') {
      notify('يرجى تفعيل Shizuku ومنح الصلاحية أولاً');
      return;
    }
    const result = scanAndImportCandidates(
      SIMULATED_CACHE_CANDIDATES,
      videos,
      skippedFingerprints,
      Date.now()
    );
    setVideos(result.videos);
    setSkippedFingerprints(result.skippedFingerprints);
    setLastScanSummary(result.summary);
    setDeletedUndoStack(null);
    notify(
      `تم استيراد ${result.summary.newlyImported} فيديو جديد (تجاهل ${result.summary.skippedDuplicates} مكرر و${result.summary.skippedUnplayable} غير صالح)`
    );
  };

  const handleSimulateTikTokWatch = () => {
    const res = applyAccessibilityDwell(
      videos,
      true,
      watchThresholdSec,
      watchThresholdSec,
      Date.now()
    );
    setVideos(res.videos);
    setDeletedUndoStack(null);
    if (res.markedCount > 0) {
      notify('تم رصد مشاهدة نشطة في تيك توك ونقل الفيديو إلى «شاهدتها اليوم»');
    } else {
      notify('لا توجد فيديوهات غير مشاهدة لنقلها');
    }
  };

  const handlePlayVideo = (video: CachedVideo) => {
    setVideos((prev) => playVideoAndTransition(prev, video.id, Date.now()));
    setDeletedUndoStack(null);
    if (video.watchStatus === 'UNWATCHED') {
      notify('تم تشغيل الفيديو ونقله تلقائياً إلى «فيديوهات شاهدتها اليوم»');
    }
  };

  const handleSavePermanent = (videoId: string) => {
    setVideos((prev) => saveVideoPermanently(prev, videoId));
    setDeletedUndoStack(null);
    notify('تم حفظ الفيديو دائماً في Movies/TikCacheKeeper');
  };

  const handleMoveTab = (videoId: string) => {
    setVideos((prev) => toggleVideoTab(prev, videoId, Date.now()));
    setDeletedUndoStack(null);
    notify('تم نقل الفيديو بين التبويبين');
  };

  const handleDeleteVideo = (videoId: string) => {
    const target = videos.find((v) => v.id === videoId) || null;
    if (!target) return;
    setVideos((prev) => prev.filter((v) => v.id !== videoId));
    setDeletedUndoStack(target);
    notify(`تم حذف «${target.title}» من الخزنة`);
  };

  const handleUndoDelete = () => {
    if (!deletedUndoStack) return;
    const restored = deletedUndoStack;
    setVideos((prev) => [restored, ...prev]);
    setDeletedUndoStack(null);
    notify(`تم استرجاع «${restored.title}»`);
  };

  const handleRunAutoCleanup = () => {
    const result = runAutoCleanup(videos, retentionDays, Date.now());
    setVideos(result.remainingVideos);
    setDeletedUndoStack(null);
    setLastCleanupSummary({
      deletedCount: result.deletedCount,
      freedBytes: result.freedBytes,
      ranAt: Date.now(),
    });
    if (retentionDays <= 0) {
      notify('الحذف التلقائي متوقف حالياً');
    } else {
      notify(
        `تم حذف ${result.deletedCount} ملف وتوفير ${formatBytesMb(result.freedBytes)}`
      );
    }
  };

  const handleDownloadZip = () => {
    const archiveBytes = buildZipArchive(
      ANDROID_PROJECT_FILES.map((file) => ({
        path: `TikCacheKeeper/${file.path}`,
        content: file.content,
      }))
    );
    const blob = new Blob([archiveBytes.buffer as ArrayBuffer], {
      type: 'application/zip',
    });
    const url = URL.createObjectURL(blob);
    const anchor = document.createElement('a');
    anchor.href = url;
    anchor.download = 'TikCacheKeeper-Android.zip';
    document.body.appendChild(anchor);
    anchor.click();
    anchor.remove();
    URL.revokeObjectURL(url);
  };

  const handleSwitchSection = (next: WorkspaceSection) => {
    setSection(next);
    window.scrollTo({ top: 0, behavior: 'auto' });
  };

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900 flex flex-col">
      {/* Three-zone Top Bar Contract */}
      <header className="md:sticky md:top-0 z-30 bg-white border-b border-slate-200">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 h-16 flex items-center justify-between gap-4 md:gap-8">
          <a
            href="#top"
            onClick={(e) => {
              e.preventDefault();
              handleSwitchSection('preview');
            }}
            className="font-display text-lg font-bold tracking-tight text-slate-900 whitespace-nowrap shrink-0"
          >
            TikCacheKeeper
          </a>

          <nav className="hidden md:flex items-center gap-7">
            <button
              type="button"
              onClick={() => handleSwitchSection('preview')}
              className={`text-sm font-medium py-1 border-b-2 transition-colors whitespace-nowrap shrink-0 ${
                section === 'preview'
                  ? 'border-teal-700 text-teal-800'
                  : 'border-transparent text-slate-600 hover:text-slate-900'
              }`}
            >
              المعاينة التفاعلية
            </button>
            <button
              type="button"
              onClick={() => handleSwitchSection('source')}
              className={`text-sm font-medium py-1 border-b-2 transition-colors whitespace-nowrap shrink-0 ${
                section === 'source'
                  ? 'border-teal-700 text-teal-800'
                  : 'border-transparent text-slate-600 hover:text-slate-900'
              }`}
            >
              ملفات المشروع ({ANDROID_PROJECT_FILES.length})
            </button>
            <button
              type="button"
              onClick={() => handleSwitchSection('architecture')}
              className={`text-sm font-medium py-1 border-b-2 transition-colors whitespace-nowrap shrink-0 ${
                section === 'architecture'
                  ? 'border-teal-700 text-teal-800'
                  : 'border-transparent text-slate-600 hover:text-slate-900'
              }`}
            >
              البنية والتجميع
            </button>
          </nav>

          <button
            type="button"
            onClick={handleDownloadZip}
            className="px-3.5 sm:px-4 py-2 rounded-lg bg-teal-700 hover:bg-teal-800 text-white text-xs sm:text-sm font-semibold flex items-center gap-2 transition-colors whitespace-nowrap shrink-0"
          >
            <Download className="w-4 h-4" />
            <span>تحميل مشروع أندرويد (ZIP)</span>
          </button>
        </div>

        {/* Mobile Section Switcher (visible below header on small screens, non-sticky) */}
        <nav
          aria-label="تنقل الأقسام"
          className="md:hidden border-t border-slate-100 px-4 flex items-center justify-between gap-2 bg-white"
        >
          <button
            type="button"
            onClick={() => handleSwitchSection('preview')}
            className={`flex-1 py-2.5 text-xs font-medium border-b-2 transition-colors whitespace-nowrap ${
              section === 'preview'
                ? 'border-teal-700 text-teal-800'
                : 'border-transparent text-slate-600'
            }`}
          >
            المعاينة التفاعلية
          </button>
          <button
            type="button"
            onClick={() => handleSwitchSection('source')}
            className={`flex-1 py-2.5 text-xs font-medium border-b-2 transition-colors whitespace-nowrap ${
              section === 'source'
                ? 'border-teal-700 text-teal-800'
                : 'border-transparent text-slate-600'
            }`}
          >
            ملفات المشروع ({ANDROID_PROJECT_FILES.length})
          </button>
          <button
            type="button"
            onClick={() => handleSwitchSection('architecture')}
            className={`flex-1 py-2.5 text-xs font-medium border-b-2 transition-colors whitespace-nowrap ${
              section === 'architecture'
                ? 'border-teal-700 text-teal-800'
                : 'border-transparent text-slate-600'
            }`}
          >
            البنية والتجميع
          </button>
        </nav>
      </header>

      <main className="max-w-7xl w-full mx-auto px-4 sm:px-6 py-6 sm:py-8 flex-1">
        <div className="mb-6">
          <h1 className="text-2xl sm:text-3xl font-bold text-slate-900 leading-tight">
            تطبيق TikCacheKeeper لإدارة كاش تيك توك محلياً
          </h1>
          <p className="text-sm text-slate-600 mt-1.5 max-w-3xl">
            مشروع أندرويد متكامل بلغة Kotlin و Jetpack Compose (Gradle APK) يعتمد على Room و Shizuku و AccessibilityService و Media3 ExoPlayer و WorkManager دون أي اتصال بالإنترنت.
          </p>
        </div>

        {section === 'preview' && (
          <PhonePreview
            videos={videos}
            shizukuStatus={shizukuStatus}
            accessibilityEnabled={accessibilityEnabled}
            retentionDays={retentionDays}
            watchThresholdSec={watchThresholdSec}
            lastScanSummary={lastScanSummary}
            lastCleanupSummary={lastCleanupSummary}
            skippedCount={skippedFingerprints.size}
            onSetShizukuStatus={(s) => {
              setShizukuStatus(s);
              notify(`تم تحديث حالة Shizuku إلى: ${s}`);
            }}
            onToggleAccessibility={() => {
              setAccessibilityEnabled((prev) => {
                const next = !prev;
                notify(
                  next
                    ? 'تم تفعيل خدمة TikWatchTrackerService'
                    : 'تم إيقاف خدمة تتبع المشاهدة'
                );
                return next;
              });
            }}
            onScanCache={handleScanCache}
            onSimulateTikTokWatch={handleSimulateTikTokWatch}
            onPlayVideo={handlePlayVideo}
            onSavePermanent={handleSavePermanent}
            onMoveTab={handleMoveTab}
            onDeleteVideo={handleDeleteVideo}
            onUndoDelete={handleUndoDelete}
            canUndo={deletedUndoStack !== null}
            onChangeRetention={setRetentionDays}
            onChangeWatchThreshold={setWatchThresholdSec}
            onRunAutoCleanup={handleRunAutoCleanup}
            statusBanner={statusBanner}
          />
        )}

        {section === 'source' && <SourceExplorer />}
        {section === 'architecture' && <ArchitectureGuide />}
      </main>
    </div>
  );
}
