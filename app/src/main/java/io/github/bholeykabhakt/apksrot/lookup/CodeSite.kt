package io.github.bholeykabhakt.apksrot.lookup

import java.net.URI

/** A download site whose pages state version codes, and how to read them. */
enum class CodeSite(val label: String, private val host: String) {
    APKMIRROR("APKMirror", "apkmirror.com") {
        override fun parse(url: String, html: String) = ApkMirrorPage.parse(url, html)
    },
    APKCUBE("APKCube", "apkcube.com") {
        override fun parse(url: String, html: String) = ApkCubePage.parse(url, html)
    };

    abstract fun parse(url: String, html: String): PageBuilds

    companion object {
        /** The site [url] is on, or null for any other page. */
        fun of(url: String): CodeSite? {
            val host = hostOf(url) ?: return null
            return entries.firstOrNull { host == it.host || host.endsWith(".${it.host}") }
        }

        internal fun hostOf(url: String): String? = runCatching { URI(url).host?.lowercase() }.getOrNull()
    }
}
