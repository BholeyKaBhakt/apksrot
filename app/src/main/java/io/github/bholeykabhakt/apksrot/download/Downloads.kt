package io.github.bholeykabhakt.apksrot.download

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import io.github.bholeykabhakt.apksrot.play.PlayApp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** A background download as the UI sees it. */
sealed interface DownloadState {
    data object Idle : DownloadState
    data class Running(val versionLabel: String, val phase: Int, val downloaded: Long, val total: Long) : DownloadState {
        val fraction: Float?
            get() = if (phase == DownloadWorker.PHASE_DOWNLOADING && total > 0) downloaded.toFloat() / total else null
    }
    data class Saved(val versionLabel: String, val location: String, val uri: Uri) : DownloadState
    data class Failed(val versionLabel: String, val message: String) : DownloadState
}

/** Starts, cancels and observes background downloads, one per app at a time. */
class Downloads(context: Context) {
    private val workManager = WorkManager.getInstance(context)

    fun start(app: PlayApp, versionCode: Long, versionLabel: String) {
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setInputData(
                workDataOf(
                    DownloadWorker.KEY_PACKAGE to app.packageName,
                    DownloadWorker.KEY_APP_NAME to app.name,
                    DownloadWorker.KEY_VERSION_CODE to versionCode,
                    DownloadWorker.KEY_VERSION_LABEL to versionLabel,
                    DownloadWorker.KEY_OFFER_TYPE to app.offerType,
                )
            )
            .addTag(TAG)
            .build()
        // REPLACE keeps a finished result from blocking a new run; a running one isn't offered a second start.
        workManager.enqueueUniqueWork(workName(app.packageName), ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel(packageName: String) {
        workManager.cancelUniqueWork(workName(packageName))
    }

    fun observe(packageName: String): Flow<DownloadState> =
        workManager.getWorkInfosForUniqueWorkFlow(workName(packageName)).map { infos ->
            infos.lastOrNull()?.toState() ?: DownloadState.Idle
        }

    private fun WorkInfo.toState(): DownloadState = when (state) {
        WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED ->
            DownloadState.Running("", DownloadWorker.PHASE_RESOLVING, 0, 0)
        WorkInfo.State.RUNNING -> DownloadState.Running(
            progress.getString(DownloadWorker.KEY_VERSION_LABEL).orEmpty(),
            progress.getInt(DownloadWorker.KEY_PHASE, DownloadWorker.PHASE_RESOLVING),
            progress.getLong(DownloadWorker.KEY_DOWNLOADED, 0),
            progress.getLong(DownloadWorker.KEY_TOTAL, 0),
        )
        WorkInfo.State.SUCCEEDED -> DownloadState.Saved(
            outputData.getString(DownloadWorker.KEY_VERSION_LABEL).orEmpty(),
            outputData.getString(DownloadWorker.KEY_LOCATION).orEmpty(),
            outputData.getString(DownloadWorker.KEY_URI).orEmpty().toUri(),
        )
        WorkInfo.State.FAILED -> DownloadState.Failed(
            outputData.getString(DownloadWorker.KEY_VERSION_LABEL).orEmpty(),
            outputData.getString(DownloadWorker.KEY_ERROR).orEmpty(),
        )
        WorkInfo.State.CANCELLED -> DownloadState.Idle
    }

    private companion object {
        const val TAG = "download"
        fun workName(packageName: String) = "download:$packageName"
    }
}
