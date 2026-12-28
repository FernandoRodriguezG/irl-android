package io.github.fernandorodriguezg.patadeperro.rtmp

/** Reads big-endian values and never past the end: malformed input throws [RtmpProtocolException]. */
internal class ByteReader(private val data: ByteArray) {
    private var position = 0

    val remaining: Int
        get() = data.size - position

    fun readUInt8(): Int {
        require(1)
        return data[position++].toInt() and 0xFF
    }

    fun readUInt16(): Int = (readUInt8() shl 8) or readUInt8()

    fun readUInt32(): UInt = (readUInt16().toUInt() shl 16) or readUInt16().toUInt()

    fun readDouble(): Double {
        val high = readUInt32().toLong()
        val low = readUInt32().toLong()
        return Double.fromBits((high shl 32) or low)
    }

    fun readUtf8(size: Int): String {
        require(size)
        return data.decodeToString(position, position + size).also { position += size }
    }

    private fun require(size: Int) {
        if (size < 0 || size > remaining) {
            throw RtmpProtocolException("Needed $size bytes, only $remaining left")
        }
    }
}
