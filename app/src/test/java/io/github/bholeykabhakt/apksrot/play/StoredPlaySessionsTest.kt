package io.github.bholeykabhakt.apksrot.play

import com.aurora.gplayapi.device.DeviceRegistry
import com.aurora.gplayapi.net.HttpEngine
import com.aurora.gplayapi.session.AnonymousSession
import java.io.File
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StoredPlaySessionsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val device = DeviceRegistry.default
    private val now = 1_000_000_000_000L
    private var requests = 0
    private lateinit var file: File

    // Counts requests and fails them, so a test can tell a reuse from an attempted checkin.
    private val offline = HttpEngine {
        requests++
        throw IOException("offline")
    }

    @Before
    fun setUp() {
        file = File(folder.root, "session.json")
    }

    private fun stored(locale: Locale = Locale.US, mintedAt: Long = now - 60_000) = AnonymousSession(
        device = device,
        locale = locale,
        gsfId = "1234",
        deviceConfigToken = "token",
        checkinConsistencyToken = "consistency",
        mintedAtMillis = mintedAt,
    ).also { file.writeText(Json.encodeToString(AnonymousSession.serializer(), it)) }

    private fun sessions(locale: Locale = Locale.US) =
        StoredPlaySessions(file, offline, device = { device }, locale = { locale }, clock = { now })

    @Test
    fun `reuses a stored session without checking in`() = runTest {
        val saved = stored()
        assertEquals(saved, sessions().session())
        assertEquals(0, requests)
    }

    @Test
    fun `checks in again once the stored session expired`() = runTest {
        stored(mintedAt = now - 9 * 60 * 60 * 1000L)
        val failure = runCatching { sessions().session() }.exceptionOrNull()
        assertTrue(failure is IOException)
        assertTrue(requests > 0)
    }

    @Test
    fun `checks in again when the locale changed`() = runTest {
        stored(locale = Locale.US)
        runCatching { sessions(locale = Locale.GERMANY).session() }
        assertTrue(requests > 0)
    }

    @Test
    fun `invalidate forgets the stored session`() = runTest {
        stored()
        val sessions = sessions()
        sessions.session()
        sessions.invalidate()
        assertFalse(file.exists())
        runCatching { sessions.session() }
        assertTrue(requests > 0)
    }
}
