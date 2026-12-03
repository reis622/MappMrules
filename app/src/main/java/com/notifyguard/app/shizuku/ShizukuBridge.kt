package com.notifyguard.app.shizuku

import com.notifyguard.app.R
import com.notifyguard.app.Tx

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.util.Log
import com.notifyguard.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import kotlin.coroutines.resume

enum class ShizukuState(@androidx.annotation.StringRes val labelRes: Int) {
    NOT_INSTALLED(R.string.shizuku_not_installed),
    NOT_RUNNING(R.string.shizuku_not_running),
    WAITING_PERMISSION(R.string.shizuku_waiting),
    READY(R.string.shizuku_ready);
    val label: String get() = Tx.t(labelRes)
}

data class ShellResult(val code: Int, val out: String) {
    val ok: Boolean get() = code == 0 && !ERR.containsMatchIn(out)

    companion object {
        private val ERR = Regex("(?i)(exception|error:|unknown command|failure|not allowed|denied|usage:)")
    }
}

object ShizukuBridge {
    private const val TAG = "NG-Shizuku"
    const val SHIZUKU_PKG = "moe.shizuku.privileged.api"
    private const val REQ = 4207

    private lateinit var appContext: Context
    private val _state = MutableStateFlow(ShizukuState.NOT_RUNNING)
    val state: StateFlow<ShizukuState> = _state
    @Volatile private var service: IShellService? = null
    private val bindLock = Mutex()
    private var onReady: (() -> Unit)? = null

    private val args by lazy {
        Shizuku.UserServiceArgs(ComponentName(appContext.packageName, ShellService::class.java.name))
            .daemon(false)
            .processNameSuffix("shell")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = if (binder != null && binder.pingBinder()) IShellService.Stub.asInterface(binder) else null
        }
        override fun onServiceDisconnected(name: ComponentName?) { service = null }
    }

    fun init(context: Context, onReadyCallback: () -> Unit) {
        appContext = context.applicationContext
        onReady = onReadyCallback
        Shizuku.addBinderReceivedListenerSticky {
            refresh()
            if (_state.value == ShizukuState.READY) onReady?.invoke()
        }
        Shizuku.addBinderDeadListener { service = null; refresh() }
        Shizuku.addRequestPermissionResultListener { code, result ->
            if (code == REQ) {
                refresh()
                if (result == PackageManager.PERMISSION_GRANTED) onReady?.invoke()
            }
        }
        refresh()
    }

    fun isInstalled(): Boolean = try {
        appContext.packageManager.getPackageInfo(SHIZUKU_PKG, 0); true
    } catch (_: Exception) { false }

    fun refresh(): ShizukuState {
        val s = try {
            when {
                !Shizuku.pingBinder() -> if (isInstalled()) ShizukuState.NOT_RUNNING else ShizukuState.NOT_INSTALLED
                Shizuku.isPreV11() -> ShizukuState.NOT_RUNNING
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> ShizukuState.READY
                else -> ShizukuState.WAITING_PERMISSION
            }
        } catch (t: Throwable) {
            Log.w(TAG, "refresh", t); ShizukuState.NOT_RUNNING
        }
        _state.value = s
        return s
    }

    val isReady: Boolean get() = refresh() == ShizukuState.READY

    fun requestPermission(): Boolean = try {
        if (!Shizuku.pingBinder()) false
        else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) { refresh(); onReady?.invoke(); true }
        else if (Shizuku.shouldShowRequestPermissionRationale()) false
        else { Shizuku.requestPermission(REQ); true }
    } catch (t: Throwable) { Log.w(TAG, "requestPermission", t); false }

    private suspend fun obtain(): IShellService? {
        service?.let { if (it.asBinder().pingBinder()) return it }
        if (!isReady) return null
        return bindLock.withLock {
            service?.let { if (it.asBinder().pingBinder()) return@withLock it }
            withTimeoutOrNull(10_000) {
                suspendCancellableCoroutine { cont ->
                    val conn = object : ServiceConnection {
                        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                            connection.onServiceConnected(name, binder)
                            if (cont.isActive) cont.resume(service)
                        }
                        override fun onServiceDisconnected(name: ComponentName?) { connection.onServiceDisconnected(name) }
                    }
                    try {
                        Shizuku.bindUserService(args, conn)
                    } catch (t: Throwable) {
                        Log.w(TAG, "bind", t)
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        }
    }

    suspend fun exec(cmd: String): ShellResult = withContext(Dispatchers.IO) {
        val s = obtain() ?: return@withContext ShellResult(-1, Tx.t(R.string.shizuku_not_ready))
        try {
            val raw = s.exec(cmd)
            val nl = raw.indexOf('\n')
            ShellResult(raw.substring(0, nl).toIntOrNull() ?: -1, raw.substring(nl + 1))
        } catch (t: Throwable) {
            service = null
            ShellResult(-1, "${t.javaClass.simpleName}: ${t.message}")
        }
    }

    suspend fun <T> withService(block: (IShellService) -> T): T? = withContext(Dispatchers.IO) {
        val s = obtain() ?: return@withContext null
        try { block(s) } catch (t: Throwable) { Log.w(TAG, "call", t); service = null; null }
    }
}
