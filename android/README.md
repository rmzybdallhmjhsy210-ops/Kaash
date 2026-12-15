# TikCacheKeeper (Offline-First Android App)

تطبيق أندرويد مفتوح المصدر مبني بلغة **Kotlin** و **Jetpack Compose** لحفظ فيديوهات كاش تطبيق تيك توك وتصنيفها وإدارتها محلياً بالكامل بدون إنترنت.

## المزايا الرئيسية
- **Offline-First**: لا يطلب صلاحية `INTERNET` نهائياً؛ جميع الفيديوهات تُحفظ في خزنة التطبيق المحلية (`getExternalFilesDir("tiktok_cache_vault")`) وتُسجّل في قاعدة بيانات **Room**.
- **التكامل مع Shizuku**: يستخدم `dev.rikka.shizuku:api` و `IShizukuCacheService.aidl` للوصول الآمن إلى `/sdcard/Android/data/com.zhiliaoapp.musically/cache` وبقية حزم تيك توك على أندرويد 11+.
- **فحص ذكي وتجميع الأجزاء**: يتحقق من ترويسات MP4/fMP4/WebM/TS، يجمع الأجزاء المقسمة، يمنع التكرار ببصمة SHA-256، ويفحص قابلية التشغيل عبر **Media3 ExoPlayer** مع تسجيل الملفات المعطوبة بأمان.
- **تتبع المشاهدة عبر AccessibilityService**: تراقب خدمة `TikWatchTrackerService` التصفح النشط في تيك توك وتصنّف المقاطع تلقائياً بين «فيديوهات لم تشاهدها» و«فيديوهات شاهدتها اليوم».
- **حفظ دائم وتنظيف تلقائي**: زر حفظ دائم ينسخ الفيديو إلى `Movies/TikCacheKeeper` عبر `MediaStore`، مع جدولة `AutoCleanupWorker` عبر **WorkManager** للحذف التلقائي وفق المدة المحددة (1، 2، 3، 7 أيام، أو إيقاف).

## البناء التلقائي عبر GitHub Actions (APK)
يتضمن المشروع ملف `.github/workflows/build-apk.yml` جاهزاً للبناء السحابي بدون الحاجة لتنصيب Android Studio:
1. ارفع محتويات مجلد المشروع إلى مستودع GitHub جديد.
2. افتح تبويب **Actions** في GitHub، وسيبدأ بناء ملفات `app-debug.apk` و `app-release-unsigned.apk` تلقائياً عند كل `push` أو يدوياً عبر زر **Run workflow**.
3. حمّل الملف الناتج من قسم **Artifacts -> TikCacheKeeper-APKs**.

## خطوات التجميع المحلي (Android Studio)
1. افتح مجلد المشروع في **Android Studio** (Ladybug أو أحدث) مع JDK 17.
2. انتظر مزامنة Gradle، ثم شغّل:
   ```bash
   gradle assembleDebug
   ```
   أو لبناء نسخة الإصدار:
   ```bash
   gradle assembleRelease
   ```
3. ثبّت الـ APK الناتج من `app/build/outputs/apk/debug/`.
