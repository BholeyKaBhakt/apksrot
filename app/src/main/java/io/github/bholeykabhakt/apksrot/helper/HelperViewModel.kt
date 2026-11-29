package io.github.bholeykabhakt.apksrot.helper

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aurora.gplayapi.PlayException
import io.github.bholeykabhakt.apksrot.R
import io.github.bholeykabhakt.apksrot.container
import io.github.bholeykabhakt.apksrot.download.ApkFetcher
import io.github.bholeykabhakt.apksrot.download.FetchRequest
import io.github.bholeykabhakt.apksrot.download.FetchStep
import io.github.bholeykabhakt.apksrot.download.FetchedApk
import io.github.bholeykabhakt.apksrot.play.FormFactor
import io.github.bholeykabhakt.apksrot.play.PlayApp
import io.github.bholeykabhakt.apksrot.play.PlayRepository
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

    /** @property canRetry False when trying again can't help, as for a paid app. */
    data class Failed(val message: String, val app: PlayApp?, val canRetry: Boolean = true) : HelperState

    data class Done(val apk: FetchedApk) : HelperState
}

class HelperViewModel(
    application: Application,
    val request: MorpheRequest,
) : AndroidViewModel(application) {

    private val container = application.container
    private val play: PlayRepository
    private val fetcher: ApkFetcher

    init {
        container.playFor(request.formFactor).let { (p, f) ->
            play = p
            fetcher = f
        }
    }

    private val _state = MutableStateFlow<HelperState>(HelperState.Loading)
    val state: StateFlow<HelperState> = _state.asStateFlow()

    private val _knownVersions = MutableStateFlow<Map<String, List<Long>>>(emptyMap())
    /** Versions with a known code, offered as quick picks in the version code dialog. */
    val knownVersions: StateFlow<Map<String, List<Long>>> = _knownVersions.asStateFlow()

    private var job: Job? = null
    private var app: PlayApp? = null

    init {
        start()
    }

    /** Reads Play's current version and fetches right away when it is the one Morphe wants. */
    fun start() = launch {
        _state.value = HelperState.Loading
        if (!request.formFactor.fetchable) {
            // No profile of that kind of device to reach Play as; Morphe's web link may still help
            _state.value = HelperState.Failed(
                getApplication<Application>().getString(
                    R.string.error_form_factor,
                    getApplication<Application>().getString(
                        if (request.formFactor == FormFactor.WEARABLE) R.string.form_factor_wearable else R.string.form_factor_automotive
                    ),
                ),
                null,
                canRetry = false,
            )
            return@launch
        }
        val minSdk = request.minSdk
        if (minSdk != null && Build.VERSION.SDK_INT < minSdk) {
            // Morphe would refuse the file after the download anyway
            _state.value = HelperState.Failed(
                getApplication<Application>().getString(R.string.error_min_sdk, minSdk, Build.VERSION.SDK_INT),
                null,
                canRetry = false,
            )
            return@launch
        }
        fetcher.pruneOutputs()
        val latest = play.details(request.packageName).also { app = it }
        if (!latest.isFree) {
            _state.value = HelperState.Failed(getApplication<Application>().getString(R.string.error_paid), latest, canRetry = false)
            return@launch
        }
        val known = knownCodes()
        _knownVersions.value = known
        val plan = VersionPlan.decide(
            versionName = request.versionName,
            versionCodes = request.versionCodes,
            compatibleVersionNames = request.compatibleVersionNames,
            latestVersionName = latest.versionName,
            latestVersionCode = latest.versionCode,
            knownCodes = known,
            deviceVersionCode = request.deviceVersionCode,
        )
        when (plan) {
            is VersionPlan.Exact -> fetchFirstAvailable(latest, plan.versionCodes, plan.versionName)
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

    /** Fetches the first of [versionCodes], all builds of [versionName], that Play serves. */
    fun downloadVersionCodes(versionCodes: List<Long>, versionName: String) {
        val latest = app ?: return
        launch { fetchFirstAvailable(latest, versionCodes, versionName) }
    }

    fun cancel() {
        job?.cancel()
    }

    /**
     * Codes seen for this app by version name, including the installed copy's. Those are phone
     * builds, so a request for a TV, watch or car build goes without them.
     */
    private suspend fun knownCodes(): Map<String, List<Long>> {
        if (request.formFactor != FormFactor.MOBILE) return emptyMap()
        container.installedApps.get(request.packageName)?.let {
            container.versionCodes.record(it.packageName, it.versionName, it.versionCode)
        }
        return container.versionCodes.of(request.packageName)
    }

    private suspend fun fetchFirstAvailable(latest: PlayApp, versionCodes: List<Long>, versionName: String?) {
        for (versionCode in versionCodes) {
            try {
                fetch(latest, versionCode, explainUnavailable = false, versionName = versionName)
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
    private suspend fun fetch(
        latest: PlayApp,
        versionCode: Long,
        explainUnavailable: Boolean = true,
        versionName: String? = null,
    ) {
        val label = when {
            versionCode == latest.versionCode -> latest.versionName
            versionName != null -> versionName
            else -> _knownVersions.value.entries.firstOrNull { versionCode in it.value }?.key
                ?: getApplication<Application>().getString(R.string.version_code_label, versionCode)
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
