package com.example.filemanageragent.ui.feature.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanageragent.data.shizuku.ShizukuAccessUiState
import com.example.filemanageragent.data.shizuku.ShizukuConnectionStatus
import com.example.filemanageragent.data.shizuku.ShizukuQqDirectoryStatus
import com.example.filemanageragent.ui.theme.FileManagerColors

@Composable
internal fun QqFileAccessDialog(
    state: ShizukuAccessUiState,
    isScanning: Boolean,
    operationMessage: String?,
    onOpenShizuku: () -> Unit,
    onRefreshShizuku: () -> Unit,
    onRequestAccess: () -> Unit,
    onCheckQqDirectory: () -> Unit,
    onScanQqFiles: () -> Unit,
    onDismiss: () -> Unit,
) {
    val busy = state.connectionStatus == ShizukuConnectionStatus.RequestingPermission ||
        state.connectionStatus == ShizukuConnectionStatus.Connecting ||
        state.directoryStatus == ShizukuQqDirectoryStatus.Checking || isScanning
    val connected = state.connectionStatus == ShizukuConnectionStatus.Ready
    val directoryReadable = state.directoryStatus == ShizukuQqDirectoryStatus.Readable

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = {
            Column {
                Text(
                    text = "QQ 文件访问",
                    color = FileManagerColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Shizuku 无 Root 访问",
                    modifier = Modifier.padding(top = 3.dp),
                    color = FileManagerColors.TextMuted,
                    fontSize = 11.sp,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = FileManagerColors.Surface,
                    border = BorderStroke(1.dp, FileManagerColors.CardBorder.copy(alpha = .7f)),
                    shadowElevation = 0.dp,
                ) {
                    Column {
                        AccessStatusRow(
                            title = "Shizuku 服务",
                            detail = connectionStatusText(state.connectionStatus),
                            icon = when (state.connectionStatus) {
                                ShizukuConnectionStatus.Ready -> Icons.Outlined.CheckCircle
                                ShizukuConnectionStatus.Denied,
                                ShizukuConnectionStatus.Error -> Icons.Outlined.ErrorOutline
                                else -> Icons.Outlined.Link
                            },
                            accent = when (state.connectionStatus) {
                                ShizukuConnectionStatus.Ready -> FileManagerColors.ProfileGreen
                                ShizukuConnectionStatus.Denied,
                                ShizukuConnectionStatus.Error -> FileManagerColors.Red
                                else -> FileManagerColors.Blue
                            },
                            container = when (state.connectionStatus) {
                                ShizukuConnectionStatus.Ready -> FileManagerColors.ProfileGreenSoft
                                ShizukuConnectionStatus.Denied,
                                ShizukuConnectionStatus.Error -> FileManagerColors.RedSoft
                                else -> FileManagerColors.BlueSoft
                            },
                            loading = state.connectionStatus == ShizukuConnectionStatus.Connecting ||
                                state.connectionStatus == ShizukuConnectionStatus.RequestingPermission,
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            color = FileManagerColors.ProfileGridLine,
                        )
                        AccessStatusRow(
                            title = "QQ 接收目录",
                            detail = directoryStatusText(state.directoryStatus),
                            icon = if (directoryReadable) Icons.Outlined.CheckCircle else Icons.Outlined.FolderOpen,
                            accent = if (directoryReadable) FileManagerColors.ProfileGreen else FileManagerColors.Blue,
                            container = if (directoryReadable) FileManagerColors.ProfileGreenSoft else FileManagerColors.BlueSoft,
                            loading = state.directoryStatus == ShizukuQqDirectoryStatus.Checking,
                        )
                    }
                }

                Text(
                    text = operationMessage?.takeIf { it.contains("QQ") } ?: state.message,
                    modifier = Modifier.padding(top = 12.dp),
                    color = if (
                        state.connectionStatus == ShizukuConnectionStatus.Denied ||
                        state.connectionStatus == ShizukuConnectionStatus.Error
                    ) FileManagerColors.Red else FileManagerColors.TextBody,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
                Text(
                    text = "首次同步只建立文件基线，不计入新增；之后每次进入应用会重新扫描，" +
                        "只有后来接收的文件才会标记为新增。手机重启后需要重新启动 Shizuku。",
                    modifier = Modifier.padding(top = 9.dp),
                    color = FileManagerColors.TextMuted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
                state.resolvedDirectory?.let { directory ->
                    Text(
                        text = directory,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .background(FileManagerColors.BlueGlow, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        color = FileManagerColors.TextSecondary,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                    )
                }

                when (state.connectionStatus) {
                    ShizukuConnectionStatus.NotInstalled,
                    ShizukuConnectionStatus.NotRunning -> PrimaryActionButton(
                        text = if (state.connectionStatus == ShizukuConnectionStatus.NotInstalled) {
                            "安装 Shizuku"
                        } else {
                            "打开 Shizuku"
                        },
                        loading = false,
                        onClick = onOpenShizuku,
                    )
                    ShizukuConnectionStatus.PermissionRequired -> PrimaryActionButton(
                        text = "申请 Shizuku 授权",
                        loading = false,
                        onClick = onRequestAccess,
                    )
                    ShizukuConnectionStatus.Denied -> PrimaryActionButton(
                        text = "打开 Shizuku 管理授权",
                        loading = false,
                        onClick = onOpenShizuku,
                    )
                    ShizukuConnectionStatus.RequestingPermission,
                    ShizukuConnectionStatus.Connecting -> PrimaryActionButton(
                        text = "正在连接",
                        loading = true,
                        onClick = {},
                    )
                    ShizukuConnectionStatus.Ready -> PrimaryActionButton(
                        text = if (isScanning) "正在同步" else if (directoryReadable) "同步 QQ 文件" else "重新检测目录",
                        loading = isScanning || state.directoryStatus == ShizukuQqDirectoryStatus.Checking,
                        onClick = if (directoryReadable) onScanQqFiles else onCheckQqDirectory,
                    )
                    ShizukuConnectionStatus.Error -> PrimaryActionButton(
                        text = "重新检测 Shizuku",
                        loading = false,
                        onClick = onRefreshShizuku,
                    )
                }

                if (connected && directoryReadable) {
                    OutlinedButton(
                        onClick = onCheckQqDirectory,
                        enabled = !busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    ) {
                        Text("重新检测 QQ 接收目录")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("完成") }
        },
    )
}

@Composable
private fun PrimaryActionButton(
    text: String,
    loading: Boolean,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = !loading,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = FileManagerColors.OnAccent,
                strokeWidth = 2.dp,
            )
            Text(text = text, modifier = Modifier.padding(start = 8.dp))
        } else {
            Text(text)
        }
    }
}

@Composable
private fun AccessStatusRow(
    title: String,
    detail: String,
    icon: ImageVector,
    accent: Color,
    container: Color,
    loading: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(container, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(19.dp),
                    color = accent,
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 10.dp),
        ) {
            Text(
                text = title,
                color = FileManagerColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = detail,
                modifier = Modifier.padding(top = 2.dp),
                color = FileManagerColors.TextMuted,
                fontSize = 11.sp,
                lineHeight = 14.sp,
            )
        }
    }
}

private fun connectionStatusText(status: ShizukuConnectionStatus): String = when (status) {
    ShizukuConnectionStatus.NotInstalled -> "手机尚未安装 Shizuku"
    ShizukuConnectionStatus.NotRunning -> "服务未启动或手机刚刚重启"
        ShizukuConnectionStatus.PermissionRequired -> "服务已运行，等待 FileMate 授权"
    ShizukuConnectionStatus.RequestingPermission -> "请在授权弹窗中选择允许"
    ShizukuConnectionStatus.Connecting -> "正在建立安全连接"
    ShizukuConnectionStatus.Ready -> "已使用 ADB Shell 身份连接"
    ShizukuConnectionStatus.Denied -> "授权被拒绝"
    ShizukuConnectionStatus.Error -> "服务连接异常"
}

private fun directoryStatusText(status: ShizukuQqDirectoryStatus): String = when (status) {
    ShizukuQqDirectoryStatus.NotChecked -> "连接后自动检测"
    ShizukuQqDirectoryStatus.Checking -> "正在检测目录"
    ShizukuQqDirectoryStatus.Readable -> "目录存在且可以读取"
    ShizukuQqDirectoryStatus.Missing -> "未找到目录或 QQ 尚未接收文件"
    ShizukuQqDirectoryStatus.Unavailable -> "系统拒绝读取该目录"
}
