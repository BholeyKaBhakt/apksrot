package io.github.bholeykabhakt.apksrot.play

import com.aurora.gplayapi.device.DeviceProfile
import com.aurora.gplayapi.net.HttpEngine
import com.aurora.gplayapi.session.AnonymousSession
import com.aurora.gplayapi.session.DefaultPlaySessions
import com.aurora.gplayapi.session.PlaySession
import com.aurora.gplayapi.session.PlaySessions
import java.io.File
import java.util.Locale
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

/**
 * Anonymous Play sessions that outlive the process.
 *
 * gplayapi keeps a minted session only in memory, so every cold start (a helper request, a
 * background update check) would check in with Google again. This keeps the last session in
 * [file] and reuses it until it expires or no longer matches the device and locale. Minting
 * itself is left to [DefaultPlaySessions], pinned to anonymous mode: no account is ever used.
 */
class StoredPlaySessions(
    private val file: File,
    engine: HttpEngine,
    private val device: () -> DeviceProfile,
    private val locale: () -> Locale = Locale::getDefault,
    private val clock: () -> Long = System::currentTimeMillis,
) : PlaySessions {

    private val minting = DefaultPlaySessions(engine = engine, device = device, locale = locale)
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    @Volatile
    private var current: AnonymousSession? = null

    // One caller mints at a time, so a burst of requests on a cold start shares one checkin.
    override suspend fun session(): PlaySession = mutex.withLock {
        val device = device()
        val locale = locale()
        val known = current ?: read()
        if (known != null && known.isUsableFor(device, locale)) {
            current = known
            return known
        }
        val minted = minting.session() as AnonymousSession
        current = minted
        write(minted)
        minted
    }

    /** Forgets the stored session, so the next call checks in again. */
    fun invalidate() {
        current = null
        file.delete()
        minting.invalidateAnonymous()
    }

    private fun AnonymousSession.isUsableFor(device: DeviceProfile, locale: Locale) =
        this.device.fingerprint == device.fingerprint &&
            this.locale == locale &&
            clock() - mintedAtMillis in 0 until SESSION_TTL_MILLIS

    private fun read(): AnonymousSession? = runCatching {
        json.decodeFromString(AnonymousSession.serializer(), file.readText())
    }.getOrNull()

    private fun write(session: AnonymousSession) {
        runCatching {
            val temp = File(file.parentFile, "${file.name}.tmp")
            temp.writeText(json.encodeToString(AnonymousSession.serializer(), session))
            temp.renameTo(file)
        }
    }

    private companion object {
        // gplayapi drops its in-memory sessions after the same eight hours.
        const val SESSION_TTL_MILLIS = 8 * 60 * 60 * 1000L
    }
}
