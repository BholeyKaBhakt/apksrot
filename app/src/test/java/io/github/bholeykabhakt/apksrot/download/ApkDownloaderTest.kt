package io.github.bholeykabhakt.apksrot.download

import com.aurora.gplayapi.model.AppFile
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ApkDownloaderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val downloader = ApkDownloader(OkHttpClient(), attempts = 2)
    private val base = ByteArray(700_000) { (it % 251).toByte() }
    private val split = ByteArray(40_000) { (it % 13).toByte() }

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.close()

    private fun sha256(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun appFile(name: String, bytes: ByteArray, type: AppFile.Type, sha256: String = sha256(bytes)) =
        AppFile(name = name, url = server.url("/$name").toString(), size = bytes.size.toLong(), type = type, sha256 = sha256)

    private fun serve(bytes: ByteArray) =
        server.enqueue(MockResponse.Builder().body(okio.Buffer().write(bytes)).build())

    @Test
    fun `downloads every file and reports progress up to the total`() = runTest {
        serve(base)
        serve(split)
        val progress = mutableListOf<DownloadProgress>()
        val files = downloader.download(
            listOf(appFile("base.apk", base, AppFile.Type.BASE), appFile("config.en.apk", split, AppFile.Type.SPLIT)),
            File(folder.root, "work"),
        ) { progress += it }

        assertArrayEquals(base, files[0].readBytes())
        assertArrayEquals(split, files[1].readBytes())
        assertEquals(DownloadProgress(740_000, 740_000), progress.last())
        assertTrue(progress.zipWithNext().all { (a, b) -> a.downloadedBytes <= b.downloadedBytes })
    }

    @Test
    fun `retries a file whose hash doesn't match, then gives up`() = runTest {
        repeat(2) { serve(split) }
        val wrong = appFile("config.en.apk", split, AppFile.Type.SPLIT, sha256 = "00".repeat(32))
        val failure = runCatching { downloader.download(listOf(wrong), File(folder.root, "work")) }.exceptionOrNull()

        assertTrue(failure is HashMismatchException)
        assertEquals(2, server.requestCount)
        assertTrue(!File(folder.root, "work/config.en.apk").exists())
    }

    @Test
    fun `keeps a file that is already downloaded`() = runTest {
        val work = File(folder.root, "work").apply { mkdirs() }
        File(work, "base.apk").writeBytes(base)
        val files = downloader.download(listOf(appFile("base.apk", base, AppFile.Type.BASE)), work)

        assertEquals(0, server.requestCount)
        assertArrayEquals(base, files.single().readBytes())
    }

    @Test
    fun `recovers when the first attempt fails`() = runTest {
        server.enqueue(MockResponse.Builder().code(503).build())
        serve(split)
        val files = downloader.download(listOf(appFile("config.en.apk", split, AppFile.Type.SPLIT)), File(folder.root, "work"))

        assertArrayEquals(split, files.single().readBytes())
        assertEquals(2, server.requestCount)
    }
}
