package io.github.fernandorodriguezg.patadeperro.protocol

import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AdaptiveBitrateTest {
    private val speeds = AdaptiveBitrate.Speed.entries

    /** A connection where packets wait in a queue if they are too many. */
    private class Link(val adaptive: AdaptiveBitrate, var capacity: Int) {
        private var queuedBits = 0.0

        /** Returns the average bitrate, without the first half. */
        fun run(seconds: Int): Int {
            val steps = List(seconds * 5) {
                queuedBits = max(0.0, queuedBits + (adaptive.bitrate - capacity) * 0.2)
                val roundTrip = 0.04 + queuedBits / capacity
                val inFlight = (adaptive.bitrate * roundTrip / 8 / 1316).toInt()
                adaptive.update(roundTrip * 1000, inFlight, minOf(adaptive.bitrate, capacity).toLong())
                adaptive.bitrate
            }
            return steps.drop(steps.size / 2).average().toInt()
        }
    }

    @Test
    fun `reaches the target and stays there`() {
        for (speed in speeds) {
            val link = Link(AdaptiveBitrate(5_000_000, speed), capacity = 20_000_000)
            assertEquals(1_000_000, link.adaptive.bitrate)
            link.run(seconds = 40)
            assertEquals(5_000_000, link.run(seconds = 10), "$speed")
        }
    }

    @Test
    fun `follows a network that gets slower and faster`() {
        for (speed in speeds) {
            val link = Link(AdaptiveBitrate(5_000_000, speed), capacity = 20_000_000)
            link.run(seconds = 40)
            link.capacity = 2_000_000
            val slow = link.run(seconds = 60)
            assertTrue(slow in 800_000..2_100_000, "$speed: $slow")
            link.capacity = 20_000_000
            link.run(seconds = 60)
            assertEquals(5_000_000, link.run(seconds = 10), "$speed")
        }
    }

    @Test
    fun `does not go up while nothing is sent`() {
        val adaptive = AdaptiveBitrate(5_000_000, AdaptiveBitrate.Speed.FAST)
        repeat(100) { adaptive.update(roundTripMs = 20.0, packetsInFlight = 0, sentBitrate = 0) }
        assertEquals(1_000_000, adaptive.bitrate)
    }

    @Test
    fun `starts low, but not above the target`() {
        assertEquals(800_000, AdaptiveBitrate(800_000, AdaptiveBitrate.Speed.SLOW).bitrate)
    }

    @Test
    fun `survives extreme values`() {
        for (speed in speeds) {
            val adaptive = AdaptiveBitrate(9_000_000, speed)
            for (value in listOf(0, 1, Int.MAX_VALUE, 0, Int.MAX_VALUE, 500)) {
                repeat(20) {
                    adaptive.update(value.toDouble(), value, value.toLong())
                    assertTrue(adaptive.bitrate in 50_000..9_000_000)
                }
            }
        }
    }
}
