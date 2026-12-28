package io.github.fernandorodriguezg.patadeperro.rtmp

internal fun hex(vararg parts: String): ByteArray =
    parts.joinToString("").filterNot { it.isWhitespace() }.hexToByteArray()
