package io.github.bholeykabhakt.apksrot

import android.app.Application
import android.content.Context
import io.github.bholeykabhakt.apksrot.notify.Notifications

class ApkSrotApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Notifications.createChannels(this)
    }
}

val Context.container: AppContainer
    get() = (applicationContext as ApkSrotApp).container
