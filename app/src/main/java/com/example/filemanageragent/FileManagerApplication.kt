package com.example.filemanageragent

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.example.filemanageragent.worker.DirectoryScanScheduler
import com.example.filemanageragent.worker.CloudIndexSyncScheduler
import com.example.filemanageragent.worker.AgentPlanResultRetryScheduler
import com.example.filemanageragent.data.scanner.MediaStoreChangeObserver
import com.example.filemanageragent.data.remote.PrincipalType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class FileManagerApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
    private lateinit var mediaStoreObserver: MediaStoreChangeObserver
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val processLifecycleObserver = object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) {
            // 回到前台只刷新云端 Outbox，不触发全盘文件扫描，也不遮挡当前页面。
            CloudIndexSyncScheduler.enqueueNow(this@FileManagerApplication)
        }
    }

    override fun onCreate() {
        super.onCreate()
        DirectoryScanScheduler.schedule(this)
        CloudIndexSyncScheduler.schedulePeriodic(this)
        AgentPlanResultRetryScheduler.enqueue(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(processLifecycleObserver)
        // 登录固定账号后立即安排一次轻量后台同步，不阻塞任何 Compose 页面。
        applicationScope.launch {
            container.agentPlanExecutionRepository.markProcessInterrupted()
        }
        applicationScope.launch {
            container.sessionStore.sessionFlow.collectLatest { session ->
                if (session?.principalType in setOf(PrincipalType.ACCOUNT, PrincipalType.GUEST) &&
                    session?.principalId != null
                ) {
                    CloudIndexSyncScheduler.enqueueNow(this@FileManagerApplication)
                }
            }
        }
        mediaStoreObserver = MediaStoreChangeObserver(this) {
            container.fileRepository.syncMediaStoreIncrementally()
        }.also { it.start() }
    }

    override fun onTerminate() {
        ProcessLifecycleOwner.get().lifecycle.removeObserver(processLifecycleObserver)
        if (::mediaStoreObserver.isInitialized) mediaStoreObserver.stop()
        applicationScope.cancel()
        super.onTerminate()
    }
}
