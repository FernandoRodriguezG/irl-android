package io.github.fernandorodriguezg.patadeperro.srt

import java.io.Closeable
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketAddress
import java.net.SocketException
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.random.Random

/** Passes packets on in both directions, but loses some of them like a bad mobile network. */
class LossyRelay(serverPort: Int, private val loss: Double) : Closeable {
    private val localhost = InetAddress.getByName("127.0.0.1")
    private val front = DatagramSocket(0, localhost)
    private val back = DatagramSocket(0, localhost)
    private val server = InetSocketAddress(localhost, serverPort)
    val port: Int = front.localPort
    val lost = AtomicInteger()

    @Volatile
    private var client: SocketAddress? = null

    init {
        relay(front, seed = 1) { packet ->
            client = packet.socketAddress
            packet.socketAddress = server
            back.send(packet)
        }
        relay(back, seed = 2) { packet ->
            packet.socketAddress = client
            front.send(packet)
        }
    }

    override fun close() {
        front.close()
        back.close()
    }

    private fun relay(from: DatagramSocket, seed: Int, pass: (DatagramPacket) -> Unit) = thread(isDaemon = true) {
        val random = Random(seed)
        val packet = DatagramPacket(ByteArray(2000), 2000)
        try {
            while (true) {
                packet.length = 2000
                from.receive(packet)
                if (random.nextDouble() < loss) lost.incrementAndGet() else pass(packet)
            }
        } catch (_: SocketException) {
            // Closed.
        }
    }
}
