package io.github.bholeykabhakt.apksrot.selfupdate

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** An ApkSrot release on GitHub that this device can install. */
@Serializable
data class AppRelease(
    /** The version name, the tag without its `v` (`1.2.0`, `1.3.0-beta.1`). */
    val version: String,
    /** The release notes, as GitHub Markdown. */
    val notes: String,
    val apkUrl: String,
    val apkSize: Long,
    /** The APK's SHA-256 as GitHub reports it, lowercase hex; null when GitHub left it out. */
    val sha256: String?,
    /** The `.sha256` file the release workflow publishes next to the APK. */
    val sha256Url: String?,
    val pageUrl: String,
)

@Serializable
internal data class GitHubRelease(
    @SerialName("tag_name") val tag: String,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @SerialName("html_url") val pageUrl: String = "",
    val assets: List<GitHubAsset> = emptyList(),
)

@Serializable
internal data class GitHubAsset(
    val name: String,
    val size: Long = 0,
    @SerialName("browser_download_url") val url: String,
    /** `sha256:<hex>`; GitHub reports it for assets uploaded since mid-2025. */
    val digest: String? = null,
)

internal val gitHubJson = Json { ignoreUnknownKeys = true }

/**
 * The newest release in [releases] that is newer than [current], or null. Pre-releases count only
 * when [includePrereleases]; a release without an `ApkSrot-*.apk` asset is skipped.
 */
internal fun newestRelease(releases: List<GitHubRelease>, current: String, includePrereleases: Boolean): AppRelease? {
    val installed = ReleaseVersion.parse(current) ?: return null
    return releases
        .asSequence()
        .filter { !it.draft && (includePrereleases || !it.prerelease) }
        .mapNotNull { release -> ReleaseVersion.parse(release.tag)?.let { it to release } }
        .filter { (version, _) -> version > installed }
        .sortedByDescending { (version, _) -> version }
        .firstNotNullOfOrNull { (_, release) -> release.toAppRelease() }
}

internal fun GitHubRelease.toAppRelease(): AppRelease? {
    val apk = assets.firstOrNull { it.name.startsWith("ApkSrot-") && it.name.endsWith(".apk") } ?: return null
    return AppRelease(
        version = tag.removePrefix("v"),
        notes = body.orEmpty(),
        apkUrl = apk.url,
        apkSize = apk.size,
        sha256 = apk.digest?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.lowercase(),
        sha256Url = assets.firstOrNull { it.name == "${apk.name}.sha256" }?.url,
        pageUrl = pageUrl,
    )
}

/**
 * A release version, `MAJOR.MINOR.PATCH` with an optional `-pre.release` suffix, ordered the way
 * semantic versioning orders them: `1.2.0-beta.2` < `1.2.0-beta.10` < `1.2.0` < `1.2.1`.
 */
internal data class ReleaseVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val prerelease: List<String> = emptyList(),
) : Comparable<ReleaseVersion> {
    val isPrerelease get() = prerelease.isNotEmpty()

    override fun compareTo(other: ReleaseVersion): Int {
        compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch }).let { if (it != 0) return it }
        if (prerelease.isEmpty() || other.prerelease.isEmpty()) return other.prerelease.size.sign() - prerelease.size.sign()
        for (i in 0 until minOf(prerelease.size, other.prerelease.size)) {
            val a = prerelease[i]
            val b = other.prerelease[i]
            val an = a.toIntOrNull()
            val bn = b.toIntOrNull()
            val order = when {
                an != null && bn != null -> an.compareTo(bn)
                an != null -> -1
                bn != null -> 1
                else -> a.compareTo(b)
            }
            if (order != 0) return order
        }
        return prerelease.size.compareTo(other.prerelease.size)
    }

    companion object {
        private val pattern = Regex("""^v?(\d+)\.(\d+)\.(\d+)(?:-([0-9A-Za-z.-]+))?$""")

        fun parse(text: String): ReleaseVersion? {
            val match = pattern.find(text.trim()) ?: return null
            val (major, minor, patch, pre) = match.destructured
            return ReleaseVersion(
                major.toIntOrNull() ?: return null,
                minor.toIntOrNull() ?: return null,
                patch.toIntOrNull() ?: return null,
                pre.split('.').filter { it.isNotEmpty() },
            )
        }

        private fun Int.sign() = if (this > 0) 1 else 0
    }
}

/**
 * The release notes as plain text: headings and bullets kept, Markdown emphasis and the
 * "Full changelog" link line dropped.
 */
fun releaseNotesText(markdown: String): String = markdown
    .lineSequence()
    .map { it.trimEnd() }
    .filterNot { it.contains("Full changelog", ignoreCase = true) }
    .map { line ->
        when {
            line.startsWith("#") -> line.trimStart('#').trim()
            line.startsWith("- ") || line.startsWith("* ") -> "• " + line.substring(2)
            else -> line
        }.replace("**", "").replace("`", "")
    }
    .joinToString("\n")
    .replace(Regex("\n{3,}"), "\n\n")
    .trim()
