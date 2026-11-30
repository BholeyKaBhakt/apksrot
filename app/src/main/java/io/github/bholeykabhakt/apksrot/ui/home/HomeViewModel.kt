package io.github.bholeykabhakt.apksrot.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.bholeykabhakt.apksrot.container
import io.github.bholeykabhakt.apksrot.data.InstalledApp
import io.github.bholeykabhakt.apksrot.data.TrackedApp
import io.github.bholeykabhakt.apksrot.download.DownloadState
import io.github.bholeykabhakt.apksrot.play.userMessage
import io.github.bholeykabhakt.apksrot.selfupdate.AppRelease
import io.github.bholeykabhakt.apksrot.selfupdate.InstallState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeItem(
    val app: TrackedApp,
    val installed: InstalledApp?,
) {
    val updateAvailable: Boolean get() = app.hasUpdate(installed?.versionCode)
}

data class HomeUiState(
    val loaded: Boolean = false,
    val items: List<HomeItem> = emptyList(),
    val refreshing: Boolean = false,
    val checksEnabled: Boolean = false,
    /** When the stalest app was last checked on Play; 0 before any check. */
    val lastChecked: Long = 0,
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val container = application.container

    private val refreshing = MutableStateFlow(false)
    private val installed = MutableStateFlow<Map<String, InstalledApp>>(emptyMap())
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    val state: StateFlow<HomeUiState> = combine(
        container.trackedApps.apps,
        installed,
        refreshing,
        container.settings.updateIntervalHours,
    ) { tracked, installedApps, busy, interval ->
        HomeUiState(
            loaded = true,
            // Apps with an update come first; the store already keeps them sorted by name.
            items = tracked.map { HomeItem(it, installedApps[it.packageName]) }.sortedByDescending { it.updateAvailable },
            refreshing = busy,
            checksEnabled = interval > 0,
            lastChecked = tracked.filter { it.checkedAt > 0 }.minOfOrNull { it.checkedAt } ?: 0,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    /** A newer ApkSrot release the user hasn't put off, and how its update is going. */
    val appUpdate: StateFlow<AppRelease?> = container.selfUpdater.undismissed
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val appInstall: StateFlow<InstallState> = container.selfUpdater.install

    /** The newer release even when put off, for the notification's "what's new". */
    val appRelease: StateFlow<AppRelease?> = container.selfUpdater.available
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun updateApp(release: AppRelease) = container.selfUpdater.update(release)

    fun download(packageName: String): Flow<DownloadState> = container.downloads.observe(packageName)

    /** Downloads Play's current version of a tracked app, as the details screen would. */
    fun downloadLatest(packageName: String) {
        viewModelScope.launch {
            try {
                val app = container.play.details(packageName)
                container.downloads.start(app, app.versionCode, app.versionName)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                _messages.send(exception.userMessage(getApplication()))
            }
        }
    }

    fun dismissAppUpdate(release: AppRelease) = container.selfUpdater.dismiss(release)

    /**
     * Re-reads installed versions whenever the screen comes back, and asks Play again when
     * the last check is old or an app was just added.
     */
    fun onResume() {
        viewModelScope.launch { container.selfUpdater.checkIfStale() }
        viewModelScope.launch {
            readInstalled()
            val now = System.currentTimeMillis()
            if (container.trackedApps.current().any { it.checkedAt == 0L || now - it.checkedAt > STALE_AFTER_MILLIS }) {
                refresh()
            }
        }
    }

    fun refresh() {
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            try {
                val packages = container.trackedApps.current().map { it.packageName }
                container.trackedApps.updateFromPlay(container.play.details(packages), packages.toSet())
                readInstalled()
            } catch (exception: Exception) {
                _messages.send(exception.userMessage(getApplication()))
            } finally {
                refreshing.value = false
            }
        }
    }

    private suspend fun readInstalled() {
        val packages = container.trackedApps.current().map { it.packageName }
        val apps = packages.mapNotNull { container.installedApps.get(it) }
        installed.value = apps.associateBy { it.packageName }
        container.versionCodes.recordAll(apps.map { Triple(it.packageName, it.versionName, it.versionCode) })
    }

    private companion object {
        const val STALE_AFTER_MILLIS = 30 * 60 * 1000L
    }
}
