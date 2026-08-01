package com.example.filemanageragent.worker

import android.content.Context
import android.util.Log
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
        val repository = application.container.cloudIndexSyncRepository
        Log.i(TAG, "Cloud index sync started, attempt=$runAttemptCount")
        val result = repository.synchronize()
        return result.fold(
            onSuccess = {
                // 单轮最多上传 1000 条，避免一个 Worker 长时间占用后台。
                // 如果仍有积压，则追加下一轮；新任务依赖当前任务成功结束后再执行。
                val remaining = repository.pendingChangeCount()
                Log.i(TAG, "Cloud index sync completed, remaining=$remaining")
                if (remaining > 0) {
                    CloudIndexSyncScheduler.enqueueContinuation(applicationContext)
                }
                Result.success()
            },
            onFailure = { error ->
                // 网络、服务端暂时不可用和 Token 刷新均交给 WorkManager 指数退避重试。
                Log.e(TAG, "Cloud index sync failed, attempt=$runAttemptCount", error)
                Result.retry()
            },
        )
    }

    private companion object {
        const val TAG = "FileMateCloudSync"
    }
}

object CloudIndexSyncScheduler {
    private const val PERIODIC_WORK_NAME = "cloud-index-sync-periodic-v2"
    private const val IMMEDIATE_WORK_NAME = "cloud-index-sync-now-v2"
    private const val LEGACY_PERIODIC_WORK_NAME = "cloud-index-sync-periodic"
    private const val LEGACY_IMMEDIATE_WORK_NAME = "cloud-index-sync-now"

    private val constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    fun schedulePeriodic(context: Context) {
        val workManager = WorkManager.getInstance(context)
        // 旧任务链可能已经处于长时间指数退避，升级后主动移除，避免新任务继续排在其后。
        workManager.cancelUniqueWork(LEGACY_PERIODIC_WORK_NAME)
        workManager.cancelUniqueWork(LEGACY_IMMEDIATE_WORK_NAME)
        val request = PeriodicWorkRequestBuilder<CloudIndexSyncWorker>(12, TimeUnit.HOURS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun enqueueNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<CloudIndexSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            // 多个扫描/前台/登录事件在短时间内合并为一次同步。
            .setInitialDelay(1, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            IMMEDIATE_WORK_NAME,
            // 新的真实变更应唤醒同步，不能继续排在一个长时间退避的失败任务后面。
            // 增量请求具备 clientChangeId 幂等，因此替换被取消的旧 Worker 后可以安全重试。
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    /**
     * 仅供 Worker 在一轮达到上限后续接使用，不能替换当前正在收尾的任务。
     */
    fun enqueueContinuation(context: Context) {
        val request = OneTimeWorkRequestBuilder<CloudIndexSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            IMMEDIATE_WORK_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request,
        )
    }
}
