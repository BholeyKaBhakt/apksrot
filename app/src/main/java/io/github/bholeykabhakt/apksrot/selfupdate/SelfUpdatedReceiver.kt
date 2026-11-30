package io.github.bholeykabhakt.apksrot.selfupdate

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.bholeykabhakt.apksrot.BuildConfig
import io.github.bholeykabhakt.apksrot.R
import io.github.bholeykabhakt.apksrot.container
import io.github.bholeykabhakt.apksrot.notify.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Runs in the new version after Android replaced ApkSrot. When ApkSrot installed that update
 * itself, it says so, since the old app closed without a word during the install.
 */
class SelfUpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (context.container.selfUpdater.justUpdated()) {
                    Notifications.post(
                        context,
                        NOTIFICATION_ID,
                        Notifications.CHANNEL_APP_UPDATES,
                        context.getString(R.string.self_update_done, context.getString(R.string.app_title), BuildConfig.VERSION_NAME),
                        context.getString(R.string.self_update_done_text),
                    )
                }
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val NOTIFICATION_ID = 0x5e20
    }
}
