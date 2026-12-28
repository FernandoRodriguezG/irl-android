package io.github.fernandorodriguezg.patadeperro.rtmp

/**
 * Where to publish. As in Moblin, everything after the last slash of the path is the stream key, with its
 * query: `rtmp://host/app/key?token=1`.
 *
 * Parsed by hand because `java.net.URI` rejects characters that real stream keys contain.
 */
class RtmpUrl private constructor(
    val isSecure: Boolean,
    val host: String,
    val port: Int,
    val app: String,
    val streamKey: String,
    private val base: String,
) {
    /** The address without the stream key, as sent in the "connect" command. */
    val connectUrl: String
        get() = if (app.isEmpty()) base else "$base/$app"

    /** Never shows the stream key, so it is safe in logs. */
    override fun toString(): String = "$connectUrl/<redacted>"

    companion object {
        private const val PORT = 1935
        private const val SECURE_PORT = 443
        private const val HOST = """(\[[0-9a-f:.]+]|[^/:@?\[\]\s]+)"""
        private val PATTERN = Regex("(rtmps?)://$HOST(?::(\\d{1,5}))?/(.*)", RegexOption.IGNORE_CASE)

        /** Throws [IllegalArgumentException], without quoting [url] because it holds a secret. */
        fun parse(url: String): RtmpUrl {
            val match = requireNotNull(PATTERN.matchEntire(url.trim())) { "Not a valid RTMP URL" }
            val (scheme, host, port) = match.destructured
            val target = match.groupValues.last()
            val isSecure = scheme.equals("rtmps", ignoreCase = true)
            val portNumber = if (port.isNotEmpty()) port.toInt() else if (isSecure) SECURE_PORT else PORT
            require(portNumber in 1..65_535) { "Invalid port in RTMP URL" }
            val path = target.substringBefore('?')
            val app = path.substringBeforeLast('/', missingDelimiterValue = "")
            val streamKey = path.substringAfterLast('/') + target.removePrefix(path)
            require(streamKey.isNotEmpty()) { "The RTMP URL has no stream key" }
            val base = "${scheme.lowercase()}://$host" + if (port.isEmpty()) "" else ":$portNumber"
            return RtmpUrl(isSecure, host.removeSurrounding("[", "]"), portNumber, app, streamKey, base)
        }
    }
}
