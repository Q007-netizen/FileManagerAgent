package com.example.filemanageragent.ui.feature.profile

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FolderShared
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.runtime.Composable
import com.example.filemanageragent.data.preferences.AppFontScale
import com.example.filemanageragent.data.preferences.FileSortOrder
import com.example.filemanageragent.data.preferences.TrashRetentionPeriod
import com.example.filemanageragent.data.repository.CloudIndexSyncStatus
import com.example.filemanageragent.data.shizuku.ShizukuAccessUiState
import com.example.filemanageragent.data.shizuku.ShizukuConnectionStatus
import com.example.filemanageragent.domain.model.AgentTone
import com.example.filemanageragent.ui.feature.files.formatFileSize
import com.example.filemanageragent.ui.theme.FileManagerColors

@Composable
internal fun commonProfileSettings(
    apiKeyConfigured: Boolean,
    allFilesGranted: Boolean,
    shizukuAccess: ShizukuAccessUiState,
    fileSortOrder: FileSortOrder,
    fontScale: AppFontScale,
    agentTone: AgentTone,
    cloudSync: CloudIndexSyncStatus,
    onApiKey: () -> Unit,
    onAgentTone: () -> Unit,
    onPermissions: () -> Unit,
    onQqFileAccess: () -> Unit,
    onSortOrder: () -> Unit,
    onDisplay: () -> Unit,
    onCloudSync: () -> Unit,
): List<ProfileSettingItem> = listOf(
    ProfileSettingItem(
        title = "DeepSeek API 设置",
        description = "配置你的智能整理能力",
        icon = Icons.Outlined.Key,
        accent = FileManagerColors.Purple,
        container = FileManagerColors.PurpleSoft,
        value = if (apiKeyConfigured) "已配置" else "未配置",
        onClick = onApiKey,
    ),
    ProfileSettingItem(
        title = "Agent 回复语气",
        description = "选择预设风格，或填写自定义表达方式",
        icon = Icons.Outlined.TextFields,
        accent = FileManagerColors.TextBody,
        container = FileManagerColors.SurfaceVariant,
        value = agentTone.label,
        onClick = onAgentTone,
    ),
    ProfileSettingItem(
        title = "云端文件索引",
        description = when {
            !cloudSync.accountEnabled -> "登录固定账号后同步，离线仍使用本地索引"
            cloudSync.lastError != null -> "上次同步未完成，点击重新同步"
            cloudSync.baselineStatus == "COMPLETED" ->
                "云端元数据已就绪，后端启用云查询后由 Agent 使用"
            else -> "首次同步只上传元数据，不计入新增文件"
        },
        icon = Icons.Outlined.CloudSync,
        accent = FileManagerColors.Blue,
        container = FileManagerColors.BlueSoft,
        value = cloudSync.displayValue,
        onClick = onCloudSync,
    ),
    ProfileSettingItem(
        title = "文件访问权限",
        description = "管理目录授权和全部文件访问",
        icon = Icons.Outlined.FolderOpen,
        accent = FileManagerColors.Blue,
        container = FileManagerColors.BlueSoft,
        value = if (allFilesGranted) "已开启" else "按目录",
        onClick = onPermissions,
    ),
    ProfileSettingItem(
        title = "QQ 文件访问",
        description = "通过 Shizuku 读取 QQ 接收文件",
        icon = Icons.Outlined.FolderShared,
        accent = FileManagerColors.Blue,
        container = FileManagerColors.BlueSoft,
        value = when (shizukuAccess.connectionStatus) {
            ShizukuConnectionStatus.Ready -> "已连接"
            ShizukuConnectionStatus.Connecting,
            ShizukuConnectionStatus.RequestingPermission -> "连接中"
            ShizukuConnectionStatus.PermissionRequired -> "待授权"
            ShizukuConnectionStatus.NotInstalled -> "未安装"
            ShizukuConnectionStatus.NotRunning -> "未启动"
            ShizukuConnectionStatus.Denied -> "已拒绝"
            ShizukuConnectionStatus.Error -> "异常"
        },
        onClick = onQqFileAccess,
    ),
    ProfileSettingItem(
        title = "默认文件排序",
        description = "应用于文件分类和文件列表",
        icon = Icons.Outlined.FilterAlt,
        accent = FileManagerColors.Mint,
        container = FileManagerColors.MintSoft,
        value = fileSortOrder.label,
        onClick = onSortOrder,
    ),
    ProfileSettingItem(
        title = "显示与字体",
        description = "全局文字大小，保留系统缩放",
        icon = Icons.Outlined.TextFields,
        accent = FileManagerColors.Blue,
        container = FileManagerColors.QuickBlueSoft,
        value = fontScale.label,
        onClick = onDisplay,
    ),
)

@Composable
internal fun moreProfileSettings(
    versionName: String,
    cacheBytes: Long,
    trashRetentionPeriod: TrashRetentionPeriod,
    onTrash: () -> Unit,
    onClearCache: () -> Unit,
    onHelp: () -> Unit,
    onAbout: () -> Unit,
): List<ProfileSettingItem> = listOf(
    ProfileSettingItem(
        title = "回收站设置",
        description = "管理文件恢复和自动清理",
        icon = Icons.Outlined.DeleteOutline,
        accent = FileManagerColors.ProfileGreen,
        container = FileManagerColors.ProfileGreenSoft,
        value = trashRetentionPeriod.label,
        onClick = onTrash,
    ),
    ProfileSettingItem(
        title = "清理缓存",
        description = "删除预览等临时文件",
        icon = Icons.Outlined.CleaningServices,
        accent = FileManagerColors.Purple,
        container = FileManagerColors.PurpleSoft,
        value = formatFileSize(cacheBytes),
        onClick = onClearCache,
    ),
    ProfileSettingItem(
        title = "帮助与反馈",
        description = "问题反馈和测试说明",
        icon = Icons.Outlined.Info,
        accent = FileManagerColors.Orange,
        container = FileManagerColors.OrangeSoft,
        onClick = onHelp,
    ),
    ProfileSettingItem(
        title = "关于 FileMate",
        description = "版本信息和隐私说明",
        icon = Icons.Outlined.Info,
        accent = FileManagerColors.Blue,
        container = FileManagerColors.BlueSoft,
        brandMark = true,
        value = "v$versionName",
        onClick = onAbout,
    ),
)
