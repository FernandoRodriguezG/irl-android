package io.github.fernandorodriguezg.patadeperro.srt

import java.io.Closeable
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketAddress
import java.net.SocketException
import java.util.concurrent.LinkedBlockingQueue
import kotlin.concurrent.thread

/** Passes packets on to the server at no more than [bitrate], like a mobile network with a long queue. */
class SlowRelay(serverPort: Int, @Volatile var bitrate: Int) : Closeable {
    private val localhost = InetAddress.getByName("127.0.0.1")
    private val front = DatagramSocket(0, localhost)
    private val back = DatagramSocket(0, localhost)
    private val server = InetSocketAddress(localhost, serverPort)
    private val queue = LinkedBlockingQueue<ByteArray>(QUEUE_SIZE)
    val port: Int = front.localPort

    @Volatile
    private var client: SocketAddress? = null

    init {
        relay(front) { packet ->
            client = packet.socketAddress
            queue.offer(packet.data.copyOf(packet.length)) // What does not fit is lost.
        }
        relay(back) { packet ->
            packet.socketAddress = client
            front.send(packet)
        }
        whileOpen {
            var freeAt = System.nanoTime()
            while (true) {
                val bytes = queue.take()
                freeAt = maxOf(freeAt, System.nanoTime()) + bytes.size * 8_000_000_000L / bitrate
                Thread.sleep(((freeAt - System.nanoTime()) / 1_000_000).coerceAtLeast(0))
                back.send(DatagramPacket(bytes, bytes.size, server))
            }
        }
    }

    override fun close() {
        front.close()
        back.close()
        queue.offer(ByteArray(0)) // Wakes up the thread that sends.
    }

    private fun relay(from: DatagramSocket, pass: (DatagramPacket) -> Unit) = whileOpen {
        val packet = DatagramPacket(ByteArray(2000), 2000)
        while (true) {
            packet.length = 2000
            from.receive(packet)
            pass(packet)
        }
    }

    private fun whileOpen(block: () -> Unit) = thread(isDaemon = true) {
        try {
            block()
        } catch (_: SocketException) {
            // Closed.
        }
    }

    private companion object {
        const val QUEUE_SIZE = 200
    }
}
