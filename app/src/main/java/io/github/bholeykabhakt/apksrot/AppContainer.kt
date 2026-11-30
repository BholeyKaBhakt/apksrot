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
import io.github.bholeykabhakt.apksrot.play.FormFactor
import io.github.bholeykabhakt.apksrot.play.PlayRepository
import io.github.bholeykabhakt.apksrot.selfupdate.SelfUpdater
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/** The app's long-lived objects, created once in [ApkSrotApp]. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    val versionCodes = VersionCodes(context)

    val play = PlayRepository(context, httpClient, versionCodes)

    val morpheLinks = MorpheLinks(httpClient, userAgent = "ApkSrot/${BuildConfig.VERSION_NAME}")

    private val downloader = ApkDownloader(httpClient)

    val fetcher = ApkFetcher(context, play, downloader, versionCodes)

    private val otherForms = mutableMapOf<FormFactor, Pair<PlayRepository, ApkFetcher>>()

    /**
     * Play and its fetcher as a device of [formFactor]: the phone's own for a phone, otherwise
     * ones that note no codes, since a TV or watch build's code is no use for the phone build.
     */
    fun playFor(formFactor: FormFactor): Pair<PlayRepository, ApkFetcher> =
        if (formFactor == FormFactor.MOBILE) play to fetcher
        else synchronized(otherForms) {
            otherForms.getOrPut(formFactor) {
                val other = PlayRepository(appContext, httpClient, versionCodes = null, formFactor = formFactor)
                other to ApkFetcher(appContext, other, downloader, versionCodes = null)
            }
        }

    val installedApps = InstalledApps(context)

    val saver = DownloadSaver(context)

    val downloads = Downloads(context)

    val settings = Settings(context)

    val trackedApps = TrackedApps(context)

    val selfUpdater = SelfUpdater(context, httpClient, settings)
}
