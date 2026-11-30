package io.github.bholeykabhakt.apksrot

import android.app.Application
import android.content.Context
import io.github.bholeykabhakt.apksrot.notify.Notifications
import io.github.bholeykabhakt.apksrot.selfupdate.SelfUpdateWorker
import io.github.bholeykabhakt.apksrot.updates.UpdateChecks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ApkSrotApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Notifications.createChannels(this)
        // Keeps an existing schedule; only a changed interval in settings restarts it.
        appScope.launch {
            UpdateChecks.schedule(this@ApkSrotApp, container.settings.updateIntervalHours.first(), replace = false)
            SelfUpdateWorker.schedule(this@ApkSrotApp, container.settings.selfUpdateChecks.first())
        }
    }
}

val Context.container: AppContainer
    get() = (applicationContext as ApkSrotApp).container
