package io.github.fernandorodriguezg.patadeperro.streaming

import io.github.fernandorodriguezg.patadeperro.media.EncodedData
import io.github.fernandorodriguezg.patadeperro.rtmp.FlvTag
import io.github.fernandorodriguezg.patadeperro.rtmp.VideoCodec
import io.github.fernandorodriguezg.patadeperro.rtmp.h264Config
import io.github.fernandorodriguezg.patadeperro.rtmp.h265Config
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel

/**
 * Turns the output of both encoders into one stream of tags. It starts with a key frame, because players
 * cannot show anything before one.
 *
 * If the network is too slow, tags pile up until [capacity]. Then it drops video until the next key frame,
 * which the viewer sees as a short freeze. Adaptive bitrate will make this rare.
 */
internal class StreamPackager(private val codec: VideoCodec, capacity: Int = 300) {
    private val channel = Channel<FlvTag>(capacity)
    private var startUs: Long? = null
    private var videoConfig: ByteArray? = null
    private var audioConfig: ByteArray? = null
    private var isDropping = false

    val tags: ReceiveChannel<FlvTag> = channel

    /** Call it with everything that the video encoder returns. The encoders run in different threads. */
    @Synchronized
    fun addVideo(data: EncodedData) {
        if (data.isConfig) {
            videoConfig = if (codec == VideoCodec.H264) h264Config(data.bytes) else h265Config(data.bytes)
            return
        }
        val config = videoConfig
        if (data.isKeyFrame && config != null) {
            val isFirst = startUs == null
            val timestamp = timestamp(startUs ?: data.timeUs.also { startUs = it }, data)
            // Repeating the configuration costs a few bytes, and makes up for one that was dropped.
            isDropping = !send(FlvTag.videoConfig(codec, timestamp, config))
            if (isFirst) {
                audioConfig?.let { send(FlvTag.aacConfig(timestamp, it)) }
            }
        }
        val start = startUs
        if (start != null && !isDropping) {
            isDropping = !send(FlvTag.videoFrame(codec, timestamp(start, data), data.isKeyFrame, data.bytes))
        }
    }

    /** Call it with everything that the audio encoder returns. */
    @Synchronized
    fun addAudio(data: EncodedData) {
        val start = startUs
        if (data.isConfig) {
            audioConfig = data.bytes
            start?.let { send(FlvTag.aacConfig(0u, data.bytes)) }
        } else if (start != null && data.timeUs >= start) {
            send(FlvTag.aacFrame(timestamp(start, data), data.bytes))
        }
    }

    /** Ends the stream after the tags that are still waiting. */
    fun close() {
        channel.close()
    }

    private fun send(tag: FlvTag): Boolean = channel.trySend(tag).isSuccess

    private fun timestamp(startUs: Long, data: EncodedData) = ((data.timeUs - startUs) / 1000).toUInt()
}
