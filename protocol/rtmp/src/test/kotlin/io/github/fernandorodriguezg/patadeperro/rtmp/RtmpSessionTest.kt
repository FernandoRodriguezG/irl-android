package io.github.fernandorodriguezg.patadeperro.rtmp

import com.code_intelligence.jazzer.junit.FuzzTest
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RtmpSessionTest {
    private val metadata = RtmpMetadata(VideoCodec.H265, 1920, 1080, 30.0, 5_000_000, 128_000, 48_000)

    @Test
    fun `rejects a server that does not speak RTMP`() {
        val session = RtmpSession(RtmpUrl.parse("rtmp://h/app/key"), metadata)
        assertFailsWith<RtmpProtocolException> { session.receive("HTTP/1.1 400".encodeToByteArray()) }
    }

    @Test
    fun `answers the handshake however it is cut`() {
        val server = byteArrayOf(3) + ByteArray(3072) { it.toByte() }
        val answers = listOf(1, 1000, server.size).map { size ->
            val session = RtmpSession(RtmpUrl.parse("rtmp://h/app/key"), metadata)
            server.asList().chunked(size).map { session.receive(it.toByteArray()) }.reduce(ByteArray::plus)
        }
        assertContentEquals(server.copyOfRange(1, 1537), answers[0].copyOf(1536))
        answers.forEach { assertContentEquals(answers[0], it) }
    }

    @Test
    fun `answers pings and acknowledges received data`() {
        val session = connectedSession()
        val ping = RtmpChunkWriter().write(2, RtmpMessage(RtmpMessage.TYPE_USER_CONTROL, 0u, 0u, hex("0006 01020304")))
        assertContentEquals(hex("02 000000 000006 04 00000000 0007 01020304"), session.receive(ping))

        val window = RtmpMessage(RtmpMessage.TYPE_WINDOW_ACKNOWLEDGEMENT_SIZE, 0u, 0u, hex("00000020"))
        val answer = RtmpChunkReader().read(session.receive(RtmpChunkWriter().write(2, window)))
        assertEquals(RtmpMessage.TYPE_ACKNOWLEDGEMENT, answer.single().type)
        assertEquals((ping.size + 16).toString(16).padStart(8, '0'), answer.single().payload.toHexString())
    }

    @FuzzTest(maxDuration = "45s")
    fun fuzzReceive(data: ByteArray) {
        val session = connectedSession()
        try {
            session.receive(data)
            session.send(FlvTag.aacFrame(0u, data))
            session.close()
        } catch (_: IOException) {
            // Any other exception would crash the app.
        }
    }

    private fun connectedSession(): RtmpSession {
        val session = RtmpSession(RtmpUrl.parse("rtmp://h/app/key"), metadata) { }
        session.start()
        session.receive(byteArrayOf(3) + ByteArray(3072))
        return session
    }
}
