package com.example.filemanageragent.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.data.scanner.RawFileScanner
import com.example.filemanageragent.data.shizuku.ShizukuAccessManager
import com.example.filemanageragent.data.shizuku.ShizukuQqContract
import com.example.filemanageragent.data.shizuku.ShizukuQqDirectoryStatus
import com.example.filemanageragent.ui.feedback.LocalAppSnackbarController
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun StartupDirectoryAccess(
    repository: FileRepository,
    shizukuAccessManager: ShizukuAccessManager,
) {
    val context = LocalContext.current
    val snackbar = LocalAppSnackbarController.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val shizukuState by shizukuAccessManager.state.collectAsStateWithLifecycle()
    val preferences = remember(context) {
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    }
    var showPermissionEducation by rememberSaveable { mutableStateOf(false) }
    var permissionPromptShownThisSession by rememberSaveable { mutableStateOf(false) }
    var accessRevokedNoticeShownThisSession by rememberSaveable { mutableStateOf(false) }
    var baselineImportRunning by remember { mutableStateOf(false) }
    var refreshRunning by remember { mutableStateOf(false) }
    var lastRefreshAt by remember { mutableLongStateOf(0L) }
    var qqRefreshRunning by remember { mutableStateOf(false) }
    var lastQqRefreshAt by remember { mutableLongStateOf(0L) }
    var lastQqDirectoryRevision by remember { mutableStateOf<Long?>(null) }
    var startupGateVisible by remember(context, preferences) {
        mutableStateOf(
            hasAllFilesAccess(context) &&
                !preferences.getBoolean(BASELINE_READY_KEY, false),
        )
    }

    // Only the first baseline import blocks the UI. Normal foreground and QQ refreshes
    // run against the cached Room index without covering the current screen.
    val startupScanRunning = startupGateVisible || baselineImportRunning
    val startupScanMessage = when {
        baselineImportRunning -> "正在建立文件索引…"
        else -> "正在准备文件扫描…"
    }

    val markAccessPromptHandled: () -> Unit = {
        preferences.edit().putBoolean(ALL_FILES_PROMPT_HANDLED_KEY, true).apply()
    }

    val initializeAllFiles: () -> Unit = initialize@{
        if (baselineImportRunning) return@initialize
        baselineImportRunning = true
        scope.launch {
            try {
                repository.initializeAllStorage()
                    .onSuccess { count ->
                        preferences.edit()
                            .putBoolean(BASELINE_READY_KEY, true)
                            .putBoolean(ALL_FILES_PROMPT_HANDLED_KEY, true)
                            .apply()
                        snackbar.show("已导入并分类 $count 个文件，首次导入不计入新增")
                    }
                    .onFailure { error ->
                        snackbar.show(error.message ?: "读取全部文件失败，请检查访问权限")
                    }
            } finally {
                baselineImportRunning = false
            }
        }
    }

    val allFilesSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        markAccessPromptHandled()
        if (hasAllFilesAccess(context)) {
            initializeAllFiles()
        } else {
            snackbar.show(
                message = "未开启完整文件访问，当前仍可使用已授权目录和缓存索引",
                actionLabel = "重试",
                onAction = { openAllFilesSettings(context) },
            )
        }
    }

    val legacyStoragePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        markAccessPromptHandled()
        if (granted) {
            initializeAllFiles()
        } else {
            snackbar.show(
                message = "文件访问权限未开启，可在系统应用设置中重新授权",
                actionLabel = "应用设置",
                onAction = { openApplicationSettings(context) },
            )
        }
    }

    val requestAllFilesAccess: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            requestAllFilesSettings(context, allFilesSettingsLauncher::launch)
        } else {
            legacyStoragePermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    val refreshQqFiles: (Boolean) -> Unit = refreshQq@{ force ->
        val access = shizukuAccessManager.state.value
        val now = System.currentTimeMillis()
        if (
            access.directoryStatus != ShizukuQqDirectoryStatus.Readable ||
            access.resolvedDirectory == null ||
            qqRefreshRunning ||
            (!force && now - lastQqRefreshAt < QQ_FOREGROUND_REFRESH_INTERVAL_MILLIS)
        ) {
            return@refreshQq
        }
        qqRefreshRunning = true
        lastQqRefreshAt = now
        scope.launch {
            try {
                repository.refreshQqStorage().onSuccess {
                    lastQqDirectoryRevision = runCatching {
                        shizukuAccessManager.getQqDirectoryRevision()
                    }.getOrNull() ?: lastQqDirectoryRevision
                }
            } finally {
                qqRefreshRunning = false
            }
        }
    }

    val refreshDirectories: () -> Unit = refresh@{
        shizukuAccessManager.refreshState()
        val now = System.currentTimeMillis()
        if (refreshRunning || baselineImportRunning || now - lastRefreshAt < FOREGROUND_SYNC_INTERVAL_MILLIS) {
            return@refresh
        }
        refreshRunning = true
        lastRefreshAt = now
        scope.launch {
            try {
                val directories = repository.observeManagedDirectories().first()
                val hasFullStorageAccess = hasAllFilesAccess(context)
                val hasAllFilesRoot = directories.any { it.treeUri == RawFileScanner.ROOT_URI }
                val hasManagedDirectory = directories.any {
                    it.treeUri != RawFileScanner.ROOT_URI &&
                        it.treeUri != ShizukuQqContract.ROOT_URI
                }
                val promptHandled = preferences.getBoolean(ALL_FILES_PROMPT_HANDLED_KEY, false)
                val baselineWasReady = preferences.getBoolean(BASELINE_READY_KEY, false)

                if (!hasFullStorageAccess) {
                    if (
                        shouldShowStorageAccessEducation(
                            hasAllFilesAccess = false,
                            promptHandled = promptHandled,
                            hasManagedDirectory = hasManagedDirectory,
                        ) && !permissionPromptShownThisSession
                    ) {
                        delay(700)
                        permissionPromptShownThisSession = true
                        showPermissionEducation = true
                    } else if (baselineWasReady && !accessRevokedNoticeShownThisSession) {
                        accessRevokedNoticeShownThisSession = true
                        snackbar.show(
                            message = "完整文件访问已关闭，当前仅显示缓存或已授权目录",
                            actionLabel = "恢复权限",
                            onAction = requestAllFilesAccess,
                        )
                    }

                    // SAF grants remain useful without broad storage access. Refresh only stale
                    // directories and never interrupt the user with another permission prompt.
                    directories.forEach { directory ->
                        if (
                            directory.treeUri != ShizukuQqContract.ROOT_URI &&
                            directory.treeUri != RawFileScanner.ROOT_URI &&
                            now - (directory.lastScannedAtMillis ?: 0L) >= SAF_REFRESH_INTERVAL_MILLIS
                        ) {
                            repository.scanDirectory(directory.treeUri)
                        }
                    }
                } else if (hasFullStorageAccess && !hasAllFilesRoot) {
                    initializeAllFiles()
                } else if (hasFullStorageAccess && hasAllFilesRoot) {
                    val needsBaseline = !preferences.getBoolean(BASELINE_READY_KEY, false)
                    if (needsBaseline) {
                        startupGateVisible = true
                        repository.initializeAllStorage()
                            .onSuccess {
                                preferences.edit().putBoolean(BASELINE_READY_KEY, true).apply()
                            }
                    } else {
                        // MediaStore generations handle normal foreground refreshes without
                        // walking every shared-storage directory.
                        repository.syncMediaStoreIncrementally()
                    }
                }
            } finally {
                refreshRunning = false
                startupGateVisible = false
            }
        }
    }

    StartupScanIndicator(
        visible = startupScanRunning,
        message = startupScanMessage,
    )

    if (showPermissionEducation) {
        StorageAccessEducationSheet(
            onContinue = {
                showPermissionEducation = false
                markAccessPromptHandled()
                requestAllFilesAccess()
            },
            onNotNow = {
                showPermissionEducation = false
                markAccessPromptHandled()
            },
        )
    }

    DisposableEffect(lifecycleOwner, repository) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                refreshDirectories()
                refreshQqFiles(false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(shizukuState.directoryStatus, shizukuState.resolvedDirectory) {
        if (shizukuState.directoryStatus == ShizukuQqDirectoryStatus.Readable) {
            refreshQqFiles(false)
        }
    }

    LaunchedEffect(lifecycleOwner, shizukuAccessManager) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(QQ_CHANGE_POLL_INTERVAL_MILLIS)
                val access = shizukuAccessManager.state.value
                if (
                    access.directoryStatus != ShizukuQqDirectoryStatus.Readable ||
                    access.resolvedDirectory == null
                ) {
                    lastQqDirectoryRevision = null
                    continue
                }

                val revision = runCatching {
                    shizukuAccessManager.getQqDirectoryRevision()
                }.getOrNull() ?: continue
                val previousRevision = lastQqDirectoryRevision
                when {
                    previousRevision == null -> lastQqDirectoryRevision = revision
                    revision != previousRevision && !qqRefreshRunning -> refreshQqFiles(true)
                }
            }
        }
    }

    LaunchedEffect(repository, shizukuAccessManager) {
        delay(250)
        refreshDirectories()
    }
}

private fun hasAllFilesAccess(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_EXTERNAL_STORAGE,
        ) == PackageManager.PERMISSION_GRANTED
    }

internal fun shouldShowStorageAccessEducation(
    hasAllFilesAccess: Boolean,
    promptHandled: Boolean,
    hasManagedDirectory: Boolean,
): Boolean = !hasAllFilesAccess && !promptHandled && !hasManagedDirectory

private fun requestAllFilesSettings(
    context: Context,
    launch: (Intent) -> Unit,
) {
    launch(allFilesSettingsIntent(context))
}

private fun openAllFilesSettings(context: Context) {
    runCatching {
        context.startActivity(
            allFilesSettingsIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

// The action strings are inlined and this intent is launched only from the Android 11+ branch.
@SuppressLint("InlinedApi")
private fun allFilesSettingsIntent(context: Context): Intent {
    val appSettingsIntent = Intent(
        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
        Uri.parse("package:${context.packageName}"),
    )
    val settingsIntent = if (appSettingsIntent.resolveActivity(context.packageManager) != null) {
        appSettingsIntent
    } else {
        Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
    }
    return settingsIntent
}

private fun openApplicationSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}"),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

private const val PREFERENCES_NAME = "file_access_state"
private const val BASELINE_READY_KEY = "initial_file_baseline_ready_v1"
private const val ALL_FILES_PROMPT_HANDLED_KEY = "all_files_prompt_handled_v1"
private const val FOREGROUND_SYNC_INTERVAL_MILLIS = 30_000L
private const val QQ_FOREGROUND_REFRESH_INTERVAL_MILLIS = 5L * 60L * 1_000L
private const val QQ_CHANGE_POLL_INTERVAL_MILLIS = 8_000L
private const val SAF_REFRESH_INTERVAL_MILLIS = 15L * 60L * 1_000L
