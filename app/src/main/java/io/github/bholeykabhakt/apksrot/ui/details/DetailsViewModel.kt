package io.github.bholeykabhakt.apksrot.ui.details

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.bholeykabhakt.apksrot.R
import io.github.bholeykabhakt.apksrot.container
import io.github.bholeykabhakt.apksrot.data.InstalledApp
import io.github.bholeykabhakt.apksrot.download.DownloadState
import io.github.bholeykabhakt.apksrot.play.PlayApp
import io.github.bholeykabhakt.apksrot.play.userMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DetailsUiState(
    val app: PlayApp? = null,
    val installed: InstalledApp? = null,
    /** Codes seen for this app, by version name. */
    val knownVersions: Map<String, List<Long>> = emptyMap(),
    val loading: Boolean = true,
    val error: String? = null,
)

class DetailsViewModel(
    application: Application,
    val packageName: String,
) : AndroidViewModel(application) {
    private val container = application.container

    private val _state = MutableStateFlow(DetailsUiState())
    val state: StateFlow<DetailsUiState> = _state.asStateFlow()

    val download: StateFlow<DownloadState> = container.downloads.observe(packageName)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DownloadState.Idle)

    val tracked: StateFlow<Boolean> = container.trackedApps.isTracked(packageName)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun toggleTracked() {
        val app = _state.value.app
        viewModelScope.launch {
            when {
                tracked.value -> container.trackedApps.untrack(packageName)
                app != null -> container.trackedApps.track(app)
            }
        }
    }

    init {
        load()
    }

    fun downloadLatest() {
        val app = _state.value.app ?: return
        container.downloads.start(app, app.versionCode, app.versionName)
    }

    /** @param versionName The version [versionCode] builds, when known. */
    fun downloadVersionCode(versionCode: Long, versionName: String? = null) {
        val app = _state.value.app ?: return
        val label = when {
            versionCode == app.versionCode -> app.versionName
            versionName != null -> versionName
            else -> getApplication<Application>().getString(R.string.version_code_label, versionCode)
        }
        container.downloads.start(app, versionCode, label)
    }

    fun cancelDownload() {
        container.downloads.cancel(packageName)
    }

    fun load() {
        _state.update { it.copy(loading = true, error = null, installed = container.installedApps.get(packageName)) }
        viewModelScope.launch {
            try {
                val app = container.play.details(packageName)
                container.installedApps.get(packageName)?.let {
                    container.versionCodes.record(it.packageName, it.versionName, it.versionCode)
                }
                val known = container.versionCodes.of(packageName)
                _state.update { it.copy(app = app, loading = false, knownVersions = known) }
                // Keep a tracked app's snapshot current while we have fresh details anyway.
                container.trackedApps.updateFromPlay(listOf(app), setOf(packageName))
            } catch (exception: Exception) {
                _state.update { it.copy(loading = false, error = exception.userMessage(getApplication())) }
            }
        }
    }

    /** Re-reads the installed version, which can change while the screen is open. */
    fun refreshInstalled() {
        _state.update { it.copy(installed = container.installedApps.get(packageName)) }
    }
}
