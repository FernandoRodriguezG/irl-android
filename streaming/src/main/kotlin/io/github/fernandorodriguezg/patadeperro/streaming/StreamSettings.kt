package io.github.fernandorodriguezg.patadeperro.streaming

import io.github.fernandorodriguezg.patadeperro.media.VideoSize
import io.github.fernandorodriguezg.patadeperro.rtmp.VideoCodec

data class StreamSettings(
    val codec: VideoCodec = VideoCodec.H264,
    /** The size of horizontal video. */
    val size: VideoSize = VideoSize(1280, 720),
    /** Swaps width and height. As in Moblin, the user chooses this, and not how the phone is held at the start. */
    val isPortrait: Boolean = false,
    val fps: Int = 30,
    val videoBitrate: Int = 3_000_000,
    val audioBitrate: Int = 128_000,
)
