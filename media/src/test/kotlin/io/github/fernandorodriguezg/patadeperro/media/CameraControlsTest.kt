package io.github.fernandorodriguezg.patadeperro.media

import kotlin.test.Test
import kotlin.test.assertEquals

class CameraControlsTest {
    @Test
    fun `offers only zoom levels that the camera has`() {
        assertEquals(listOf(0.5f, 1f, 2f, 5f), zoomPresets(0.5f..20f))
        assertEquals(listOf(1f, 2f), zoomPresets(1f..4f))
        assertEquals(listOf(1f), zoomPresets(1f..1f))
    }
}
