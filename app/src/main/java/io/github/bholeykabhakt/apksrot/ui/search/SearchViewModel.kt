package io.github.bholeykabhakt.apksrot.ui.search

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.bholeykabhakt.apksrot.container
import io.github.bholeykabhakt.apksrot.data.InstalledApp
import io.github.bholeykabhakt.apksrot.play.PlayApp
import io.github.bholeykabhakt.apksrot.play.userMessage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

/** Play results for the current query. */
sealed interface PlayResults {
    data object Idle : PlayResults
    data object Loading : PlayResults
    data class Loaded(val apps: List<PlayApp>) : PlayResults
    data class Failed(val message: String) : PlayResults
}

data class SearchUiState(
    val query: String = "",
    /** The query itself, when it reads as a package name worth opening directly. */
    val packageName: String? = null,
    val installed: List<InstalledApp> = emptyList(),
    val play: PlayResults = PlayResults.Idle,
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(application: Application) : AndroidViewModel(application) {
    private val play = application.container.play
    private val installedApps = application.container.installedApps

    private val query = MutableStateFlow("")
    private val allInstalled = MutableStateFlow<List<InstalledApp>>(emptyList())
    private val retries = MutableStateFlow(0)

    private val playResults = combine(
        query.debounce(400).map { it.trim() }.distinctUntilChanged(),
        retries,
    ) { q, _ -> q }
        .transformLatest { q ->
            if (q.length < 2) {
                emit(PlayResults.Idle)
                return@transformLatest
            }
            emit(PlayResults.Loading)
            emit(
                try {
                    PlayResults.Loaded(play.search(q))
                } catch (exception: Exception) {
                    PlayResults.Failed(exception.userMessage(getApplication()))
                }
            )
        }

    val state: StateFlow<SearchUiState> = combine(query, allInstalled, playResults) { q, installed, results ->
        val trimmed = q.trim()
        SearchUiState(
            query = q,
            packageName = trimmed.takeIf { PACKAGE_NAME.matches(it) },
            installed = if (trimmed.isEmpty()) installed else installed.filter {
                it.label.contains(trimmed, ignoreCase = true) || it.packageName.contains(trimmed, ignoreCase = true)
            },
            play = results,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    init {
        viewModelScope.launch { allInstalled.value = installedApps.list() }
    }

    fun onQueryChange(value: String) {
        query.value = value
    }

    fun retry() {
        retries.value++
    }

    private companion object {
        val PACKAGE_NAME = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")
    }
}
