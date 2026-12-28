package io.github.fernandorodriguezg.patadeperro.streaming

enum class LiveStatus { OFF, CONNECTING, LIVE, STOPPING }

/** [problem] says why the last stream failed. [liveSince] is in milliseconds since 1970. */
data class LiveState(
    val status: LiveStatus = LiveStatus.OFF,
    val problem: String? = null,
    val liveSince: Long? = null,
)
