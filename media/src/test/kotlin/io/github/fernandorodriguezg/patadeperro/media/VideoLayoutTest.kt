package io.github.fernandorodriguezg.patadeperro.media

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VideoLayoutTest {
    private val portrait = VideoSize(1080, 1920)

    @Test
    fun `fills an output of the same shape`() {
        assertEquals(
            listOf(-1f to -1f, 1f to -1f, -1f to 1f, 1f to 1f),
            corners(portrait, rotation = 0, output = VideoSize(540, 960)),
        )
    }

    @Test
    fun `turns the picture back when the screen turns`() {
        // The bottom left corner of the picture moves counterclockwise around the screen.
        val landscape = VideoSize(1920, 1080)
        assertEquals(1f to -1f, corners(portrait, rotation = 90, output = landscape).first())
        assertEquals(1f to 1f, corners(portrait, rotation = 180, output = portrait).first())
        assertEquals(-1f to 1f, corners(portrait, rotation = 270, output = landscape).first())
    }

    @Test
    fun `never crops or stretches`() {
        // Half the width stays free on the almost square inner screen of a foldable.
        assertEquals(0.5f to 1f, corners(VideoSize(1000, 2000), rotation = 0, output = VideoSize(2000, 2000)).last())
        assertEquals(1f to 0.5f, corners(VideoSize(2000, 1000), rotation = 0, output = VideoSize(2000, 2000)).last())
    }

    @Test
    fun `detects sensors that are mounted sideways`() {
        val upright = FloatArray(16).also { it[0] = 1f; it[5] = -1f }
        val sideways = FloatArray(16).also { it[1] = -1f; it[4] = 1f }
        assertFalse(isSideways(upright))
        assertTrue(isSideways(sideways))
    }

    private fun corners(input: VideoSize, rotation: Int, output: VideoSize) =
        quadPositions(input, rotation, output).toList().chunked(2) { (x, y) -> x to y }
}
