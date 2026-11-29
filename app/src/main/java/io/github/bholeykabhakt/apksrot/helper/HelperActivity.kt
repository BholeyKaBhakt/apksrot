package io.github.bholeykabhakt.apksrot.helper

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.bholeykabhakt.apksrot.R
import io.github.bholeykabhakt.apksrot.download.FetchedApk
import io.github.bholeykabhakt.apksrot.ui.theme.ApkSrotTheme

/**
 * Serves Morphe Manager's "download original APK" requests: fetches the version Morphe names
 * from Google Play and hands the file back through a content URI Morphe may read.
 */
class HelperActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val request = MorpheRequest.from(intent)
        if (request == null) {
            Toast.makeText(this, R.string.helper_invalid_request, Toast.LENGTH_LONG).show()
            setResult(RESULT_CANCELED)
            finish()
            return
        }

        val viewModel: HelperViewModel by viewModels {
            viewModelFactory { initializer { HelperViewModel(application, request) } }
        }
        onBackPressedDispatcher.addCallback(this) { cancel(viewModel) }

        setContent {
            ApkSrotTheme {
                AppAccentTheme(request.appColor) {
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    val knownVersions by viewModel.knownVersions.collectAsStateWithLifecycle()
                    LaunchedEffect(state) {
                        (state as? HelperState.Done)?.let { deliver(it.apk) }
                    }
                    HelperScreen(
                        request = request,
                        state = state,
                        knownVersions = knownVersions,
                        onCancel = { cancel(viewModel) },
                        onRetry = viewModel::start,
                        onDownloadLatest = viewModel::downloadLatest,
                        onDownloadVersionCode = viewModel::downloadVersionCode,
                        onDownloadVersionCodes = viewModel::downloadVersionCodes,
                        onOpenWebsite = request.websiteUrl?.let { url -> { openWebsite(viewModel, url) } },
                    )
                }
            }
        }
    }

    private fun deliver(apk: FetchedApk) {
        val uri = FileProvider.getUriForFile(this, "$packageName.files", apk.file)
        val type = if (apk.isSplit) "application/zip" else "application/vnd.android.package-archive"
        val result = Intent()
            .setDataAndType(uri, type)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        setResult(RESULT_OK, result)
        finish()
    }

    private fun cancel(viewModel: HelperViewModel) {
        viewModel.cancel()
        setResult(RESULT_CANCELED)
        finish()
    }

    private fun openWebsite(viewModel: HelperViewModel, url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        } catch (_: ActivityNotFoundException) {
            return
        }
        cancel(viewModel)
    }
}
