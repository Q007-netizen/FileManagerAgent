package com.example.filemanageragent.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.filemanageragent.FileManagerApplication
import kotlinx.coroutines.flow.first
import com.example.filemanageragent.data.scanner.RawFileScanner
import com.example.filemanageragent.data.shizuku.ShizukuQqContract

class DirectoryScanWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val application = applicationContext as? FileManagerApplication ?: return Result.failure()
        val repository = application.container.fileRepository
        val directories = repository.observeManagedDirectories().first()
        var hasFailure = false
        directories.forEach { directory ->
            val result = when (directory.treeUri) {
                RawFileScanner.ROOT_URI -> repository.scanAllStorage()
                ShizukuQqContract.ROOT_URI ->
                    if (application.container.shizukuAccessManager.state.value.resolvedDirectory != null) {
                        repository.refreshQqStorage()
                    } else null
                else -> repository.scanDirectory(directory.treeUri)
            }
            if (result?.isFailure == true) hasFailure = true
        }
        if (repository.purgeExpiredTrash().isFailure) hasFailure = true
        return if (hasFailure) Result.retry() else Result.success()
    }
}
