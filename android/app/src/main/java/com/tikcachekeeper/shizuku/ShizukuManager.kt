package com.tikcachekeeper.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.tikcachekeeper.BuildConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

class ShizukuManager(private val context: Context) {

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        const val REQUEST_CODE_SHIZUKU = 9042
    }

    private val _status = MutableStateFlow(ShizukuStatus.NOT_INSTALLED)
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    @Volatile
    private var boundService: IShizukuCacheService? = null

    private var pendingConnectionDeferred: CompletableDeferred<IShizukuCacheService?>? = null

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(context.packageName, ShizukuCacheUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("cache_service")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val aidl = IShizukuCacheService.Stub.asInterface(service)
            boundService = aidl
            pendingConnectionDeferred?.complete(aidl)
            pendingConnectionDeferred = null
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            boundService = null
            pendingConnectionDeferred?.complete(null)
            pendingConnectionDeferred = null
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener { refreshStatus() }
    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        boundService = null
        refreshStatus()
    }
    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_CODE_SHIZUKU) {
                refreshStatus()
            }
        }

    fun registerListeners() {
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionResultListener)
        refreshStatus()
    }

    fun unregisterListeners() {
        runCatching { Shizuku.removeBinderReceivedListener(binderReceivedListener) }
        runCatching { Shizuku.removeBinderDeadListener(binderDeadListener) }
        runCatching { Shizuku.removeRequestPermissionResultListener(permissionResultListener) }
        unbindUserService()
    }

    fun refreshStatus(): ShizukuStatus {
        val installed = isShizukuInstalled()
        val next = when {
            !installed -> ShizukuStatus.NOT_INSTALLED
            !Shizuku.pingBinder() -> ShizukuStatus.NOT_RUNNING
            Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED ->
                ShizukuStatus.PERMISSION_REQUIRED
            else -> ShizukuStatus.READY
        }
        _status.value = next
        return next
    }

    fun isShizukuInstalled(): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        }.getOrDefault(false)
    }

    fun requestPermission() {
        if (!Shizuku.pingBinder()) {
            refreshStatus()
            return
        }
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            refreshStatus()
            return
        }
        Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
    }

    fun launchShizukuApp(): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
            ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
        return true
    }

    suspend fun getOrBindUserService(): IShizukuCacheService? {
        if (refreshStatus() != ShizukuStatus.READY) return null
        boundService?.let { existing ->
            if (existing.asBinder().isBinderAlive) return existing
        }

        val deferred = CompletableDeferred<IShizukuCacheService?>()
        pendingConnectionDeferred = deferred
        runCatching {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
        }.onFailure {
            pendingConnectionDeferred = null
            deferred.complete(null)
        }

        return withTimeoutOrNull(6_000L) {
            deferred.await()
        }
    }

    fun unbindUserService() {
        runCatching {
            Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
        }
        boundService = null
    }
}
