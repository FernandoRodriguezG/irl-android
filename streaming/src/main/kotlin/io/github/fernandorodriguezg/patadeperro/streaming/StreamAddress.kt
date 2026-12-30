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
        override val isEncrypted get() = false
        override val server get() = url.server
        override val key get() = url.streamId.orEmpty()
    }

    companion object {
        fun isSrt(server: String): Boolean = server.trim().startsWith("srt://", ignoreCase = true)

        /** Throws [IllegalArgumentException], without quoting [text] because it holds a secret. */
        fun parse(text: String): StreamAddress =
            if (isSrt(text)) Srt(SrtUrl.parse(text)) else Rtmp(RtmpUrl.parse(text))

        /** The opposite of [server] and [key]. The result holds a secret, so never show or log it. */
        fun join(server: String, key: String): String {
            val start = server.trim()
            val secret = key.trim()
            return when {
                !isSrt(start) -> "${start.trimEnd('/')}/$secret"
                secret.isEmpty() -> start
                else -> {
                    val separator = if ('?' in start) '&' else '?'
                    "$start${separator}streamid=${URLEncoder.encode(secret, "UTF-8").replace("+", "%20")}"
                }
            }
        }
    }
}
