package io.github.bholeykabhakt.apksrot.ui.settings

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.bholeykabhakt.apksrot.container
import io.github.bholeykabhakt.apksrot.selfupdate.AppRelease
import io.github.bholeykabhakt.apksrot.selfupdate.InstallState
import io.github.bholeykabhakt.apksrot.selfupdate.SelfUpdateWorker
import io.github.bholeykabhakt.apksrot.updates.UpdateChecks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    /** The picked folder's name, or null for the default `Download/ApkSrot`. */
    val folderName: String? = null,
    val updateIntervalHours: Int = UpdateChecks.DEFAULT_INTERVAL_HOURS,
    val selfUpdateChecks: Boolean = true,
)

/** The outcome of the last "Check for updates" tap. */
enum class SelfUpdateCheck { CHECKING, LATEST, OFFLINE }

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val container = application.container

    val state: StateFlow<SettingsUiState> = combine(
        container.settings.downloadFolder,
        container.settings.updateIntervalHours,
        container.settings.selfUpdateChecks,
    ) { folder, hours, selfUpdates ->
        SettingsUiState(folderName = folder?.let(::folderName), updateIntervalHours = hours, selfUpdateChecks = selfUpdates)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    val selfUpdateSupported = container.selfUpdater.supported
    val appRelease: StateFlow<AppRelease?> = container.selfUpdater.available
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val appInstall: StateFlow<InstallState> = container.selfUpdater.install
    val selfUpdateCheck = MutableStateFlow<SelfUpdateCheck?>(null)

    fun setSelfUpdateChecks(enabled: Boolean) {
        viewModelScope.launch {
            container.settings.setSelfUpdateChecks(enabled)
            SelfUpdateWorker.schedule(getApplication(), enabled)
        }
    }

    fun checkForAppUpdate() {
        if (selfUpdateCheck.value == SelfUpdateCheck.CHECKING) return
        viewModelScope.launch {
            selfUpdateCheck.value = SelfUpdateCheck.CHECKING
            selfUpdateCheck.value = try {
                // A release found here shows above, so the user has seen it.
                container.selfUpdater.check()?.let { container.selfUpdater.markNotified(it.version) }
                SelfUpdateCheck.LATEST
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                SelfUpdateCheck.OFFLINE
            }
        }
    }

    fun updateApp(release: AppRelease) = container.selfUpdater.update(release)

    fun setUpdateInterval(hours: Int) {
        viewModelScope.launch {
            container.settings.setUpdateIntervalHours(hours)
            UpdateChecks.schedule(getApplication(), hours, replace = true)
        }
    }

    fun checkNow() {
        UpdateChecks.checkNow(getApplication())
    }

    fun setFolder(uri: Uri) {
        val resolver = getApplication<Application>().contentResolver
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { resolver.takePersistableUriPermission(uri, flags) }
        viewModelScope.launch {
            val previous = container.settings.downloadFolder()
            container.settings.setDownloadFolder(uri)
            previous?.takeIf { it != uri }?.let { old -> runCatching { resolver.releasePersistableUriPermission(old, flags) } }
        }
    }

    fun resetFolder() {
        viewModelScope.launch {
            val previous = container.settings.downloadFolder()
            container.settings.setDownloadFolder(null)
            previous?.let { old ->
                runCatching {
                    getApplication<Application>().contentResolver.releasePersistableUriPermission(
                        old,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                }
            }
        }
    }

    private fun folderName(uri: Uri): String =
        DocumentFile.fromTreeUri(getApplication(), uri)?.name ?: uri.lastPathSegment.orEmpty()
}
