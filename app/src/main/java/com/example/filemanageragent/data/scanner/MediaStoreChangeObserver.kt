package com.example.filemanageragent.data.scanner

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Keeps the in-process index fresh without triggering a directory-tree scan. */
class MediaStoreChangeObserver(
    context: Context,
    private val onFilesChanged: suspend () -> Unit,
) : ContentObserver(Handler(Looper.getMainLooper())) {
    private val resolver = context.applicationContext.contentResolver
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var debounceJob: Job? = null
    private var started = false

    fun start() {
        if (started) return
        observedUris.forEach { uri ->
            resolver.registerContentObserver(uri, true, this)
        }
        started = true
    }

    fun stop() {
        if (!started) return
        resolver.unregisterContentObserver(this)
        started = false
        debounceJob?.cancel()
        scope.cancel()
    }

    override fun onChange(selfChange: Boolean) {
        scheduleSync()
    }

    override fun onChange(selfChange: Boolean, uri: Uri?) {
        scheduleSync()
    }

    private fun scheduleSync() {
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(CHANGE_DEBOUNCE_MILLIS)
            runCatching { onFilesChanged() }
        }
    }

    private companion object {
        const val CHANGE_DEBOUNCE_MILLIS = 1_500L
    }

    private val observedUris: List<Uri> = listOf(
        MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
        MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
        MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
    )
}
