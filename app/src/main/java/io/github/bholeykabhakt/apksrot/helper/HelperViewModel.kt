package io.github.bholeykabhakt.apksrot.helper

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aurora.gplayapi.PlayException
import io.github.bholeykabhakt.apksrot.R
import io.github.bholeykabhakt.apksrot.container
import io.github.bholeykabhakt.apksrot.download.FetchRequest
import io.github.bholeykabhakt.apksrot.download.FetchStep
import io.github.bholeykabhakt.apksrot.download.FetchedApk
import io.github.bholeykabhakt.apksrot.play.PlayApp
import io.github.bholeykabhakt.apksrot.play.UserFacingException
import io.github.bholeykabhakt.apksrot.play.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface HelperState {
    data object Loading : HelperState

    /** Play doesn't serve what was asked for; the user picks what to do. */
    data class Choose(
        val app: PlayApp,
        val latestIsCompatible: Boolean,
        /** True when declared version codes were tried and Play served none of them. */
        val codesUnavailable: Boolean,
    ) : HelperState

    data class Fetching(val app: PlayApp, val versionLabel: String, val step: FetchStep) : HelperState

    data class Failed(val message: String, val app: PlayApp?) : HelperState

    data class Done(val apk: FetchedApk) : HelperState
}

class HelperViewModel(
    application: Application,
    val request: MorpheRequest,
) : AndroidViewModel(application) {

    private val play = application.container.play
    private val fetcher = application.container.fetcher

    private val _state = MutableStateFlow<HelperState>(HelperState.Loading)
    val state: StateFlow<HelperState> = _state.asStateFlow()

    private var job: Job? = null
    private var app: PlayApp? = null

    init {
        start()
    }

    /** Reads Play's current version and fetches right away when it is the one Morphe wants. */
    fun start() = launch {
        _state.value = HelperState.Loading
        fetcher.pruneOutputs()
        val latest = play.details(request.packageName).also { app = it }
        val plan = VersionPlan.decide(
            versionName = request.versionName,
            versionCodes = request.versionCodes,
            compatibleVersionNames = request.compatibleVersionNames,
            latestVersionName = latest.versionName,
            latestVersionCode = latest.versionCode,
        )
        when (plan) {
            is VersionPlan.Exact -> fetchFirstAvailable(latest, plan.versionCodes)
            VersionPlan.Latest -> fetch(latest, latest.versionCode)
            is VersionPlan.Mismatch ->
                _state.value = HelperState.Choose(latest, plan.latestIsCompatible, codesUnavailable = false)
        }
    }

    fun downloadLatest() {
        val latest = app ?: return
        launch { fetch(latest, latest.versionCode) }
    }

    fun downloadVersionCode(versionCode: Long) {
        val latest = app ?: return
        launch { fetch(latest, versionCode) }
    }

    fun cancel() {
        job?.cancel()
    }

    private suspend fun fetchFirstAvailable(latest: PlayApp, versionCodes: List<Long>) {
        for (versionCode in versionCodes) {
            try {
                fetch(latest, versionCode, explainUnavailable = false)
                return
            } catch (exception: PlayException) {
                if (!exception.meansVersionUnavailable()) throw exception
            }
        }
        _state.value = HelperState.Choose(
            latest,
            latestIsCompatible = latest.versionName in request.compatibleVersionNames,
            codesUnavailable = true,
        )
    }

    /**
     * @param explainUnavailable Whether to turn Play's refusal of an older version code into a
     *   message naming that code, instead of the generic "not offered" Play answers with.
     */
    private suspend fun fetch(latest: PlayApp, versionCode: Long, explainUnavailable: Boolean = true) {
        val label = when {
            versionCode == latest.versionCode -> latest.versionName
            versionCode in request.versionCodes && request.versionName != null -> request.versionName
            else -> getApplication<Application>().getString(R.string.version_code_label, versionCode)
        }
        _state.value = HelperState.Fetching(latest, label, FetchStep.Resolving)
        val apk = try {
            fetcher.fetch(
                FetchRequest(
                    packageName = request.packageName,
                    versionCode = versionCode,
                    offerType = latest.offerType,
                    allowSplits = request.allowSplitArchive,
                )
            ) { step -> _state.value = HelperState.Fetching(latest, label, step) }
        } catch (exception: PlayException) {
            if (explainUnavailable && versionCode != latest.versionCode && exception.meansVersionUnavailable()) {
                throw UserFacingException(
                    getApplication<Application>().getString(R.string.error_version_unavailable, versionCode)
                )
            }
            throw exception
        }
        _state.value = HelperState.Done(apk)
    }

    private fun launch(block: suspend () -> Unit) {
        job?.cancel()
        job = viewModelScope.launch {
            try {
                block()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                _state.value = HelperState.Failed(exception.userMessage(getApplication()), app)
            }
        }
    }

    /** Play's answers when it simply doesn't serve that version code (any more). */
    private fun PlayException.meansVersionUnavailable() =
        this is PlayException.NotFound ||
            this is PlayException.NoFilesAvailable ||
            this is PlayException.AppNotSupported ||
            this is PlayException.Unknown
}
