package io.github.bholeykabhakt.apksrot.ui.settings

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.bholeykabhakt.apksrot.container
import io.github.bholeykabhakt.apksrot.updates.UpdateChecks
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    /** The picked folder's name, or null for the default `Download/ApkSrot`. */
    val folderName: String? = null,
    val updateIntervalHours: Int = UpdateChecks.DEFAULT_INTERVAL_HOURS,
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val container = application.container

    val state: StateFlow<SettingsUiState> = combine(
        container.settings.downloadFolder,
        container.settings.updateIntervalHours,
    ) { folder, hours ->
        SettingsUiState(folderName = folder?.let(::folderName), updateIntervalHours = hours)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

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
