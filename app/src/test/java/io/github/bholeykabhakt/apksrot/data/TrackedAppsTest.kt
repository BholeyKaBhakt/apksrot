package io.github.bholeykabhakt.apksrot.data

import io.github.bholeykabhakt.apksrot.play.PlayApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackedAppsTest {
    private val now = 1_000L

    @Test
    fun `fresh details update the snapshot and keep the announced version`() {
        val tracked = listOf(TrackedApp("com.a", name = "Old", playVersionCode = 10, notifiedVersionCode = 10))
        val merged = mergePlayDetails(
            tracked,
            listOf(
                PlayApp(
                    "com.a", "App A", developer = "Dev", versionName = "1.1", versionCode = 11, iconUrl = "icon",
                    size = 2048, updatedOn = "Nov 24, 2026",
                ),
            ),
            checked = setOf("com.a"),
            now = now,
        ).single()

        assertEquals("App A", merged.name)
        assertEquals("Dev", merged.developer)
        assertEquals(11L, merged.playVersionCode)
        assertEquals(2048L, merged.playSize)
        assertEquals("Nov 24, 2026", merged.playUpdatedOn)
        assertEquals(10L, merged.notifiedVersionCode)
        assertEquals(now, merged.checkedAt)
        assertTrue(merged.onPlay)
    }

    @Test
    fun `the first check doesn't count the current version as new`() {
        val merged = mergePlayDetails(
            listOf(TrackedApp("com.a")),
            listOf(PlayApp("com.a", "App A", versionCode = 11)),
            checked = setOf("com.a"),
            now = now,
        ).single()
        assertEquals(11L, merged.notifiedVersionCode)
    }

    @Test
    fun `an app play didn't return is marked as not on play, unasked ones are left alone`() {
        val merged = mergePlayDetails(
            listOf(TrackedApp("com.sideloaded"), TrackedApp("com.other", checkedAt = 5)),
            details = emptyList(),
            checked = setOf("com.sideloaded"),
            now = now,
        )
        assertFalse(merged[0].onPlay)
        assertEquals(now, merged[0].checkedAt)
        assertEquals(TrackedApp("com.other", checkedAt = 5), merged[1])
    }

    @Test
    fun `an update is a higher version code than the installed one`() {
        val app = TrackedApp("com.a", playVersionCode = 101)
        assertTrue(app.hasUpdate(100))
        assertFalse(app.hasUpdate(101))
        assertFalse(app.hasUpdate(null))
    }
}
