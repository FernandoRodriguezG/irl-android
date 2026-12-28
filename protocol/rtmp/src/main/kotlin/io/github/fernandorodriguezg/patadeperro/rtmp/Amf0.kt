package io.github.fernandorodriguezg.patadeperro.rtmp

/**
 * A value in AMF0, the format of RTMP commands and metadata.
 *
 * Based on `Amf.swift` in Moblin, Copyright (c) 2023 Erik Moqvist, MIT License.
 */
sealed interface Amf0Value {
    data class Number(val value: Double) : Amf0Value

    data class Bool(val value: Boolean) : Amf0Value

    data class Text(val value: String) : Amf0Value

    data class Object(val properties: Map<String, Amf0Value>) : Amf0Value

    data class EcmaArray(val properties: Map<String, Amf0Value>) : Amf0Value

    data class StrictArray(val items: List<Amf0Value>) : Amf0Value

    data class Date(val millisSinceEpoch: Double) : Amf0Value

    data object Null : Amf0Value

    data object Undefined : Amf0Value
}

object Amf0 {
    /** Encodes [values] one after another, as in the body of a command. */
    fun encode(vararg values: Amf0Value): ByteArray {
        val writer = ByteWriter()
        values.forEach { writer.writeValue(it) }
        return writer.toByteArray()
    }

    /** Decodes all values in [data]. Throws [RtmpProtocolException] if any of them is malformed. */
    fun decode(data: ByteArray): List<Amf0Value> {
        val reader = ByteReader(data)
        return buildList {
            while (reader.remaining > 0) {
                add(reader.readValue(depth = 0))
            }
        }
    }
}

private const val NUMBER = 0x00
private const val BOOLEAN = 0x01
private const val STRING = 0x02
private const val OBJECT = 0x03
private const val NULL = 0x05
private const val UNDEFINED = 0x06
private const val ECMA_ARRAY = 0x08
private const val OBJECT_END = 0x09
private const val STRICT_ARRAY = 0x0A
private const val DATE = 0x0B
private const val LONG_STRING = 0x0C
private const val UNSUPPORTED = 0x0D

private const val MAX_SHORT_STRING_SIZE = 0xFFFF

/** Same limit as Moblin. Without one, nested input could overflow the stack. */
private const val MAX_DEPTH = 32

private fun ByteWriter.writeValue(value: Amf0Value) {
    when (value) {
        is Amf0Value.Number -> {
            writeUInt8(NUMBER)
            writeDouble(value.value)
        }
        is Amf0Value.Bool -> {
            writeUInt8(BOOLEAN)
            writeUInt8(if (value.value) 1 else 0)
        }
        is Amf0Value.Text -> writeText(value.value)
        is Amf0Value.Object -> {
            writeUInt8(OBJECT)
            writeProperties(value.properties)
        }
        is Amf0Value.EcmaArray -> {
            writeUInt8(ECMA_ARRAY)
            writeUInt32(value.properties.size.toUInt())
            writeProperties(value.properties)
        }
        is Amf0Value.StrictArray -> {
            writeUInt8(STRICT_ARRAY)
            writeUInt32(value.items.size.toUInt())
            value.items.forEach { writeValue(it) }
        }
        is Amf0Value.Date -> {
            writeUInt8(DATE)
            writeDouble(value.millisSinceEpoch)
            writeUInt16(0) // Time zone, reserved.
        }
        Amf0Value.Null -> writeUInt8(NULL)
        Amf0Value.Undefined -> writeUInt8(UNDEFINED)
    }
}

private fun ByteWriter.writeText(value: String) {
    val bytes = value.encodeToByteArray()
    if (bytes.size <= MAX_SHORT_STRING_SIZE) {
        writeUInt8(STRING)
        writeUInt16(bytes.size)
    } else {
        writeUInt8(LONG_STRING)
        writeUInt32(bytes.size.toUInt())
    }
    writeBytes(bytes)
}

private fun ByteWriter.writeProperties(properties: Map<String, Amf0Value>) {
    for ((name, value) in properties) {
        val bytes = name.encodeToByteArray()
        // An empty name would end the object early.
        require(bytes.size in 1..MAX_SHORT_STRING_SIZE) { "Invalid property name size: ${bytes.size}" }
        writeUInt16(bytes.size)
        writeBytes(bytes)
        writeValue(value)
    }
    writeUInt16(0)
    writeUInt8(OBJECT_END)
}

private fun ByteReader.readValue(depth: Int): Amf0Value {
    if (depth >= MAX_DEPTH) {
        throw RtmpProtocolException("AMF0 value is nested too deep")
    }
    return when (val type = readUInt8()) {
        NUMBER -> Amf0Value.Number(readDouble())
        BOOLEAN -> Amf0Value.Bool(readUInt8() != 0)
        STRING -> Amf0Value.Text(readUtf8(readUInt16()))
        LONG_STRING -> Amf0Value.Text(readUtf8(readSize()))
        OBJECT -> Amf0Value.Object(readProperties(depth))
        ECMA_ARRAY -> {
            // The count is only a hint, and some servers always send 0.
            readUInt32()
            Amf0Value.EcmaArray(readProperties(depth))
        }
        STRICT_ARRAY -> Amf0Value.StrictArray(readItems(depth))
        DATE -> Amf0Value.Date(readDouble()).also { readUInt16() }
        NULL -> Amf0Value.Null
        UNDEFINED, UNSUPPORTED -> Amf0Value.Undefined
        else -> throw RtmpProtocolException("Unsupported AMF0 type $type")
    }
}

private fun ByteReader.readProperties(depth: Int): Map<String, Amf0Value> =
    buildMap {
        while (true) {
            val name = readUtf8(readUInt16())
            if (name.isEmpty()) {
                break
            }
            put(name, readValue(depth + 1))
        }
        if (readUInt8() != OBJECT_END) {
            throw RtmpProtocolException("AMF0 object has no end marker")
        }
    }

private fun ByteReader.readItems(depth: Int): List<Amf0Value> {
    // Every item takes at least one byte, so readSize also bounds the number of items.
    val count = readSize()
    return buildList { repeat(count) { add(readValue(depth + 1)) } }
}

private fun ByteReader.readSize(): Int {
    val size = readUInt32()
    if (size > remaining.toUInt()) {
        throw RtmpProtocolException("AMF0 size $size is larger than the data")
    }
    return size.toInt()
}
