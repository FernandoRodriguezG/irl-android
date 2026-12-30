package io.github.fernandorodriguezg.patadeperro.streaming

import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** Passes connections on to a server, until the test blocks them to imitate a lost network. */
class TcpProxy(private val host: String, private val hostPort: Int) : Closeable {
    private val listener = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
    private val sockets = CopyOnWriteArrayList<Socket>()
    val port: Int = listener.localPort

    @Volatile
    var isBlocked = false
        set(value) {
            field = value
            if (value) {
                sockets.forEach { it.close() }
            }
        }

    init {
        thread { ignoreClosed { while (true) accept(listener.accept()) } }
    }

    override fun close() {
        listener.close()
        sockets.forEach { it.close() }
    }

    private fun accept(client: Socket) {
        if (isBlocked) {
            client.close()
            return
        }
        val server = Socket(host, hostPort)
        sockets += listOf(client, server)
        thread { copy(client, server) }
        thread { copy(server, client) }
    }

    private fun copy(from: Socket, to: Socket) = ignoreClosed {
        from.use { to.use { from.getInputStream().copyTo(to.getOutputStream()) } }
    }

    private fun ignoreClosed(block: () -> Unit) {
        try {
            block()
        } catch (@Suppress("SwallowedException") exception: IOException) {
            // Either side can end at any time.
        }
    }
}
