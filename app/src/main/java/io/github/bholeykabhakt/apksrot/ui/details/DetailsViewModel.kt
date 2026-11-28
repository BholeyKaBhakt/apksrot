package io.github.bholeykabhakt.apksrot.ui.details

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.bholeykabhakt.apksrot.container
import io.github.bholeykabhakt.apksrot.data.InstalledApp
import io.github.bholeykabhakt.apksrot.play.PlayApp
import io.github.bholeykabhakt.apksrot.play.userMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DetailsUiState(
    val app: PlayApp? = null,
    val installed: InstalledApp? = null,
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

    init {
        load()
    }

    fun load() {
        _state.update { it.copy(loading = true, error = null, installed = container.installedApps.get(packageName)) }
        viewModelScope.launch {
            try {
                val app = container.play.details(packageName)
                _state.update { it.copy(app = app, loading = false) }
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
