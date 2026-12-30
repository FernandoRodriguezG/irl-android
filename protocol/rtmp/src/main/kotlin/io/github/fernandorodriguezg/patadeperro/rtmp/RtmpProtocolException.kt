package io.github.fernandorodriguezg.patadeperro.rtmp

import java.io.IOException

/** The peer sent something that is not valid RTMP. The connection cannot be used any more. */
class RtmpProtocolException(message: String) : IOException(message)

/** The server answered, but refused the stream. Trying again only helps if something changes. */
class RtmpRejectedException(val code: String, description: String?) :
    IOException(listOfNotNull(code, description).joinToString(": "))

/** The server did not answer, or stopped taking data. */
class RtmpTimeoutException(message: String) : IOException(message)

/** The server closed the connection. Some, such as Twitch, do only this when the stream key is wrong. */
class RtmpClosedException :
    IOException("The server closed the connection. If this happens at the start, check the stream key.")
