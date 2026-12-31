package io.github.fernandorodriguezg.patadeperro.srt

import java.io.IOException

/** The connection ended or could not be made. */
sealed class SrtException(message: String) : IOException(message)

/** The server answered, but refused the stream. The [code] is from the SRT protocol, or 1000 plus an HTTP code. */
class SrtRejectedException(val code: Int) : SrtException(
    when (code) {
        WRONG_PASSPHRASE -> "The server did not accept the passphrase"
        PASSPHRASE_MISMATCH -> "Either the server needs a passphrase, or it does not support one"
        else -> "The server refused the stream (code $code). Check the stream id."
    },
) {
    internal companion object {
        const val WRONG_PASSPHRASE = 1010
        const val PASSPHRASE_MISMATCH = 1011
    }
}

class SrtTimeoutException(message: String) : SrtException(message)

class SrtClosedException : SrtException("The server closed the connection")
