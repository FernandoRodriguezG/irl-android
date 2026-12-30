package io.github.fernandorodriguezg.patadeperro.streaming

import kotlinx.coroutines.Job

/** Controls a running stream. It ends when [stop] completes. [isMuted] is asked all the time. */
class StreamControls(val stop: Job, val isMuted: () -> Boolean = { false })
