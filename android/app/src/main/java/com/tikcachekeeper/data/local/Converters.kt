package com.tikcachekeeper.data.local

import androidx.room.TypeConverter

class Converters {
    @TypeConverter
    fun fromWatchStatus(status: WatchStatus): String = status.name

    @TypeConverter
    fun toWatchStatus(raw: String): WatchStatus =
        runCatching { WatchStatus.valueOf(raw) }.getOrDefault(WatchStatus.UNWATCHED)
}
