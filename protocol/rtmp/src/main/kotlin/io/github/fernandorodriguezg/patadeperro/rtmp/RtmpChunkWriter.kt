package io.github.fernandorodriguezg.patadeperro.rtmp

internal const val DEFAULT_CHUNK_SIZE = 128
internal const val EXTENDED_TIMESTAMP = 0xFFFFFF
internal const val MAX_MESSAGE_SIZE = 0xFFFFFF
private const val CONTINUATION = 3 shl 6

/**
 * Splits messages into chunks, so a large video frame does not block audio for long.
 *
 * Every message starts with a full header (type 0). Moblin saves 4 bytes per message by sending time
 * deltas instead, but then it has to track rounding. Absolute timestamps cannot drift.
 */
class RtmpChunkWriter {
    /** Must only be changed right after sending a "set chunk size" message with the same value. */
    var chunkSize: Int = DEFAULT_CHUNK_SIZE
        set(value) {
            require(value in 1..MAX_MESSAGE_SIZE) { "Invalid chunk size: $value" }
            field = value
        }

    fun write(chunkStreamId: Int, message: RtmpMessage): ByteArray {
        // Larger ids need a longer header, and a client only uses a handful of streams.
        require(chunkStreamId in 2..63) { "Unsupported chunk stream id: $chunkStreamId" }
        val payload = message.payload
        require(payload.size <= MAX_MESSAGE_SIZE) { "Message is too large: ${payload.size}" }
        val hasExtendedTimestamp = message.timestamp >= EXTENDED_TIMESTAMP.toUInt()

        val writer = ByteWriter()
        writer.writeUInt8(chunkStreamId)
        writer.writeUInt24(if (hasExtendedTimestamp) EXTENDED_TIMESTAMP else message.timestamp.toInt())
        writer.writeUInt24(payload.size)
        writer.writeUInt8(message.type)
        writer.writeUInt32LittleEndian(message.streamId)
        if (hasExtendedTimestamp) {
            writer.writeUInt32(message.timestamp)
        }
        writer.writeBytes(payload, 0, minOf(chunkSize, payload.size))
        for (offset in chunkSize until payload.size step chunkSize) {
            writer.writeUInt8(CONTINUATION or chunkStreamId)
            if (hasExtendedTimestamp) {
                writer.writeUInt32(message.timestamp)
            }
            writer.writeBytes(payload, offset, minOf(chunkSize, payload.size - offset))
        }
        return writer.toByteArray()
    }
}
