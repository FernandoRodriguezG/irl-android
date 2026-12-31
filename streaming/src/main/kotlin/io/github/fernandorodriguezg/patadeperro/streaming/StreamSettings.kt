package io.github.fernandorodriguezg.patadeperro.streaming

import io.github.fernandorodriguezg.patadeperro.media.VideoSize
import io.github.fernandorodriguezg.patadeperro.protocol.AdaptiveBitrate
import io.github.fernandorodriguezg.patadeperro.rtmp.VideoCodec

data class StreamSettings(
    val codec: VideoCodec = VideoCodec.H264,
    /** The size of horizontal video. */
    val size: VideoSize = VideoSize(1280, 720),
    /** Swaps width and height. As in Moblin, the user chooses this, and not how the phone is held at the start. */
    val isPortrait: Boolean = false,
    val fps: Int = 30,
    val videoBitrate: Int = 3_000_000,
    /** Lowers the bitrate when the network is slow. Only for SRT. */
    val adaptiveBitrate: AdaptiveBitrate.Speed? = null,
    val audioBitrate: Int = 128_000,
) {
    internal val outputSize: VideoSize
        get() = if (isPortrait) size.rotated() else size
}
