package io.github.fernandorodriguezg.patadeperro.media

import kotlin.test.Test
import kotlin.test.assertEquals

class DeviceRotationTest {
    @Test
    fun `counts in the opposite direction of the sensor`() {
        val expected = mapOf(0 to 0, 10 to 0, 350 to 0, 90 to 270, 180 to 180, 270 to 90, 359 to 0)
        for ((tilt, rotation) in expected) {
            assertEquals(rotation, nextRotation(current = null, tilt), "tilt $tilt")
        }
    }

    @Test
    fun `does not change while the device is held diagonally`() {
        assertEquals(0, nextRotation(current = 0, tilt = 50))
        assertEquals(270, nextRotation(current = 0, tilt = 65))
        assertEquals(270, nextRotation(current = 270, tilt = 40))
        assertEquals(0, nextRotation(current = 270, tilt = 330))
    }
}
