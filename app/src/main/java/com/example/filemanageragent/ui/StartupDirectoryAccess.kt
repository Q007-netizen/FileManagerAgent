package com.example.filemanageragent.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun StartupDirectoryAccess(
    repository: FileRepository,
    shizukuAccessManager: ShizukuAccessManager,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val shizukuState by shizukuAccessManager.state.collectAsStateWithLifecycle()
    val preferences = remember(context) {
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    }
    var showPermissionDialog by rememberSaveable { mutableStateOf(false) }
    var permissionPromptShownThisSession by rememberSaveable { mutableStateOf(false) }
    var baselineImportRunning by remember { mutableStateOf(false) }
    var refreshRunning by remember { mutableStateOf(false) }
    var lastRefreshAt by remember { mutableLongStateOf(0L) }
    var qqRefreshRunning by remember { mutableStateOf(false) }
    var lastQqRefreshAt by remember { mutableLongStateOf(0L) }
    var lastQqDirectoryRevision by remember { mutableStateOf<Long?>(null) }
    var startupGateVisible by remember {
        mutableStateOf(!preferences.getBoolean(BASELINE_READY_KEY, false))
    }

    // Only the first baseline import blocks the UI. Normal foreground and QQ refreshes
    // run against the cached Room index without covering the current screen.
    val startupScanRunning = startupGateVisible || baselineImportRunning
    val startupScanMessage = when {
        baselineImportRunning -> "正在建立文件索引…"
        else -> "正在准备文件扫描…"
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
                        Toast.makeText(
                            context,
                            "已导入并分类 $count 个文件，首次导入不计入新增",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                    .onFailure { error ->
                        Toast.makeText(
                            context,
                            error.message ?: "读取全部文件失败，请检查访问权限",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
            } finally {
                baselineImportRunning = false
            }
        }
    }

    val allFilesSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        if (hasAllFilesAccess(context)) {
            initializeAllFiles()
        } else {
            Toast.makeText(context, "未获得全部文件访问，可稍后在“我的”页面开启", Toast.LENGTH_LONG).show()
        }
    }

    val legacyStoragePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            initializeAllFiles()
        } else {
            Toast.makeText(context, "未获得文件访问权限，可稍后在“我的”页面开启", Toast.LENGTH_LONG).show()
        }
    }

    val requestAllFilesAccess: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val appSettingsIntent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}"),
            )
            val settingsIntent = if (appSettingsIntent.resolveActivity(context.packageManager) != null) {
                appSettingsIntent
            } else {
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
            }
            allFilesSettingsLauncher.launch(settingsIntent)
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
                if (!hasFullStorageAccess && !permissionPromptShownThisSession) {
                    delay(350)
                    permissionPromptShownThisSession = true
                    showPermissionDialog = true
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
                } else {
                    // SAF providers do not offer a universal generation API. Refresh only stale
                    // grants and keep showing cached data while this work runs.
                    directories.forEach { directory ->
                        if (
                            directory.treeUri != ShizukuQqContract.ROOT_URI &&
                            now - (directory.lastScannedAtMillis ?: 0L) >= SAF_REFRESH_INTERVAL_MILLIS
                        ) {
                            repository.scanDirectory(directory.treeUri)
                        }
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

    if (showPermissionDialog) {
        AlertDialog(
            onDismissRequest = {
                showPermissionDialog = false
            },
            title = { Text("允许访问全部文件？") },
            text = {
                Text(
                    "允许后，FileMate 会读取手机共享存储中的文档、图片、安装包等文件并自动分类。" +
                        "首次导入只建立文件基线，不会计入新增；以后进入应用只进行快速增量同步，" +
                        "只有首次导入后出现的文件才会标记为新增。",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPermissionDialog = false
                        requestAllFilesAccess()
                    },
                ) {
                    Text("允许访问")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showPermissionDialog = false
                    },
                ) {
                    Text("暂不允许")
                }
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

private const val PREFERENCES_NAME = "file_access_state"
private const val BASELINE_READY_KEY = "initial_file_baseline_ready_v1"
private const val ALL_FILES_PROMPT_HANDLED_KEY = "all_files_prompt_handled_v1"
private const val FOREGROUND_SYNC_INTERVAL_MILLIS = 30_000L
private const val QQ_FOREGROUND_REFRESH_INTERVAL_MILLIS = 5L * 60L * 1_000L
private const val QQ_CHANGE_POLL_INTERVAL_MILLIS = 8_000L
private const val SAF_REFRESH_INTERVAL_MILLIS = 15L * 60L * 1_000L
