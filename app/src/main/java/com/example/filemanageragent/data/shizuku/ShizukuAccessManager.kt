package com.example.filemanageragent.data.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.DeadObjectException
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.RemoteException
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import rikka.shizuku.Shizuku

enum class ShizukuConnectionStatus {
    NotInstalled,
    NotRunning,
    PermissionRequired,
    RequestingPermission,
    Connecting,
    Ready,
    Denied,
    Error,
}

enum class ShizukuQqDirectoryStatus {
    NotChecked,
    Checking,
    Readable,
    Missing,
    Unavailable,
}

data class ShizukuAccessUiState(
    val connectionStatus: ShizukuConnectionStatus = ShizukuConnectionStatus.NotRunning,
    val directoryStatus: ShizukuQqDirectoryStatus = ShizukuQqDirectoryStatus.NotChecked,
    val resolvedDirectory: String? = null,
    val message: String = "正在检测 Shizuku…",
)

class ShizukuAccessManager(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mutableState = MutableStateFlow(ShizukuAccessUiState())
    val state: StateFlow<ShizukuAccessUiState> = mutableState.asStateFlow()

    private val serviceState = MutableStateFlow<IQqFileService?>(null)
    @Volatile
    private var service: IQqFileService? = null
    private var binding = false
    private var bindingAttempts = 0
    private var bindingTimeoutJob: Job? = null
    private var permissionTimeoutJob: Job? = null
    private var binderProbeJob: Job? = null
    private var managerWarmUpJob: Job? = null
    private var restartingUserService = false

    private val userServiceArgs = Shizuku.UserServiceArgs(
        ComponentName(appContext.packageName, QqFileUserService::class.java.name),
    )
        .daemon(false)
        .processNameSuffix("qq_file")
        .tag("qq_file_access")
        .version(USER_SERVICE_VERSION)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            Log.i(TAG, "UserService connected: $name")
            binding = false
            bindingAttempts = 0
            restartingUserService = false
            bindingTimeoutJob?.cancel()
            bindingTimeoutJob = null
            if (!binder.pingBinder()) {
                onServiceUnavailable("Shizuku 文件服务连接无效")
                return
            }
            service = IQqFileService.Stub.asInterface(binder)
            serviceState.value = service
            mutableState.value = mutableState.value.copy(
                connectionStatus = ShizukuConnectionStatus.Ready,
                message = "Shizuku 已授权，正在检测 QQ 接收目录",
            )
            scope.launch { checkQqDirectory() }
        }

        override fun onServiceDisconnected(name: ComponentName) {
            Log.w(TAG, "UserService disconnected: $name, restarting=$restartingUserService")
            if (restartingUserService) return
            if (runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
                clearUserServiceReference(resetAttempts = true)
                mutableState.value = mutableState.value.copy(
                    connectionStatus = ShizukuConnectionStatus.Connecting,
                    directoryStatus = ShizukuQqDirectoryStatus.NotChecked,
                    resolvedDirectory = null,
                    message = "Shizuku 文件服务已断开，正在自动重连…",
                )
                refreshState()
            } else {
                onServiceUnavailable("Shizuku 已停止，请重新启动")
            }
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        scope.launch {
            Log.i(TAG, "Shizuku binder received")
            binderProbeJob?.cancel()
            binderProbeJob = null
            if (restartingUserService) {
                Log.i(TAG, "Ignoring Binder refresh while UserService is restarting")
                return@launch
            }
            if (!hasAliveUserService() && !binding) {
                clearUserServiceReference(resetAttempts = true)
            }
            refreshState()
        }
    }
    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        Log.w(TAG, "Shizuku binder died")
        binderProbeJob?.cancel()
        binderProbeJob = null
        managerWarmUpJob?.cancel()
        managerWarmUpJob = null
        onServiceUnavailable("Shizuku 已停止，请重新启动")
    }
    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, result ->
        if (requestCode == PERMISSION_REQUEST_CODE) {
            Log.i(TAG, "Shizuku permission result: $result")
            permissionTimeoutJob?.cancel()
            permissionTimeoutJob = null
            if (result == PackageManager.PERMISSION_GRANTED) {
                refreshState()
            } else {
                mutableState.value = ShizukuAccessUiState(
                    connectionStatus = ShizukuConnectionStatus.Denied,
                    message = "Shizuku 授权被拒绝，可在 Shizuku 的已授权应用中重新允许",
                )
            }
        }
    }

    init {
        // 明确让回调进入主线程，避免冷启动时 Binder、权限和 UI 状态并发更新。
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener, mainHandler)
        Shizuku.addBinderDeadListener(binderDeadListener, mainHandler)
        Shizuku.addRequestPermissionResultListener(permissionResultListener, mainHandler)
        refreshState()
    }

    fun refreshState() {
        if (!isShizukuInstalled()) {
            binderProbeJob?.cancel()
            binderProbeJob = null
            mutableState.value = ShizukuAccessUiState(
                connectionStatus = ShizukuConnectionStatus.NotInstalled,
                message = "尚未安装 Shizuku",
            )
            return
        }

        val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!binderAlive) {
            // 应用冷启动早于 ShizukuProvider 收到 Binder 是正常时序，先短暂等待 Sticky 回调，
            // 不能立即清空状态并判定服务未运行。
            scheduleBinderProbe()
            return
        }
        binderProbeJob?.cancel()
        binderProbeJob = null
        if (runCatching { Shizuku.isPreV11() }.getOrDefault(true)) {
            mutableState.value = ShizukuAccessUiState(
                connectionStatus = ShizukuConnectionStatus.Error,
                message = "Shizuku 版本过低，请升级到 v11 以上",
            )
            return
        }

        val permission = runCatching { Shizuku.checkSelfPermission() }.getOrDefault(PackageManager.PERMISSION_DENIED)
        if (permission == PackageManager.PERMISSION_GRANTED) {
            when {
                hasAliveUserService() -> scope.launch { checkQqDirectory() }
                binding -> mutableState.value = mutableState.value.copy(
                    connectionStatus = ShizukuConnectionStatus.Connecting,
                    message = "正在连接 Shizuku 文件服务…",
                )
                managerWarmUpJob?.isActive == true -> mutableState.value = mutableState.value.copy(
                    connectionStatus = ShizukuConnectionStatus.Connecting,
                    message = "正在准备 Shizuku 文件服务…",
                )
                else -> {
                    clearUserServiceReference(resetAttempts = true)
                    warmUpManagerAndBind()
                }
            }
        } else {
            mutableState.value = ShizukuAccessUiState(
                connectionStatus = ShizukuConnectionStatus.PermissionRequired,
                message = "Shizuku 已运行，等待 FileMate 授权",
            )
        }
    }

    /**
     * vivo/Android 15 上，预授权启动可能在 Shizuku 管理器 Provider 尚未就绪时直接创建
     * UserService，服务端随后会报 provider is null。显式请求一次 Binder 可以唤醒管理器
     * 进程及其 Provider；等待其稳定后再启动 UserService。
     */
    private fun warmUpManagerAndBind() {
        if (service != null || binding || managerWarmUpJob?.isActive == true) return
        mutableState.value = mutableState.value.copy(
            connectionStatus = ShizukuConnectionStatus.Connecting,
            message = "正在准备 Shizuku 文件服务…",
        )
        managerWarmUpJob = scope.launch {
            requestShizukuManagerWarmUp()
            delay(MANAGER_WARM_UP_MILLIS)
            managerWarmUpJob = null

            val canBind = runCatching { Shizuku.pingBinder() }.getOrDefault(false) &&
                runCatching { Shizuku.checkSelfPermission() }.getOrDefault(PackageManager.PERMISSION_DENIED) ==
                PackageManager.PERMISSION_GRANTED
            if (canBind) {
                bindUserService()
            } else {
                refreshState()
            }
        }
    }

    private fun requestShizukuManagerWarmUp() {
        runCatching {
            val intent = Intent(SHIZUKU_REQUEST_BINDER_ACTION)
                .setPackage(ShizukuQqContract.SHIZUKU_PACKAGE)
                .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            appContext.sendBroadcast(intent)
        }.onSuccess {
            Log.i(TAG, "Requested Shizuku manager Binder warm-up")
        }.onFailure { error ->
            // Binder 已经存在时广播失败也不影响后续 bindUserService，保留日志继续尝试。
            Log.w(TAG, "Unable to warm up Shizuku manager", error)
        }
    }

    private fun scheduleBinderProbe() {
        mutableState.value = mutableState.value.copy(
            connectionStatus = ShizukuConnectionStatus.Connecting,
            directoryStatus = ShizukuQqDirectoryStatus.NotChecked,
            resolvedDirectory = null,
            message = "正在等待 Shizuku 服务连接…",
        )
        if (binderProbeJob?.isActive == true) return

        binderProbeJob = scope.launch {
            repeat(MAX_BINDER_PROBE_ATTEMPTS) {
                delay(BINDER_PROBE_INTERVAL_MILLIS)
                if (runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
                    binderProbeJob = null
                    refreshState()
                    return@launch
                }
            }
            binderProbeJob = null
            onServiceUnavailable("Shizuku 未运行，请先通过无线调试或电脑启动")
        }
    }

    fun requestPermission() {
        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
            refreshState()
            return
        }
        if (runCatching { Shizuku.checkSelfPermission() }.getOrDefault(PackageManager.PERMISSION_DENIED) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            refreshState()
            return
        }
        if (runCatching { Shizuku.shouldShowRequestPermissionRationale() }.getOrDefault(false)) {
            mutableState.value = ShizukuAccessUiState(
                connectionStatus = ShizukuConnectionStatus.Denied,
                message = "授权曾被拒绝，请前往 Shizuku 的已授权应用页面重新允许",
            )
            return
        }
        mutableState.value = ShizukuAccessUiState(
            connectionStatus = ShizukuConnectionStatus.RequestingPermission,
            message = "请在 Shizuku 弹窗中允许 FileMate 访问",
        )
        runCatching { Shizuku.requestPermission(PERMISSION_REQUEST_CODE) }
            .onSuccess { startPermissionTimeout() }
            .onFailure { setError(it.message ?: "无法申请 Shizuku 权限") }
    }

    private fun startPermissionTimeout() {
        permissionTimeoutJob?.cancel()
        permissionTimeoutJob = scope.launch {
            delay(PERMISSION_RESULT_TIMEOUT_MILLIS)
            if (mutableState.value.connectionStatus == ShizukuConnectionStatus.RequestingPermission) {
                // 个别系统切回应用时不回调授权结果，主动重新读取真实权限状态。
                refreshState()
            }
        }
    }

    suspend fun checkQqDirectory() {
        mutableState.value = mutableState.value.copy(
            directoryStatus = ShizukuQqDirectoryStatus.Checking,
            message = "正在检测 QQ 接收目录…",
        )
        runCatching {
            val resolved = withContext(Dispatchers.IO) { awaitService().findReadableRoot() }
            if (resolved.isBlank()) {
                mutableState.value = mutableState.value.copy(
                    connectionStatus = ShizukuConnectionStatus.Ready,
                    directoryStatus = ShizukuQqDirectoryStatus.Missing,
                    resolvedDirectory = null,
                    message = "没有找到 QQ 接收目录，请确认 QQ 已接收过文件",
                )
            } else {
                mutableState.value = mutableState.value.copy(
                    connectionStatus = ShizukuConnectionStatus.Ready,
                    directoryStatus = ShizukuQqDirectoryStatus.Readable,
                    resolvedDirectory = resolved,
                    message = "QQ 接收目录可以读取",
                )
            }
        }.onFailure { error ->
            if (isUserServiceConnectionFailure(error)) {
                mutableState.value = mutableState.value.copy(
                    connectionStatus = ShizukuConnectionStatus.Connecting,
                    directoryStatus = ShizukuQqDirectoryStatus.NotChecked,
                    resolvedDirectory = null,
                    message = "Shizuku 文件连接已失效，正在自动重连…",
                )
                if (!binding) {
                    clearUserServiceReference(resetAttempts = true)
                    refreshState()
                }
            } else {
                mutableState.value = mutableState.value.copy(
                    connectionStatus = ShizukuConnectionStatus.Ready,
                    directoryStatus = ShizukuQqDirectoryStatus.Unavailable,
                    message = error.message ?: "系统拒绝读取 QQ 接收目录",
                )
            }
        }
    }

    suspend fun listChildren(relativeDirectory: String, offset: Int, limit: Int): List<Bundle> =
        withContext(Dispatchers.IO) { awaitService().listChildren(relativeDirectory, offset, limit) }

    suspend fun rename(relativePath: String, newName: String): String =
        withContext(Dispatchers.IO) { awaitService().rename(relativePath, newName) }

    suspend fun delete(relativePath: String): Boolean =
        withContext(Dispatchers.IO) { awaitService().delete(relativePath) }

    suspend fun getQqDirectoryRevision(): Long =
        withContext(Dispatchers.IO) { awaitService().getDirectoryRevision() }

    fun statBlocking(relativePath: String): Bundle = requireServiceNow().stat(relativePath)

    fun openReadBlocking(relativePath: String): ParcelFileDescriptor =
        requireNotNull(requireServiceNow().openRead(relativePath)) { "无法打开 QQ 文件" }

    fun openWriteBlocking(relativePath: String): ParcelFileDescriptor =
        requireNotNull(requireServiceNow().openWrite(relativePath)) { "无法写入 QQ 文件" }

    private fun bindUserService() {
        if (service != null || binding) return
        binding = true
        bindingAttempts += 1
        Log.i(TAG, "Binding UserService, attempt=$bindingAttempts")
        mutableState.value = mutableState.value.copy(
            connectionStatus = ShizukuConnectionStatus.Connecting,
            message = "正在连接 Shizuku 文件服务…",
        )
        runCatching { Shizuku.bindUserService(userServiceArgs, connection) }
            .onSuccess { startBindingTimeout() }
            .onFailure {
                Log.e(TAG, "bindUserService failed", it)
                binding = false
                setError(it.message ?: "无法连接 Shizuku 文件服务")
            }
    }

    private fun startBindingTimeout() {
        bindingTimeoutJob?.cancel()
        bindingTimeoutJob = scope.launch {
            delay(SERVICE_BIND_TIMEOUT_MILLIS)
            if (!binding || service != null) return@launch

            Log.w(TAG, "UserService bind timed out, attempt=$bindingAttempts")
            binding = false
            val canRetry = bindingAttempts < MAX_BIND_ATTEMPTS &&
                runCatching { Shizuku.pingBinder() }.getOrDefault(false) &&
                runCatching { Shizuku.checkSelfPermission() }.getOrDefault(PackageManager.PERMISSION_DENIED) ==
                PackageManager.PERMISSION_GRANTED

            // 清理同一 tag 下可能残留的旧版或启动失败的用户服务，避免永久停留在“正在连接”。
            restartingUserService = true
            runCatching { Shizuku.unbindUserService(userServiceArgs, connection, true) }

            if (canRetry) {
                mutableState.value = mutableState.value.copy(
                    connectionStatus = ShizukuConnectionStatus.Connecting,
                    message = "首次连接未响应，正在重新启动 Shizuku 文件服务…",
                )
                requestShizukuManagerWarmUp()
                delay(SERVICE_RETRY_DELAY_MILLIS)
                bindUserService()
            } else {
                restartingUserService = false
                setError("Shizuku 管理器未能接收文件服务，请重启 Shizuku 服务后重试")
            }
        }
    }

    private suspend fun awaitService(): IQqFileService {
        service?.let { return it }
        withContext(Dispatchers.Main.immediate) { refreshState() }
        return withTimeout(SERVICE_TIMEOUT_MILLIS) { serviceState.filterNotNull().first() }
    }

    private fun requireServiceNow(): IQqFileService = service
        ?: error("Shizuku 文件服务未连接，请重新打开应用")

    private fun hasAliveUserService(): Boolean {
        val binder = service?.asBinder() ?: return false
        return runCatching { binder.isBinderAlive && binder.pingBinder() }.getOrDefault(false)
    }

    private fun clearUserServiceReference(resetAttempts: Boolean) {
        bindingTimeoutJob?.cancel()
        bindingTimeoutJob = null
        service = null
        serviceState.value = null
        binding = false
        restartingUserService = false
        if (resetAttempts) bindingAttempts = 0
    }

    private fun isUserServiceConnectionFailure(error: Throwable): Boolean =
        generateSequence(error) { it.cause }.any {
            it is DeadObjectException || it is RemoteException || it is TimeoutCancellationException
        }

    private fun onServiceUnavailable(message: String) {
        binderProbeJob?.cancel()
        binderProbeJob = null
        managerWarmUpJob?.cancel()
        managerWarmUpJob = null
        permissionTimeoutJob?.cancel()
        permissionTimeoutJob = null
        bindingTimeoutJob?.cancel()
        bindingTimeoutJob = null
        service = null
        serviceState.value = null
        binding = false
        bindingAttempts = 0
        restartingUserService = false
        mutableState.value = ShizukuAccessUiState(
            connectionStatus = if (isShizukuInstalled()) {
                ShizukuConnectionStatus.NotRunning
            } else {
                ShizukuConnectionStatus.NotInstalled
            },
            message = message,
        )
    }

    private fun setError(message: String) {
        binderProbeJob?.cancel()
        binderProbeJob = null
        managerWarmUpJob?.cancel()
        managerWarmUpJob = null
        permissionTimeoutJob?.cancel()
        permissionTimeoutJob = null
        bindingTimeoutJob?.cancel()
        bindingTimeoutJob = null
        service = null
        serviceState.value = null
        binding = false
        bindingAttempts = 0
        restartingUserService = false
        mutableState.value = ShizukuAccessUiState(
            connectionStatus = ShizukuConnectionStatus.Error,
            directoryStatus = ShizukuQqDirectoryStatus.Unavailable,
            message = message,
        )
    }

    @Suppress("DEPRECATION")
    private fun isShizukuInstalled(): Boolean = runCatching {
        appContext.packageManager.getApplicationInfo(ShizukuQqContract.SHIZUKU_PACKAGE, 0)
    }.isSuccess

    companion object {
        private const val TAG = "FileMateShizuku"
        private const val PERMISSION_REQUEST_CODE = 6201
        // AIDL 或用户服务实现发生变化时必须递增，防止 Shizuku 复用旧服务进程。
        private const val USER_SERVICE_VERSION = 6
        private const val SERVICE_TIMEOUT_MILLIS = 36_000L
        // Shizuku 服务端的 UserService 启动超时是 30 秒，客户端必须比服务端更晚超时。
        private const val SERVICE_BIND_TIMEOUT_MILLIS = 32_000L
        private const val PERMISSION_RESULT_TIMEOUT_MILLIS = 10_000L
        private const val BINDER_PROBE_INTERVAL_MILLIS = 250L
        private const val MANAGER_WARM_UP_MILLIS = 1_200L
        private const val SERVICE_RETRY_DELAY_MILLIS = 1_500L
        private const val SHIZUKU_REQUEST_BINDER_ACTION = "rikka.shizuku.intent.action.REQUEST_BINDER"
        private const val MAX_BINDER_PROBE_ATTEMPTS = 16
        private const val MAX_BIND_ATTEMPTS = 2
    }
}
