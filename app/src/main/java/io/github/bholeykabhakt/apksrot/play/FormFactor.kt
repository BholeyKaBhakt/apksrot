package io.github.bholeykabhakt.apksrot.play

/**
 * The kind of device a build is for. Google Play lists TV, watch and car builds apart from the
 * phone build, sometimes under the same package name, and serves each only to that kind of
 * device.
 *
 * @property profileId The gplayapi-bundled profile ApkSrot reaches Play as for this kind of
 *   device, or null when it has none. A phone uses this device's own profile.
 */
enum class FormFactor(val profileId: String?) {
    MOBILE(null),
    TV("bravia_vu2"),
    WEARABLE(null),
    AUTOMOTIVE(null);

    /** Whether ApkSrot can get this kind of build from Play. */
    val fetchable: Boolean get() = this == MOBILE || profileId != null

    companion object {
        /**
         * The form factor Morphe Manager names in a helper request (`mobile`, `tv`, `wearable` or
         * `automotive`). Anything else, including no value from an older Morphe, is a phone.
         */
        fun fromHelper(value: String?): FormFactor = when (value?.trim()?.lowercase()) {
            "tv" -> TV
            "wearable" -> WEARABLE
            "automotive" -> AUTOMOTIVE
            else -> MOBILE
        }
    }
}
