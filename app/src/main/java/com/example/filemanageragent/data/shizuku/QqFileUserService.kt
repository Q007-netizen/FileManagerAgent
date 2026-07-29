package com.example.filemanageragent.data.shizuku

import android.content.Context
import android.os.Bundle
import android.os.ParcelFileDescriptor
import androidx.annotation.Keep
import java.io.File
import java.io.FileNotFoundException
import java.util.ArrayDeque

@Keep
class QqFileUserService() : IQqFileService.Stub() {
    @Keep
    constructor(@Suppress("UNUSED_PARAMETER") context: Context) : this()

    override fun destroy() {
        System.exit(0)
    }

    override fun findReadableRoot(): String = findRootDirectory()?.absolutePath.orEmpty()

    override fun listChildren(
        relativeDirectory: String,
        offset: Int,
        limit: Int,
    ): MutableList<Bundle> {
        val root = requireRootDirectory()
        val directory = resolveInsideRoot(root, relativeDirectory)
        require(directory.isDirectory) { "QQ 子目录不存在" }

        val safeOffset = offset.coerceAtLeast(0)
        val safeLimit = limit.coerceIn(1, MAX_PAGE_SIZE)
        return directory.listFiles()
            .orEmpty()
            .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
            .drop(safeOffset)
            .take(safeLimit)
            .mapTo(mutableListOf()) { file -> file.toBundle(root) }
    }

    override fun stat(relativePath: String): Bundle {
        val root = requireRootDirectory()
        val file = resolveInsideRoot(root, relativePath)
        return if (file.exists()) file.toBundle(root) else Bundle()
    }

    override fun openRead(relativePath: String): ParcelFileDescriptor {
        val root = requireRootDirectory()
        val file = resolveInsideRoot(root, relativePath)
        require(file.isFile) { "QQ 文件不存在" }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun openWrite(relativePath: String): ParcelFileDescriptor {
        val root = requireRootDirectory()
        val file = resolveInsideRoot(root, relativePath)
        require(file.parentFile?.isDirectory == true) { "QQ 文件目标目录不存在" }
        return ParcelFileDescriptor.open(
            file,
            ParcelFileDescriptor.MODE_WRITE_ONLY or
                ParcelFileDescriptor.MODE_CREATE or
                ParcelFileDescriptor.MODE_TRUNCATE,
        )
    }

    override fun rename(relativePath: String, newName: String): String {
        require(newName.isNotBlank()) { "文件名不能为空" }
        require('/' !in newName && '\\' !in newName && newName != "." && newName != "..") {
            "文件名包含无效字符"
        }
        val root = requireRootDirectory()
        val source = resolveInsideRoot(root, relativePath)
        require(source.isFile) { "QQ 文件不存在" }
        val target = resolveInsideRoot(root, joinRelative(source.parentFile, root, newName))
        require(!target.exists()) { "目标文件已存在" }
        check(source.renameTo(target)) { "系统拒绝重命名 QQ 文件" }
        return target.relativeTo(root).invariantSeparatorsPath
    }

    override fun delete(relativePath: String): Boolean {
        val root = requireRootDirectory()
        val file = resolveInsideRoot(root, relativePath)
        require(file.isFile) { "只允许删除 QQ 接收目录中的文件" }
        return file.delete()
    }

    /**
     * Returns a stable, lightweight snapshot fingerprint for foreground change polling.
     * The traversal remains inside the privileged process, so only one Long crosses Binder.
     */
    override fun getDirectoryRevision(): Long {
        val root = findRootDirectory() ?: return MISSING_DIRECTORY_REVISION
        val pending = ArrayDeque<File>().apply { add(root) }
        var xor = 0L
        var sum = 0L
        var count = 0L

        while (pending.isNotEmpty() && count < MAX_REVISION_ENTRIES) {
            val directory = pending.removeFirst()
            val children = directory.listFiles()?.sortedBy { it.name } ?: continue
            for (file in children) {
                val relativePath = runCatching {
                    file.relativeTo(root).invariantSeparatorsPath
                }.getOrElse { file.absolutePath }
                val itemRevision = mixRevision(
                    pathHash = relativePath.hashCode().toLong(),
                    modifiedAt = file.lastModified(),
                    size = if (file.isFile) file.length() else 0L,
                    isDirectory = file.isDirectory,
                )
                xor = xor xor itemRevision
                sum += itemRevision
                count += 1
                if (file.isDirectory) pending.addLast(file)
                if (count >= MAX_REVISION_ENTRIES) break
            }
        }
        return mixRevision(
            pathHash = xor,
            modifiedAt = root.lastModified(),
            size = sum,
            isDirectory = true,
        ) xor count
    }

    private fun mixRevision(
        pathHash: Long,
        modifiedAt: Long,
        size: Long,
        isDirectory: Boolean,
    ): Long {
        var value = pathHash
        value = value * 31L + modifiedAt
        value = value * 31L + size
        value = value * 31L + if (isDirectory) 1L else 0L
        value = value xor (value ushr 33)
        value *= -49064778989728563L
        return value xor (value ushr 33)
    }

    private fun findRootDirectory(): File? {
        val packageDirectory = File(QQ_PACKAGE_DIRECTORY)
        val tencentDirectory = packageDirectory.listFiles()
            ?.firstOrNull { it.isDirectory && it.name.equals("tencent", ignoreCase = true) }
            ?: return null
        return tencentDirectory.listFiles()
            ?.firstOrNull { it.isDirectory && it.name.equals("qqfile_recv", ignoreCase = true) }
            ?.canonicalFile
            ?.takeIf { it.listFiles() != null }
    }

    private fun requireRootDirectory(): File = findRootDirectory()
        ?: throw FileNotFoundException("未找到可读取的 QQ 接收目录")

    private fun resolveInsideRoot(root: File, relativePath: String): File {
        val normalized = relativePath.replace('\\', '/').trim('/')
        require(normalized.split('/').none { it == "." || it == ".." }) { "路径越界" }
        val target = File(root, normalized).canonicalFile
        val rootPath = root.canonicalPath
        require(target.path == rootPath || target.path.startsWith(rootPath + File.separator)) { "路径越界" }
        return target
    }

    private fun File.toBundle(root: File): Bundle = Bundle().apply {
        putString(ShizukuQqContract.KEY_NAME, name)
        putString(ShizukuQqContract.KEY_RELATIVE_PATH, relativeTo(root).invariantSeparatorsPath)
        putBoolean(ShizukuQqContract.KEY_IS_DIRECTORY, isDirectory)
        putLong(ShizukuQqContract.KEY_SIZE, if (isFile) length().coerceAtLeast(0L) else 0L)
        putLong(ShizukuQqContract.KEY_MODIFIED, lastModified().coerceAtLeast(0L))
    }

    private fun joinRelative(parent: File?, root: File, name: String): String {
        val parentRelative = parent?.relativeTo(root)?.invariantSeparatorsPath.orEmpty()
        return if (parentRelative.isBlank()) name else "$parentRelative/$name"
    }

    companion object {
        private const val QQ_PACKAGE_DIRECTORY =
            "/storage/emulated/0/Android/data/com.tencent.mobileqq"
        private const val MAX_PAGE_SIZE = 500
        private const val MAX_REVISION_ENTRIES = 50_000L
        private const val MISSING_DIRECTORY_REVISION = Long.MIN_VALUE
    }
}
