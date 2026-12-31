package io.github.fernandorodriguezg.patadeperro.srt

import java.net.URLDecoder

/**
 * Where to publish: `srt://host:port?streamid=...&latency=...&passphrase=...&pbkeylen=...`, with the latency
 * in milliseconds and the length of the encryption key in bytes. The stream id often holds a key, so it is a
 * secret, like the passphrase.
 *
 * Parsed by hand, because `java.net.URI` rejects characters that real stream ids contain.
 */
class SrtUrl private constructor(
    val host: String,
    val port: Int,
    val streamId: String?,
    val latencyMs: Int,
    val passphrase: String?,
    val keyLength: Int,
) {
    /** The address without the secrets. */
    val server: String
        get() = "srt://${if (':' in host) "[$host]" else host}:$port?latency=$latencyMs" +
            if (keyLength == DEFAULT_KEY_LENGTH) "" else "&pbkeylen=$keyLength"

    /** Never shows the secrets, so it is safe in logs. */
    override fun toString(): String = "$server&streamid=<redacted>"

    companion object {
        internal const val DEFAULT_LATENCY_MS = 3000 // As in Moblin.
        private const val MAX_STREAM_ID_SIZE = 512
        private const val DEFAULT_KEY_LENGTH = 16
        private val KEY_LENGTHS = setOf(16, 24, 32)
        private val PASSPHRASE_SIZES = 10..79
        private val PATTERN =
            Regex("""srt://(\[[0-9a-f:.]+]|[^/:@?#\[\]\s]+):(\d{1,5})/?(?:\?(.*))?""", RegexOption.IGNORE_CASE)

        /** Throws [IllegalArgumentException], without quoting [url] because it holds a secret. */
        fun parse(url: String): SrtUrl {
            val match = requireNotNull(PATTERN.matchEntire(url.trim())) {
                "Not a valid SRT URL. It needs a port, as in srt://host:port"
            }
            val (host, port, query) = match.destructured
            require(port.toInt() in 1..65_535) { "Invalid port in SRT URL" }
            val parameters = query.split('&').associate {
                it.substringBefore('=').lowercase() to decode(it.substringAfter('=', ""))
            }
            val passphrase = parameters["passphrase"]?.ifEmpty { null }
            require(passphrase == null || passphrase.toByteArray().size in PASSPHRASE_SIZES) {
                "The SRT passphrase must have between 10 and 79 characters"
            }
            // 0 means that the other side may choose.
            val keyLength = parameters["pbkeylen"]?.takeIf { it != "0" }?.let { it.toIntOrNull() ?: -1 }
                ?: DEFAULT_KEY_LENGTH
            require(keyLength in KEY_LENGTHS) { "The pbkeylen in the SRT URL must be 16, 24 or 32" }
            val streamId = parameters["streamid"]?.ifEmpty { null }
            require(streamId == null || streamId.toByteArray().size <= MAX_STREAM_ID_SIZE) {
                "The stream id in the SRT URL is too long"
            }
            val latency = parameters["latency"]?.let { it.toIntOrNull() ?: -1 } ?: DEFAULT_LATENCY_MS
            require(latency in 0..0xFFFF) { "Invalid latency in SRT URL" }
            return SrtUrl(host.removeSurrounding("[", "]"), port.toInt(), streamId, latency, passphrase, keyLength)
        }

        private fun decode(value: String): String =
            try {
                URLDecoder.decode(value.replace("+", "%2B"), "UTF-8")
            } catch (@Suppress("SwallowedException") exception: IllegalArgumentException) {
                // The message would quote part of the secret.
                throw IllegalArgumentException("Invalid percent encoding in SRT URL")
            }
    }
}
