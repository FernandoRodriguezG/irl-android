package io.github.fernandorodriguezg.patadeperro.streaming

import io.github.fernandorodriguezg.patadeperro.rtmp.RtmpUrl
import io.github.fernandorodriguezg.patadeperro.srt.SrtUrl
import java.net.URLEncoder

/** Where to stream, over any protocol that the app supports. */
sealed interface StreamAddress {
    val host: String
    val port: Int
    val isEncrypted: Boolean

    /** The address without its secret part, which is the [key]. */
    val server: String
    val key: String

    /** Encrypts SRT. Another secret. */
    val passphrase: String get() = ""

    class Rtmp(val url: RtmpUrl) : StreamAddress {
        override val host get() = url.host
        override val port get() = url.port
        override val isEncrypted get() = url.isSecure
        override val server get() = url.connectUrl
        override val key get() = url.streamKey
    }

    class Srt(val url: SrtUrl) : StreamAddress {
        override val host get() = url.host
        override val port get() = url.port
        override val isEncrypted get() = url.passphrase != null
        override val server get() = url.server
        override val key get() = url.streamId.orEmpty()
        override val passphrase get() = url.passphrase.orEmpty()
    }

    companion object {
        fun isSrt(server: String): Boolean = server.trim().startsWith("srt://", ignoreCase = true)

        /** Throws [IllegalArgumentException], without quoting [text] because it holds a secret. */
        fun parse(text: String): StreamAddress =
            if (isSrt(text)) Srt(SrtUrl.parse(text)) else Rtmp(RtmpUrl.parse(text))

        /** The opposite of [server], [key] and [passphrase]. The result holds a secret, so never show or log it. */
        fun join(server: String, key: String, passphrase: String = ""): String {
            val start = server.trim()
            if (!isSrt(start)) {
                return "${start.trimEnd('/')}/${key.trim()}"
            }
            val secrets = listOf("streamid" to key.trim(), "passphrase" to passphrase)
                .filter { (_, value) -> value.isNotEmpty() }
                .map { (name, value) -> "$name=${URLEncoder.encode(value, "UTF-8").replace("+", "%20")}" }
            val separator = if (secrets.isEmpty()) "" else if ('?' in start) "&" else "?"
            return start + separator + secrets.joinToString("&")
        }
    }
}
