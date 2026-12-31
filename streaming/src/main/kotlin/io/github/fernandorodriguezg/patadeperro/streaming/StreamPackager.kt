package io.github.fernandorodriguezg.patadeperro.streaming

import io.github.fernandorodriguezg.patadeperro.media.EncodedData
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel

/**
 * Turns the output of both encoders into one stream in the given [format]. It starts with a key frame, because players
 * cannot show anything before one.
 *
 * If the network is too slow, frames pile up until [capacity]. Then it drops video until the next key frame,
 * which the viewer sees as a short freeze. SRT avoids this with adaptive bitrate.
 */
internal class StreamPackager<T : Any>(private val format: StreamFormat<T>, capacity: Int = 300) {
    private val channel = Channel<T>(capacity)
    private var startUs: Long? = null
    private var videoConfig: ByteArray? = null
    private var audioConfig: ByteArray? = null
    private var isDropping = false

    val output: ReceiveChannel<T> = channel

    /** Call it with everything that the video encoder returns. The encoders run in different threads. */
    @Synchronized
    fun addVideo(data: EncodedData) {
        if (data.isConfig) {
            videoConfig = data.bytes
            return
        }
        val config = videoConfig
        if (data.isKeyFrame && config != null) {
            val isFirst = startUs == null
            val timeUs = data.timeUs - (startUs ?: data.timeUs.also { startUs = it })
            // Repeating the configuration costs a few bytes, and makes up for one that was dropped.
            isDropping = !send(format.videoConfig(timeUs, config))
            if (isFirst) {
                audioConfig?.let { send(format.audioConfig(timeUs, it)) }
            }
        }
        val start = startUs
        if (start != null && !isDropping) {
            isDropping = !send(format.video(data.timeUs - start, data.isKeyFrame, data.bytes))
        }
    }

    /** Call it with everything that the audio encoder returns. */
    @Synchronized
    fun addAudio(data: EncodedData) {
        val start = startUs
        if (data.isConfig) {
            audioConfig = data.bytes
            start?.let { send(format.audioConfig(0, data.bytes)) }
        } else if (start != null && data.timeUs >= start) {
            send(format.audio(data.timeUs - start, data.bytes))
        }
    }

    /** Ends the stream after the frames that are still waiting. */
    fun close() {
        channel.close()
    }

    private fun send(message: T?): Boolean = message == null || channel.trySend(message).isSuccess
}
