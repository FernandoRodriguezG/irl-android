package io.github.fernandorodriguezg.patadeperro.streaming

import kotlinx.coroutines.Job

/**
 * Controls a running stream. It ends when [stop] completes. [isMuted] is asked all the time. [onStats] is
 * called several times per second, if the protocol knows how the connection is doing.
 */
class StreamControls(
    val stop: Job,
    val isMuted: () -> Boolean = { false },
    val onStats: (LiveStats) -> Unit = {},
)

/** What was sent in the last second, in bits per second, and how long the network takes. */
data class LiveStats(val bitrate: Long, val roundTripMs: Double)
