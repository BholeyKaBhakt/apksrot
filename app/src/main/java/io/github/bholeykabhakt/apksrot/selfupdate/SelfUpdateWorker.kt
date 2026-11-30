package io.github.bholeykabhakt.apksrot.selfupdate

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.bholeykabhakt.apksrot.MainActivity
import io.github.bholeykabhakt.apksrot.R
import io.github.bholeykabhakt.apksrot.container
import io.github.bholeykabhakt.apksrot.notify.Notifications
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

/** Looks for a new ApkSrot release once a day and announces each one once. */
class SelfUpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val updater = applicationContext.container.selfUpdater
        if (!updater.supported || !applicationContext.container.settings.selfUpdateChecks.first()) return Result.success()
        val release = try {
            updater.check()
        } catch (_: IOException) {
            return if (runAttemptCount < 2) Result.retry() else Result.success()
        } ?: return Result.success()
        // A version counts as announced only once the user could see it, so blocked
        // notifications don't swallow it.
        if (updater.needsNotification(release) && notify(release)) updater.markNotified(release.version)
        return Result.success()
    }

    private fun notify(release: AppRelease): Boolean {
        val context = applicationContext
        val open = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_APP_UPDATE, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notifications.post(
            context,
            NOTIFICATION_ID,
            Notifications.CHANNEL_APP_UPDATES,
            context.getString(R.string.self_update_available, context.getString(R.string.app_title), release.version),
            context.getString(R.string.self_update_notification_text),
            open,
        )
    }

    companion object {
        private const val NOTIFICATION_ID = 0x5e1f
        private const val WORK = "self-update-check"

        /** Starts the daily check when [enabled], or stops it. Keeps a running schedule as it is. */
        fun schedule(context: Context, enabled: Boolean) {
            val workManager = WorkManager.getInstance(context)
            if (!enabled || !context.container.selfUpdater.supported) {
                workManager.cancelUniqueWork(WORK)
                return
            }
            val request = PeriodicWorkRequestBuilder<SelfUpdateWorker>(1, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            workManager.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
