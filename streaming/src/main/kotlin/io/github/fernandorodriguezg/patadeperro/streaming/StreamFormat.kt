package io.github.fernandorodriguezg.patadeperro.streaming

import io.github.fernandorodriguezg.patadeperro.media.AUDIO_SAMPLE_RATE
import io.github.fernandorodriguezg.patadeperro.mpegts.MpegTsWriter
import io.github.fernandorodriguezg.patadeperro.mpegts.TsVideoCodec
import io.github.fernandorodriguezg.patadeperro.rtmp.FlvTag
import io.github.fernandorodriguezg.patadeperro.rtmp.VideoCodec
import io.github.fernandorodriguezg.patadeperro.rtmp.h264Config
import io.github.fernandorodriguezg.patadeperro.rtmp.h265Config

/**
 * How a protocol wants the output of the encoders. Times are in microseconds since the start of the stream.
 * The configurations return null if the format has no message of its own for them.
 */
internal interface StreamFormat<T : Any> {
    fun videoConfig(timeUs: Long, config: ByteArray): T?
    fun audioConfig(timeUs: Long, config: ByteArray): T?
    fun video(timeUs: Long, isKeyFrame: Boolean, frame: ByteArray): T
    fun audio(timeUs: Long, frame: ByteArray): T
}

/** For RTMP. */
internal class FlvFormat(private val codec: VideoCodec) : StreamFormat<FlvTag> {
    override fun videoConfig(timeUs: Long, config: ByteArray): FlvTag {
        val record = if (codec == VideoCodec.H264) h264Config(config) else h265Config(config)
        return FlvTag.videoConfig(codec, milliseconds(timeUs), record)
    }

    override fun audioConfig(timeUs: Long, config: ByteArray) = FlvTag.aacConfig(milliseconds(timeUs), config)

    override fun video(timeUs: Long, isKeyFrame: Boolean, frame: ByteArray) =
        FlvTag.videoFrame(codec, milliseconds(timeUs), isKeyFrame, frame)

    override fun audio(timeUs: Long, frame: ByteArray) = FlvTag.aacFrame(milliseconds(timeUs), frame)

    private fun milliseconds(timeUs: Long) = (timeUs / 1000).toUInt()
}

/** For SRT. Every key frame and every audio frame describes itself. */
internal class MpegTsFormat(codec: VideoCodec) : StreamFormat<ByteArray> {
    private val writer = MpegTsWriter(
        videoCodec = if (codec == VideoCodec.H264) TsVideoCodec.H264 else TsVideoCodec.H265,
        sampleRate = AUDIO_SAMPLE_RATE,
        channels = 1,
    )

    override fun videoConfig(timeUs: Long, config: ByteArray): ByteArray? {
        writer.videoConfig = config
        return null
    }

    override fun audioConfig(timeUs: Long, config: ByteArray): ByteArray? = null

    override fun video(timeUs: Long, isKeyFrame: Boolean, frame: ByteArray) =
        writer.writeVideo(timeUs, isKeyFrame, frame)

    override fun audio(timeUs: Long, frame: ByteArray) = writer.writeAudio(timeUs, frame)
}
