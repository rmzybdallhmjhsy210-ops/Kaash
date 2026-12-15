import React from 'react';
import {
  Accessibility,
  Database,
  HardDrive,
  ShieldCheck,
  Terminal,
  TimerReset,
} from 'lucide-react';

export const ArchitectureGuide: React.FC = () => {
  const pillars = [
    {
      icon: Database,
      title: '01. قاعدة بيانات Room والتخزين المحلي (Offline-First)',
      body: 'يحفظ التطبيق سجلات الفيديوهات في TikCacheDatabase عبر جدولين: cached_videos (المعرّف، بصمة SHA-256، المسار داخل tiktok_cache_vault، المدة، الحجم، حالة المشاهدة UNWATCHED / WATCHED_TODAY، وقت المشاهدة، وحالة الحفظ الدائم) وجدول skipped_cache_entries لتجاهل الملفات التالفة بأمان دون أي اتصال بالإنترنت.',
      files: 'CachedVideoEntity.kt · CachedVideoDao.kt · TikCacheDatabase.kt',
    },
    {
      icon: ShieldCheck,
      title: '02. التكامل مع Shizuku وماسح الكاش الذكي',
      body: 'يعتمد على rikka.shizuku:api و rikka.shizuku:provider مع خدمة Binder مخصصة (ShizukuCacheUserService + IShizukuCacheService.aidl) لقراءة مسارات /sdcard/Android/data/com.zhiliaoapp.musically/cache على أندرويد 11+، وفحص ترويسات MP4/fMP4/WebM، وتجميع أجزاء .exo المتسلسلة، والتحقق عبر Media3 ExoPlayer.',
      files: 'ShizukuManager.kt · ShizukuCacheUserService.kt · ShizukuCacheScanner.kt',
    },
    {
      icon: Accessibility,
      title: '03. خدمة إمكانية الوصول (TikWatchTrackerService)',
      body: 'تراقب الحزمة النشطة (com.zhiliaoapp.musically وحزم تيك توك الشائعة)؛ وعند استمرار التصفح النشط لمدة قابلة للضبط (افتراضياً ثانيتان) تُوسم المقاطع الحديثة كـ WATCHED_TODAY، بينما تبقى المقاطع المسحوبة التي لم تُعرض بعد في قائمة «فيديوهات لم تشاهدها».',
      files: 'TikWatchTrackerService.kt · AccessibilityHelper.kt · tik_watch_tracker_config.xml',
    },
    {
      icon: HardDrive,
      title: '04. الحفظ الدائم في الاستوديو والمشغل المدمج',
      body: 'يعرض VideoPlayerDialog الفيديو محلياً عبر Media3 ExoPlayer، وينقله تلقائياً إلى تبويب «شاهدتها اليوم» فور التشغيل. وزر «حفظ دائم» ينسخ الملف إلى Movies/TikCacheKeeper عبر MediaStore ليظهر في استوديو الهاتف ويُستثنى من الحذف التلقائي.',
      files: 'VideoRepository.kt · VideoPlayerDialog.kt · MainScreen.kt',
    },
    {
      icon: TimerReset,
      title: '05. الحذف التلقائي عبر WorkManager',
      body: 'مهمة AutoCleanupWorker تعمل دورياً كل 6 ساعات وعند فتح التطبيق لحذف الفيديوهات المنتهية حسب المدة المختارة (1، 2، 3، 7 أيام، أو إيقاف) مع استثناء الفيديوهات المحفوظة دائماً، وتسجيل عدد الملفات المحذوفة والمساحة الموفّرة.',
      files: 'AutoCleanupWorker.kt · AppPreferences.kt · SettingsBottomSheet.kt',
    },
  ];

  return (
    <div className="space-y-6">
      <div className="bg-white border border-slate-200 rounded-xl p-6">
        <h2 className="text-lg font-bold text-slate-900 mb-2">
          دليل البناء التلقائي عبر GitHub Actions وتجميع APK
        </h2>
        <p className="text-sm text-slate-600 leading-relaxed mb-4">
          يتضمن المشروع ملف <code className="font-mono text-xs bg-slate-100 px-1.5 py-0.5 rounded" dir="ltr">.github/workflows/build-apk.yml</code> وملفات Gradle القياسية. عند تحميل ملف ZIP وفك ضغطه ورفع محتويات مجلد <code className="font-mono text-xs bg-slate-100 px-1.5 py-0.5 rounded" dir="ltr">TikCacheKeeper/</code> إلى مستودع GitHub، يقوم GitHub Actions تلقائياً ببناء ملفي <code className="font-mono text-xs bg-slate-100 px-1.5 py-0.5 rounded" dir="ltr">app-debug.apk</code> و <code className="font-mono text-xs bg-slate-100 px-1.5 py-0.5 rounded" dir="ltr">app-release-unsigned.apk</code> ورفعهما في تبويب Actions.
        </p>

        <div className="bg-slate-950 text-slate-100 rounded-xl p-4 font-mono text-xs space-y-1.5" dir="ltr">
          <div className="flex items-center gap-2 text-teal-400 mb-1">
            <Terminal className="w-4 h-4" />
            <span>GitHub Actions / Local Gradle Build Commands</span>
          </div>
          <div>gradle assembleDebug --no-daemon --stacktrace</div>
          <div>gradle assembleRelease --no-daemon --stacktrace</div>
          <div className="text-slate-400 pt-1">
            Artifacts: app/build/outputs/apk/debug/app-debug.apk
          </div>
        </div>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
        {pillars.map((item) => {
          const Icon = item.icon;
          return (
            <div
              key={item.title}
              className="bg-white border border-slate-200 rounded-xl p-5 space-y-2.5"
            >
              <div className="flex items-center gap-2.5">
                <Icon className="w-5 h-5 text-teal-700 shrink-0" />
                <h3 className="text-sm font-bold text-slate-900">{item.title}</h3>
              </div>
              <p className="text-xs text-slate-600 leading-relaxed">{item.body}</p>
              <div className="text-[11px] font-mono text-slate-500 pt-1 border-t border-slate-100" dir="ltr">
                {item.files}
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
};
