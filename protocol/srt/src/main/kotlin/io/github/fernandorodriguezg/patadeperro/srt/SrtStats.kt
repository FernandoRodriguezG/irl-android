package io.github.fernandorodriguezg.patadeperro.srt

/**
 * How the connection is doing. [packetsInFlight] is how many packets the server has not confirmed yet, and
 * [bitrate] is what was sent in the last second, with repeated packets, in bits per second.
 */
data class SrtStats(val roundTripMs: Double, val packetsInFlight: Int, val bitrate: Long)
