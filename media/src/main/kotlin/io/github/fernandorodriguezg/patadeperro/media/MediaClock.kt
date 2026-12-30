package io.github.fernandorodriguezg.patadeperro.media

import kotlin.math.abs

/*
 * Picture and sound only stay together if both are timed with the same clock. We use the one of
 * `System.nanoTime()`, which Android calls "monotonic".
 */

/**
 * Many cameras use the "boot" clock instead, which also counts the time that the phone was asleep. A frame is
 * always recent, so its time is close to the current time of the clock that it uses.
 */
internal fun toMonotonicTime(time: Long, monotonicNow: Long, bootNow: Long): Long =
    if (abs(time - bootNow) < abs(time - monotonicNow)) time - bootNow + monotonicNow else time

/** Finds out when each block of samples was recorded. */
internal class AudioClock(private val sampleRate: Int) {
    private var samples = 0L
    private var start: Long? = null
    private var earliest = Long.MIN_VALUE

    /**
     * Returns the time of the first of [count] samples that were just read, in nanoseconds.
     *
     * [stampSamples] and [stampTime] are the last position that the microphone reported with its time, if it
     * did. Using it every time also corrects microphones that run slightly too fast or too slow.
     */
    fun next(count: Int, now: Long, stampSamples: Long?, stampTime: Long?): Long {
        val firstSample = samples
        samples += count
        val reported = if (stampSamples != null && stampTime != null) stampTime - duration(stampSamples) else null
        val guessed = start ?: (now - duration(samples))
        // Some devices report nonsense.
        val current = reported?.takeIf { abs(it + duration(samples) - now) < MAX_DELAY } ?: guessed
        start = current
        // A correction must not move time back or squeeze blocks together, so spread it over several of them.
        val time = maxOf(current + duration(firstSample), earliest)
        earliest = time + duration(count.toLong()) / 2
        return time
    }

    private fun duration(samples: Long) = samples * 1_000_000_000 / sampleRate

    private companion object {
        const val MAX_DELAY = 1_000_000_000L
    }
}
