package io.github.fernandorodriguezg.patadeperro.rtmp

import java.io.IOException

/** The peer sent something that is not valid RTMP. The connection cannot be used any more. */
class RtmpProtocolException(message: String) : IOException(message)
