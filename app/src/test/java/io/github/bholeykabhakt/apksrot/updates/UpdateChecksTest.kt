package io.github.bholeykabhakt.apksrot.updates

import io.github.bholeykabhakt.apksrot.data.TrackedApp
import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateChecksTest {
    @Test
    fun `only versions newer than the last announced one are new`() {
        val apps = listOf(
            TrackedApp("a", playVersionCode = 101, notifiedVersionCode = 100),
            TrackedApp("b", playVersionCode = 100, notifiedVersionCode = 100),
            TrackedApp("c", playVersionCode = 0, notifiedVersionCode = 0),
            TrackedApp("d", playVersionCode = 99, notifiedVersionCode = 100),
        )
        assertEquals(listOf("a"), UpdateChecks.newVersions(apps).map { it.packageName })
    }
}
