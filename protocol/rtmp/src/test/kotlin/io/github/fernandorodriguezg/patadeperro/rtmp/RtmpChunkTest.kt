package io.github.fernandorodriguezg.patadeperro.rtmp

import com.code_intelligence.jazzer.junit.FuzzTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RtmpChunkTest {
    // The byte fixtures of the writer match those in Moblin's RtmpChunkSuite.

    @Test
    fun `writes a full header`() {
        val message = RtmpMessage(RtmpMessage.TYPE_SET_CHUNK_SIZE, 1u, 0x010203u, hex("00001000"))
        assertContentEquals(
            hex("03 010203 000004 01 01000000 00001000"),
            RtmpChunkWriter().write(chunkStreamId = 3, message),
        )
    }

    @Test
    fun `writes an extended timestamp from the marker value on`() {
        val message = RtmpMessage(RtmpMessage.TYPE_AUDIO, 1u, 0xFFFFFFu, hex("07"))
        assertContentEquals(
            hex("04 ffffff 000001 08 01000000 00ffffff 07"),
            RtmpChunkWriter().write(chunkStreamId = 4, message),
        )
    }

    @Test
    fun `splits only what does not fit in a chunk`() {
        val payload = payload(129)
        val fits = RtmpChunkWriter().write(8, audio(payload.copyOf(128)))
        assertEquals(12 + 128, fits.size)

        val split = RtmpChunkWriter().write(8, audio(payload))
        assertContentEquals(hex("c8") + payload.last(), split.copyOfRange(12 + 128, split.size))
    }

    @Test
    fun `reads messages however the bytes are cut`() {
        val writer = RtmpChunkWriter()
        val sent = listOf(
            audio(payload(300)),
            audio(payload(0)),
            audio(payload(128), timestamp = 0xFFFFFFu),
            audio(payload(500), timestamp = UInt.MAX_VALUE),
        )
        val bytes = sent.map { writer.write(4, it) }.reduce(ByteArray::plus)
        for (size in listOf(1, 7, 128, bytes.size)) {
            val reader = RtmpChunkReader()
            val received = bytes.asList().chunked(size).flatMap { reader.read(it.toByteArray()) }
            assertEquals(sent.map(::describe), received.map(::describe), "cut every $size bytes")
        }
    }

    @Test
    fun `reads interleaved chunk streams`() {
        val video = payload(200)
        val bytes = hex("06 000005 0000c8 09 01000000") + video.copyOf(128) +
            hex("04 000006 000001 08 01000000 2a") +
            hex("c6") + video.copyOfRange(128, 200)
        val messages = RtmpChunkReader().read(bytes)
        assertEquals(listOf(RtmpMessage.TYPE_AUDIO, RtmpMessage.TYPE_VIDEO), messages.map { it.type })
        assertContentEquals(video, messages[1].payload)
    }

    @Test
    fun `adds time deltas of short headers`() {
        val messages = RtmpChunkReader().read(
            hex(
                "04 0003e8 000001 08 01000000 01", // Full header at 1000 ms.
                "44 000014 000001 08 02", // Plus 20 ms.
                "84 000015 03", // Plus 21 ms, same size.
                "c4 04", // Same delta again.
            ),
        )
        assertEquals(listOf(1000u, 1020u, 1041u, 1062u), messages.map { it.timestamp })
    }

    @Test
    fun `reads long chunk stream ids`() {
        val messages = RtmpChunkReader().read(
            hex("00 ff 000000 000001 08 01000000 01") + hex("01 0001 000000 000001 08 01000000 02"),
        )
        assertEquals(2, messages.size)
    }

    @Test
    fun `applies a new chunk size to the bytes right after it`() {
        val writer = RtmpChunkWriter()
        val setSize = writer.write(2, RtmpMessage(RtmpMessage.TYPE_SET_CHUNK_SIZE, 0u, 0u, hex("00001000")))
        writer.chunkSize = 4096
        val payload = payload(4000)
        val messages = RtmpChunkReader().read(setSize + writer.write(4, audio(payload)))
        assertContentEquals(payload, messages.last().payload)
    }

    @Test
    fun `abort drops the unfinished message`() {
        val reader = RtmpChunkReader()
        val unfinished = RtmpChunkWriter().write(4, audio(payload(200))).copyOf(12 + 128)
        reader.read(unfinished)
        reader.read(RtmpChunkWriter().write(2, RtmpMessage(RtmpMessage.TYPE_ABORT, 0u, 0u, hex("00000004"))))
        val next = reader.read(RtmpChunkWriter().write(4, audio(hex("2a"))))
        assertContentEquals(hex("2a"), next.single().payload)
    }

    @Test
    fun `rejects hostile input`() {
        val streams = (2..63).fold(ByteArray(0)) { all, id -> all + id.toByte() + hex("000000 000001 08 00000000 00") }
        val cases = mapOf(
            "no full header" to hex("c4 00"),
            "message over the limit" to hex("04 000000 ffffff 08 01000000"),
            "chunk size of zero" to hex("02 000000 000004 01 00000000 00000000"),
            "chunk size with the high bit set" to hex("02 000000 000004 01 00000000 80000000"),
            "short control message" to hex("02 000000 000001 01 00000000 00"),
        )
        for ((name, data) in cases) {
            assertFailsWith<RtmpProtocolException>(name) { RtmpChunkReader().read(data) }
        }
        assertFailsWith<RtmpProtocolException> { RtmpChunkReader(maxChunkStreams = 10).read(streams) }
    }

    @FuzzTest(maxDuration = "45s")
    fun fuzzRead(data: ByteArray) {
        val whole = readAll(data, data.size.coerceAtLeast(1))
        assertTrue(whole.orEmpty().all { it.length < 2 * RtmpChunkReader.DEFAULT_MAX_MESSAGE_SIZE + 100 })
        // The result must not depend on how the network cuts the data.
        assertEquals(whole, readAll(data, 1))
    }

    /** Returns null if the data is rejected. */
    private fun readAll(data: ByteArray, size: Int): List<String>? {
        val reader = RtmpChunkReader()
        return try {
            data.asList().chunked(size).flatMap { reader.read(it.toByteArray()) }.map(::describe)
        } catch (_: RtmpProtocolException) {
            null
        }
    }

    private fun describe(message: RtmpMessage) =
        "${message.type} ${message.streamId} ${message.timestamp} ${message.payload.toHexString()}"

    private fun audio(payload: ByteArray, timestamp: UInt = 5u) =
        RtmpMessage(RtmpMessage.TYPE_AUDIO, 1u, timestamp, payload)

    private fun payload(size: Int) = ByteArray(size) { it.toByte() }
}
