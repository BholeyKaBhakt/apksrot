package io.github.bholeykabhakt.apksrot.lookup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FoundBuildTest {
    private val arm64 = listOf("arm64-v8a", "armeabi-v7a", "armeabi")

    @Test
    fun `a site's track suffix still names the same version`() {
        assertTrue(FoundBuild("21.45.90-BETA", 1).isVersion("21.45.90"))
        assertTrue(FoundBuild("1.54.0-play", 1).isVersion("1.54.0-play"))
        assertFalse(FoundBuild("1.54.0-play", 1).isVersion("1.54.0"))
        assertFalse(FoundBuild("21.45.9", 1).isVersion("21.45.90"))
    }

    @Test
    fun `builds for other ABIs don't run here, unknown and universal ones do`() {
        assertTrue(FoundBuild("1", 1).runsOn(arm64))
        assertTrue(FoundBuild("1", 1, listOf("universal")).runsOn(arm64))
        assertTrue(FoundBuild("1", 1, listOf("armeabi-v7a")).runsOn(arm64))
        assertFalse(FoundBuild("1", 1, listOf("x86", "x86_64")).runsOn(arm64))
    }

    @Test
    fun `the version asked for comes first, then builds that run here, newest first`() {
        val builds = listOf(
            FoundBuild("3.6.6", 306061),
            FoundBuild("3.6.4", 306041, listOf("x86")),
            FoundBuild("3.6.4", 306042, listOf("arm64-v8a")),
            FoundBuild("3.6.5", 306051, listOf("x86")),
        )

        assertEquals(
            listOf(306042L, 306041L, 306061L, 306051L),
            rankBuilds(builds, "3.6.4", arm64).map { it.versionCode },
        )
        assertEquals(listOf(306061L, 306042L, 306051L, 306041L), rankBuilds(builds, null, arm64).map { it.versionCode })
    }

    @Test
    fun `x86_64 is not read as x86`() {
        assertEquals(listOf("x86_64"), abisIn("x86_64 nodpi"))
        assertEquals(listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64"), abisIn("arm64-v8a + armeabi-v7a + x86 + x86_64"))
    }
}
