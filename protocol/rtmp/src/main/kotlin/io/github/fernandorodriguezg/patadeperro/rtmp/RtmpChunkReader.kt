package io.github.fernandorodriguezg.patadeperro.rtmp

/**
 * Rebuilds messages from received bytes, which may be cut at any point.
 *
 * It applies "set chunk size" and "abort" itself, because they change how the next bytes are read.
 * The limits keep a hostile server from exhausting memory: the protocol alone allows 16 MB messages on
 * more than 65,000 chunk streams at once.
 *
 * Based on `RtmpChunk.swift` in Moblin, Copyright (c) 2023 Erik Moqvist, MIT License.
 */
class RtmpChunkReader(
    private val maxMessageSize: Int = DEFAULT_MAX_MESSAGE_SIZE,
    private val maxChunkStreams: Int = DEFAULT_MAX_CHUNK_STREAMS,
) {
    private var buffer = ByteArray(INITIAL_BUFFER_SIZE)
    private var start = 0
    private var end = 0
    private var chunkSize = DEFAULT_CHUNK_SIZE
    private val chunkStreams = HashMap<Int, ChunkStream>()

    /** Adds received bytes and returns the messages they complete. */
    fun read(data: ByteArray, size: Int = data.size): List<RtmpMessage> {
        append(data, size)
        return buildList {
            try {
                while (true) {
                    readChunk()?.let { add(it) }
                }
            } catch (_: IncompleteChunk) {
                // The rest arrives with the next call.
            }
        }
    }

    private fun append(data: ByteArray, size: Int) {
        val unread = end - start
        if (end + size > buffer.size) {
            val target = if (unread + size > buffer.size) ByteArray((unread + size) * 2) else buffer
            buffer.copyInto(target, 0, start, end)
            buffer = target
            start = 0
            end = unread
        }
        data.copyInto(buffer, end, 0, size)
        end += size
    }

    /**
     * Reads one chunk and returns the message it completes, if any. Changes no state before the whole
     * chunk has arrived, so an incomplete one is simply read again later.
     */
    private fun readChunk(): RtmpMessage? {
        val cursor = Cursor(start)
        val first = cursor.next(1)
        val chunkStreamId = when (val id = first and 0x3F) {
            0 -> cursor.next(1) + 64
            // The only little-endian field here besides the message stream id.
            1 -> cursor.next(1) + (cursor.next(1) shl 8) + 64
            else -> id
        }
        val stream = findStream(chunkStreamId)
        val header = readHeader(cursor, type = first shr 6, stream)
        val received = if (header.startsMessage) 0 else stream.received
        val payloadSize = minOf(header.messageSize - received, chunkSize)
        cursor.require(payloadSize)

        if (header.startsMessage) {
            stream.startMessage(header)
        }
        stream.append(buffer, cursor.position, payloadSize)
        chunkStreams[chunkStreamId] = stream
        start = cursor.position + payloadSize
        return stream.takeMessage()?.also { handleControl(it) }
    }

    private fun findStream(chunkStreamId: Int): ChunkStream =
        chunkStreams[chunkStreamId] ?: run {
            if (chunkStreams.size >= maxChunkStreams) {
                throw RtmpProtocolException("Too many chunk streams")
            }
            ChunkStream()
        }

    private fun readHeader(cursor: Cursor, type: Int, stream: ChunkStream): Header {
        val previous = stream.header ?: NO_HEADER
        if (type != TYPE_FULL && previous === NO_HEADER) {
            throw RtmpProtocolException("Chunk stream has no full header")
        }
        if (type == TYPE_CONTINUATION) {
            if (previous.isExtended) {
                cursor.next(4) // Repeats the extended timestamp, so it says nothing new.
            }
            return previous.copy(type = type, startsMessage = !stream.isReceiving)
        }
        val shortTime = cursor.next(3)
        val messageSize = if (type <= TYPE_SAME_STREAM) cursor.next(3) else previous.messageSize
        val messageType = if (type <= TYPE_SAME_STREAM) cursor.next(1) else previous.messageType
        val messageStreamId =
            if (type == TYPE_FULL) Integer.reverseBytes(cursor.next(4)).toUInt() else previous.messageStreamId
        if (messageSize > maxMessageSize) {
            throw RtmpProtocolException("Message of $messageSize bytes is too large")
        }
        val isExtended = shortTime == EXTENDED_TIMESTAMP
        val time = if (isExtended) cursor.next(4) else shortTime
        // Like Moblin, a new header in the middle of a message drops the unfinished one.
        return Header(type, time.toUInt(), isExtended, messageSize, messageType, messageStreamId, startsMessage = true)
    }

    private fun handleControl(message: RtmpMessage) {
        when (message.type) {
            RtmpMessage.TYPE_SET_CHUNK_SIZE -> {
                val size = ByteReader(message.payload).readUInt32()
                if (size == 0u || size > Int.MAX_VALUE.toUInt()) {
                    throw RtmpProtocolException("Invalid chunk size $size")
                }
                chunkSize = size.toInt()
            }
            RtmpMessage.TYPE_ABORT -> {
                val chunkStreamId = ByteReader(message.payload).readUInt32()
                chunkStreams[chunkStreamId.toInt()]?.abort()
            }
        }
    }

    private inner class Cursor(var position: Int) {
        /** Reads a big-endian value of [size] bytes. */
        fun next(size: Int): Int {
            require(size)
            var value = 0
            repeat(size) { value = (value shl 8) or (buffer[position++].toInt() and 0xFF) }
            return value
        }

        fun require(size: Int) {
            if (end - position < size) {
                throw IncompleteChunk
            }
        }
    }

    /** Normal while data is arriving, so it is one shared instance without the cost of a stack trace. */
    @Suppress("JavaIoSerializableObjectMustHaveReadResolve") // Never serialized.
    private object IncompleteChunk : RuntimeException(null, null, false, false)

    private data class Header(
        val type: Int,
        /** Absolute for a full header, otherwise the time since the previous message. */
        val time: UInt,
        val isExtended: Boolean,
        val messageSize: Int,
        val messageType: Int,
        val messageStreamId: UInt,
        val startsMessage: Boolean,
    )

    private class ChunkStream {
        var header: Header? = null
        var isReceiving = false
        var received = 0
        private var delta = 0u
        private var timestamp = 0u
        private var payload = EMPTY

        fun startMessage(header: Header) {
            when (header.type) {
                TYPE_FULL -> {
                    timestamp = header.time
                    // The specification reuses the full timestamp as the next delta. Moblin uses 0.
                    delta = 0u
                }
                TYPE_CONTINUATION -> timestamp += delta
                else -> {
                    delta = header.time
                    timestamp += delta
                }
            }
            this.header = header
            isReceiving = true
            received = 0
            payload = EMPTY
        }

        fun append(source: ByteArray, offset: Int, size: Int) {
            // Grows with the data that arrived, not with the size that the peer announced.
            if (received + size > payload.size) {
                val capacity = maxOf(received + size, payload.size * 2)
                payload = payload.copyOf(minOf(capacity, checkNotNull(header).messageSize))
            }
            source.copyInto(payload, received, offset, offset + size)
            received += size
        }

        fun takeMessage(): RtmpMessage? {
            val header = checkNotNull(header)
            if (received < header.messageSize) {
                return null
            }
            return RtmpMessage(header.messageType, header.messageStreamId, timestamp, payload).also { abort() }
        }

        fun abort() {
            isReceiving = false
            received = 0
            payload = EMPTY
        }
    }

    companion object {
        /** Servers only send short commands to a client that publishes. */
        const val DEFAULT_MAX_MESSAGE_SIZE = 1024 * 1024
        const val DEFAULT_MAX_CHUNK_STREAMS = 64

        private const val INITIAL_BUFFER_SIZE = 4096
        private const val TYPE_FULL = 0
        private const val TYPE_SAME_STREAM = 1
        private const val TYPE_CONTINUATION = 3
        private val EMPTY = ByteArray(0)
        private val NO_HEADER = Header(TYPE_FULL, 0u, false, 0, 0, 0u, startsMessage = false)
    }
}
