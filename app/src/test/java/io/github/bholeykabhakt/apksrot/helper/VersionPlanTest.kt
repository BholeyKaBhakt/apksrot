package io.github.bholeykabhakt.apksrot.helper

import org.junit.Assert.assertEquals
import org.junit.Test

class VersionPlanTest {
    private fun decide(
        versionName: String? = "1.54.0",
        versionCodes: List<Long> = emptyList(),
        compatible: List<String> = listOf("1.53.0", "1.54.0"),
        latestName: String = "1.54.0",
        latestCode: Long = 100,
    ) = VersionPlan.decide(versionName, versionCodes, compatible, latestName, latestCode)

    @Test
    fun `declared codes are tried, newest first`() {
        assertEquals(VersionPlan.Exact(listOf(95L, 93L)), decide(versionCodes = listOf(93, 95, 93), latestName = "1.55.0"))
    }

    @Test
    fun `play's latest code goes first when it is declared`() {
        assertEquals(VersionPlan.Exact(listOf(100L, 101L)), decide(versionCodes = listOf(101, 100)))
    }

    @Test
    fun `latest is used when it is the requested version`() {
        assertEquals(VersionPlan.Latest, decide())
    }

    @Test
    fun `a newer play version is a mismatch, noting whether the patches support it`() {
        assertEquals(VersionPlan.Mismatch(false), decide(latestName = "1.55.0", latestCode = 101))
        assertEquals(
            VersionPlan.Mismatch(true),
            decide(versionName = "1.53.0", compatible = listOf("1.53.0", "1.54.0")),
        )
    }

    @Test
    fun `any version accepts latest when the patches support it or list nothing`() {
        assertEquals(VersionPlan.Latest, decide(versionName = null))
        assertEquals(VersionPlan.Latest, decide(versionName = null, compatible = emptyList(), latestName = "9.9"))
        assertEquals(VersionPlan.Mismatch(false), decide(versionName = null, latestName = "1.55.0"))
    }
}
