package io.github.fernandorodriguezg.patadeperro.srt

import java.nio.ByteBuffer

/* The layouts are described in https://datatracker.ietf.org/doc/html/draft-sharabayko-srt-01 */

internal const val HEADER_SIZE = 16
internal const val MAX_SEQUENCE = 0x7FFF_FFFF

internal enum class ControlType(val value: Int) {
    HANDSHAKE(0),
    KEEP_ALIVE(1),
    ACK(2),
    NAK(3),
    SHUTDOWN(5),
    ACK_ACK(6),
}

/** [timestamp] is in microseconds since the start of the connection. [info] depends on the type. */
internal fun controlPacket(type: ControlType, timestamp: Int, socketId: Int, info: Int = 0, size: Int = 4): ByteBuffer =
    ByteBuffer.allocate(HEADER_SIZE + size)
        .putShort((0x8000 or type.value).toShort())
        .putShort(0)
        .putInt(info)
        .putInt(timestamp)
        .putInt(socketId)

/** What both sides tell each other before the stream. */
internal class Handshake(
    val sequence: Int,
    val type: Int,
    val socketId: Int,
    val cookie: Int,
    /** Only in the last message. In milliseconds. */
    val latencyMs: Int? = null,
    val streamId: String? = null,
) {
    fun toPacket(timestamp: Int): ByteArray {
        val isInduction = type == INDUCTION
        // In the first message this is always 2. Later its bits say which extensions follow.
        val extensions = if (isInduction) 2 else if (streamId == null) 1 else 5
        val id = streamId?.toByteArray()
        // Texts travel as 32 bit words with their bytes in the opposite order.
        val words = id?.let { ByteArray((it.size + 3) / 4 * 4) { index -> it.getOrElse(index xor 3) { 0 } } }
        val size = SIZE + (if (latencyMs != null) 16 else 0) + (if (words != null) 4 + words.size else 0)
        val packet = controlPacket(ControlType.HANDSHAKE, timestamp, socketId = 0, size = size)
            .putInt(if (isInduction) 4 else 5) // Version.
            .putShort(0) // Not encrypted.
            .putShort(extensions.toShort())
            .putInt(sequence)
            .putInt(MAX_PACKET_SIZE)
            .putInt(FLOW_WINDOW)
            .putInt(type)
            .putInt(socketId)
            .putInt(cookie)
            .put(LOCALHOST)
        if (latencyMs != null) {
            packet.putShort(EXTENSION_REQUEST).putShort(3)
                .putInt(SRT_VERSION)
                .putInt(SRT_FLAGS)
                .putShort(latencyMs.toShort())
                .putShort(latencyMs.toShort())
        }
        if (words != null) {
            packet.putShort(EXTENSION_STREAM_ID).putShort((words.size / 4).toShort()).put(words)
        }
        return packet.array()
    }

    companion object {
        const val INDUCTION = 1
        const val CONCLUSION = -1
        const val FLOW_WINDOW = 8192
        private const val SIZE = 48
        private const val MAX_PACKET_SIZE = 1500
        private const val EXTENSION_REQUEST: Short = 1
        private const val EXTENSION_RESPONSE = 2
        private const val EXTENSION_STREAM_ID: Short = 5
        private const val SRT_VERSION = 0x0001_0503
        private const val SRT_FLAGS = 0xBF // Everything except the stream mode.
        private val LOCALHOST = ByteArray(16).also {
            it[0] = 1
            it[3] = 127
        }

        /** [buffer] starts after the header. Returns null if it is too short. */
        fun read(buffer: ByteBuffer): Handshake? {
            if (buffer.remaining() < SIZE) {
                return null
            }
            buffer.position(buffer.position() + 8)
            val sequence = buffer.getInt()
            buffer.position(buffer.position() + 8)
            val type = buffer.getInt()
            val socketId = buffer.getInt()
            val cookie = buffer.getInt()
            buffer.position(buffer.position() + LOCALHOST.size)
            return Handshake(sequence, type, socketId, cookie, readLatency(buffer))
        }

        private fun readLatency(buffer: ByteBuffer): Int? {
            var latency: Int? = null
            while (latency == null && buffer.remaining() >= 4) {
                val type = buffer.getShort().toInt()
                val size = minOf((buffer.getShort().toInt() and 0xFFFF) * 4, buffer.remaining())
                if (type == EXTENSION_RESPONSE && size >= 12) {
                    latency = buffer.getShort(buffer.position() + 8).toInt() and 0xFFFF
                }
                buffer.position(buffer.position() + size)
            }
            return latency
        }
    }
}
