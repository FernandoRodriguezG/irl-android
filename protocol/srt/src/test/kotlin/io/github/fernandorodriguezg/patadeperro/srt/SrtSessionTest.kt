package io.github.fernandorodriguezg.patadeperro.srt

import com.code_intelligence.jazzer.junit.FuzzTest
import java.nio.ByteBuffer
import java.security.SecureRandom
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SrtSessionTest {
    private val sent = mutableListOf<ByteBuffer>()
    private var session = newSession()
    private var nowUs = 1_000_000L

    @Test
    fun `connects with the cookie and the stream id`() {
        session.start(nowUs)
        val induction = sent.single()
        assertEquals(4, induction.getInt(16))
        assertEquals(Handshake.INDUCTION, induction.getInt(36))

        answer(handshake(Handshake.INDUCTION, cookie = 77))
        val conclusion = sent.last()
        assertEquals(5, conclusion.getInt(16))
        assertEquals(Handshake.CONCLUSION, conclusion.getInt(36))
        assertEquals(77, conclusion.getInt(44))
        assertEquals("dcba\u0000\u0000\u0000e", String(conclusion.array().takeLast(8).toByteArray()))
        assertFalse(session.isConnected)

        answer(handshake(Handshake.CONCLUSION))
        assertTrue(session.isConnected)
    }

    @Test
    fun `repeats a lost handshake and gives up later`() {
        session.start(nowUs)
        tick(300)
        assertEquals(2, sent.size)
        assertFailsWith<SrtTimeoutException> { tick(5_000) }
    }

    @Test
    fun `reports a refusal`() {
        session.start(nowUs)
        answer(handshake(Handshake.INDUCTION))
        assertEquals(1403, assertFailsWith<SrtRejectedException> { answer(handshake(1403)) }.code)
    }

    @Test
    fun `encrypts, and does not go on if the server does not understand`() {
        val encryption = Encryption("a passphrase", 16, SecureRandom())
        for (answer in listOf(encryption.keyMaterial, ByteArray(16), null)) {
            session = SrtSession("a", 2000, encryption) { sent += ByteBuffer.wrap(it.copyOf()) }
            socketId = 0
            sent.clear()
            session.start(nowUs)
            answer(handshake(Handshake.INDUCTION))
            assertEquals(0x0002_0007, sent.last().getInt(20)) // 16 byte key, and all three extensions.
            val conclusion = handshake(Handshake.CONCLUSION, extensions = Handshake.Extensions(null, null, answer))
            // Requests and answers only differ in their type.
            if (answer != null) conclusion[HEADER_SIZE + 48 + 1] = 4
            if (answer !== encryption.keyMaterial) {
                assertFailsWith<SrtRejectedException> { answer(conclusion) }
                continue
            }
            answer(conclusion)
            sent.clear()
            session.send(ByteArray(100), nowUs)
            tick(5)
            val packet = sent.single()
            assertEquals(1, (packet.getInt(4) shr 27) and 3) // The first key.
            assertContentEquals(ByteArray(100), encryption.apply(packet.getInt(0), packet.array(), 16, 100))
            assertFalse(ByteArray(100).contentEquals(packet.array().copyOfRange(16, 116)))
        }
    }

    @Test
    fun `ignores a conclusion that nobody asked for`() {
        session.start(nowUs)
        answer(handshake(Handshake.CONCLUSION))
        assertFalse(session.isConnected)
    }

    @Test
    fun `sends data in order and resends what is lost`() {
        connect()
        session.send(ByteArray(1316 * 2 + 1) { it.toByte() }, nowUs)
        tick(5)
        assertEquals(listOf(1316, 1316, 1), sent.map { it.capacity() - 16 })
        val first = sent[0].getInt(0)
        assertEquals(listOf(first, next(first, 1), next(first, 2)), sent.map { it.getInt(0) })
        val second = sent[1]

        sent.clear()
        answer(control(ControlType.NAK, next(first, 1)))
        tick(5)
        val copy = sent.single()
        assertEquals(second.getInt(0), copy.getInt(0))
        assertEquals(second.getInt(4) or 0x0400_0000, copy.getInt(4))
        assertContentEquals(second.array().drop(16), copy.array().drop(16))

        sent.clear()
        answer(control(ControlType.ACK, next(first, 3), 20_000, info = 9))
        assertTrue(session.isFlushed)
        assertEquals(0x8006, sent.single().getShort(0).toUShort().toInt())
        assertEquals(9, sent.single().getInt(4))
    }

    @Test
    fun `resends ranges, but not before the last copy can arrive`() {
        connect()
        session.send(ByteArray(1316 * 5), nowUs)
        tick(5)
        val first = sent[0].getInt(0)
        answer(control(ControlType.ACK, first, 50_000, info = 1))
        val nak = control(ControlType.NAK, next(first, 1) or Int.MIN_VALUE, next(first, 3))
        for ((waitMs, copies) in listOf(5 to 3, 10 to 0, 50 to 3)) {
            sent.clear()
            answer(nak)
            tick(waitMs)
            assertEquals(copies, sent.size)
        }
    }

    @Test
    fun `resends the last packet if nobody confirms it`() {
        connect()
        session.send(ByteArray(1), nowUs)
        tick(5)
        tick(100)
        assertEquals(1, sent.size)
        tick(150)
        assertEquals(listOf(sent[0].getInt(0)), sent.drop(1).map { it.getInt(0) })
    }

    @Test
    fun `sends many packets little by little`() {
        connect()
        session.send(ByteArray(1316 * 50), nowUs)
        tick(5)
        assertEquals(10, sent.size)
        repeat(4) { tick(5) }
        assertEquals(50, sent.size)
    }

    @Test
    fun `forgets data that is too late`() {
        connect()
        session.send(ByteArray(1), nowUs)
        tick(5)
        repeat(3) {
            answer(control(ControlType.KEEP_ALIVE))
            assertFalse(session.isFlushed)
            tick(1000)
        }
        assertTrue(session.isFlushed)
    }

    @Test
    fun `notices when the server is gone`() {
        connect()
        tick(4_900)
        assertFailsWith<SrtTimeoutException> { tick(200) }
    }

    @Test
    fun `ends when the server ends`() {
        connect()
        assertFailsWith<SrtClosedException> { answer(control(ControlType.SHUTDOWN)) }
    }

    @Test
    fun `does not mind that the server also says goodbye`() {
        connect()
        session.close(nowUs)
        assertEquals(0x8005, sent.single().getShort(0).toUShort().toInt())
        answer(control(ControlType.SHUTDOWN))
        tick(10_000)
        assertEquals(1, sent.size)
    }

    @Test
    fun `ignores packets for another connection`() {
        connect()
        val shutdown = control(ControlType.SHUTDOWN)
        shutdown[15] = (shutdown[15] + 1).toByte()
        answer(shutdown)
        assertTrue(session.isConnected)
    }

    @Test
    fun `sequence numbers start again`() {
        val buffer = SendBuffer()
        val numbers = listOf(MAX_SEQUENCE - 1, MAX_SEQUENCE, 0, 1)
        numbers.forEach { buffer.add(DataPacket(it, ByteArray(0), 0)) }
        repeat(4) { buffer.next(0, 0) }
        assertEquals(3, buffer.reportLost(MAX_SEQUENCE, 1, limit = 10))
        assertEquals(3, buffer.pending)
        buffer.acknowledge(0)
        assertEquals(2, buffer.pending)
        assertEquals(listOf(0, 1), List(2) { buffer.next(1, 0)?.sequence })
    }

    @FuzzTest
    fun fuzzReceive(data: ByteArray) {
        // The fuzzer uses the same test object for all inputs.
        session = newSession()
        socketId = 0
        sent.clear()
        connect()
        session.send(ByteArray(1316 * 20), nowUs)
        tick(5)
        // The first byte splits the rest into packets, which all reach the session.
        val size = 16 + (data.firstOrNull()?.toUByte()?.toInt() ?: 0)
        try {
            for (part in data.drop(1).chunked(size)) {
                val packet = part.toByteArray()
                if (packet.size >= 16) {
                    ByteBuffer.wrap(packet).putInt(12, socketId)
                }
                session.receive(packet, packet.size, nowUs)
                tick(5)
            }
        } catch (_: SrtException) {
            // Any other exception would crash the app.
        }
    }

    private var socketId = 0

    private fun newSession() = SrtSession("abcde", latencyMs = 2000) { sent += ByteBuffer.wrap(it.copyOf()) }

    private fun connect() {
        session.start(nowUs)
        answer(handshake(Handshake.INDUCTION))
        answer(handshake(Handshake.CONCLUSION))
        sent.clear()
    }

    private fun tick(milliseconds: Int) {
        nowUs += milliseconds * 1000L
        session.tick(nowUs)
    }

    private fun next(sequence: Int, count: Int) = (sequence + count) and MAX_SEQUENCE

    private fun answer(packet: ByteArray) = session.receive(packet, packet.size, nowUs)

    private fun handshake(type: Int, cookie: Int = 5, extensions: Handshake.Extensions? = null): ByteArray {
        if (socketId == 0) {
            socketId = sent.first().getInt(40)
        }
        return Handshake(sequence = 0, type, socketId = 1234, cookie, extensions).toPacket(0).also {
            ByteBuffer.wrap(it).putInt(12, socketId)
        }
    }

    private fun control(type: ControlType, vararg content: Int, info: Int = 0): ByteArray {
        val packet = controlPacket(type, 0, socketId, info, content.size * 4)
        content.forEach(packet::putInt)
        return packet.array()
    }
}
