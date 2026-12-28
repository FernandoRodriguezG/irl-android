package io.github.fernandorodriguezg.patadeperro.rtmp

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** Publishes streams over TCP, or over TLS for `rtmps` addresses. */
class RtmpClient(
    private val sslSocketFactory: SSLSocketFactory = SSLSocketFactory.getDefault() as SSLSocketFactory,
    private val connectTimeout: Duration = 10.seconds,
    private val publishTimeout: Duration = 20.seconds,
    private val stallTimeout: Duration = 10.seconds,
) {
    /**
     * Connects and sends [tags] until that channel is closed. [onPublishing] is called when the server
     * accepts the stream; tags should only be produced from then on.
     *
     * Throws an [IOException] if the connection fails at any point. Cancelling the coroutine
     * closes the connection.
     */
    suspend fun publish(
        url: RtmpUrl,
        metadata: RtmpMetadata,
        tags: ReceiveChannel<FlvTag>,
        onPublishing: () -> Unit = {},
    ) {
        try {
            connectAndPublish(url, metadata, tags, onPublishing)
        } catch (exception: IOException) {
            // Cancelling closes the socket, which then fails. The caller should only see the cancellation.
            currentCoroutineContext().ensureActive()
            throw exception
        }
    }

    private suspend fun connectAndPublish(
        url: RtmpUrl,
        metadata: RtmpMetadata,
        tags: ReceiveChannel<FlvTag>,
        onPublishing: () -> Unit,
    ) = withContext(Dispatchers.IO) {
        val socket = Socket()
        // Blocking socket calls ignore cancellation. Closing the socket is what makes them return.
        launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                socket.close()
            }
        }
        val connection = Connection(open(socket, url), RtmpSession(url, metadata))
        with(connection) {
            watchForStalls()
            val reader = launch { readUntilClosed() }
            withTimeoutOrNull(publishTimeout) { publishing.await() }
                ?: throw RtmpTimeoutException("The server did not accept the stream in time")
            onPublishing()
            for (tag in tags) {
                exchange { send(tag) }
            }
            isClosing = true
            exchange { close() }
            // Closing at once could discard what is still on its way to the server.
            withTimeoutOrNull(CLOSE_TIMEOUT) { reader.join() }
        }
        coroutineContext.cancelChildren()
    }

    private fun open(socket: Socket, url: RtmpUrl): Socket {
        val timeout = connectTimeout.inWholeMilliseconds.toInt()
        socket.tcpNoDelay = true
        socket.connect(InetSocketAddress(url.host, url.port), timeout)
        if (!url.isSecure) {
            return socket
        }
        val secureSocket = sslSocketFactory.createSocket(socket, url.host, url.port, true) as SSLSocket
        // Off by default for plain sockets. Without it, any valid certificate of any site is accepted.
        secureSocket.sslParameters = secureSocket.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
        secureSocket.soTimeout = timeout
        secureSocket.startHandshake()
        secureSocket.soTimeout = 0
        return secureSocket
    }

    private inner class Connection(socket: Socket, private val session: RtmpSession) {
        private val input = socket.getInputStream()
        private val output = socket.getOutputStream()
        val publishing = CompletableDeferred<Unit>()

        @Volatile
        var isClosing = false

        @Volatile
        private var writeStart: TimeSource.Monotonic.ValueTimeMark? = null

        /** Runs one step of the session and sends its bytes. Locked, so bytes leave in the same order. */
        @Synchronized
        fun exchange(step: RtmpSession.() -> ByteArray) {
            val bytes = session.step()
            if (bytes.isNotEmpty()) {
                writeStart = TimeSource.Monotonic.markNow()
                output.write(bytes)
                output.flush()
                writeStart = null
            }
        }

        fun readUntilClosed() {
            exchange { start() }
            val buffer = ByteArray(READ_BUFFER_SIZE)
            while (true) {
                val size = readOrClosed(buffer)
                if (size < 0) {
                    return
                }
                exchange { receive(buffer, size) }
                if (session.isPublishing) {
                    publishing.complete(Unit)
                }
            }
        }

        private fun readOrClosed(buffer: ByteArray): Int =
            try {
                input.read(buffer).also { if (it < 0) throw RtmpClosedException() }
            } catch (exception: IOException) {
                if (isClosing) -1 else throw exception
            }

        /** When a phone loses its network, a blocked write could otherwise wait for many minutes. */
        fun CoroutineScope.watchForStalls() = launch {
            while (true) {
                delay(minOf(stallTimeout / 4, 1.seconds))
                val elapsed = writeStart?.elapsedNow() ?: continue
                if (elapsed > stallTimeout) {
                    throw RtmpTimeoutException("The server stopped taking data")
                }
            }
        }
    }

    private companion object {
        const val READ_BUFFER_SIZE = 4096
        val CLOSE_TIMEOUT = 1000.milliseconds
    }
}
