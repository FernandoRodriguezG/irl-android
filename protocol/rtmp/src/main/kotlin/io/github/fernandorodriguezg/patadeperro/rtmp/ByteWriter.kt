package io.github.fernandorodriguezg.patadeperro.rtmp

import java.io.ByteArrayOutputStream

/** Writes big-endian values. */
internal class ByteWriter {
    private val output = ByteArrayOutputStream()

    fun writeUInt8(value: Int) = output.write(value)

    fun writeUInt16(value: Int) {
        writeUInt8(value shr 8)
        writeUInt8(value)
    }

    fun writeUInt24(value: Int) {
        writeUInt8(value shr 16)
        writeUInt16(value)
    }

    fun writeUInt32(value: UInt) {
        writeUInt16((value shr 16).toInt())
        writeUInt16(value.toInt())
    }

    fun writeUInt32LittleEndian(value: UInt) = writeUInt32(value.toInt().reverseBytes().toUInt())

    fun writeDouble(value: Double) {
        val bits = value.toRawBits()
        writeUInt32((bits ushr 32).toUInt())
        writeUInt32(bits.toUInt())
    }

    fun writeBytes(bytes: ByteArray, offset: Int = 0, size: Int = bytes.size) = output.write(bytes, offset, size)

    fun toByteArray(): ByteArray = output.toByteArray()

    private fun Int.reverseBytes(): Int = Integer.reverseBytes(this)
}
