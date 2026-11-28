package io.github.bholeykabhakt.apksrot.download

import android.content.Context
import android.content.pm.ServiceInfo
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.github.bholeykabhakt.apksrot.R
import io.github.bholeykabhakt.apksrot.container
import io.github.bholeykabhakt.apksrot.notify.Notifications
import io.github.bholeykabhakt.apksrot.play.userMessage
import io.github.bholeykabhakt.apksrot.util.formatSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.launch

/**
 * Downloads one app version in the background and saves it to the download folder, showing
 * progress in a notification. Started and observed through [Downloads].
 */
class DownloadWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    private val packageName = inputData.getString(KEY_PACKAGE).orEmpty()
    private val appName = inputData.getString(KEY_APP_NAME) ?: packageName
    private val versionLabel = inputData.getString(KEY_VERSION_LABEL).orEmpty()
    private val title get() = applicationContext.getString(R.string.download_notification_title, appName, versionLabel)

    @OptIn(FlowPreview::class)
    override suspend fun doWork(): Result {
        val container = applicationContext.container
        val request = FetchRequest(
            packageName = packageName,
            versionCode = inputData.getLong(KEY_VERSION_CODE, 0),
            offerType = inputData.getInt(KEY_OFFER_TYPE, 1),
        )
        if (packageName.isBlank() || request.versionCode <= 0) return Result.failure()

        setForeground(foregroundInfo(applicationContext.getString(R.string.helper_step_resolving), null))
        return try {
            val saved = coroutineScope {
                val steps = MutableStateFlow<FetchStep>(FetchStep.Resolving)
                val reporter = launch { steps.sample(PROGRESS_INTERVAL_MILLIS).collect { report(it) } }
                try {
                    val apk = container.fetcher.fetch(request) { steps.value = it }
                    container.saver.save(apk.file, container.settings.downloadFolder()).also { apk.file.delete() }
                } finally {
                    reporter.cancel()
                }
            }
            Notifications.post(
                applicationContext,
                Notifications.idFor(packageName, RESULT_ID),
                Notifications.CHANNEL_RESULTS,
                applicationContext.getString(R.string.download_saved_title, appName, versionLabel),
                saved.location,
            )
            Result.success(
                workDataOf(
                    KEY_VERSION_LABEL to versionLabel,
                    KEY_LOCATION to saved.location,
                    KEY_URI to saved.uri.toString(),
                )
            )
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            val message = exception.userMessage(applicationContext)
            Notifications.post(
                applicationContext,
                Notifications.idFor(packageName, RESULT_ID),
                Notifications.CHANNEL_RESULTS,
                applicationContext.getString(R.string.download_failed_title, appName),
                message,
            )
            Result.failure(workDataOf(KEY_VERSION_LABEL to versionLabel, KEY_ERROR to message))
        }
    }

    private suspend fun report(step: FetchStep) {
        val context = applicationContext
        val (phase, text, fraction) = when (step) {
            FetchStep.Resolving -> Triple(PHASE_RESOLVING, context.getString(R.string.helper_step_resolving), null)
            FetchStep.Packaging -> Triple(PHASE_PACKAGING, context.getString(R.string.helper_step_packaging), null)
            is FetchStep.Downloading -> Triple(
                PHASE_DOWNLOADING,
                context.getString(
                    R.string.helper_step_downloading,
                    context.formatSize(step.progress.downloadedBytes),
                    context.formatSize(step.progress.totalBytes),
                ),
                step.progress.fraction,
            )
        }
        val progress = step as? FetchStep.Downloading
        setProgress(
            workDataOf(
                KEY_VERSION_LABEL to versionLabel,
                KEY_PHASE to phase,
                KEY_DOWNLOADED to (progress?.progress?.downloadedBytes ?: 0L),
                KEY_TOTAL to (progress?.progress?.totalBytes ?: 0L),
            )
        )
        setForeground(foregroundInfo(text, fraction))
    }

    override suspend fun getForegroundInfo() =
        foregroundInfo(applicationContext.getString(R.string.helper_step_resolving), null)

    private fun foregroundInfo(text: String, fraction: Float?): ForegroundInfo {
        val cancel = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
        return ForegroundInfo(
            Notifications.idFor(packageName, PROGRESS_ID),
            Notifications.progress(applicationContext, title, text, fraction, cancel),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
    }

    companion object {
        const val KEY_PACKAGE = "package"
        const val KEY_APP_NAME = "app_name"
        const val KEY_VERSION_CODE = "version_code"
        const val KEY_VERSION_LABEL = "version_label"
        const val KEY_OFFER_TYPE = "offer_type"

        const val KEY_PHASE = "phase"
        const val KEY_DOWNLOADED = "downloaded"
        const val KEY_TOTAL = "total"
        const val KEY_LOCATION = "location"
        const val KEY_URI = "uri"
        const val KEY_ERROR = "error"

        const val PHASE_RESOLVING = 0
        const val PHASE_DOWNLOADING = 1
        const val PHASE_PACKAGING = 2

        private const val PROGRESS_ID = 1
        private const val RESULT_ID = 2
        private const val PROGRESS_INTERVAL_MILLIS = 500L
    }
}
