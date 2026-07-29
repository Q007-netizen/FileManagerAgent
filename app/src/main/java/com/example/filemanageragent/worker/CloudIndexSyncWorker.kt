package com.example.filemanageragent.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.filemanageragent.FileManagerApplication
import java.util.concurrent.TimeUnit

class CloudIndexSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val application = applicationContext as? FileManagerApplication ?: return Result.failure()
        val result = application.container.cloudIndexSyncRepository.synchronize()
        return result.fold(
            onSuccess = { Result.success() },
            onFailure = {
                // 网络、服务端暂时不可用和 Token 刷新均交给 WorkManager 指数退避重试。
                Result.retry()
            },
        )
    }
}

object CloudIndexSyncScheduler {
    private const val PERIODIC_WORK_NAME = "cloud-index-sync-periodic"
    private const val IMMEDIATE_WORK_NAME = "cloud-index-sync-now"

    private val constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    fun schedulePeriodic(context: Context) {
        val request = PeriodicWorkRequestBuilder<CloudIndexSyncWorker>(12, TimeUnit.HOURS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun enqueueNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<CloudIndexSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            IMMEDIATE_WORK_NAME,
            // 新变更可能在上一轮 Worker 即将结束时到达，追加一轮可避免被 KEEP 静默丢掉。
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request,
        )
    }
}
