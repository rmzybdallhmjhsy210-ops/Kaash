import React, { useEffect, useState } from 'react';
import {
  Accessibility,
  ArrowLeftRight,
  BookmarkCheck,
  CheckCircle2,
  Clock,
  Download,
  Eye,
  FolderSearch,
  KeyRound,
  Pause,
  Play,
  RotateCcw,
  Settings,
  ShieldAlert,
  Smartphone,
  Trash2,
  Video,
  X,
} from 'lucide-react';
import {
  formatBytesMb,
  formatDurationSec,
  type CachedVideo,
  type RetentionDays,
  type ScanSummary,
  type ShizukuStatus,
  type WatchStatus,
} from '../utils/cacheEngine';

interface PhonePreviewProps {
  videos: CachedVideo[];
  shizukuStatus: ShizukuStatus;
  accessibilityEnabled: boolean;
  retentionDays: RetentionDays;
  watchThresholdSec: number;
  lastScanSummary: ScanSummary | null;
  lastCleanupSummary: { deletedCount: number; freedBytes: number; ranAt: number } | null;
  skippedCount: number;
  onSetShizukuStatus: (status: ShizukuStatus) => void;
  onToggleAccessibility: () => void;
  onScanCache: () => void;
  onSimulateTikTokWatch: () => void;
  onPlayVideo: (video: CachedVideo) => void;
  onSavePermanent: (videoId: string) => void;
  onMoveTab: (videoId: string) => void;
  onDeleteVideo: (videoId: string) => void;
  onUndoDelete: () => void;
  canUndo: boolean;
  onChangeRetention: (days: RetentionDays) => void;
  onChangeWatchThreshold: (sec: number) => void;
  onRunAutoCleanup: () => void;
  statusBanner: string | null;
}

export const PhonePreview: React.FC<PhonePreviewProps> = ({
  videos,
  shizukuStatus,
  accessibilityEnabled,
  retentionDays,
  watchThresholdSec,
  lastScanSummary,
  lastCleanupSummary,
  skippedCount,
  onSetShizukuStatus,
  onToggleAccessibility,
  onScanCache,
  onSimulateTikTokWatch,
  onPlayVideo,
  onSavePermanent,
  onMoveTab,
  onDeleteVideo,
  onUndoDelete,
  canUndo,
  onChangeRetention,
  onChangeWatchThreshold,
  onRunAutoCleanup,
  statusBanner,
}) => {
  const [activeTab, setActiveTab] = useState<WatchStatus>('UNWATCHED');
  const [showSettings, setShowSettings] = useState(false);
  const [playingVideo, setPlayingVideo] = useState<CachedVideo | null>(null);
  const [isPlaying, setIsPlaying] = useState(true);
  const [playbackSec, setPlaybackSec] = useState(0);

  const unwatchedVideos = videos.filter((v) => v.watchStatus === 'UNWATCHED');
  const watchedVideos = videos.filter((v) => v.watchStatus === 'WATCHED_TODAY');
  const displayedVideos = activeTab === 'UNWATCHED' ? unwatchedVideos : watchedVideos;

  useEffect(() => {
    if (!playingVideo || !isPlaying) return;
    const timer = window.setInterval(() => {
      setPlaybackSec((prev) =>
        prev + 1 >= playingVideo.durationSec ? 0 : prev + 1
      );
    }, 1000);
    return () => window.clearInterval(timer);
  }, [playingVideo, isPlaying]);

  const handleOpenVideo = (video: CachedVideo) => {
    onPlayVideo(video);
    setPlayingVideo({
      ...video,
      watchStatus: 'WATCHED_TODAY',
      watchedAtEpochMs: Date.now(),
    });
    setPlaybackSec(0);
    setIsPlaying(true);
  };

  const formatTime = (epochMs: number) => {
    return new Intl.DateTimeFormat('ar-EG', {
      hour: '2-digit',
      minute: '2-digit',
    }).format(new Date(epochMs));
  };

  const shizukuMeta = {
    NOT_INSTALLED: {
      title: 'Shizuku غير مثبت',
      desc: 'ثبّت Shizuku للوصول إلى مجلد كاش تيك توك داخل Android/data.',
      ready: false,
    },
    NOT_RUNNING: {
      title: 'خدمة Shizuku متوقفة',
      desc: 'شغّل خدمة Shizuku عبر تصحيح أخطاء USB أو اللاسلكي.',
      ready: false,
    },
    PERMISSION_REQUIRED: {
      title: 'مطلوب صلاحية Shizuku',
      desc: 'Shizuku يعمل حالياً. امنح التطبيق صلاحية قراءة مسار الكاش.',
      ready: false,
    },
    READY: {
      title: 'Shizuku متصل ومصرّح له',
      desc: 'جاهز لفحص مسارات تيك توك والتحقق من ترويسات MP4/fMP4 محلياً.',
      ready: true,
    },
  }[shizukuStatus];

  const retentionOptions: { days: RetentionDays; label: string }[] = [
    { days: 1, label: 'يوم واحد' },
    { days: 2, label: 'يومان' },
    { days: 3, label: '3 أيام' },
    { days: 7, label: '7 أيام' },
    { days: -1, label: 'إيقاف الحذف التلقائي' },
  ];

  return (
    <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
      {/* Left/Start Control & Simulation Column */}
      <div className="lg:col-span-5 space-y-4">
        <div className="bg-white border border-slate-200 rounded-xl p-5">
          <div className="flex items-center justify-between gap-3 mb-3">
            <h2 className="text-base font-bold text-slate-900">
              محاكاة بيئة الأندرويد والصلاحيات
            </h2>
            <span className="text-xs text-slate-500 font-mono whitespace-nowrap shrink-0">
              Offline-First
            </span>
          </div>
          <p className="text-sm text-slate-600 leading-relaxed mb-4">
            جرّب تدفق التطبيق الفعلي كما يعمل على هاتفك: منح صلاحية Shizuku، فحص كاش تيك توك مع منع التكرار، تتبع المشاهدة عبر خدمة إمكانية الوصول، وتشغيل الحذف التلقائي.
          </p>

          <div className="space-y-3 border-t border-slate-100 pt-4">
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-2">
                تبديل حالة Shizuku للاختبار
              </label>
              <div className="grid grid-cols-2 gap-2">
                {(
                  [
                    ['NOT_INSTALLED', 'غير مثبت'],
                    ['NOT_RUNNING', 'متوقف'],
                    ['PERMISSION_REQUIRED', 'بانتظار الصلاحية'],
                    ['READY', 'متصل ومفعّل'],
                  ] as [ShizukuStatus, string][]
                ).map(([st, label]) => (
                  <button
                    key={st}
                    type="button"
                    onClick={() => onSetShizukuStatus(st)}
                    className={`px-3 py-2 text-xs font-medium rounded-lg border transition-colors text-center whitespace-nowrap ${
                      shizukuStatus === st
                        ? 'bg-teal-700 text-white border-teal-700'
                        : 'bg-slate-50 text-slate-700 border-slate-200 hover:bg-slate-100'
                    }`}
                  >
                    {label}
                  </button>
                ))}
              </div>
            </div>

            <div className="pt-2 border-t border-slate-100 flex flex-wrap gap-2">
              <button
                type="button"
                onClick={onSimulateTikTokWatch}
                disabled={!accessibilityEnabled}
                className="flex-1 px-3 py-2 text-xs font-medium rounded-lg border border-slate-200 bg-white text-slate-800 hover:bg-slate-50 disabled:opacity-50 disabled:cursor-not-allowed flex items-center justify-center gap-2 whitespace-nowrap"
              >
                <Eye className="w-4 h-4 text-teal-700" />
                <span>محاكاة مشاهدة في تيك توك ({watchThresholdSec} ث)</span>
              </button>
              <button
                type="button"
                onClick={() => setShowSettings(true)}
                className="px-3 py-2 text-xs font-medium rounded-lg border border-slate-200 bg-white text-slate-800 hover:bg-slate-50 flex items-center gap-1.5 whitespace-nowrap"
              >
                <Settings className="w-4 h-4 text-slate-600" />
                <span>إعدادات التنظيف</span>
              </button>
            </div>
          </div>
        </div>

        {/* Vault & Cleanup Telemetry */}
        <div className="bg-white border border-slate-200 rounded-xl p-5 space-y-3">
          <h3 className="text-sm font-bold text-slate-900">ملخص الخزنة المحلية (Room + WorkManager)</h3>
          <div className="grid grid-cols-3 gap-3 text-center">
            <div className="bg-slate-50 rounded-lg p-3 border border-slate-100">
              <div className="text-lg font-bold text-slate-900 tabular-nums">
                {unwatchedVideos.length}
              </div>
              <div className="text-xs text-slate-500">لم تشاهدها</div>
            </div>
            <div className="bg-slate-50 rounded-lg p-3 border border-slate-100">
              <div className="text-lg font-bold text-slate-900 tabular-nums">
                {watchedVideos.length}
              </div>
              <div className="text-xs text-slate-500">شاهدتها اليوم</div>
            </div>
            <div className="bg-slate-50 rounded-lg p-3 border border-slate-100">
              <div className="text-lg font-bold text-teal-700 tabular-nums">
                {videos.filter((v) => v.savedPermanently).length}
              </div>
              <div className="text-xs text-slate-500">محفوظة دائماً</div>
            </div>
          </div>

          {lastScanSummary && (
            <div className="text-xs text-slate-600 border-t border-slate-100 pt-3 leading-relaxed tabular-nums">
              نتيجة آخر فحص: استيراد {lastScanSummary.newlyImported} جديد · تجاهل{' '}
              {lastScanSummary.skippedDuplicates} مكرر · استبعاد {lastScanSummary.skippedUnplayable}{' '}
              ملف غير قابل للتشغيل
            </div>
          )}

          {lastCleanupSummary && (
            <div className="text-xs text-slate-600 border-t border-slate-100 pt-3 leading-relaxed tabular-nums">
              آخر تنظيف تلقائي: حذف {lastCleanupSummary.deletedCount} ملف · توفير{' '}
              {formatBytesMb(lastCleanupSummary.freedBytes)}
            </div>
          )}
        </div>
      </div>

      {/* Right/End Interactive Android Compose App Frame */}
      <div className="lg:col-span-7">
        <div
          className="bg-white border border-slate-300 rounded-2xl shadow-sm overflow-hidden max-w-xl mx-auto"
          data-testid="android-app-preview"
        >
          {/* Compose TopAppBar */}
          <div className="flex items-center justify-between px-5 py-3.5 border-b border-slate-200 bg-white">
            <div className="flex items-center gap-2.5">
              <Smartphone className="w-5 h-5 text-teal-700" />
              <span className="font-display font-bold text-base text-slate-900">
                TikCacheKeeper
              </span>
            </div>
            <button
              type="button"
              onClick={() => setShowSettings(true)}
              aria-label="الإعدادات والحذف التلقائي"
              className="p-2 rounded-lg text-slate-600 hover:bg-slate-100 transition-colors"
            >
              <Settings className="w-5 h-5" />
            </button>
          </div>

          {/* Status Cards */}
          <div className="p-4 space-y-3 bg-slate-50 border-b border-slate-200">
            {/* Shizuku Card */}
            <div className="bg-white border border-slate-200 rounded-xl p-3.5">
              <div className="flex items-start justify-between gap-3">
                <div className="flex items-start gap-2.5">
                  {shizukuMeta.ready ? (
                    <CheckCircle2 className="w-5 h-5 text-teal-700 shrink-0 mt-0.5" />
                  ) : (
                    <ShieldAlert className="w-5 h-5 text-amber-600 shrink-0 mt-0.5" />
                  )}
                  <div>
                    <div className="text-sm font-bold text-slate-900">
                      {shizukuMeta.title}
                    </div>
                    <p className="text-xs text-slate-600 mt-0.5 leading-relaxed">
                      {shizukuMeta.desc}
                    </p>
                  </div>
                </div>
              </div>

              <div className="mt-3 flex flex-wrap items-center gap-2">
                {shizukuStatus === 'READY' && (
                  <button
                    type="button"
                    onClick={onScanCache}
                    className="px-3.5 py-2 rounded-lg bg-teal-700 hover:bg-teal-800 text-white text-xs font-medium flex items-center gap-1.5 transition-colors whitespace-nowrap"
                  >
                    <FolderSearch className="w-4 h-4" />
                    <span>فحص الكاش الآن</span>
                  </button>
                )}
                {shizukuStatus === 'PERMISSION_REQUIRED' && (
                  <button
                    type="button"
                    onClick={() => onSetShizukuStatus('READY')}
                    className="px-3.5 py-2 rounded-lg bg-teal-700 hover:bg-teal-800 text-white text-xs font-medium flex items-center gap-1.5 transition-colors whitespace-nowrap"
                  >
                    <KeyRound className="w-4 h-4" />
                    <span>منح صلاحية Shizuku</span>
                  </button>
                )}
                {(shizukuStatus === 'NOT_RUNNING' || shizukuStatus === 'NOT_INSTALLED') && (
                  <button
                    type="button"
                    onClick={() =>
                      onSetShizukuStatus(
                        shizukuStatus === 'NOT_INSTALLED'
                          ? 'NOT_RUNNING'
                          : 'PERMISSION_REQUIRED'
                      )
                    }
                    className="px-3.5 py-2 rounded-lg border border-slate-300 bg-white hover:bg-slate-50 text-slate-800 text-xs font-medium transition-colors whitespace-nowrap"
                  >
                    {shizukuStatus === 'NOT_INSTALLED'
                      ? 'تثبيت وتجهيز Shizuku'
                      : 'تشغيل خدمة Shizuku'}
                  </button>
                )}
              </div>
            </div>

            {/* Accessibility Service Card */}
            <div className="bg-white border border-slate-200 rounded-xl p-3.5 flex items-center justify-between gap-3">
              <div className="flex items-start gap-2.5">
                <Accessibility
                  className={`w-5 h-5 shrink-0 mt-0.5 ${
                    accessibilityEnabled ? 'text-teal-700' : 'text-slate-400'
                  }`}
                />
                <div>
                  <div className="text-sm font-semibold text-slate-900">
                    {accessibilityEnabled
                      ? 'متتبع المشاهدة مفعّل'
                      : 'تفعيل متتبع المشاهدة التلقائي'}
                  </div>
                  <p className="text-xs text-slate-600 mt-0.5">
                    {accessibilityEnabled
                      ? `يرصد النشاط داخل تيك توك (${watchThresholdSec} ث) لتصنيف المقاطع تلقائياً.`
                      : 'افتح إعدادات إمكانية الوصول لتفعيل خدمة TikWatchTrackerService.'}
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={onToggleAccessibility}
                className="px-3 py-1.5 rounded-lg border border-slate-300 text-xs font-medium text-slate-700 hover:bg-slate-50 whitespace-nowrap shrink-0"
              >
                {accessibilityEnabled ? 'إيقاف' : 'فتح الإعدادات'}
              </button>
            </div>
          </div>

          {/* Two Main Tabs */}
          <div className="grid grid-cols-2 border-b border-slate-200 bg-white" role="tablist">
            <button
              type="button"
              role="tab"
              aria-selected={activeTab === 'UNWATCHED'}
              onClick={() => setActiveTab('UNWATCHED')}
              className={`py-3 px-4 text-xs sm:text-sm font-semibold border-b-2 transition-colors whitespace-nowrap ${
                activeTab === 'UNWATCHED'
                  ? 'border-teal-700 text-teal-800 bg-teal-50/40'
                  : 'border-transparent text-slate-600 hover:text-slate-900'
              }`}
            >
              فيديوهات لم تشاهدها ({unwatchedVideos.length})
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={activeTab === 'WATCHED_TODAY'}
              onClick={() => setActiveTab('WATCHED_TODAY')}
              className={`py-3 px-4 text-xs sm:text-sm font-semibold border-b-2 transition-colors whitespace-nowrap ${
                activeTab === 'WATCHED_TODAY'
                  ? 'border-teal-700 text-teal-800 bg-teal-50/40'
                  : 'border-transparent text-slate-600 hover:text-slate-900'
              }`}
            >
              فيديوهات شاهدتها اليوم ({watchedVideos.length})
            </button>
          </div>

          {/* Undo / Status Notification Bar */}
          {(statusBanner || canUndo) && (
            <div className="px-4 py-2.5 bg-slate-900 text-white text-xs flex items-center justify-between gap-3">
              <span>{statusBanner || 'تم حذف الفيديو من الخزنة'}</span>
              {canUndo && (
                <button
                  type="button"
                  onClick={onUndoDelete}
                  className="px-2.5 py-1 rounded bg-teal-600 hover:bg-teal-500 text-white font-semibold flex items-center gap-1 whitespace-nowrap"
                >
                  <RotateCcw className="w-3.5 h-3.5" />
                  <span>تراجع</span>
                </button>
              )}
            </div>
          )}

          {/* Video Grid */}
          <div className="p-4 bg-slate-50 min-h-[340px]">
            {displayedVideos.length === 0 ? (
              <div className="py-14 text-center px-4">
                <Video className="w-10 h-10 text-slate-300 mx-auto mb-3" />
                <div className="text-sm font-semibold text-slate-800">
                  {activeTab === 'UNWATCHED'
                    ? 'لا توجد فيديوهات غير مشاهدة حالياً'
                    : 'لم يتم تسجيل فيديوهات مشاهدة اليوم بعد'}
                </div>
                <p className="text-xs text-slate-500 mt-1">
                  اضغط «فحص الكاش الآن» لاستخراج المقاطع الجديدة من مجلد كاش تيك توك.
                </p>
              </div>
            ) : (
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
                {displayedVideos.map((video) => (
                  <article
                    key={video.id}
                    data-testid={`video-card-${video.id}`}
                    className="bg-white border border-slate-200 rounded-xl overflow-hidden flex flex-col"
                  >
                    <button
                      type="button"
                      onClick={() => handleOpenVideo(video)}
                      aria-label={`تشغيل ${video.title}`}
                      className="relative aspect-[9/12] w-full bg-slate-900 overflow-hidden group text-right"
                    >
                      {video.thumbnailUrl ? (
                        <img
                          src={video.thumbnailUrl}
                          alt={video.title}
                          referrerPolicy="no-referrer"
                          className="w-full h-full object-cover group-hover:scale-[1.02] transition-transform duration-200"
                        />
                      ) : (
                        <div className="w-full h-full flex items-center justify-center bg-slate-800 text-slate-400">
                          <Video className="w-10 h-10" />
                        </div>
                      )}
                      <div className="absolute inset-0 bg-gradient-to-t from-black/75 via-black/15 to-transparent" />
                      <div className="absolute inset-0 flex items-center justify-center">
                        <span className="w-11 h-11 rounded-full bg-black/60 text-white flex items-center justify-center">
                          <Play className="w-5 h-5 fill-current" />
                        </span>
                      </div>
                      <div className="absolute bottom-2.5 right-2.5 left-2.5 flex items-center justify-between text-white text-[11px]">
                        <span className="font-mono tabular-nums bg-black/70 px-1.5 py-0.5 rounded">
                          {formatDurationSec(video.durationSec)}
                        </span>
                        {video.savedPermanently && (
                          <span className="bg-teal-700 text-white px-2 py-0.5 rounded font-medium flex items-center gap-1">
                            <BookmarkCheck className="w-3 h-3" />
                            <span>محفوظ دائم</span>
                          </span>
                        )}
                      </div>
                    </button>

                    <div className="p-3 flex-1 flex flex-col justify-between gap-2.5">
                      <div>
                        <h4 className="text-xs font-bold text-slate-900 truncate">
                          {video.title}
                        </h4>
                        <div className="mt-1 flex items-center gap-1.5 text-[11px] text-slate-500 tabular-nums">
                          <span>{formatBytesMb(video.fileSizeBytes)}</span>
                          <span aria-hidden="true">·</span>
                          <span>{formatTime(video.capturedAtEpochMs)}</span>
                          {video.watchedAtEpochMs && (
                            <>
                              <span aria-hidden="true">·</span>
                              <span>شُوهد {formatTime(video.watchedAtEpochMs)}</span>
                            </>
                          )}
                        </div>
                      </div>

                      <div className="flex items-center justify-between gap-1.5 pt-2 border-t border-slate-100">
                        <button
                          type="button"
                          onClick={() => onSavePermanent(video.id)}
                          disabled={video.savedPermanently}
                          aria-label={`حفظ دائم ${video.title}`}
                          className={`flex-1 py-1.5 px-2 rounded-lg text-[11px] font-medium flex items-center justify-center gap-1 transition-colors whitespace-nowrap ${
                            video.savedPermanently
                              ? 'bg-teal-50 text-teal-800 cursor-default'
                              : 'bg-slate-100 hover:bg-teal-700 hover:text-white text-slate-800'
                          }`}
                        >
                          {video.savedPermanently ? (
                            <>
                              <BookmarkCheck className="w-3.5 h-3.5" />
                              <span>في الاستوديو</span>
                            </>
                          ) : (
                            <>
                              <Download className="w-3.5 h-3.5" />
                              <span>حفظ دائم</span>
                            </>
                          )}
                        </button>

                        <button
                          type="button"
                          onClick={() => onMoveTab(video.id)}
                          aria-label={`نقل ${video.title}`}
                          title="نقل بين التبويبين"
                          className="p-1.5 rounded-lg border border-slate-200 text-slate-700 hover:bg-slate-100 transition-colors"
                        >
                          <ArrowLeftRight className="w-3.5 h-3.5" />
                        </button>

                        <button
                          type="button"
                          onClick={() => onDeleteVideo(video.id)}
                          aria-label={`حذف ${video.title}`}
                          title="حذف الآن"
                          className="p-1.5 rounded-lg border border-slate-200 text-red-600 hover:bg-red-50 transition-colors"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      </div>
                    </div>
                  </article>
                ))}
              </div>
            )}
          </div>
        </div>
      </div>

      {/* Offline Media3 ExoPlayer Simulation Dialog */}
      {playingVideo && (
        <div
          className="fixed inset-0 z-50 bg-black/75 flex items-center justify-center p-4"
          role="dialog"
          aria-modal="true"
          aria-label="مشغل الفيديو المحلي"
        >
          <div className="bg-slate-950 text-white rounded-2xl overflow-hidden max-w-md w-full border border-slate-800">
            <div className="flex items-center justify-between px-4 py-3 border-b border-slate-800">
              <div className="text-xs font-medium text-slate-300">
                Media3 ExoPlayer · تشغيل محلي بدون إنترنت
              </div>
              <button
                type="button"
                onClick={() => setPlayingVideo(null)}
                aria-label="إغلاق المشغل"
                className="p-1.5 rounded-lg text-slate-400 hover:text-white hover:bg-slate-800"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="relative aspect-[9/13] bg-black">
              <img
                src={playingVideo.thumbnailUrl}
                alt={playingVideo.title}
                referrerPolicy="no-referrer"
                className="w-full h-full object-cover opacity-90"
              />
              <div className="absolute inset-0 bg-gradient-to-t from-black/80 via-transparent to-black/30" />
              <div className="absolute bottom-4 right-4 left-4 space-y-2">
                <div className="text-sm font-bold">{playingVideo.title}</div>
                <div className="text-[11px] font-mono text-slate-300 truncate" dir="ltr">
                  {playingVideo.localFilePath}
                </div>
                <div className="flex items-center gap-3 pt-1">
                  <button
                    type="button"
                    onClick={() => setIsPlaying((p) => !p)}
                    className="w-9 h-9 rounded-full bg-white text-slate-950 flex items-center justify-center shrink-0"
                    aria-label={isPlaying ? 'إيقاف مؤقت' : 'تشغيل'}
                  >
                    {isPlaying ? <Pause className="w-4 h-4" /> : <Play className="w-4 h-4" />}
                  </button>
                  <div className="flex-1 h-1.5 bg-white/25 rounded-full overflow-hidden">
                    <div
                      className="h-full bg-teal-400 transition-all"
                      style={{
                        width: `${Math.min(
                          100,
                          (playbackSec / Math.max(1, playingVideo.durationSec)) * 100
                        )}%`,
                      }}
                    />
                  </div>
                  <span className="text-xs font-mono tabular-nums whitespace-nowrap" dir="ltr">
                    {formatDurationSec(playbackSec)} /{' '}
                    {formatDurationSec(playingVideo.durationSec)}
                  </span>
                </div>
              </div>
            </div>

            <div className="p-3.5 bg-slate-900 flex items-center justify-between gap-3">
              <span className="text-xs text-teal-300">
                نُقل تلقائياً إلى «فيديوهات شاهدتها اليوم»
              </span>
              <button
                type="button"
                onClick={() => {
                  onSavePermanent(playingVideo.id);
                  setPlayingVideo((prev) =>
                    prev ? { ...prev, savedPermanently: true } : null
                  );
                }}
                disabled={playingVideo.savedPermanently}
                className="px-3 py-1.5 rounded-lg bg-teal-600 hover:bg-teal-500 disabled:bg-slate-700 text-xs font-semibold whitespace-nowrap"
              >
                {playingVideo.savedPermanently ? 'محفوظ في الاستوديو' : 'حفظ دائم في الاستوديو'}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Auto-Cleanup & Settings Dialog */}
      {showSettings && (
        <div
          className="fixed inset-0 z-50 bg-black/50 flex items-center justify-center p-4"
          role="dialog"
          aria-modal="true"
          aria-label="إعدادات التنظيف والتتبع"
        >
          <div className="bg-white rounded-2xl border border-slate-200 max-w-lg w-full p-6 space-y-5">
            <div className="flex items-center justify-between">
              <h3 className="text-lg font-bold text-slate-900">
                إعدادات التنظيف التلقائي والتتبع
              </h3>
              <button
                type="button"
                onClick={() => setShowSettings(false)}
                aria-label="إغلاق الإعدادات"
                className="p-1.5 rounded-lg text-slate-500 hover:bg-slate-100"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <div>
              <div className="text-sm font-semibold text-slate-900 mb-1">
                مدة الاحتفاظ التلقائي قبل الحذف (WorkManager)
              </div>
              <p className="text-xs text-slate-500 mb-3">
                لا يشمل الحذف التلقائي أي فيديو تم حفظه دائماً داخل مجلد Movies/TikCacheKeeper.
              </p>
              <div className="flex flex-wrap gap-2">
                {retentionOptions.map((opt) => (
                  <button
                    key={opt.days}
                    type="button"
                    onClick={() => onChangeRetention(opt.days)}
                    className={`px-3 py-1.5 rounded-lg text-xs font-medium border transition-colors ${
                      retentionDays === opt.days
                        ? 'bg-teal-700 text-white border-teal-700'
                        : 'bg-white text-slate-700 border-slate-300 hover:bg-slate-50'
                    }`}
                  >
                    {opt.label}
                  </button>
                ))}
              </div>
            </div>

            <div className="border-t border-slate-100 pt-4">
              <div className="text-sm font-semibold text-slate-900 mb-2 flex items-center gap-1.5">
                <Clock className="w-4 h-4 text-slate-600" />
                <span>مدة البقاء النشط في تيك توك (AccessibilityService)</span>
              </div>
              <div className="flex gap-2">
                {[1, 2, 3, 5].map((sec) => (
                  <button
                    key={sec}
                    type="button"
                    onClick={() => onChangeWatchThreshold(sec)}
                    className={`px-3 py-1.5 rounded-lg text-xs font-medium border transition-colors tabular-nums ${
                      watchThresholdSec === sec
                        ? 'bg-teal-700 text-white border-teal-700'
                        : 'bg-white text-slate-700 border-slate-300 hover:bg-slate-50'
                    }`}
                  >
                    {sec} ثانية
                  </button>
                ))}
              </div>
            </div>

            <div className="bg-slate-50 border border-slate-200 rounded-xl p-3.5 text-xs text-slate-700 space-y-1 tabular-nums">
              <div className="font-semibold text-slate-900">حالة الخزنة والتنظيف</div>
              <div>
                ملفات كاش مستبعدة بأمان (غير قابلة للتشغيل): {skippedCount}
              </div>
              {lastCleanupSummary ? (
                <div>
                  آخر تنظيف: حُذف {lastCleanupSummary.deletedCount} ملف · تم توفير{' '}
                  {formatBytesMb(lastCleanupSummary.freedBytes)}
                </div>
              ) : (
                <div>اضغط «تشغيل التنظيف التلقائي الآن» لفحص المقاطع المنتهية الصلاحية.</div>
              )}
            </div>

            <div className="flex items-center gap-3 pt-2">
              <button
                type="button"
                onClick={onRunAutoCleanup}
                className="flex-1 py-2.5 px-4 rounded-lg bg-teal-700 hover:bg-teal-800 text-white text-sm font-medium transition-colors"
              >
                تشغيل التنظيف التلقائي الآن
              </button>
              <button
                type="button"
                onClick={() => setShowSettings(false)}
                className="py-2.5 px-4 rounded-lg border border-slate-300 text-slate-700 hover:bg-slate-50 text-sm font-medium transition-colors"
              >
                إغلاق
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
