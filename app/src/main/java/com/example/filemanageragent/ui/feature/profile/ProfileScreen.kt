package com.example.filemanageragent.ui.feature.profile

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.filemanageragent.data.preferences.AppPreferencesStore
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.data.repository.AuthRepository
import com.example.filemanageragent.data.repository.CloudIndexSyncRepository
import com.example.filemanageragent.data.remote.PrincipalType
import com.example.filemanageragent.data.repository.LocalFileRepository
import com.example.filemanageragent.data.shizuku.ShizukuAccessManager
import com.example.filemanageragent.data.shizuku.ShizukuQqContract
import com.example.filemanageragent.ui.theme.FileManagerColors
import com.example.filemanageragent.ui.feature.trash.TrashSettingsDialog
import com.example.filemanageragent.ui.feedback.LocalAppSnackbarController
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ProfileDialogContent(
    val title: String,
    val message: String,
)

@Composable
fun ProfileScreen(
    repository: FileRepository,
    preferencesStore: AppPreferencesStore,
    shizukuAccessManager: ShizukuAccessManager,
    authRepository: AuthRepository,
    cloudIndexSyncRepository: CloudIndexSyncRepository,
    apiKeyConfigured: Boolean,
    onLogin: () -> Unit,
    onApiKey: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenSuggestions: () -> Unit,
    viewModel: ProfileViewModel = viewModel(
        factory = ProfileViewModel.factory(
            repository,
            preferencesStore,
            shizukuAccessManager,
            cloudIndexSyncRepository,
        ),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val authSession by authRepository.sessionFlow.collectAsStateWithLifecycle(
        initialValue = authRepository.currentSession(),
    )
    val context = LocalContext.current
    val snackbar = LocalAppSnackbarController.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val storage = remember(context.filesDir.absolutePath) { readStorageSnapshot(context) }
    val versionName = remember(context.packageName) { readVersionName(context) }

    fun hasFullAccess(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }

    var allFilesGranted by remember { mutableStateOf(hasFullAccess()) }
    var showPermissionDialog by remember { mutableStateOf(false) }
    var showQqFileAccessDialog by remember { mutableStateOf(false) }
    var showSortOrderDialog by remember { mutableStateOf(false) }
    var showDisplaySettingsDialog by remember { mutableStateOf(false) }
    var showAgentToneDialog by remember { mutableStateOf(false) }
    var showClearCacheDialog by remember { mutableStateOf(false) }
    var showTrashSettingsDialog by remember { mutableStateOf(false) }
    var infoDialog by remember { mutableStateOf<ProfileDialogContent?>(null) }
    var cacheBytes by remember { mutableLongStateOf(0L) }
    var suggestionDismissed by remember(state.pendingFileCount) { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        cacheBytes = withContext(Dispatchers.IO) { context.cacheDir.safeSize() }
    }

    val legacyStorageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allFilesGranted = granted
        if (granted) viewModel.onFullStorageAccessGranted()
    }
    val allFilesLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        allFilesGranted = hasFullAccess()
        if (allFilesGranted) viewModel.onFullStorageAccessGranted()
    }
    val directoryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                LocalFileRepository.takeDirectoryPermission(
                    context.contentResolver,
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
                val name = DocumentFile.fromTreeUri(context, uri)?.name ?: "已授权目录"
                viewModel.addDirectory(uri.toString(), name)
            }.onFailure {
                snackbar.show(it.message ?: "目录授权失败")
            }
        }
    }
    val requestFullAccess: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            allFilesLauncher.launch(
                Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:${context.packageName}"),
                ),
            )
        } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && !allFilesGranted) {
            legacyStorageLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
        } else {
            viewModel.scanAllStorage()
        }
    }

    val commonSettings = commonProfileSettings(
        apiKeyConfigured = apiKeyConfigured,
        allFilesGranted = allFilesGranted,
        shizukuAccess = state.shizukuAccess,
        fileSortOrder = state.fileSortOrder,
        fontScale = state.fontScale,
        agentTone = state.agentTone,
        cloudSync = state.cloudSync,
        onApiKey = onApiKey,
        onAgentTone = { showAgentToneDialog = true },
        onPermissions = { showPermissionDialog = true },
        onQqFileAccess = {
            viewModel.refreshShizukuAccess()
            showQqFileAccessDialog = true
        },
        onSortOrder = { showSortOrderDialog = true },
        onDisplay = { showDisplaySettingsDialog = true },
        onCloudSync = viewModel::syncCloudIndex,
    )

    val moreSettings = moreProfileSettings(
        versionName = versionName,
        cacheBytes = cacheBytes,
        trashRetentionPeriod = state.trashRetentionPeriod,
        onTrash = { showTrashSettingsDialog = true },
        onClearCache = { showClearCacheDialog = true },
        onHelp = {
            infoDialog = ProfileDialogContent("帮助与反馈", "当前为少量用户测试版本。如遇问题，请记录操作步骤、手机型号和 Android 版本后反馈给开发者。")
        },
        onAbout = {
            infoDialog = ProfileDialogContent(
                "关于 FileMate",
                "版本 $versionName\n\n文件索引和目录授权保存在本机；DeepSeek API Key 使用 Android Keystore 加密保存。",
            )
        },
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(FileManagerColors.Background),
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "profile-header") {
            MyTopHeader(
                onOpenSettings = { scope.launch { listState.animateScrollToItem(3) } },
            )
        }
        item(key = "profile-summary") {
            val accountSession = authSession?.takeIf { it.principalType == PrincipalType.ACCOUNT }
            ProfileSummaryCard(
                apiKeyConfigured = apiKeyConfigured,
                displayName = accountSession?.displayName,
                onAccountAction = {
                    if (accountSession == null) {
                        onLogin()
                    } else {
                        scope.launch {
                            authRepository.logout()
                            snackbar.show("已退出登录")
                        }
                    }
                },
            )
        }
        item(key = "storage-summary") {
            StorageSummaryCard(
                storage = storage,
                indexedFileCount = state.indexedFileCount,
                trashFileCount = state.trashFileCount,
                pendingFileCount = state.pendingFileCount,
            )
        }
        item(key = "common-settings") {
            ProfileSettingsCard(title = "常用设置", items = commonSettings)
        }
        item(key = "more-settings") {
            ProfileSettingsCard(title = "更多", items = moreSettings)
        }
        if (state.pendingFileCount > 0 && !suggestionDismissed) {
            item(key = "agent-suggestion") {
                AgentSuggestionBanner(
                    pendingFileCount = state.pendingFileCount,
                    pendingBytes = state.pendingBytes,
                    onOpen = onOpenSuggestions,
                    onDismiss = { suggestionDismissed = true },
                )
            }
        }
    }

    if (showPermissionDialog) {
        FilePermissionDialog(
            directories = state.directories,
            allFilesGranted = allFilesGranted,
            isScanning = state.isScanning,
            message = state.message,
            onAddDirectory = { directoryLauncher.launch(null) },
            onRemoveDirectory = viewModel::removeDirectory,
            onScanAllFiles = requestFullAccess,
            onDismiss = { showPermissionDialog = false },
        )
    }
    if (showTrashSettingsDialog) {
        TrashSettingsDialog(
            retentionPeriod = state.trashRetentionPeriod,
            isWorking = state.isScanning,
            onDismiss = { showTrashSettingsDialog = false },
            onRetentionSelected = viewModel::setTrashRetentionPeriod,
            onPurgeExpired = {
                viewModel.purgeExpiredTrash()
                showTrashSettingsDialog = false
            },
            onOpenTrash = {
                showTrashSettingsDialog = false
                onOpenTrash()
            },
        )
    }
    if (showQqFileAccessDialog) {
        QqFileAccessDialog(
            state = state.shizukuAccess,
            isScanning = state.isScanning,
            operationMessage = state.message,
            onOpenShizuku = {
                openShizuku(context).onFailure { snackbar.show("无法打开 Shizuku") }
            },
            onRefreshShizuku = viewModel::refreshShizukuAccess,
            onRequestAccess = viewModel::requestShizukuAccess,
            onCheckQqDirectory = viewModel::checkQqDirectory,
            onScanQqFiles = viewModel::scanQqFiles,
            onDismiss = { showQqFileAccessDialog = false },
        )
    }
    if (showSortOrderDialog) {
        FileSortOrderDialog(
            selected = state.fileSortOrder,
            onSelect = viewModel::setFileSortOrder,
            onDismiss = { showSortOrderDialog = false },
        )
    }
    if (showDisplaySettingsDialog) {
        DisplaySettingsDialog(
            selected = state.fontScale,
            onSelect = viewModel::setFontScale,
            onDismiss = { showDisplaySettingsDialog = false },
        )
    }
    if (showAgentToneDialog) {
        AgentToneSettingsDialog(
            selected = state.agentTone,
            customInstruction = state.customAgentToneInstruction,
            onSave = { tone, instruction ->
                viewModel.setAgentTone(tone, instruction)
                showAgentToneDialog = false
            },
            onDismiss = { showAgentToneDialog = false },
        )
    }
    infoDialog?.let { dialog ->
        ProfileInfoDialog(
            title = dialog.title,
            message = dialog.message,
            onDismiss = { infoDialog = null },
        )
    }
    if (showClearCacheDialog) {
        ClearCacheDialog(
            cacheBytes = cacheBytes,
            onDismiss = { showClearCacheDialog = false },
            onConfirm = {
                scope.launch {
                    withContext(Dispatchers.IO) { clearCacheDirectory(context.cacheDir) }
                    cacheBytes = withContext(Dispatchers.IO) { context.cacheDir.safeSize() }
                    showClearCacheDialog = false
                    snackbar.show("缓存已清理")
                }
            },
        )
    }
}

private fun readStorageSnapshot(context: Context): StorageSnapshot = runCatching {
    val stat = StatFs(context.filesDir.absolutePath)
    val total = stat.totalBytes.coerceAtLeast(0L)
    val available = stat.availableBytes.coerceAtLeast(0L)
    StorageSnapshot(usedBytes = (total - available).coerceAtLeast(0L), totalBytes = total)
}.getOrDefault(StorageSnapshot(0L, 0L))

@Suppress("DEPRECATION")
private fun readVersionName(context: Context): String = runCatching {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0.1.0"
}.getOrDefault("0.1.0")

private fun openShizuku(context: Context): Result<Unit> {
    val launchIntent = context.packageManager.getLaunchIntentForPackage(ShizukuQqContract.SHIZUKU_PACKAGE)
    val intent = launchIntent ?: Intent(
        Intent.ACTION_VIEW,
        Uri.parse("https://shizuku.rikka.app/zh-hans/download/"),
    )
    return runCatching { context.startActivity(intent) }
}

private fun File.safeSize(): Long = when {
    !exists() -> 0L
    isFile -> length()
    else -> listFiles()?.sumOf { it.safeSize() } ?: 0L
}

private fun clearCacheDirectory(directory: File) {
    directory.listFiles()?.forEach { it.deleteRecursively() }
}
