package io.github.bholeykabhakt.apksrot.updates

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import io.github.bholeykabhakt.apksrot.data.TrackedApp
import java.util.concurrent.TimeUnit

/** Schedules the background check for new versions of tracked apps. */
object UpdateChecks {
    /** The intervals offered in settings, in hours; 0 turns checks off. */
    val INTERVALS = listOf(6, 12, 24, 0)
    const val DEFAULT_INTERVAL_HOURS = 24

    private const val PERIODIC = "update-check"
    private const val NOW = "update-check-now"

    private val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /**
     * Schedules checks every [hours], or cancels them for 0. [replace] restarts the schedule,
     * for when the interval changed; otherwise an existing schedule is kept.
     */
    fun schedule(context: Context, hours: Int, replace: Boolean) {
        val workManager = WorkManager.getInstance(context)
        if (hours <= 0) {
            workManager.cancelUniqueWork(PERIODIC)
            return
        }
        val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(hours.toLong(), TimeUnit.HOURS)
            .setConstraints(constraints)
            .setInitialDelay(hours.toLong(), TimeUnit.HOURS)
            .build()
        workManager.enqueueUniquePeriodicWork(
            PERIODIC,
            if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    fun checkNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<UpdateCheckWorker>().setConstraints(constraints).build()
        WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.KEEP, request)
    }

    /** Tracked apps whose Play version is newer than the one the user was last told about. */
    fun newVersions(apps: List<TrackedApp>): List<TrackedApp> =
        apps.filter { it.playVersionCode > 0 && it.playVersionCode > it.notifiedVersionCode }
}
