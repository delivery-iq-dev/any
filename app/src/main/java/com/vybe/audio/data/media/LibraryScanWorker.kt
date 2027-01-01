package com.vybe.audio.data.media

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.collect

@HiltWorker
class LibraryScanWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val scanner: LocalMediaScanner
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return runCatching {
            val full = inputData.getBoolean("full_rescan", false)
            scanner.scanLibrary(full).collect()
            Result.success()
        }.getOrElse { Result.retry() }
    }
}
