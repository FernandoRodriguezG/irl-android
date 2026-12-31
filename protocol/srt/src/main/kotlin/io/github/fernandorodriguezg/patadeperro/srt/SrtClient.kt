package io.github.fernandorodriguezg.patadeperro.srt

import kotlinx.coroutines.CompletableDeferred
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
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.PortUnreachableException
import java.security.SecureRandom
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Publishes streams over SRT, as the side that calls. */
class SrtClient {
    /**
     * Connects and sends [data], an MPEG transport stream, until that channel is closed. Then it waits for
     * the latency, so that viewers get the end too. [onPublishing] is called when the server accepts the
     * stream; data should only be produced from then on. From there, [onStats] is called every 200 ms.
     *
     * Throws an [IOException] if the connection fails at any point. Cancelling the coroutine closes it.
     */
    suspend fun publish(
        url: SrtUrl,
        data: ReceiveChannel<ByteArray>,
        onStats: (SrtStats) -> Unit = {},
        onPublishing: () -> Unit = {},
    ) {
        try {
            connectAndPublish(url, data, onStats, onPublishing)
        } catch (exception: IOException) {
            // Cancelling closes the socket, which then fails. The caller should only see the cancellation.
            currentCoroutineContext().ensureActive()
            throw exception
        }
    }

    private suspend fun connectAndPublish(
        url: SrtUrl,
        data: ReceiveChannel<ByteArray>,
        onStats: (SrtStats) -> Unit,
        onPublishing: () -> Unit,
    ) = withContext(Dispatchers.IO) {
        val socket = DatagramSocket()
        // Blocking socket calls ignore cancellation. Closing the socket is what makes them return.
        launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                socket.close()
            }
        }
        // From here on, the system only lets packets from this address through.
        socket.connect(InetSocketAddress(InetAddress.getByName(url.host), url.port))
        val connection = Connection(socket, url)
        connection.exchange { start(it) }
        launch { connection.receive() }
        launch { connection.keepSending() }
        connection.isReady.await()
        onPublishing()
        launch { connection.report(onStats) }
        for (bytes in data) {
            connection.exchange { send(bytes, it) }
        }
        withTimeoutOrNull(FLUSH_TIMEOUT) { connection.flush() }
        // Until then the server holds back the end of the stream, and it would throw that away.
        delay(connection.exchange { latencyMs }.milliseconds + CLOSE_MARGIN)
        connection.close()
        coroutineContext.cancelChildren()
    }

    private class Connection(private val socket: DatagramSocket, url: SrtUrl) {
        private val session = SrtSession(
            url.streamId,
            url.latencyMs,
            url.passphrase?.let { Encryption(it, url.keyLength, SecureRandom()) },
            output = ::send,
        )
        val isReady = CompletableDeferred<Unit>()

        @Volatile
        private var isClosing = false

        @Synchronized
        fun <T> exchange(step: SrtSession.(nowUs: Long) -> T): T = session.step(System.nanoTime() / 1000)

        fun close() {
            isClosing = true
            exchange { close(it) }
        }

        fun receive() {
            val packet = DatagramPacket(ByteArray(RECEIVE_SIZE), RECEIVE_SIZE)
            while (receiveOrClosed(packet)) {
                exchange { receive(packet.data, packet.length, it) }
                if (exchange { isConnected }) {
                    isReady.complete(Unit)
                }
            }
        }

        private fun receiveOrClosed(packet: DatagramPacket): Boolean =
            try {
                packet.length = RECEIVE_SIZE
                socket.receive(packet)
                true
            } catch (exception: IOException) {
                if (isClosing) false else throw exception
            }

        suspend fun keepSending() {
            while (true) {
                exchange { tick(it) }
                delay(TICK)
            }
        }

        suspend fun report(onStats: (SrtStats) -> Unit) {
            val sent = ArrayDeque(listOf(exchange { sentBytes }))
            while (true) {
                delay(1.seconds / REPORTS_PER_SECOND)
                val stats = exchange {
                    sent += sentBytes
                    // At the start there is less than a second to look at.
                    val bitrate = (sent.last() - sent.first()) * 8 * REPORTS_PER_SECOND / (sent.size - 1)
                    SrtStats(roundTripMs, unconfirmed, bitrate)
                }
                if (sent.size > REPORTS_PER_SECOND) {
                    sent.removeFirst()
                }
                onStats(stats)
            }
        }

        suspend fun flush() {
            while (!exchange { isFlushed }) {
                delay(TICK)
            }
        }

        private fun send(packet: ByteArray) {
            try {
                socket.send(DatagramPacket(packet, packet.size))
            } catch (exception: PortUnreachableException) {
                throw exception
            } catch (@Suppress("SwallowedException") exception: IOException) {
                // The same as a lost packet, for example while the phone changes networks. If it lasts, the
                // session notices that the server does not answer.
            }
        }
    }

    private companion object {
        const val RECEIVE_SIZE = 1500
        const val REPORTS_PER_SECOND = 5
        val TICK = 5.milliseconds
        val FLUSH_TIMEOUT = 2.seconds
        val CLOSE_MARGIN = 250.milliseconds // The clocks of both sides are not exactly equal.
    }
}
