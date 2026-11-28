package io.github.bholeykabhakt.apksrot

import android.content.Context
import io.github.bholeykabhakt.apksrot.data.InstalledApps
import io.github.bholeykabhakt.apksrot.data.Settings
import io.github.bholeykabhakt.apksrot.data.TrackedApps
import io.github.bholeykabhakt.apksrot.data.VersionCodes
import io.github.bholeykabhakt.apksrot.download.ApkDownloader
import io.github.bholeykabhakt.apksrot.download.ApkFetcher
import io.github.bholeykabhakt.apksrot.download.DownloadSaver
import io.github.bholeykabhakt.apksrot.download.Downloads
import io.github.bholeykabhakt.apksrot.lookup.MorpheLinks
import io.github.bholeykabhakt.apksrot.play.PlayRepository
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/** The app's long-lived objects, created once in [ApkSrotApp]. */
class AppContainer(context: Context) {
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    val versionCodes = VersionCodes(context)

    val play = PlayRepository(context, httpClient, versionCodes)

    val morpheLinks = MorpheLinks(httpClient, userAgent = "ApkSrot/${BuildConfig.VERSION_NAME}")

    val fetcher = ApkFetcher(context, play, ApkDownloader(httpClient), versionCodes)

    val installedApps = InstalledApps(context)

    val saver = DownloadSaver(context)

    val downloads = Downloads(context)

    val settings = Settings(context)

    val trackedApps = TrackedApps(context)
}
