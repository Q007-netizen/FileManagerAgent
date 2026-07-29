package com.example.filemanageragent.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object DirectoryScanScheduler {
    private const val WORK_NAME = "managed-directory-scan"

    fun schedule(context: Context) {
        // Full directory traversal is a consistency repair, not the normal refresh path.
        // MediaStore generations and the in-process observer handle day-to-day changes.
        val request = PeriodicWorkRequestBuilder<DirectoryScanWorker>(7, TimeUnit.DAYS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiresBatteryNotLow(true)
                    .build()
            )
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }
}
