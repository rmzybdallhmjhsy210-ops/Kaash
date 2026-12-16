package com.tikcachekeeper.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "tik_cache_settings")

data class CleanupSummary(
    val deletedCount: Int = 0,
    val freedBytes: Long = 0L,
    val lastRunEpochMs: Long = 0L
)

data class UserSettings(
    val retentionDays: Int = 3, // 1, 2, 3, 7, or -1 (disabled)
    val watchThresholdSeconds: Int = 2,
    val autoScanOnOpen: Boolean = true,
    val safTreeUri: String? = null,
    val lastCleanup: CleanupSummary = CleanupSummary()
)

class AppPreferences(private val context: Context) {

    private object Keys {
        val RETENTION_DAYS = intPreferencesKey("retention_days")
        val WATCH_THRESHOLD_SEC = intPreferencesKey("watch_threshold_seconds")
        val AUTO_SCAN_ON_OPEN = booleanPreferencesKey("auto_scan_on_open")
        val SAF_TREE_URI = stringPreferencesKey("saf_tree_uri")
        val LAST_CLEANUP_DELETED = intPreferencesKey("last_cleanup_deleted")
        val LAST_CLEANUP_FREED_BYTES = longPreferencesKey("last_cleanup_freed_bytes")
        val LAST_CLEANUP_TIME = longPreferencesKey("last_cleanup_time")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            retentionDays = prefs[Keys.RETENTION_DAYS] ?: 3,
            watchThresholdSeconds = prefs[Keys.WATCH_THRESHOLD_SEC] ?: 2,
            autoScanOnOpen = prefs[Keys.AUTO_SCAN_ON_OPEN] ?: true,
            safTreeUri = prefs[Keys.SAF_TREE_URI],
            lastCleanup = CleanupSummary(
                deletedCount = prefs[Keys.LAST_CLEANUP_DELETED] ?: 0,
                freedBytes = prefs[Keys.LAST_CLEANUP_FREED_BYTES] ?: 0L,
                lastRunEpochMs = prefs[Keys.LAST_CLEANUP_TIME] ?: 0L
            )
        )
    }

    suspend fun setRetentionDays(days: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.RETENTION_DAYS] = days
        }
    }

    suspend fun setWatchThresholdSeconds(seconds: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.WATCH_THRESHOLD_SEC] = seconds.coerceIn(1, 15)
        }
    }

    suspend fun setAutoScanOnOpen(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTO_SCAN_ON_OPEN] = enabled
        }
    }

    suspend fun setSafTreeUri(uri: String?) {
        context.dataStore.edit { prefs ->
            if (uri.isNullOrBlank()) {
                prefs.remove(Keys.SAF_TREE_URI)
            } else {
                prefs[Keys.SAF_TREE_URI] = uri
            }
        }
    }

    suspend fun recordCleanupSummary(deletedCount: Int, freedBytes: Long, timestampEpochMs: Long) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_CLEANUP_DELETED] = deletedCount
            prefs[Keys.LAST_CLEANUP_FREED_BYTES] = freedBytes
            prefs[Keys.LAST_CLEANUP_TIME] = timestampEpochMs
        }
    }
}
