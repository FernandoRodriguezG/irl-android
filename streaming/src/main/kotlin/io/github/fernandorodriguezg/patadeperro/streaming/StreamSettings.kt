package io.github.fernandorodriguezg.patadeperro.streaming

import io.github.fernandorodriguezg.patadeperro.media.VideoSize
import io.github.fernandorodriguezg.patadeperro.rtmp.VideoCodec

data class StreamSettings(
    val codec: VideoCodec = VideoCodec.H264,
    /** For a phone that is held sideways. Held upright, width and height are swapped. */
    val size: VideoSize = VideoSize(1280, 720),
    val fps: Int = 30,
    val videoBitrate: Int = 3_000_000,
    val audioBitrate: Int = 128_000,
)
