package io.github.fernandorodriguezg.patadeperro.data

import kotlinx.serialization.Serializable

/** Everything that the app remembers. New fields need a default value, so that old files can still be read. */
@Serializable
data class Settings(val stream: StreamTarget = StreamTarget(), val quality: VideoQuality = VideoQuality())

/** Quality of the streamed video. [height] is that of horizontal video, and [bitrate] is in bits per second. */
@Serializable
data class VideoQuality(
    val height: Int = 720,
    val fps: Int = 30,
    val bitrate: Int = 3_000_000,
    val isStabilized: Boolean = false,
    val adaptiveBitrate: AdaptiveBitrateMode = AdaptiveBitrateMode.FAST,
) {
    /** What the user can choose. */
    companion object {
        val HEIGHTS = listOf(1080, 720, 540, 360)
        val FRAME_RATES = listOf(60, 30)
        val BITRATES = listOf(9, 7, 6, 5, 4, 3, 2, 1).map { it * 1_000_000 }
    }
}

/** How the bitrate follows the network. The names are saved, so do not change them. */
enum class AdaptiveBitrateMode { OFF, SLOW, FAST }

/** Where to stream, as the user typed it. */
@Serializable
data class StreamTarget(
    val server: String = "",
    val key: String = "",
    val isPortrait: Boolean = false,
    /** Only for SRT. */
    val passphrase: String = "",
) {
    /** Hides the secrets, in case somebody logs this. */
    override fun toString(): String = "StreamTarget(server=$server, isPortrait=$isPortrait)"
}
