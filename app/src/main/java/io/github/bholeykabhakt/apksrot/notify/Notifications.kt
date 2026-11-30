package io.github.bholeykabhakt.apksrot.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.github.bholeykabhakt.apksrot.MainActivity
import io.github.bholeykabhakt.apksrot.R

/** Notification channels and the notifications ApkSrot posts. */
object Notifications {
    const val CHANNEL_DOWNLOADS = "downloads"
    const val CHANNEL_RESULTS = "download_results"
    const val CHANNEL_UPDATES = "updates"
    const val CHANNEL_APP_UPDATES = "app_updates"

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(
                    CHANNEL_DOWNLOADS,
                    context.getString(R.string.channel_downloads),
                    NotificationManager.IMPORTANCE_LOW,
                ),
                NotificationChannel(
                    CHANNEL_RESULTS,
                    context.getString(R.string.channel_download_results),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
                NotificationChannel(
                    CHANNEL_UPDATES,
                    context.getString(R.string.channel_updates),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
                NotificationChannel(
                    CHANNEL_APP_UPDATES,
                    context.getString(R.string.channel_app_updates),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
            )
        )
    }

    /** Whether notifications reach the user: allowed, and not switched off in the system settings. */
    fun canPost(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Whether notifications are a permission to ask for (Android 13+) rather than only a setting. */
    val isRuntimePermission get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** A stable id per package, so a result replaces that app's earlier one. */
    fun idFor(packageName: String, kind: Int) = packageName.hashCode() * 31 + kind

    fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun progress(
        context: Context,
        title: String,
        text: String,
        fraction: Float?,
        cancel: PendingIntent,
    ): Notification = NotificationCompat.Builder(context, CHANNEL_DOWNLOADS)
        .setSmallIcon(R.drawable.ic_stat_apksrot)
        .setContentTitle(title)
        .setContentText(text)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setProgress(100, ((fraction ?: 0f) * 100).toInt(), fraction == null)
        .addAction(0, context.getString(R.string.action_cancel), cancel)
        .setContentIntent(openAppIntent(context))
        .build()

    /** Posts a notification; returns false when notifications are blocked and nothing was shown. */
    fun post(context: Context, id: Int, channel: String, title: String, text: String, intent: PendingIntent? = null): Boolean {
        if (!canPost(context)) return false
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_apksrot)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(intent ?: openAppIntent(context))
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(id, notification)
        return true
    }
}
