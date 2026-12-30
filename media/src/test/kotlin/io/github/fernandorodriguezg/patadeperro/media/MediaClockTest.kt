package io.github.fernandorodriguezg.patadeperro.media

import kotlin.test.Test
import kotlin.test.assertEquals

class MediaClockTest {
    private val second = 1_000_000_000L

    @Test
    fun `converts only times of the boot clock`() {
        // The phone was asleep for 1000 seconds. The frame is 50 ms old.
        val monotonicNow = 500 * second
        val bootNow = 1500 * second
        val age = second / 20
        assertEquals(monotonicNow - age, toMonotonicTime(bootNow - age, monotonicNow, bootNow))
        assertEquals(monotonicNow - age, toMonotonicTime(monotonicNow - age, monotonicNow, bootNow))
    }

    @Test
    fun `times audio with what the microphone reports`() {
        val clock = AudioClock(sampleRate = 1000)
        assertEquals(10 * second, clock.next(100, now = 11 * second, stampSamples = 500, stampTime = 21 * second / 2))
        // The microphone runs a bit slow, which moves the next block.
        val late = 21 * second / 2 + 1_000_000
        assertEquals(10 * second + 101_000_000, clock.next(100, 11 * second, stampSamples = 500, stampTime = late))
    }

    @Test
    fun `counts samples if the microphone reports nothing or nonsense`() {
        val clock = AudioClock(sampleRate = 1000)
        assertEquals(10 * second, clock.next(1000, now = 11 * second, stampSamples = null, stampTime = null))
        assertEquals(11 * second, clock.next(1000, now = 13 * second, stampSamples = 0, stampTime = 900 * second))
    }

    @Test
    fun `corrects backwards in small steps`() {
        val clock = AudioClock(sampleRate = 1000)
        // Blocks of 20 ms. From the second one on, the microphone reports that all was 50 ms earlier.
        val times = List(10) {
            val reported = if (it == 0) 10 * second else 10 * second - 50_000_000
            clock.next(20, now = 10 * second, stampSamples = 0, stampTime = reported)
        }
        // RTMP counts in milliseconds, so blocks that are closer together would get the same time.
        assertEquals(10_000_000, times.zipWithNext { a, b -> b - a }.min())
        assertEquals(10 * second - 50_000_000 + 9 * 20_000_000, times.last())
    }
}
