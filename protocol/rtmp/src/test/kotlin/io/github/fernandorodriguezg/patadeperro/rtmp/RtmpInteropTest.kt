package io.github.fernandorodriguezg.patadeperro.rtmp

import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import java.io.File
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Publishes real video to a real server. Run it with `scripts/test-rtmp-interop.sh`, which starts the
 * server and then checks what the server recorded.
 */
@EnabledIfEnvironmentVariable(named = "RTMP_INTEROP_MEDIA", matches = ".+")
class RtmpInteropTest {
    private val media = File(System.getenv("RTMP_INTEROP_MEDIA").orEmpty())

    @Test
    fun `publishes H264 and AAC`() = publish(VideoCodec.H264, "video.h264")

    @Test
    fun `publishes H265 and AAC`() = publish(VideoCodec.H265, "video.h265")

    @Test
    fun `reports a stream that the server refuses`() {
        assertFailsWith<RtmpRejectedException> { publish(VideoCodec.H264, "video.h264", name = "forbidden/stream") }
    }

    private fun publish(codec: VideoCodec, file: String, name: String = codec.name.lowercase()) = runBlocking {
        val frames = splitFrames(codec, media.resolve(file).readBytes())
        val audio = splitAdts(media.resolve("audio.aac").readBytes())
        val config = if (codec == VideoCodec.H264) h264Config(frames[0]) else h265Config(frames[0])
        val tags = buildList {
            frames.forEachIndexed { index, frame ->
                val isKeyFrame = index % KEY_INTERVAL == 0
                add(FlvTag.videoFrame(codec, (index * 1000 / FPS).toUInt(), isKeyFrame, frame))
            }
            audio.forEachIndexed { index, frame ->
                add(FlvTag.aacFrame((index * 1024 * 1000L / SAMPLE_RATE).toUInt(), frame))
            }
        }.sortedBy { it.timestampMs }

        val channel = Channel<FlvTag>(Channel.UNLIMITED)
        channel.send(FlvTag.videoConfig(codec, 0u, config))
        channel.send(FlvTag.aacConfig(0u, hex("1190"))) // AAC-LC, 48 kHz, stereo.
        val metadata = RtmpMetadata(codec, 640, 360, FPS.toDouble(), 1_000_000, 128_000, SAMPLE_RATE)
        withTimeout(20.seconds) {
            val url = RtmpUrl.parse("rtmp://127.0.0.1:19350/$name")
            val client = async { RtmpClient().publish(url, metadata, channel) }
            for (tag in tags) {
                channel.send(tag)
                if (tag.type == RtmpMessage.TYPE_VIDEO) {
                    delay(5.milliseconds) // Faster than real time, but not all at once.
                }
            }
            channel.close()
            client.await()
        }
    }

    /** The files are made with a delimiter before every frame. */
    private fun splitFrames(codec: VideoCodec, data: ByteArray): List<ByteArray> {
        val delimiter = if (codec == VideoCodec.H264) 9 else 35
        val frames = mutableListOf<ByteArray>()
        for (unit in splitAnnexB(data)) {
            if (unit.nalType(codec) == delimiter) {
                frames += ByteArray(0)
            }
            frames[frames.lastIndex] += hex("00000001") + unit
        }
        return frames
    }

    private fun splitAdts(data: ByteArray): List<ByteArray> =
        buildList {
            var offset = 0
            while (offset < data.size) {
                fun byte(index: Int) = data[offset + index].toInt() and 0xFF
                val size = ((byte(3) and 3) shl 11) or (byte(4) shl 3) or (byte(5) shr 5)
                add(data.copyOfRange(offset + 7, offset + size))
                offset += size
            }
        }

    private companion object {
        const val FPS = 30
        const val KEY_INTERVAL = 30
        const val SAMPLE_RATE = 48_000
    }
}
