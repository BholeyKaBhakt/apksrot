package io.github.bholeykabhakt.apksrot.ui.choose

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.bholeykabhakt.apksrot.container
import io.github.bholeykabhakt.apksrot.data.InstalledApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ChooseAppsUiState(
    val loading: Boolean = true,
    val apps: List<InstalledApp> = emptyList(),
    val selected: Set<String> = emptySet(),
    val query: String = "",
    val showSystem: Boolean = false,
    /** Whether the selection differs from what is tracked now. */
    val changed: Boolean = false,
)

/** Picks which installed apps to track; system apps stay hidden unless asked for. */
class ChooseAppsViewModel(application: Application) : AndroidViewModel(application) {
    private val container = application.container

    private val allApps = MutableStateFlow<List<InstalledApp>?>(null)
    private val tracked = MutableStateFlow<Set<String>>(emptySet())
    private val selected = MutableStateFlow<Set<String>>(emptySet())
    private val query = MutableStateFlow("")
    private val showSystem = MutableStateFlow(false)

    val state: StateFlow<ChooseAppsUiState> = combine(allApps, selected, query, showSystem, tracked) { all, chosen, q, system, current ->
        val trimmed = q.trim()
        ChooseAppsUiState(
            loading = all == null,
            apps = all.orEmpty().filter { app ->
                (system || !app.isSystem) &&
                    (trimmed.isEmpty() || app.label.contains(trimmed, true) || app.packageName.contains(trimmed, true))
            },
            selected = chosen,
            query = q,
            showSystem = system,
            changed = chosen != current,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ChooseAppsUiState())

    init {
        viewModelScope.launch {
            val installed = container.installedApps.list(includeSystem = true)
            val installedNames = installed.map { it.packageName }.toSet()
            val current = container.trackedApps.current().map { it.packageName }.filter { it in installedNames }.toSet()
            tracked.value = current
            selected.value = current
            allApps.value = installed
        }
    }

    fun toggle(packageName: String) {
        selected.value = selected.value.let { if (packageName in it) it - packageName else it + packageName }
    }

    fun onQueryChange(value: String) {
        query.value = value
    }

    fun setShowSystem(value: Boolean) {
        showSystem.value = value
    }

    /** Tracks the selected installed apps and drops the installed ones left unselected. */
    fun save(onDone: () -> Unit) {
        val apps = allApps.value ?: return
        val labels = apps.associate { it.packageName to it.label }
        viewModelScope.launch {
            container.trackedApps.setTracked(
                candidates = labels.keys,
                selection = selected.value.associateWith { labels[it] ?: it },
            )
            onDone()
        }
    }
}
