package com.tikcachekeeper.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import com.tikcachekeeper.data.local.TikCacheDatabase
import com.tikcachekeeper.data.prefs.AppPreferences
import com.tikcachekeeper.data.repository.VideoRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Monitors active foreground TikTok package and marks recently cached videos
 * as WATCHED_TODAY when the user stays/interacts inside TikTok for >= watchThresholdSeconds.
 * Videos captured from cache that were not actively viewed before exiting TikTok remain UNWATCHED.
 */
class TikWatchTrackerService : AccessibilityService() {

    companion object {
        val TIKTOK_PACKAGES = setOf(
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill",
            "com.zhiliaoapp.musically.go",
            "com.ss.android.ugc.aweme"
        )
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var dwellJob: Job? = null
    private var isInTikTok = false
    private var lastScrollOrStateEpochMs = 0L

    private lateinit var repository: VideoRepository
    private lateinit var preferences: AppPreferences

    override fun onServiceConnected() {
        super.onServiceConnected()
        val db = TikCacheDatabase.getInstance(applicationContext)
        repository = VideoRepository(applicationContext, db.cachedVideoDao(), db.skippedCacheDao())
        preferences = AppPreferences(applicationContext)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return

        if (pkg !in TIKTOK_PACKAGES) {
            if (isInTikTok) {
                // User exited TikTok -> cancel pending dwell timer so unviewed cache stays UNWATCHED
                isInTikTok = false
                dwellJob?.cancel()
                dwellJob = null
            }
            return
        }

        val eventType = event.eventType
        val isSignificantChange = eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED ||
            eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED

        if (!isSignificantChange) return

        val now = System.currentTimeMillis()
        // Reset dwell timer when user scrolls to a new feed item or enters TikTok
        if (!isInTikTok || eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED || now - lastScrollOrStateEpochMs > 1_200L) {
            isInTikTok = true
            lastScrollOrStateEpochMs = now
            restartWatchDwellTimer()
        }
    }

    private fun restartWatchDwellTimer() {
        dwellJob?.cancel()
        dwellJob = serviceScope.launch {
            val settings = runCatching { preferences.settingsFlow.first() }.getOrNull()
            val thresholdSec = settings?.watchThresholdSeconds ?: 2
            delay(thresholdSec * 1000L)

            if (isInTikTok) {
                repository.markLatestUnwatchedAsWatched(count = 1)
            }
        }
    }

    override fun onInterrupt() {
        dwellJob?.cancel()
        isInTikTok = false
    }

    override fun onDestroy() {
        super.onDestroy()
        dwellJob?.cancel()
        serviceScope.cancel()
    }
}
