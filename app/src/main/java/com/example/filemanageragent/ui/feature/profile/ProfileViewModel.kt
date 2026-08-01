package com.example.filemanageragent.ui.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.filemanageragent.data.preferences.AppFontScale
import com.example.filemanageragent.data.preferences.AppPreferencesStore
import com.example.filemanageragent.data.preferences.FileSortOrder
import com.example.filemanageragent.data.preferences.TrashRetentionPeriod
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.data.repository.CloudIndexSyncRepository
import com.example.filemanageragent.data.repository.CloudIndexSyncStatus
import com.example.filemanageragent.data.scanner.RawFileScanner
import com.example.filemanageragent.data.shizuku.ShizukuAccessManager
import com.example.filemanageragent.data.shizuku.ShizukuAccessUiState
import com.example.filemanageragent.domain.model.AgentTone
import com.example.filemanageragent.domain.model.ManagedDirectory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ProfileUiState(
    val directories: List<ManagedDirectory> = emptyList(),
    val indexedFileCount: Int = 0,
    val trashFileCount: Int = 0,
    val pendingFileCount: Int = 0,
    val pendingBytes: Long = 0L,
    val fileSortOrder: FileSortOrder = FileSortOrder.MODIFIED_DESC,
    val fontScale: AppFontScale = AppFontScale.STANDARD,
    val trashRetentionPeriod: TrashRetentionPeriod = TrashRetentionPeriod.DAYS_30,
    val agentTone: AgentTone = AgentTone.HUMOROUS,
    val customAgentToneInstruction: String = "",
    val shizukuAccess: ShizukuAccessUiState = ShizukuAccessUiState(),
    val cloudSync: CloudIndexSyncStatus = CloudIndexSyncStatus(accountEnabled = false),
    val isScanning: Boolean = false,
    val message: String? = null,
)

private data class ProfileContentState(
    val directories: List<ManagedDirectory>,
    val indexedFileCount: Int,
    val trashFileCount: Int,
    val pendingFileCount: Int,
    val pendingBytes: Long,
)

class ProfileViewModel(
    private val repository: FileRepository,
    private val preferencesStore: AppPreferencesStore,
    private val shizukuAccessManager: ShizukuAccessManager,
    private val cloudIndexSyncRepository: CloudIndexSyncRepository,
) : ViewModel() {
    private val operationState = MutableStateFlow(false to null as String?)

    private val contentState = combine(
        repository.observeManagedDirectories(),
        repository.observeFileCount(),
        repository.observeTrashCount(),
        repository.observeInboxSummary(),
    ) { directories, fileCount, trashCount, inboxSummary ->
        ProfileContentState(
            directories = directories,
            indexedFileCount = fileCount,
            trashFileCount = trashCount,
            pendingFileCount = inboxSummary.first,
            pendingBytes = inboxSummary.second,
        )
    }

    val uiState: StateFlow<ProfileUiState> = combine(
        contentState,
        operationState,
        preferencesStore.state,
        shizukuAccessManager.state,
        cloudIndexSyncRepository.observeStatus(),
    ) { content, operation, preferences, shizukuAccess, cloudSync ->
        ProfileUiState(
            directories = content.directories,
            indexedFileCount = content.indexedFileCount,
            trashFileCount = content.trashFileCount,
            pendingFileCount = content.pendingFileCount,
            pendingBytes = content.pendingBytes,
            fileSortOrder = preferences.fileSortOrder,
            fontScale = preferences.fontScale,
            trashRetentionPeriod = preferences.trashRetentionPeriod,
            agentTone = preferences.agentTone,
            customAgentToneInstruction = preferences.customAgentToneInstruction,
            shizukuAccess = shizukuAccess,
            cloudSync = cloudSync,
            isScanning = operation.first,
            message = operation.second,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileUiState())

    fun addDirectory(treeUri: String, displayName: String) = viewModelScope.launch {
        operationState.value = true to "正在读取目录…"
        runCatching {
            val isFirstImport = repository.registerDirectory(treeUri, displayName)
            if (isFirstImport) {
                repository.initializeDirectory(treeUri).getOrThrow()
            } else {
                repository.scanDirectory(treeUri).getOrThrow()
            }
        }.onSuccess { count ->
            operationState.value = false to "已读取并分类 $count 个文件"
        }.onFailure { error ->
            operationState.value = false to (error.message ?: "扫描失败")
        }
    }

    fun scanAllStorage() = viewModelScope.launch {
        operationState.value = true to "正在读取共享存储…"
        repository.scanAllStorage()
            .onSuccess { operationState.value = false to "已读取并分类 $it 个文件" }
            .onFailure { operationState.value = false to (it.message ?: "完整扫描失败") }
    }

    fun onFullStorageAccessGranted() = viewModelScope.launch {
        operationState.value = true to "正在读取共享存储…"
        val isFirstImport = uiState.value.directories.none { it.treeUri == RawFileScanner.ROOT_URI }
        val result = if (isFirstImport) repository.initializeAllStorage() else repository.scanAllStorage()
        result
            .onSuccess { count ->
                operationState.value = false to if (isFirstImport) {
                    "已导入并分类 $count 个文件，首次导入不计入新增"
                } else {
                    "已读取并分类 $count 个文件"
                }
            }
            .onFailure { operationState.value = false to (it.message ?: "完整扫描失败") }
    }

    fun removeDirectory(treeUri: String) = viewModelScope.launch {
        repository.removeDirectory(treeUri)
            .onSuccess { operationState.value = false to "已移除目录授权和索引" }
            .onFailure { operationState.value = false to (it.message ?: "移除目录失败") }
    }

    fun setFileSortOrder(value: FileSortOrder) {
        preferencesStore.setFileSortOrder(value)
    }

    fun setFontScale(value: AppFontScale) {
        preferencesStore.setFontScale(value)
    }

    fun setTrashRetentionPeriod(value: TrashRetentionPeriod) {
        preferencesStore.setTrashRetentionPeriod(value)
        operationState.value = false to "之后移入回收站的文件将按${value.label}处理"
    }

    fun setAgentTone(
        value: AgentTone,
        customInstruction: String,
    ) {
        preferencesStore.setAgentTone(value, customInstruction)
        operationState.value = false to "Agent 回复语气已切换为${value.label}"
    }

    fun purgeExpiredTrash() = viewModelScope.launch {
        operationState.value = true to "正在清理到期文件…"
        repository.purgeExpiredTrash()
            .onSuccess { operationState.value = false to "已清理 $it 个到期文件" }
            .onFailure { operationState.value = false to (it.message ?: "清理失败") }
    }

    fun refreshShizukuAccess() {
        shizukuAccessManager.refreshState()
    }

    fun requestShizukuAccess() {
        shizukuAccessManager.requestPermission()
    }

    fun checkQqDirectory() = viewModelScope.launch {
        shizukuAccessManager.checkQqDirectory()
    }

    fun scanQqFiles() = viewModelScope.launch {
        operationState.value = true to "正在同步 QQ 接收文件…"
        repository.refreshQqStorage()
            .onSuccess { operationState.value = false to "已同步并分类 $it 个 QQ 文件" }
            .onFailure { operationState.value = false to (it.message ?: "QQ 文件同步失败") }
    }

    fun syncCloudIndex() = viewModelScope.launch {
        if (!uiState.value.cloudSync.accountEnabled) {
            operationState.value = false to "请先登录固定账号再启用云端索引"
            return@launch
        }
        operationState.value = true to "正在同步文件索引…"
        cloudIndexSyncRepository.synchronize()
            .onSuccess { operationState.value = false to "云端文件索引已更新" }
            .onFailure { error ->
                operationState.value = false to (error.message ?: "云端索引同步失败")
            }
    }

    companion object {
        fun factory(
            repository: FileRepository,
            preferencesStore: AppPreferencesStore,
            shizukuAccessManager: ShizukuAccessManager,
            cloudIndexSyncRepository: CloudIndexSyncRepository,
        ) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ProfileViewModel(
                    repository,
                    preferencesStore,
                    shizukuAccessManager,
                    cloudIndexSyncRepository,
                ) as T
        }
    }
}
