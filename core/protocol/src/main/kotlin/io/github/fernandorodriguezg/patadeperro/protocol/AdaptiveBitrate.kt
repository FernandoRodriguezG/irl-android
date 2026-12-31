package io.github.fernandorodriguezg.patadeperro.protocol

import kotlin.math.max
import kotlin.math.min

/*
 * Ported from AdaptiveBitrateSrtFight.swift and AdaptiveBitrate.swift in Moblin (MIT, Copyright (c) 2023 Erik
 * Moqvist).
 */

/**
 * Chooses the video bitrate that the network can carry, never more than [target]. If the network is too
 * slow, packets wait on their way, so the round trip gets longer and more of them are in flight. That shows
 * before packets are lost.
 *
 * It works with two values. The maximum follows the network slowly, and [bitrate] drops below it for a
 * moment when packets pile up. That way a short problem does not lower the quality for a long time.
 */
class AdaptiveBitrate(private val target: Int, private val speed: Speed) {
    /** How it reacts. [FAST] follows the network closely, and [SLOW] prefers a steady picture. */
    enum class Speed(
        internal val packetsInFlight: Int,
        internal val roundTripFactor: Double,
        internal val roundTripSpikeMs: Double,
        internal val minDecrease: Int,
        internal val increase: Int,
    ) {
        FAST(200, 0.9, 50.0, 250_000, 100_000),
        SLOW(500, 0.95, 100.0, 100_000, 25_000),
    }

    /** What the encoder should use now, in bits per second. */
    var bitrate = min(target, START)
        private set

    private var maximum = bitrate
    private var averageRoundTrip = 0.0
    private var fastRoundTrip = 0.0
    private var smoothInFlight = 0.0
    private var fastInFlight = 0.0

    /**
     * Call it every 200 ms. [packetsInFlight] have been sent, but the server has not confirmed them.
     * [sentBitrate] is what really left the device.
     */
    fun update(roundTripMs: Double, packetsInFlight: Int, sentBitrate: Long) {
        averageInFlight(packetsInFlight.toDouble())
        averageRoundTrip(roundTripMs)
        increaseMaximum(packetsInFlight - smoothInFlight)
        if (smoothInFlight > MAX_IN_FLIGHT) {
            decreaseMaximum(0.9, 250_000)
        }
        if (averageRoundTrip > MAX_ROUND_TRIP_MS) {
            decreaseMaximum(0.9, 250_000)
        }
        if (roundTripMs > averageRoundTrip + speed.roundTripSpikeMs) {
            decreaseMaximum(speed.roundTripFactor, speed.minDecrease)
        }
        chooseBitrate(sentBitrate)
    }

    private fun averageInFlight(now: Double) {
        smoothInFlight = mix(smoothInFlight, now, if (now > smoothInFlight) 0.03 else 0.1)
        fastInFlight = mix(fastInFlight, now, 0.33)
    }

    private fun averageRoundTrip(now: Double) {
        if (averageRoundTrip < 1) {
            averageRoundTrip = now
        }
        averageRoundTrip = when {
            now < averageRoundTrip -> mix(averageRoundTrip, now, 0.4)
            now < WORST_ROUND_TRIP_MS -> mix(averageRoundTrip, now, 0.04)
            // Hardly counts, so that it stays a spike.
            else -> averageRoundTrip * 0.96 + WORST_ROUND_TRIP_MS * 0.001
        }.coerceAtMost(WORST_ROUND_TRIP_MS)
        fastRoundTrip = mix(fastRoundTrip, now, if (now < fastRoundTrip) 0.3 else 0.1)
    }

    private fun increaseMaximum(spike: Double) {
        val isCalm = smoothInFlight < speed.packetsInFlight && fastRoundTrip <= averageRoundTrip + 15 && spike < 10
        if (isCalm) {
            maximum = min(target, maximum + scale(speed.increase, spike.toInt()))
        }
    }

    private fun decreaseMaximum(factor: Double, minimum: Int) {
        maximum -= max((maximum * (1 - factor)).toInt(), minimum)
    }

    private fun chooseBitrate(sentBitrate: Long) {
        val spike = fastInFlight.toInt() - smoothInFlight.toInt()
        if (spike > speed.packetsInFlight) {
            maximum = (maximum * 0.95).toInt()
        }
        if (spike >= speed.packetsInFlight) {
            maximum -= 500_000
        }
        // A still picture needs less than what the encoder may use. That does not prove that the network could
        // carry more.
        val proven = max(sentBitrate + START, sentBitrate * 17 / 10)
        maximum = min(maximum.toLong(), proven).toInt().coerceAtLeast(MINIMUM)
        bitrate = when {
            fastInFlight - smoothInFlight > speed.packetsInFlight * 2 -> MINIMUM
            spike <= speed.packetsInFlight / 5 -> maximum
            else -> scale(maximum, spike).coerceAtLeast(MINIMUM)
        }
    }

    /** Less of [value] the larger the [spike] is, down to nothing. */
    private fun scale(value: Int, spike: Int): Int {
        val limit = speed.packetsInFlight
        return (value.toLong() * (limit - spike.coerceIn(0, limit)) / limit).toInt()
    }

    private fun mix(old: Double, new: Double, share: Double) = old * (1 - share) + new * share

    private companion object {
        const val START = 1_000_000
        const val MINIMUM = 50_000
        const val MAX_IN_FLIGHT = 100
        const val MAX_ROUND_TRIP_MS = 250
        const val WORST_ROUND_TRIP_MS = 450.0
    }
}
