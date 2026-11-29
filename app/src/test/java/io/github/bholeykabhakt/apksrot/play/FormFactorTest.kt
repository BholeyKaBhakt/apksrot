package io.github.bholeykabhakt.apksrot.play

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FormFactorTest {
    @Test
    fun `Morphe's names map to form factors`() {
        assertEquals(FormFactor.TV, FormFactor.fromHelper("tv"))
        assertEquals(FormFactor.WEARABLE, FormFactor.fromHelper("wearable"))
        assertEquals(FormFactor.AUTOMOTIVE, FormFactor.fromHelper(" Automotive "))
        assertEquals(FormFactor.MOBILE, FormFactor.fromHelper("mobile"))
    }

    @Test
    fun `no or unknown form factor is a phone`() {
        assertEquals(FormFactor.MOBILE, FormFactor.fromHelper(null))
        assertEquals(FormFactor.MOBILE, FormFactor.fromHelper("fridge"))
    }

    @Test
    fun `phones and TVs can be fetched, watches and cars can't`() {
        assertTrue(FormFactor.MOBILE.fetchable)
        assertTrue(FormFactor.TV.fetchable)
        assertFalse(FormFactor.WEARABLE.fetchable)
        assertFalse(FormFactor.AUTOMOTIVE.fetchable)
    }
}
