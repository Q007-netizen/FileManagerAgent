package com.example.filemanageragent.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MoveToInbox
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoveToInbox
import androidx.compose.material.icons.rounded.Person
import androidx.compose.ui.graphics.vector.ImageVector

sealed class AppDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    data object Home : AppDestination("home", "首页", Icons.Rounded.Home, Icons.Outlined.Home)
    data object Timeline : AppDestination("timeline", "时间线", Icons.Rounded.History, Icons.Outlined.History)
    data object Inbox : AppDestination("inbox", "收件箱", Icons.Rounded.MoveToInbox, Icons.Outlined.MoveToInbox)
    data object Trash : AppDestination("trash", "回收站", Icons.Rounded.Delete, Icons.Outlined.DeleteOutline)
    data object Profile : AppDestination("profile", "我的", Icons.Rounded.Person, Icons.Outlined.PersonOutline)

    companion object {
        val topLevel = listOf(Home, Timeline, Inbox, Trash, Profile)
    }
}

object DetailRoutes {
    const val Agent = "agent"
    const val AgentPattern = "agent?fileId={fileId}"
    const val Recent = "recent"
    const val Favorites = "favorites"
    const val Suggestions = "suggestions"
    const val FileDetailPattern = "file/{fileId}"
    const val FolderLocationPattern = "folder/{fileId}"
    const val Login = "login"
    const val ApiKey = "api-key"
    const val ZipPreviewPattern = "zip/{fileId}"
    const val FilePreviewPattern = "preview/{fileId}"
    const val CustomFileCategoryPattern = "custom-category/{categoryId}"

    data class FileCategoryPage(
        val category: String,
        val title: String,
        val route: String,
    )

    val fileCategoryPages = listOf(
        FileCategoryPage(category = "全部", title = "全部文件", route = "category/all"),
        FileCategoryPage(category = "文档", title = "文档", route = "category/documents"),
        FileCategoryPage(category = "图片", title = "图片", route = "category/images"),
        FileCategoryPage(category = "视频", title = "视频", route = "category/videos"),
        FileCategoryPage(category = "Word 文档", title = "Word 文档", route = "category/word"),
        FileCategoryPage(category = "PDF", title = "PDF 文件", route = "category/pdf"),
        FileCategoryPage(category = "Excel 表格", title = "Excel 表格", route = "category/excel"),
        FileCategoryPage(category = "压缩包", title = "压缩包", route = "category/archives"),
        FileCategoryPage(category = "安装包", title = "安装包", route = "category/installers"),
        FileCategoryPage(category = "音频", title = "音频", route = "category/audio"),
    )

    fun fileDetail(fileId: Long) = "file/$fileId"
    fun folderLocation(fileId: Long) = "folder/$fileId"
    fun zipPreview(fileId: Long) = "zip/$fileId"
    fun filePreview(fileId: Long) = "preview/$fileId"
    fun agentWithFile(fileId: Long) = "agent?fileId=$fileId"
    fun customFileCategory(categoryId: String) = "custom-category/$categoryId"
    fun fileCategory(category: String): String =
        fileCategoryPages.firstOrNull { it.category == category }?.route
            ?: fileCategoryPages.first().route
}
