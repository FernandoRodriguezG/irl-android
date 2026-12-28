package io.github.fernandorodriguezg.patadeperro.rtmp

import java.security.SecureRandom

/** Describes the stream to the server. */
data class RtmpMetadata(
    val videoCodec: VideoCodec,
    val width: Int,
    val height: Int,
    val fps: Double,
    val videoBitrate: Int,
    val audioBitrate: Int,
    val audioSampleRate: Int,
)

/**
 * The publishing side of an RTMP conversation, without any networking: received bytes go in, and bytes to
 * send come out. That makes every step testable and fuzzable without sockets. Not thread safe.
 *
 * Based on `RtmpStream.swift` in Moblin, Copyright (c) 2023 Erik Moqvist, MIT License.
 */
class RtmpSession(
    private val url: RtmpUrl,
    private val metadata: RtmpMetadata,
    private val randomBytes: (ByteArray) -> Unit = SecureRandom()::nextBytes,
) {
    private enum class State { HANDSHAKE, CONNECTING, PUBLISHING, CLOSED }

    private var state = State.HANDSHAKE
    private var handshake = ByteArray(0)
    private val reader = RtmpChunkReader()
    private val writer = RtmpChunkWriter()
    private var streamId = 0u
    private var receivedBytes = 0u
    private var acknowledgedBytes = 0u
    private var acknowledgementWindow = UInt.MAX_VALUE

    val isPublishing: Boolean
        get() = state == State.PUBLISHING

    /** The first bytes to send. */
    fun start(): ByteArray {
        val random = ByteArray(HANDSHAKE_SIZE - 8).also(randomBytes)
        return byteArrayOf(VERSION) + ByteArray(8) + random
    }

    /**
     * Handles received bytes and returns the answer, which may be empty.
     * Throws [RtmpRejectedException] if the server refuses, or [RtmpProtocolException].
     */
    fun receive(data: ByteArray, size: Int = data.size): ByteArray {
        val output = ByteWriter()
        if (state == State.HANDSHAKE) {
            receiveHandshake(data.copyOf(size), output)
        } else {
            receiveChunks(data, size, output)
        }
        return output.toByteArray()
    }

    /** Returns the bytes for [tag], or none if the server is not ready for it. */
    fun send(tag: FlvTag): ByteArray {
        if (!isPublishing) {
            return ByteArray(0)
        }
        val chunkStreamId = if (tag.type == RtmpMessage.TYPE_AUDIO) AUDIO_CHUNKS else VIDEO_CHUNKS
        return writer.write(chunkStreamId, RtmpMessage(tag.type, streamId, tag.timestampMs, tag.payload))
    }

    /** Returns the bytes that end the stream politely. */
    fun close(): ByteArray {
        val output = ByteWriter()
        if (isPublishing) {
            output.command("FCUnpublish", CLOSE_TRANSACTION, Amf0Value.Null, Amf0Value.Text(url.streamKey))
            output.command("deleteStream", CLOSE_TRANSACTION, Amf0Value.Null, Amf0Value.Number(streamId.toDouble()))
        }
        state = State.CLOSED
        return output.toByteArray()
    }

    private fun receiveHandshake(data: ByteArray, output: ByteWriter) {
        val hadFirstPart = handshake.size > HANDSHAKE_SIZE
        handshake += data
        if (handshake.isNotEmpty() && handshake[0] != VERSION) {
            throw RtmpProtocolException("Not an RTMP server")
        }
        if (!hadFirstPart && handshake.size > HANDSHAKE_SIZE) {
            output.writeBytes(handshake, offset = 1, size = HANDSHAKE_SIZE) // Echo of the server's part.
        }
        val total = 1 + 2 * HANDSHAKE_SIZE
        if (handshake.size >= total) {
            state = State.CONNECTING
            output.command("connect", CONNECT_TRANSACTION, connectObject())
            val rest = handshake.copyOfRange(total, handshake.size)
            handshake = ByteArray(0)
            receiveChunks(rest, rest.size, output)
        }
    }

    private fun receiveChunks(data: ByteArray, size: Int, output: ByteWriter) {
        receivedBytes += size.toUInt()
        for (message in reader.read(data, size)) {
            handle(message, output)
        }
        if (receivedBytes - acknowledgedBytes >= acknowledgementWindow) {
            acknowledgedBytes = receivedBytes
            output.control(RtmpMessage.TYPE_ACKNOWLEDGEMENT) { writeUInt32(receivedBytes) }
        }
    }

    private fun handle(message: RtmpMessage, output: ByteWriter) {
        when (message.type) {
            RtmpMessage.TYPE_WINDOW_ACKNOWLEDGEMENT_SIZE ->
                // At least 1, or every received byte would ask for an answer.
                acknowledgementWindow = ByteReader(message.payload).readUInt32().coerceAtLeast(1u)
            RtmpMessage.TYPE_USER_CONTROL -> {
                val event = ByteReader(message.payload)
                if (event.readUInt16() == EVENT_PING) {
                    val time = event.readUInt32()
                    output.control(RtmpMessage.TYPE_USER_CONTROL) {
                        writeUInt16(EVENT_PONG)
                        writeUInt32(time)
                    }
                }
            }
            RtmpMessage.TYPE_COMMAND_AMF0 -> handleCommand(Amf0.decode(message.payload), output)
        }
    }

    private fun handleCommand(command: List<Amf0Value>, output: ByteWriter) {
        val name = (command.getOrNull(0) as? Amf0Value.Text)?.value
        val transaction = (command.getOrNull(1) as? Amf0Value.Number)?.value
        val argument = command.getOrNull(3)
        when (name) {
            "_result" -> when (transaction) {
                CONNECT_TRANSACTION -> handleConnected(output)
                CREATE_STREAM_TRANSACTION -> handleStreamCreated(argument, output)
            }
            // Many servers do not know the optional releaseStream and FCPublish. That is fine.
            "_error" -> if (transaction == CONNECT_TRANSACTION || transaction == CREATE_STREAM_TRANSACTION) {
                throw rejection(argument)
            }
            "onStatus" -> handleStatus(argument, output)
            "close" -> throw RtmpClosedException()
        }
    }

    private fun handleConnected(output: ByteWriter) {
        if (state != State.CONNECTING) {
            return
        }
        output.control(RtmpMessage.TYPE_SET_CHUNK_SIZE) { writeUInt32(CHUNK_SIZE.toUInt()) }
        writer.chunkSize = CHUNK_SIZE
        val key = Amf0Value.Text(url.streamKey)
        output.command("releaseStream", RELEASE_STREAM_TRANSACTION, Amf0Value.Null, key)
        output.command("FCPublish", FC_PUBLISH_TRANSACTION, Amf0Value.Null, key)
        output.command("createStream", CREATE_STREAM_TRANSACTION, Amf0Value.Null)
    }

    private fun handleStreamCreated(argument: Amf0Value?, output: ByteWriter) {
        val id = (argument as? Amf0Value.Number)?.value
        if (id == null || id < 0 || id > UInt.MAX_VALUE.toDouble()) {
            throw RtmpProtocolException("The server sent no valid stream id")
        }
        if (state != State.CONNECTING) {
            return
        }
        streamId = id.toUInt()
        output.command(
            "publish",
            PUBLISH_TRANSACTION,
            Amf0Value.Null,
            Amf0Value.Text(url.streamKey),
            Amf0Value.Text("live"),
            messageStreamId = streamId,
        )
    }

    private fun handleStatus(argument: Amf0Value?, output: ByteWriter) {
        val status = (argument as? Amf0Value.Object)?.properties.orEmpty()
        if (status["level"] == Amf0Value.Text("error")) {
            throw rejection(argument)
        }
        if (status["code"] == Amf0Value.Text("NetStream.Publish.Start") && state == State.CONNECTING) {
            state = State.PUBLISHING
            val data = Amf0.encode(Amf0Value.Text("@setDataFrame"), Amf0Value.Text("onMetaData"), metadataObject())
            output.writeBytes(writer.write(DATA_CHUNKS, RtmpMessage(RtmpMessage.TYPE_DATA_AMF0, streamId, 0u, data)))
        }
    }

    /** Servers may repeat the stream key in the description, and exceptions end up in logs. */
    private fun rejection(argument: Amf0Value?): RtmpRejectedException {
        val status = (argument as? Amf0Value.Object)?.properties.orEmpty()
        // Some servers repeat the key without its query.
        val secrets = listOf(url.streamKey, url.streamKey.substringBefore('?')).filter { it.isNotEmpty() }
        fun text(name: String) = (status[name] as? Amf0Value.Text)?.value?.let { value ->
            secrets.fold(value) { text, secret -> text.replace(secret, "<redacted>") }
        }
        return RtmpRejectedException(text("code") ?: "Unknown error", text("description"))
    }

    private fun connectObject() =
        Amf0Value.Object(
            mapOf(
                "app" to Amf0Value.Text(url.app),
                "type" to Amf0Value.Text("nonprivate"),
                "flashVer" to Amf0Value.Text("FMLE/3.0 (compatible; FMSc/1.0)"),
                "tcUrl" to Amf0Value.Text(url.connectUrl),
            ),
        )

    private fun metadataObject() =
        Amf0Value.EcmaArray(
            mapOf(
                "width" to metadata.width.toDouble(),
                "height" to metadata.height.toDouble(),
                "framerate" to metadata.fps,
                "videocodecid" to if (metadata.videoCodec == VideoCodec.H264) 7.0 else 0x68766331.toDouble(),
                "videodatarate" to metadata.videoBitrate / 1000.0,
                "audiocodecid" to 10.0,
                "audiodatarate" to metadata.audioBitrate / 1000.0,
                "audiosamplerate" to metadata.audioSampleRate.toDouble(),
            ).mapValues { Amf0Value.Number(it.value) },
        )

    private fun ByteWriter.command(
        name: String,
        transaction: Double,
        vararg arguments: Amf0Value,
        messageStreamId: UInt = 0u,
    ) {
        val payload = Amf0.encode(Amf0Value.Text(name), Amf0Value.Number(transaction), *arguments)
        val message = RtmpMessage(RtmpMessage.TYPE_COMMAND_AMF0, messageStreamId, 0u, payload)
        writeBytes(writer.write(COMMAND_CHUNKS, message))
    }

    private fun ByteWriter.control(type: Int, writePayload: ByteWriter.() -> Unit) {
        val payload = ByteWriter().apply(writePayload).toByteArray()
        writeBytes(writer.write(CONTROL_CHUNKS, RtmpMessage(type, 0u, 0u, payload)))
    }

    private companion object {
        const val VERSION: Byte = 3
        const val HANDSHAKE_SIZE = 1536
        const val CHUNK_SIZE = 8192

        const val CONTROL_CHUNKS = 2
        const val COMMAND_CHUNKS = 3
        const val DATA_CHUNKS = 4
        const val AUDIO_CHUNKS = 5
        const val VIDEO_CHUNKS = 6

        const val CLOSE_TRANSACTION = 0.0
        const val CONNECT_TRANSACTION = 1.0
        const val RELEASE_STREAM_TRANSACTION = 2.0
        const val FC_PUBLISH_TRANSACTION = 3.0
        const val CREATE_STREAM_TRANSACTION = 4.0
        const val PUBLISH_TRANSACTION = 5.0

        const val EVENT_PING = 6
        const val EVENT_PONG = 7
    }
}
