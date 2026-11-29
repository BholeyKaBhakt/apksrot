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
        known: Map<String, List<Long>> = emptyMap(),
        deviceCode: Long? = null,
    ) = VersionPlan.decide(versionName, versionCodes, compatible, latestName, latestCode, known, deviceCode)

    @Test
    fun `the code for this device's ABI goes first, even before Play's latest`() {
        assertEquals(
            VersionPlan.Exact(listOf(102L, 100L, 103L, 101L), "1.54.0"),
            decide(versionCodes = listOf(101, 100, 103, 102), deviceCode = 102),
        )
    }

    @Test
    fun `a device code alone is tried`() {
        assertEquals(VersionPlan.Exact(listOf(99L), "1.54.0"), decide(latestName = "1.55.0", deviceCode = 99))
    }

    @Test
    fun `declared codes are tried, newest first`() {
        assertEquals(
            VersionPlan.Exact(listOf(95L, 93L), "1.54.0"),
            decide(versionCodes = listOf(93, 95, 93), latestName = "1.55.0"),
        )
    }

    @Test
    fun `play's latest code goes first when it is declared`() {
        assertEquals(VersionPlan.Exact(listOf(100L, 101L), "1.54.0"), decide(versionCodes = listOf(101, 100)))
    }

    @Test
    fun `latest is used when it is the requested version`() {
        assertEquals(VersionPlan.Latest, decide())
    }

    @Test
    fun `a known code serves an older version`() {
        assertEquals(
            VersionPlan.Exact(listOf(100L), "1.54.0"),
            decide(latestName = "1.55.0", latestCode = 101, known = mapOf("1.54.0" to listOf(100L))),
        )
    }

    @Test
    fun `a newer play version without a known code is a mismatch`() {
        assertEquals(VersionPlan.Mismatch(false), decide(latestName = "1.55.0", latestCode = 101))
        assertEquals(
            VersionPlan.Mismatch(true),
            decide(versionName = "1.53.0", known = mapOf("1.52.0" to listOf(90L))),
        )
    }

    @Test
    fun `any version takes latest when supported, else the newest supported version with a known code`() {
        assertEquals(VersionPlan.Latest, decide(versionName = null))
        assertEquals(VersionPlan.Latest, decide(versionName = null, compatible = emptyList(), latestName = "9.9"))
        assertEquals(VersionPlan.Mismatch(false), decide(versionName = null, latestName = "1.55.0"))
        assertEquals(
            VersionPlan.Exact(listOf(100L), "1.54.0"),
            decide(
                versionName = null,
                latestName = "1.55.0",
                known = mapOf("1.53.0" to listOf(98L), "1.54.0" to listOf(100L)),
            ),
        )
    }
}
