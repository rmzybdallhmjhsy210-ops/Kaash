package com.tikcachekeeper

import android.app.Application
import com.tikcachekeeper.worker.AutoCleanupWorker

class TikCacheApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AutoCleanupWorker.schedulePeriodic(this)
        AutoCleanupWorker.runNow(this)
    }
}
