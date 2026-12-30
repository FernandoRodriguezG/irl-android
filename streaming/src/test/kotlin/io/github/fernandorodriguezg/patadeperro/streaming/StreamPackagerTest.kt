package io.github.fernandorodriguezg.patadeperro.streaming

import io.github.fernandorodriguezg.patadeperro.media.EncodedData
import io.github.fernandorodriguezg.patadeperro.rtmp.FlvTag
import io.github.fernandorodriguezg.patadeperro.rtmp.RtmpMessage
import io.github.fernandorodriguezg.patadeperro.rtmp.VideoCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StreamPackagerTest {
    private val parameterSets = "0000000167640028acd90000000168ee3c80".hexToByteArray()

    @Test
    fun `starts at the first key frame with both configurations`() {
        val packager = StreamPackager(FlvFormat(VideoCodec.H264))
        packager.audio(900, isConfig = true)
        packager.video(900, isConfig = true)
        packager.audio(950)
        packager.video(960)
        packager.video(1000, isKeyFrame = true)
        packager.audio(990)
        packager.audio(1010)
        packager.video(1033)
        packager.close()
        assertEquals(
            listOf("video config 0", "audio config 0", "key frame 0", "audio 10", "frame 33"),
            packager.drain(),
        )
    }

    @Test
    fun `sends an audio configuration that comes late`() {
        val packager = StreamPackager(FlvFormat(VideoCodec.H264))
        packager.video(0, isConfig = true)
        packager.video(1000, isKeyFrame = true)
        packager.audio(1005, isConfig = true)
        packager.audio(1010)
        packager.close()
        assertEquals(listOf("video config 0", "key frame 0", "audio config 0", "audio 10"), packager.drain())
    }

    @Test
    fun `drops video until the next key frame when the network is slow`() {
        val packager = StreamPackager(FlvFormat(VideoCodec.H264), capacity = 3)
        packager.video(0, isConfig = true)
        packager.video(1000, isKeyFrame = true)
        packager.video(1033)
        packager.video(1066) // No room.
        assertEquals(listOf("video config 0", "key frame 0", "frame 33"), packager.drain())
        packager.video(1100) // There is room, but it depends on the dropped frame.
        packager.audio(1110)
        packager.video(3000, isKeyFrame = true)
        packager.close()
        assertEquals(listOf("audio 110", "video config 2000", "key frame 2000"), packager.drain())
    }

    @Test
    fun `packs MPEG-TS with the parameter sets in the key frames`() {
        val packager = StreamPackager(MpegTsFormat(VideoCodec.H264))
        packager.audio(900, isConfig = true)
        packager.video(900, isConfig = true)
        packager.audio(950)
        packager.video(1000, isKeyFrame = true)
        packager.audio(1010)
        packager.close()
        val messages = generateSequence { packager.output.tryReceive().getOrNull() }.toList()
        assertEquals(listOf(3 * 188, 188), messages.map { it.size }) // Two tables and a frame, then sound.
        assertTrue(parameterSets.toHexString() in messages[0].toHexString())
    }

    private fun StreamPackager<*>.video(timeMs: Long, isConfig: Boolean = false, isKeyFrame: Boolean = false) {
        val bytes = if (isConfig) parameterSets else "0000000141aa".hexToByteArray()
        addVideo(EncodedData(bytes, timeMs * 1000, isConfig, isKeyFrame))
    }

    private fun StreamPackager<*>.audio(timeMs: Long, isConfig: Boolean = false) =
        addAudio(EncodedData(byteArrayOf(0x11, 0x88.toByte()), timeMs * 1000, isConfig, isKeyFrame = false))

    private fun StreamPackager<FlvTag>.drain(): List<String> =
        generateSequence { output.tryReceive().getOrNull() }.map { describe(it) }.toList()

    private fun describe(tag: FlvTag): String {
        val isConfig = tag.payload[1] == 0.toByte()
        val name = when {
            tag.type == RtmpMessage.TYPE_AUDIO -> if (isConfig) "audio config" else "audio"
            isConfig -> "video config"
            tag.payload[0] == 0x17.toByte() -> "key frame"
            else -> "frame"
        }
        return "$name ${tag.timestampMs}"
    }
}
