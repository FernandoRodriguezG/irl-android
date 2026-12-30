package io.github.fernandorodriguezg.patadeperro.streaming

enum class LiveStatus { OFF, CONNECTING, LIVE, RECONNECTING, STOPPING }

/**
 * [problem] says why the last connection failed. [liveSince] is in milliseconds since 1970, and stays the same
 * when the stream reconnects.
 */
data class LiveState(
    val status: LiveStatus = LiveStatus.OFF,
    val problem: String? = null,
    val liveSince: Long? = null,
)
