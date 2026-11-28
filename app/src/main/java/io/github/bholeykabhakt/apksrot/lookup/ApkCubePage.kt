package io.github.bholeykabhakt.apksrot.lookup

import java.net.URI
import java.net.URLEncoder
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode

/**
 * Reads version codes off APKCube pages, which are Next.js pages under
 * `apkcube.com/<slug>/<package>/...`.
 *
 * - A page loaded in full carries its builds as JSON in the Next.js payload
 *   (`{"versionName":"21.45.82","versionCode":1561310996,"arch":"arm64-v8a",...}`).
 * - A page reached by navigating inside the site has no payload, so the rendered text is read
 *   as well: a version followed by a monospace "(1561310996)" or "build 1561310996", with the
 *   ABI nearby.
 */
object ApkCubePage {

    fun parse(url: String, html: String): PageBuilds {
        val document = Jsoup.parse(html, url)
        val payload = nextPayload(html)
        val payloadPackage = PAYLOAD_PACKAGE.find(payload)?.groupValues?.get(1)
        val packageName = packageName(url) ?: payloadPackage
        // Moving around inside the site keeps the first page's payload, which may be another app's
        val fromPayload = if (payloadPackage == null || payloadPackage == packageName) payloadBuilds(payload) else emptyList()
        return PageBuilds(packageName, (fromPayload + renderedBuilds(document)).merged())
    }

    /** APKCube's search for [packageName], which goes straight to the app's page when it has it. */
    fun searchUrl(packageName: String): String = "https://apkcube.com/search?q=" + URLEncoder.encode(packageName, "UTF-8")

    /** The path segments of [url], such as `[<slug>, <package>, old-versions]`. */
    fun segments(url: String): List<String> =
        runCatching { URI(url).path }.getOrNull()?.split('/')?.filter { it.isNotEmpty() }.orEmpty()

    /** The app's own path in a link on the page, `/<slug>/<package>`, for pages that only link to it. */
    fun appLink(html: String, packageName: String): String? =
        Regex("""href="(/[\w-]+/${Regex.escape(packageName)})(?:/[\w-]*)?"""").find(html)?.groupValues?.get(1)

    private fun packageName(url: String): String? {
        val segments = runCatching { URI(url).path }.getOrNull()?.split('/')?.filter { it.isNotEmpty() } ?: return null
        return segments.getOrNull(1)?.takeIf { PACKAGE_NAME.matches(it) }
    }

    /**
     * The Next.js payload: the strings the page pushes through `self.__next_f.push([1,"..."])`,
     * decoded and joined. Scanned by hand, since a regex over a long escaped string can exhaust
     * the stack.
     */
    internal fun nextPayload(html: String): String = buildString {
        var from = 0
        while (true) {
            val start = html.indexOf(PUSH, from).takeIf { it >= 0 } ?: break
            var i = start + PUSH.length
            while (i < html.length && html[i] != '"') i += if (html[i] == '\\') 2 else 1
            val literal = html.substring(start + PUSH.length - 1, (i + 1).coerceAtMost(html.length))
            runCatching { json.decodeFromString<String>(literal) }.onSuccess(::append)
            from = i + 1
        }
    }

    private fun payloadBuilds(payload: String): List<FoundBuild> =
        PAYLOAD_BUILD.findAll(payload).mapNotNull { match ->
            runCatching { json.decodeFromString<CubeApk>(match.value) }.getOrNull()
        }.filter { it.versionName.isNotBlank() && it.versionCode > 0 }.map { apk ->
            FoundBuild(
                versionName = apk.versionName,
                versionCode = apk.versionCode,
                abis = apk.arch?.let(::abisIn).orEmpty(),
                isBundle = apk.format?.let { it.equals("apks", true) || it.equals("xapk", true) || it.equals("apkm", true) },
            )
        }.toList()

    /** Builds in the rendered page: a version, then its code in the next element. */
    private fun renderedBuilds(document: Document): List<FoundBuild> =
        document.body().select("span").mapNotNull { codeElement ->
            val text = codeElement.ownText().trim()
            // Codes are set in monospace, which keeps counts like a rating's "(2300)" out
            if (!codeElement.hasClass("font-mono") && !text.startsWith("build")) return@mapNotNull null
            val code = RENDERED_CODE.matchEntire(text)?.groupValues?.get(1)?.toLongOrNull()
                ?: return@mapNotNull null
            // The version is the nearest text before the code: loose text after the app's name
            // ("<bdi>YouTube</bdi> 21.45.82 <span>(1561310996)</span>"), or an element of its own
            val before = generateSequence(codeElement.previousSibling()) { it.previousSibling() }
                .map { node -> (node as? TextNode)?.text() ?: (node as? Element)?.text().orEmpty() }
                .firstOrNull { it.isNotBlank() }
            val versionName = before?.trim()?.substringAfterLast(' ')
                ?.takeIf { VERSION_NAME.matches(it) } ?: return@mapNotNull null
            val context = surroundings(codeElement)
            FoundBuild(
                versionName = versionName,
                versionCode = code,
                abis = renderedAbis(context),
                isBundle = when {
                    BUNDLE_FORMAT.containsMatchIn(context) -> true
                    APK_FORMAT.containsMatchIn(context) -> false
                    else -> null
                },
            )
        }

    /** Text of the closest ancestor that also states an ABI, or of the nearest few levels. */
    private fun surroundings(element: Element): String {
        var current: Element = element
        repeat(4) {
            val parent = current.parent() ?: return spacedText(current)
            current = parent
            val text = spacedText(current)
            if (renderedAbis(text).isNotEmpty()) return text
        }
        return spacedText(current)
    }

    /** [element]'s text with every element's own text apart, so badges don't run into words. */
    private fun spacedText(element: Element): String =
        element.allElements.joinToString(" ") { it.ownText() }

    /** ABIs as APKCube writes them, in words ("64-bit ARM") or by name ("arm64-v8a"). */
    private fun renderedAbis(text: String): List<String> = buildList {
        addAll(abisIn(text))
        if ("64-bit ARM" in text) add("arm64-v8a")
        if ("32-bit ARM" in text) add("armeabi-v7a")
        if ("64-bit x86" in text) add("x86_64")
        if ("32-bit x86" in text) add("x86")
    }.distinct()

    @Serializable
    private data class CubeApk(
        val versionName: String = "",
        val versionCode: Long = 0,
        val arch: String? = null,
        val format: String? = null,
    )

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private const val PUSH = "self.__next_f.push([1,\""
    private val PACKAGE_NAME = Regex("""[A-Za-z][\w]*(\.[A-Za-z0-9_]+)+""")
    private val PAYLOAD_PACKAGE = Regex(""""packageName":"([A-Za-z][\w.]*)"""")
    private val PAYLOAD_BUILD = Regex("""\{"apkId":[^{}]*\}""")
    private val RENDERED_CODE = Regex("""(?:\(|build\s+)(\d{1,19})\)?""")
    private val VERSION_NAME = Regex("""\d[\w.+-]*""")
    // Badges are lowercase in the page and uppercased by its styles
    private val BUNDLE_FORMAT = Regex("""\b(APKS|XAPK|APKM)\b""", RegexOption.IGNORE_CASE)
    private val APK_FORMAT = Regex("""\bAPK\b""", RegexOption.IGNORE_CASE)
}
