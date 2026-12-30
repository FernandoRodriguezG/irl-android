package io.github.fernandorodriguezg.patadeperro.media

import kotlin.test.Test
import kotlin.test.assertEquals

class VideoSizeTest {
    private val fullHd = VideoSize(1920, 1080)

    @Test
    fun `prefers the largest widescreen size within the limit`() {
        val sizes = listOf(VideoSize(4000, 3000), VideoSize(3840, 2160), VideoSize(1440, 1080), VideoSize(1280, 720))
        assertEquals(fullHd, chooseCaptureSize(sizes + fullHd, fullHd))
        assertEquals(VideoSize(1280, 720), chooseCaptureSize(sizes, fullHd))
    }

    @Test
    fun `accepts any shape if there is no widescreen size`() {
        assertEquals(VideoSize(640, 480), chooseCaptureSize(listOf(VideoSize(640, 480), VideoSize(320, 240)), fullHd))
        assertEquals(VideoSize(4000, 3000), chooseCaptureSize(listOf(VideoSize(4000, 3000)), fullHd))
    }

    @Test
    fun `prefers a steady frame rate`() {
        assertEquals(30..30, chooseFpsRange(listOf(15..30, 30..30, 30..60), 30))
        assertEquals(24..30, chooseFpsRange(listOf(15..30, 24..30, 60..60), 30))
        assertEquals(24..60, chooseFpsRange(listOf(15..60, 24..60), 30))
        assertEquals(15..15, chooseFpsRange(listOf(15..15), 30))
        assertEquals(30..30, chooseFpsRange(listOf(15..30, 30..30), 60))
    }

    @Test
    fun `leaves out frame rates that the size cannot reach`() {
        val ranges = listOf(30..30, 30..60, 60..60)
        assertEquals(listOf(30..30), possibleFpsRanges(ranges, frameDuration = 33_333_333))
        assertEquals(ranges, possibleFpsRanges(ranges, frameDuration = 16_666_667))
        assertEquals(ranges, possibleFpsRanges(ranges, frameDuration = 0))
        assertEquals(ranges, possibleFpsRanges(ranges, frameDuration = 1_000_000_000))
    }
}
