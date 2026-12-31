package io.github.fernandorodriguezg.patadeperro.srt

import java.nio.ByteBuffer
import java.security.SecureRandom

/*
 * Follows SrtSender.swift in Moblin (MIT, Copyright (c) 2023 Erik Moqvist). Different from the original, it
 * repeats the handshake and the last packets if they are lost, understands refusals, tells the server when
 * the stream ends, and ignores packets that are not for this connection.
 */

/**
 * Sends one stream over SRT. It knows nothing about sockets or clocks: packets leave through [output], and
 * every function gets the time in microseconds. Not thread-safe.
 *
 * Anyone can send packets to a UDP port, so what makes no sense is ignored instead of ending the stream.
 */
internal class SrtSession(
    private val streamId: String?,
    latencyMs: Int,
    private val encryption: Encryption? = null,
    random: SecureRandom = SecureRandom(),
    private val output: (ByteArray) -> Unit,
) {
    private enum class State { INDUCTION, CONCLUSION, CONNECTED, CLOSED }

    // Unpredictable, so that others cannot send packets in the name of the server.
    private val socketId = 1 + random.nextInt(MAX_SEQUENCE)
    private var sequence = random.nextInt(MAX_SEQUENCE)
    private var message = 0
    private var state = State.INDUCTION
    private var cookie = 0
    private var peerSocketId = 0
    private var roundTripUs = 0L
    private var startUs = 0L
    private var lastHandshakeUs = 0L
    private var lastReceivedUs = 0L
    private var lastSentUs = 0L
    private var lastDataUs = 0L
    private val buffer = SendBuffer()

    /** The server shows everything this much later. Both sides ask for a value, and the larger one counts. */
    var latencyMs = latencyMs
        private set

    val isConnected: Boolean
        get() = state == State.CONNECTED

    /** Whether the server has everything. */
    val isFlushed: Boolean
        get() = buffer.isEmpty

    val unconfirmed: Int
        get() = buffer.size

    val roundTripMs: Double
        get() = roundTripUs / 1000.0

    /** Everything that was sent, also repeated packets. */
    var sentBytes = 0L
        private set

    fun start(nowUs: Long) {
        startUs = nowUs
        sendHandshake(nowUs)
    }

    /** Queues [data] of any size. */
    fun send(data: ByteArray, nowUs: Long) {
        check(isConnected)
        for (offset in data.indices step PAYLOAD_SIZE) {
            val size = minOf(PAYLOAD_SIZE, data.size - offset)
            message = message % MAX_MESSAGE + 1
            val payload = encryption?.apply(sequence, data, offset, size) ?: data.copyOfRange(offset, offset + size)
            val flags = if (encryption != null) WHOLE_MESSAGE or FIRST_KEY else WHOLE_MESSAGE
            val packet = ByteBuffer.allocate(HEADER_SIZE + size)
                .putInt(sequence)
                .putInt(flags or message)
                .putInt(timestamp(nowUs))
                .putInt(peerSocketId)
                .put(payload)
            buffer.add(DataPacket(sequence, packet.array(), nowUs))
            sequence = (sequence + 1) and MAX_SEQUENCE
        }
    }

    /** Call it every few milliseconds. Throws [SrtTimeoutException] if the server is gone. */
    fun tick(nowUs: Long) {
        if (state == State.CLOSED) {
            return
        }
        if (!isConnected) {
            if (nowUs - startUs > TIMEOUT_US) {
                throw SrtTimeoutException("The server does not answer")
            }
            if (nowUs - lastHandshakeUs >= HANDSHAKE_INTERVAL_US) {
                sendHandshake(nowUs)
            }
            return
        }
        if (nowUs - lastReceivedUs > TIMEOUT_US) {
            throw SrtTimeoutException("The server does not answer any more")
        }
        buffer.dropOlderThan(nowUs - maxOf(latencyMs * 1500L, MIN_DROP_AGE_US))
        // The server cannot know that a packet is missing if it was the last one.
        if (buffer.pending == 0 && nowUs - lastDataUs > 2 * roundTripUs + ACK_TIMEOUT_US) {
            buffer.reportAllLost()
        }
        // A key frame at once could overflow the queues of the network.
        val pending = buffer.pending
        repeat(maxOf(pending / 10, minOf(pending, BURST_SIZE))) {
            buffer.next(nowUs, roundTripUs)?.let { packet ->
                if (packet.resentUs != null) {
                    packet.bytes[4] = (packet.bytes[4].toInt() or RESENT).toByte()
                }
                lastDataUs = nowUs
                emit(packet.bytes, nowUs)
            }
        }
        if (nowUs - lastSentUs >= KEEP_ALIVE_INTERVAL_US) {
            emit(controlPacket(ControlType.KEEP_ALIVE, timestamp(nowUs), peerSocketId).array(), nowUs)
        }
    }

    /** The last step. After it, the answer of the server and the time do not matter any more. */
    fun close(nowUs: Long) {
        if (isConnected) {
            emit(controlPacket(ControlType.SHUTDOWN, timestamp(nowUs), peerSocketId).array(), nowUs)
            state = State.CLOSED
        }
    }

    /** Handles one packet. Throws an [SrtException] if the server refuses or ends the stream. */
    fun receive(data: ByteArray, size: Int, nowUs: Long) {
        val packet = ByteBuffer.wrap(data, 0, size)
        if (size < HEADER_SIZE || packet.getInt(12) != socketId) {
            return
        }
        val type = packet.getShort().toInt() and 0xFFFF
        packet.getShort()
        val info = packet.getInt()
        packet.position(HEADER_SIZE)
        if (type == 0x8000 or ControlType.HANDSHAKE.value) {
            Handshake.read(packet)?.let { receiveHandshake(it, nowUs) }
        } else if (isConnected) {
            lastReceivedUs = nowUs
            when (type) {
                0x8000 or ControlType.ACK.value -> receiveAck(packet, info, nowUs)
                0x8000 or ControlType.NAK.value -> receiveNak(packet)
                0x8000 or ControlType.SHUTDOWN.value -> throw SrtClosedException()
            }
        }
    }

    private fun receiveHandshake(handshake: Handshake, nowUs: Long) {
        if (isConnected || state == State.CLOSED) {
            return // A copy.
        }
        when (handshake.type) {
            Handshake.INDUCTION -> {
                state = State.CONCLUSION
                cookie = handshake.cookie
                peerSocketId = handshake.socketId
                sendHandshake(nowUs)
            }
            Handshake.CONCLUSION -> if (state == State.CONCLUSION) {
                // Without an answer the server would not understand anything.
                val answerSize = handshake.extensions?.keyMaterial?.size ?: 0
                if (encryption != null && answerSize < encryption.keyMaterial.size) {
                    throw SrtRejectedException(SrtRejectedException.WRONG_PASSPHRASE)
                }
                state = State.CONNECTED
                peerSocketId = handshake.socketId
                latencyMs = maxOf(latencyMs, handshake.extensions?.latencyMs ?: 0)
                lastReceivedUs = nowUs
            }
            in FIRST_REJECTION..Int.MAX_VALUE -> throw SrtRejectedException(handshake.type)
        }
    }

    private fun receiveAck(packet: ByteBuffer, number: Int, nowUs: Long) {
        if (packet.remaining() < 4) {
            return
        }
        buffer.acknowledge(packet.getInt() and MAX_SEQUENCE)
        // Short ones have no number and no more data.
        if (number != 0 && packet.remaining() >= 4) {
            roundTripUs = packet.getInt().toLong().coerceIn(0, MAX_ROUND_TRIP_US)
            emit(controlPacket(ControlType.ACK_ACK, timestamp(nowUs), peerSocketId, number).array(), nowUs)
        }
    }

    private fun receiveNak(packet: ByteBuffer) {
        // One small packet could name billions of numbers.
        var budget = Handshake.FLOW_WINDOW
        while (packet.remaining() >= 4 && budget > 0) {
            val first = packet.getInt()
            val isRange = first < 0
            if (isRange && packet.remaining() < 4) {
                return
            }
            val last = if (isRange) packet.getInt() else first
            budget -= buffer.reportLost(first and MAX_SEQUENCE, last and MAX_SEQUENCE, budget)
        }
    }

    private fun sendHandshake(nowUs: Long) {
        lastHandshakeUs = nowUs
        val handshake = if (state == State.INDUCTION) {
            Handshake(sequence, Handshake.INDUCTION, socketId, cookie = 0)
        } else {
            val extensions = Handshake.Extensions(latencyMs, streamId, encryption?.keyMaterial)
            Handshake(sequence, Handshake.CONCLUSION, socketId, cookie, extensions)
        }
        emit(handshake.toPacket(timestamp(nowUs)), nowUs)
    }

    private fun emit(packet: ByteArray, nowUs: Long) {
        lastSentUs = nowUs
        sentBytes += packet.size
        output(packet)
    }

    /** Has 32 bits, so it starts again after 71 minutes. */
    private fun timestamp(nowUs: Long): Int = (nowUs - startUs).toInt()

    internal companion object {
        const val PAYLOAD_SIZE = 1316 // 7 packets of MPEG-TS.
        const val TIMEOUT_US = 5_000_000L
        private const val HANDSHAKE_INTERVAL_US = 250_000L
        private const val KEEP_ALIVE_INTERVAL_US = 1_000_000L
        private const val MIN_DROP_AGE_US = 1_000_000L
        private const val MAX_ROUND_TRIP_US = 1_000_000L
        private const val ACK_TIMEOUT_US = 200_000L
        private const val BURST_SIZE = 10
        private const val FIRST_REJECTION = 1000
        private const val MAX_MESSAGE = 0x03FF_FFFF
        private const val WHOLE_MESSAGE = 0xE000_0000.toInt()
        private const val FIRST_KEY = 0x0800_0000
        private const val RESENT = 0x04
    }
}
