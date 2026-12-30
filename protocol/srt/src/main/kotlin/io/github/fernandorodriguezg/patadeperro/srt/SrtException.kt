package io.github.fernandorodriguezg.patadeperro.srt

import java.io.IOException

/** The connection ended or could not be made. */
sealed class SrtException(message: String) : IOException(message)

/** The server answered, but refused the stream. The [code] is from the SRT protocol, or 1000 plus an HTTP code. */
class SrtRejectedException(val code: Int) :
    SrtException("The server refused the stream (code $code). Check the stream id.")

class SrtTimeoutException(message: String) : SrtException(message)

class SrtClosedException : SrtException("The server closed the connection")
