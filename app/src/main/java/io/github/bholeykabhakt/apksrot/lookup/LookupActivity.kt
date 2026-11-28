package io.github.bholeykabhakt.apksrot.lookup

import android.os.Bundle
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.bholeykabhakt.apksrot.BuildConfig
import io.github.bholeykabhakt.apksrot.ui.theme.ApkSrotTheme

/**
 * A browser for APKMirror and APKCube pages that reads the version codes off whatever page is
 * open, starting from the page Morphe's web search points to.
 *
 * The pages load in a real browser view, as they would in Chrome, since both sites turn away
 * anything that isn't a browser. ApkSrot only reads them; downloads still come from Google Play.
 */
class LookupActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val request = LookUpVersionCode.requestFrom(intent)
        if (request == null) {
            finish()
            return
        }
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)

        val viewModel: LookupViewModel by viewModels {
            viewModelFactory { initializer { LookupViewModel(application, request) } }
        }

        setContent {
            ApkSrotTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                LaunchedEffect(state.picked) { state.picked?.let(::finishWith) }
                LookupScreen(
                    request = request,
                    state = state,
                    supportedAbis = viewModel.supportedAbis,
                    viewModel = viewModel,
                    onClose = ::finish,
                    onPick = { build -> finishWith(listOf(build)) },
                )
            }
        }
    }

    private fun finishWith(builds: List<FoundBuild>) {
        if (isFinishing) return
        setResult(RESULT_OK, LookUpVersionCode.resultIntent(builds))
        finish()
    }
}
