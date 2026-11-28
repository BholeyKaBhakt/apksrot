package io.github.bholeykabhakt.apksrot.lookup

/**
 * A build of an app that a download site lists, with the version code Google Play knows it by.
 *
 * @property abis ABIs the build runs on, as the site names them ("arm64-v8a", "universal").
 *   Empty when the site doesn't say.
 * @property isBundle Whether it ships as a base APK with splits. Null when the site doesn't say.
 */
data class FoundBuild(
    val versionName: String,
    val versionCode: Long,
    val abis: List<String> = emptyList(),
    val isBundle: Boolean? = null,
) {
    /** Whether a device with [supportedAbis] can run this build, assuming yes when unknown. */
    fun runsOn(supportedAbis: List<String>): Boolean =
        abis.isEmpty() || abis.any { it in UNIVERSAL || it in supportedAbis }

    /**
     * Whether this build is [versionName]. Some sites tag extra Play tracks onto the name
     * ("21.45.90-BETA"), so an all-caps suffix still counts as the same version.
     */
    fun isVersion(versionName: String): Boolean =
        this.versionName == versionName || this.versionName.replace(SITE_SUFFIX, "") == versionName

    private companion object {
        val UNIVERSAL = setOf("universal", "noarch")
        val SITE_SUFFIX = Regex("-[A-Z]+$")
    }
}

/** What one page says: the package it's about, when it names one, and the builds it lists. */
data class PageBuilds(val packageName: String?, val builds: List<FoundBuild>) {
    companion object {
        val EMPTY = PageBuilds(null, emptyList())
    }
}

/**
 * Orders [builds] for picking: the version asked for first, then builds this device runs,
 * newest first within each.
 */
fun rankBuilds(builds: List<FoundBuild>, versionName: String?, supportedAbis: List<String>): List<FoundBuild> =
    builds.sortedWith(
        compareByDescending<FoundBuild> { versionName != null && it.isVersion(versionName) }
            .thenByDescending { it.runsOn(supportedAbis) }
            .thenByDescending { it.versionCode }
    )

/**
 * One build per version code, in first-seen order. A page can list a build twice, saying more
 * in one place than the other, so missing details are filled in from the later mentions.
 */
internal fun List<FoundBuild>.merged(): List<FoundBuild> =
    groupBy { it.versionCode }.values.map { same ->
        same.reduce { a, b -> a.copy(abis = a.abis.ifEmpty { b.abis }, isBundle = a.isBundle ?: b.isBundle) }
    }

/** ABI names as sites write them, longest first so "x86_64" isn't read as "x86". */
internal val ABI_PATTERN = Regex("""\b(arm64-v8a|armeabi-v7a|armeabi|x86_64|x86|universal|noarch)\b""")

/** The ABIs [text] names, in order and without repeats. */
internal fun abisIn(text: String): List<String> = ABI_PATTERN.findAll(text).map { it.value }.distinct().toList()
