package io.github.bholeykabhakt.apksrot.data

import io.github.bholeykabhakt.apksrot.util.compareVersions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionCodesTest {
    @Test
    fun `keeps every code of a version name and ignores repeats`() {
        val history = emptyMap<String, Map<String, List<Long>>>()
            .with("com.a", "2.2.9", 2290052)
            .with("com.a", "2.2.9", 2290051)
            .with("com.a", "2.3.0", 2300052)
        assertEquals(mapOf("2.2.9" to listOf(2290052L, 2290051L), "2.3.0" to listOf(2300052L)), history["com.a"])
        assertSame(history, history.with("com.a", "2.3.0", 2300052))
    }

    @Test
    fun `skips blank names and missing codes`() {
        val empty = emptyMap<String, Map<String, List<Long>>>()
        assertSame(empty, empty.with("com.a", "", 1))
        assertSame(empty, empty.with("com.a", "1.0", 0))
    }

    @Test
    fun `drops the oldest names past the cap`() {
        var history: VersionCodeHistory = emptyMap()
        (1..5).forEach { history = history.with("com.a", "1.$it", it.toLong(), maxVersions = 3) }
        assertEquals(listOf("1.3", "1.4", "1.5"), history.getValue("com.a").keys.toList())
    }

    @Test
    fun `orders versions by their numbers`() {
        assertTrue(compareVersions("1.10", "1.9") > 0)
        assertTrue(compareVersions("1.54.0", "1.54") > 0)
        assertEquals(0, compareVersions("7.0.0", "7.0.0"))
        assertTrue(compareVersions("6.13.04", "6.12.18") > 0)
    }
}
