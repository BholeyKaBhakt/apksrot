package io.github.bholeykabhakt.apksrot.helper

import io.github.bholeykabhakt.apksrot.util.compareVersions

/**
 * What to fetch for a Morphe request, given the version Google Play currently serves.
 *
 * Play has no version list: it reports only its latest version, and serves an older one only
 * to a caller who already knows that version's code. So a request is served exactly when a
 * code is known for it, from the patches or from what ApkSrot has seen, or when Play's latest
 * is the version asked for. Anything else goes back to the user.
 */
sealed interface VersionPlan {
    /**
     * Try these codes in order; the first one Play serves wins.
     *
     * @property versionName The version the codes build, when known.
     */
    data class Exact(val versionCodes: List<Long>, val versionName: String? = null) : VersionPlan

    /** Play's latest version is what was asked for, or acceptable when any version will do. */
    data object Latest : VersionPlan

    /**
     * Play's latest version is not the one asked for, and no code is known for that one.
     *
     * @property latestIsCompatible Whether the patches list Play's latest version as well.
     */
    data class Mismatch(val latestIsCompatible: Boolean) : VersionPlan

    companion object {
        /**
         * @param versionCodes Codes the patches declare for [versionName].
         * @param deviceVersionCode The declared code for this device's ABI, when Morphe names it.
         * @param knownCodes Codes ApkSrot has seen, by version name.
         */
        fun decide(
            versionName: String?,
            versionCodes: List<Long>,
            compatibleVersionNames: List<String>,
            latestVersionName: String,
            latestVersionCode: Long,
            knownCodes: Map<String, List<Long>> = emptyMap(),
            deviceVersionCode: Long? = null,
        ): VersionPlan {
            val latestIsCompatible = latestVersionName in compatibleVersionNames
            val declared = listOfNotNull(deviceVersionCode) + versionCodes
            return when {
                // Declared codes are authoritative. The build for this device's ABI goes first,
                // then Play's latest when it is one of them, then the newest.
                declared.isNotEmpty() -> Exact(
                    declared.distinct().sortedWith(
                        compareByDescending<Long> { it == deviceVersionCode }
                            .thenByDescending { it == latestVersionCode }
                            .thenByDescending { it }
                    ),
                    versionName,
                )
                versionName == null -> when {
                    compatibleVersionNames.isEmpty() || latestIsCompatible -> Latest
                    else -> newestKnown(compatibleVersionNames, knownCodes) ?: Mismatch(false)
                }
                versionName == latestVersionName -> Latest
                !knownCodes[versionName].isNullOrEmpty() ->
                    Exact(knownCodes.getValue(versionName).distinct().sortedDescending(), versionName)
                else -> Mismatch(latestIsCompatible)
            }
        }

        /** The newest of [versions] ApkSrot knows a code for. */
        private fun newestKnown(versions: List<String>, knownCodes: Map<String, List<Long>>): Exact? =
            versions.filter { !knownCodes[it].isNullOrEmpty() }
                .maxWithOrNull(::compareVersions)
                ?.let { name -> Exact(knownCodes.getValue(name).distinct().sortedDescending(), name) }
    }
}
