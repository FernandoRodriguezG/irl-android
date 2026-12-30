package io.github.fernandorodriguezg.patadeperro.data

import kotlinx.serialization.Serializable

/** Everything that the app remembers. New fields need a default value, so that old files can still be read. */
@Serializable
data class Settings(val stream: StreamTarget = StreamTarget())

/** Where to stream, as the user typed it. */
@Serializable
data class StreamTarget(val server: String = "", val key: String = "", val isPortrait: Boolean = false) {
    /** Hides the key, in case somebody logs this. */
    override fun toString(): String = "StreamTarget(server=$server, isPortrait=$isPortrait)"
}
