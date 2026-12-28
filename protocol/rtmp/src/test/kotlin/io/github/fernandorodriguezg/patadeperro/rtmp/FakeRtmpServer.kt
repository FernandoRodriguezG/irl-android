package io.github.fernandorodriguezg.patadeperro.rtmp

import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CompletableFuture
import kotlin.concurrent.thread

/** Accepts one connection and answers commands with [answer]. The interop test uses a real server. */
internal class FakeRtmpServer(
    private val listener: ServerSocket = ServerSocket(0),
    private val answer: FakeRtmpServer.(command: String) -> Unit = { accept(it) },
) : AutoCloseable {
    val url = "://localhost:${listener.localPort}/app/secret-key"
    val messages = CompletableFuture<List<RtmpMessage>>()
    private val writer = RtmpChunkWriter()
    private lateinit var socket: Socket

    init {
        thread(isDaemon = true) {
            runCatching { listener.accept().also { socket = it }.use { serve(it) } }
                .onSuccess(messages::complete)
                .onFailure(messages::completeExceptionally)
        }
    }

    fun accept(command: String) {
        when (command) {
            "connect" -> reply("_result", 1.0, Amf0Value.Null, Amf0Value.Null)
            "releaseStream" -> reply("_error", 2.0, Amf0Value.Null, Amf0Value.Null)
            "createStream" -> reply("_result", 4.0, Amf0Value.Null, Amf0Value.Number(1.0))
            "publish" -> status("status", "NetStream.Publish.Start", "")
        }
    }

    fun status(level: String, code: String, description: String) {
        val values = mapOf("level" to level, "code" to code, "description" to description)
        reply("onStatus", 0.0, Amf0Value.Null, Amf0Value.Object(values.mapValues { Amf0Value.Text(it.value) }))
    }

    fun reply(name: String, transaction: Double, vararg arguments: Amf0Value) {
        val payload = Amf0.encode(Amf0Value.Text(name), Amf0Value.Number(transaction), *arguments)
        socket.getOutputStream().write(writer.write(3, RtmpMessage(RtmpMessage.TYPE_COMMAND_AMF0, 0u, 0u, payload)))
    }

    fun disconnect() = socket.close()

    override fun close() {
        listener.close()
        if (::socket.isInitialized) {
            socket.close()
        }
    }

    private fun serve(socket: Socket): List<RtmpMessage> {
        val input = socket.getInputStream()
        val hello = input.readNBytes(1537)
        socket.getOutputStream().write(hello + hello.drop(1).toByteArray())
        input.readNBytes(1536)
        val reader = RtmpChunkReader()
        val buffer = ByteArray(4096)
        return buildList {
            while (true) {
                val size = input.read(buffer)
                if (size < 0) {
                    break
                }
                for (message in reader.read(buffer, size)) {
                    add(message)
                    message.command()?.let { answer(it) }
                }
            }
        }
    }
}

internal fun RtmpMessage.command(): String? =
    if (type == RtmpMessage.TYPE_COMMAND_AMF0) (Amf0.decode(payload)[0] as Amf0Value.Text).value else null
