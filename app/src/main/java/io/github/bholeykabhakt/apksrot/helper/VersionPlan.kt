package io.github.bholeykabhakt.apksrot.helper

/**
 * What to fetch for a Morphe request, given the version Google Play currently serves.
 *
 * Play has no version list: it reports only its latest version, and serves an older one only
 * to a caller who already knows that version's code. So a request is served exactly when the
 * patches declare build codes, or when Play's latest is the version asked for. Anything else
 * goes back to the user.
 */
sealed interface VersionPlan {
    /** Try these codes in order; the first one Play serves wins. */
    data class Exact(val versionCodes: List<Long>) : VersionPlan

    /** Play's latest version is what was asked for, or acceptable when any version will do. */
    data object Latest : VersionPlan

    /**
     * Play's latest version is not the one asked for.
     *
     * @property latestIsCompatible Whether the patches list Play's latest version as well.
     */
    data class Mismatch(val latestIsCompatible: Boolean) : VersionPlan

    companion object {
        fun decide(
            versionName: String?,
            versionCodes: List<Long>,
            compatibleVersionNames: List<String>,
            latestVersionName: String,
            latestVersionCode: Long,
        ): VersionPlan {
            val latestIsCompatible = latestVersionName in compatibleVersionNames
            return when {
                // Declared codes are authoritative; Play's latest goes first when it is one of them.
                versionCodes.isNotEmpty() -> Exact(
                    versionCodes.distinct().sortedWith(
                        compareByDescending<Long> { it == latestVersionCode }.thenByDescending { it }
                    )
                )
                versionName == null ->
                    if (compatibleVersionNames.isEmpty() || latestIsCompatible) Latest else Mismatch(false)
                versionName == latestVersionName -> Latest
                else -> Mismatch(latestIsCompatible)
            }
        }
    }
}
