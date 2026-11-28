package io.github.bholeykabhakt.apksrot.updates

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import io.github.bholeykabhakt.apksrot.MainActivity
import io.github.bholeykabhakt.apksrot.R
import io.github.bholeykabhakt.apksrot.container
import io.github.bholeykabhakt.apksrot.data.TrackedApp
import io.github.bholeykabhakt.apksrot.notify.Notifications
import kotlinx.coroutines.CancellationException

/** Refreshes tracked apps from Play and posts one notification per newly released version. */
class UpdateCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = applicationContext.container
        val packages = container.trackedApps.current().map { it.packageName }
        if (packages.isEmpty()) return Result.success()

        return try {
            container.trackedApps.updateFromPlay(container.play.details(packages), packages.toSet())
            for (app in UpdateChecks.newVersions(container.trackedApps.current())) {
                // A version counts as announced only once the user could see it, so blocked
                // notifications don't swallow it.
                if (notify(app, container.installedApps.get(app.packageName)?.versionName)) {
                    container.trackedApps.markNotified(app.packageName, app.playVersionCode)
                }
            }
            Result.success()
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun notify(app: TrackedApp, installedVersion: String?): Boolean {
        val context = applicationContext
        val open = PendingIntent.getActivity(
            context,
            app.packageName.hashCode(),
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_PACKAGE, app.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notifications.post(
            context,
            Notifications.idFor(app.packageName, UPDATE_ID),
            Notifications.CHANNEL_UPDATES,
            context.getString(R.string.update_title, app.name, app.playVersionName),
            installedVersion?.let { context.getString(R.string.update_installed, it) }
                ?: context.getString(R.string.update_open_details),
            open,
        )
    }

    private companion object {
        const val UPDATE_ID = 3
    }
}
