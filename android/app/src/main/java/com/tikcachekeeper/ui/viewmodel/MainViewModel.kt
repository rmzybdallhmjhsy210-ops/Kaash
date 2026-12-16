package com.tikcachekeeper.ui.viewmodel

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tikcachekeeper.accessibility.AccessibilityHelper
import com.tikcachekeeper.data.local.CachedVideoEntity
import com.tikcachekeeper.data.local.TikCacheDatabase
import com.tikcachekeeper.data.local.WatchStatus
import com.tikcachekeeper.data.prefs.AppPreferences
import com.tikcachekeeper.data.prefs.UserSettings
import com.tikcachekeeper.data.repository.VideoRepository
import com.tikcachekeeper.scanner.ScanReport
import com.tikcachekeeper.scanner.ShizukuCacheScanner
import com.tikcachekeeper.shizuku.ShizukuManager
import com.tikcachekeeper.shizuku.ShizukuStatus
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

sealed interface UiEvent {
    data class ShowMessage(val text: String) : UiEvent
    data class ShowUndoDelete(val stagedVideo: CachedVideoEntity) : UiEvent
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val db = TikCacheDatabase.getInstance(application)
    private val preferences = AppPreferences(application)
    private val repository = VideoRepository(application, db.cachedVideoDao(), db.skippedCacheDao())
    val shizukuManager = ShizukuManager(application)
    private val scanner = ShizukuCacheScanner(
        context = application,
        shizukuManager = shizukuManager,
        repository = repository,
        videoDao = db.cachedVideoDao(),
        skippedDao = db.skippedCacheDao()
    )

    val unwatchedVideos: StateFlow<List<CachedVideoEntity>> = repository.observeUnwatched()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val watchedTodayVideos: StateFlow<List<CachedVideoEntity>> = repository.observeWatchedToday()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val unwatchedCount: StateFlow<Int> = repository.observeUnwatchedCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val watchedTodayCount: StateFlow<Int> = repository.observeWatchedTodayCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val skippedCount: StateFlow<Int> = repository.observeSkippedCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val settings: StateFlow<UserSettings> = preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    val shizukuStatus: StateFlow<ShizukuStatus> = shizukuManager.status

    private val _accessibilityEnabled = MutableStateFlow(false)
    val accessibilityEnabled: StateFlow<Boolean> = _accessibilityEnabled.asStateFlow()

    private val _hasMediaPermission = MutableStateFlow(false)
    val hasMediaPermission: StateFlow<Boolean> = _hasMediaPermission.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _lastScanReport = MutableStateFlow<ScanReport?>(null)
    val lastScanReport: StateFlow<ScanReport?> = _lastScanReport.asStateFlow()

    private val _activeVideo = MutableStateFlow<CachedVideoEntity?>(null)
    val activeVideo: StateFlow<CachedVideoEntity?> = _activeVideo.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>()
    val events = _events.asSharedFlow()

    private var didInitialAutoScan = false
    private var didAutoRequestShizuku = false
    private var previousShizukuReady = false

    init {
        shizukuManager.registerListeners()
        refreshSystemStatuses()

        viewModelScope.launch {
            val currentSettings = runCatching { preferences.settingsFlow.first() }.getOrNull()
            if (currentSettings?.autoScanOnOpen == true && !didInitialAutoScan) {
                didInitialAutoScan = true
                scanCacheNow(silentIfEmpty = true)
            }
        }

        // Automatically prompt Shizuku permission if running, and auto-scan when READY
        viewModelScope.launch {
            shizukuStatus.collect { status ->
                if (status == ShizukuStatus.PERMISSION_REQUIRED && !didAutoRequestShizuku) {
                    didAutoRequestShizuku = true
                    shizukuManager.requestPermission()
                }
                val isReady = status == ShizukuStatus.READY
                if (isReady && !previousShizukuReady) {
                    previousShizukuReady = true
                    scanCacheNow(silentIfEmpty = false)
                } else if (!isReady) {
                    previousShizukuReady = false
                }
            }
        }
    }

    fun requiredMediaPermission(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    fun refreshSystemStatuses() {
        val app = getApplication<Application>()
        shizukuManager.refreshStatus()
        _accessibilityEnabled.value = AccessibilityHelper.isWatchTrackerEnabled(app)
        _hasMediaPermission.value = ContextCompat.checkSelfPermission(
            app,
            requiredMediaPermission()
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun onMediaPermissionResult(granted: Boolean) {
        _hasMediaPermission.value = granted
        if (granted) {
            scanCacheNow(silentIfEmpty = false)
        } else {
            viewModelScope.launch {
                _events.emit(UiEvent.ShowMessage("لم يتم منح إذن قراءة ملفات الفيديو"))
            }
        }
    }

    fun onSafFolderSelected(uri: Uri?) {
        if (uri == null) return
        val app = getApplication<Application>()
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            app.contentResolver.takePersistableUriPermission(uri, flags)
        }.onFailure {
            runCatching {
                app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        viewModelScope.launch {
            preferences.setSafTreeUri(uri.toString())
            _events.emit(UiEvent.ShowMessage("تم ربط مجلد الكاش بنجاح، جاري الفحص..."))
            scanCacheNow(silentIfEmpty = false)
        }
    }

    fun clearSafFolder() {
        viewModelScope.launch {
            preferences.setSafTreeUri(null)
            _events.emit(UiEvent.ShowMessage("تم إزالة المجلد المربوط"))
        }
    }

    fun requestShizukuPermission() {
        shizukuManager.requestPermission()
    }

    fun openShizukuApp() {
        val launched = shizukuManager.launchShizukuApp()
        if (!launched) {
            viewModelScope.launch {
                _events.emit(UiEvent.ShowMessage("تطبيق Shizuku غير مثبت. يمكنك استخدام «اختيار مجلد الكاش» أو تثبيت Shizuku."))
            }
        }
    }

    fun openAccessibilitySettings() {
        AccessibilityHelper.openAccessibilitySettings(getApplication())
    }

    fun scanCacheNow(silentIfEmpty: Boolean = false) {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            val currentSaf = runCatching { preferences.settingsFlow.first().safTreeUri }.getOrNull()
            val report = scanner.scanAndImport(safTreeUriString = currentSaf)
            _lastScanReport.value = report
            _isScanning.value = false

            if (silentIfEmpty && report.newlyImported == 0) {
                return@launch
            }

            val msg = when {
                report.errorMessage != null -> report.errorMessage
                report.newlyImported > 0 ->
                    "تم استيراد ${report.newlyImported} فيديو جديد من الكاش!"
                report.totalCandidates == 0 ->
                    "لم يتم العثور على ملفات فيديو بعد (تصفح تيك توك قليلاً أو تأكد من منح صلاحية مجلد الكاش/Shizuku)."
                else ->
                    "لا توجد فيديوهات جديدة (فُحص ${report.totalCandidates} ملفاً: ${report.skippedDuplicates} مكرر و${report.skippedUnplayable} غير صالح)."
            }
            _events.emit(UiEvent.ShowMessage(msg))
        }
    }

    fun playVideo(video: CachedVideoEntity) {
        _activeVideo.value = video
        if (video.watchStatus == WatchStatus.UNWATCHED) {
            viewModelScope.launch {
                repository.markWatchedNow(video.id)
            }
        }
    }

    fun closePlayer() {
        _activeVideo.value = null
    }

    fun savePermanently(video: CachedVideoEntity) {
        viewModelScope.launch {
            val result = repository.saveVideoPermanently(video)
            result.onSuccess {
                _events.emit(UiEvent.ShowMessage("تم حفظ الفيديو دائماً في Movies/TikCacheKeeper"))
            }.onFailure { err ->
                _events.emit(UiEvent.ShowMessage("فشل الحفظ الدائم: ${err.message}"))
            }
        }
    }

    fun toggleWatchStatus(video: CachedVideoEntity) {
        viewModelScope.launch {
            repository.toggleWatchStatus(video)
            val label = if (video.watchStatus == WatchStatus.UNWATCHED) {
                "نُقل إلى فيديوهات شاهدتها اليوم"
            } else {
                "نُقل إلى فيديوهات لم تشاهدها"
            }
            _events.emit(UiEvent.ShowMessage(label))
        }
    }

    fun deleteWithUndo(video: CachedVideoEntity) {
        viewModelScope.launch {
            val staged = repository.softDeleteForUndo(video)
            if (staged != null) {
                _events.emit(UiEvent.ShowUndoDelete(staged))
            } else {
                _events.emit(UiEvent.ShowMessage("تعذر حذف الفيديو"))
            }
        }
    }

    fun undoDelete(stagedVideo: CachedVideoEntity) {
        viewModelScope.launch {
            val ok = repository.restoreFromUndo(stagedVideo)
            if (ok) {
                _events.emit(UiEvent.ShowMessage("تم استرجاع الفيديو"))
            }
        }
    }

    fun updateRetentionDays(days: Int) {
        viewModelScope.launch {
            preferences.setRetentionDays(days)
        }
    }

    fun updateWatchThresholdSeconds(seconds: Int) {
        viewModelScope.launch {
            preferences.setWatchThresholdSeconds(seconds)
        }
    }

    fun runManualCleanupNow() {
        viewModelScope.launch {
            val days = settings.value.retentionDays
            if (days <= 0) {
                _events.emit(UiEvent.ShowMessage("الحذف التلقائي متوقف حالياً"))
                return@launch
            }
            val (deletedCount, freedBytes) = repository.runAutoCleanup(days)
            preferences.recordCleanupSummary(deletedCount, freedBytes, System.currentTimeMillis())
            val freedMb = String.format(Locale.US, "%.1f", freedBytes / (1024.0 * 1024.0))
            _events.emit(UiEvent.ShowMessage("تم حذف $deletedCount ملف وتوفير $freedMb ميجابايت"))
        }
    }

    override fun onCleared() {
        super.onCleared()
        shizukuManager.unregisterListeners()
    }
}
