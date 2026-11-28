package io.github.bholeykabhakt.apksrot.ui.developer

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.bholeykabhakt.apksrot.R
import io.github.bholeykabhakt.apksrot.container
import io.github.bholeykabhakt.apksrot.play.PlayApp
import io.github.bholeykabhakt.apksrot.play.userMessage
import io.github.bholeykabhakt.apksrot.ui.components.PlayAppRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface DeveloperState {
    data object Loading : DeveloperState
    data class Loaded(val apps: List<PlayApp>) : DeveloperState
    data class Failed(val message: String) : DeveloperState
}

class DeveloperViewModel(application: Application, val developer: String) : AndroidViewModel(application) {
    private val _state = MutableStateFlow<DeveloperState>(DeveloperState.Loading)
    val state: StateFlow<DeveloperState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        _state.value = DeveloperState.Loading
        viewModelScope.launch {
            _state.value = try {
                DeveloperState.Loaded(getApplication<Application>().container.play.developerApps(developer))
            } catch (exception: Exception) {
                DeveloperState.Failed(exception.userMessage(getApplication()))
            }
        }
    }
}

/** Every app a publisher has on Google Play. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeveloperScreen(viewModel: DeveloperViewModel, onBack: () -> Unit, onOpenApp: (String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(viewModel.developer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        (state as? DeveloperState.Loaded)?.let {
                            Text(
                                pluralStringResource(R.plurals.developer_app_count, it.apps.size, it.apps.size),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        when (val current = state) {
            DeveloperState.Loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            is DeveloperState.Failed -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxSize().padding(padding).padding(32.dp),
            ) {
                Text(current.message, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                Button(onClick = viewModel::load) { Text(stringResource(R.string.action_retry)) }
            }
            is DeveloperState.Loaded -> LazyColumn(
                contentPadding = PaddingValues(vertical = 8.dp),
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                items(current.apps, key = { it.packageName }) { app ->
                    PlayAppRow(app, onClick = { onOpenApp(app.packageName) }, showDeveloper = false)
                }
            }
        }
    }
}
