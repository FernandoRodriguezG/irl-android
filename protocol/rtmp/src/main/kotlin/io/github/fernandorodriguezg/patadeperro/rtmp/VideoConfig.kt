package io.github.fernandorodriguezg.patadeperro.rtmp

/*
 * Android encoders separate NAL units with start codes ("Annex B"). RTMP wants a length before each unit,
 * and the parameter sets apart, in a configuration record. iOS returns the RTMP form directly, so this
 * file has no counterpart in Moblin.
 */

private const val H264_SPS = 7
private const val H264_PPS = 8
private const val H264_DELIMITER = 9
private const val H265_VPS = 32
private const val H265_SPS = 33
private const val H265_PPS = 34
private const val H265_DELIMITER = 35

private const val H264_BASELINE = 66
private const val H264_MAIN = 77
private const val H264_EXTENDED = 88

/** Builds an AVCDecoderConfigurationRecord from the encoder's parameter sets (`csd-0` and `csd-1`). */
fun h264Config(annexB: ByteArray): ByteArray {
    val units = splitAnnexB(annexB)
    val sps = units.parameterSet(VideoCodec.H264, H264_SPS)
    val pps = units.parameterSet(VideoCodec.H264, H264_PPS)
    val bits = BitReader(removeEmulationPrevention(sps))
    bits.skip(8)
    val profile = bits.read(8)
    val compatibility = bits.read(8)
    val level = bits.read(8)

    val writer = ByteWriter()
    writer.writeUInt8(1)
    writer.writeUInt8(profile)
    writer.writeUInt8(compatibility)
    writer.writeUInt8(level)
    writer.writeUInt8(0xFF) // Lengths take 4 bytes.
    writer.writeUInt8(0xE1) // One SPS.
    writer.writeUnit(sps)
    writer.writeUInt8(1)
    writer.writeUnit(pps)
    if (profile !in setOf(H264_BASELINE, H264_MAIN, H264_EXTENDED)) {
        bits.readExpGolomb() // SPS id.
        val chromaFormat = bits.readChromaFormat()
        writer.writeUInt8(0xFC or chromaFormat)
        writer.writeUInt8(0xF8 or bits.readExpGolomb()) // Luma bit depth - 8.
        writer.writeUInt8(0xF8 or bits.readExpGolomb()) // Chroma bit depth - 8.
        writer.writeUInt8(0)
    }
    return writer.toByteArray()
}

/** Builds an HEVCDecoderConfigurationRecord from the encoder's parameter sets (`csd-0`). */
fun h265Config(annexB: ByteArray): ByteArray {
    val units = splitAnnexB(annexB)
    val sps = units.parameterSet(VideoCodec.H265, H265_SPS)
    val rawSps = removeEmulationPrevention(sps)
    val bits = BitReader(rawSps)
    bits.skip(16 + 4)
    val subLayers = bits.read(3) // Minus 1.
    val isNested = bits.read(1)
    bits.skip(PROFILE_TIER_LEVEL_SIZE * 8)
    bits.skipSubLayers(subLayers)
    bits.readExpGolomb() // SPS id.
    val chromaFormat = bits.readChromaFormat()
    repeat(2) { bits.readExpGolomb() } // Width and height.
    if (bits.read(1) == 1) {
        repeat(4) { bits.readExpGolomb() } // Cropping.
    }

    val writer = ByteWriter()
    writer.writeUInt8(1)
    writer.writeBytes(rawSps, offset = 3, size = PROFILE_TIER_LEVEL_SIZE)
    writer.writeUInt16(0xF000) // Segmentation: unknown.
    writer.writeUInt8(0xFC) // Parallelism: unknown.
    writer.writeUInt8(0xFC or chromaFormat)
    writer.writeUInt8(0xF8 or bits.readExpGolomb()) // Luma bit depth - 8.
    writer.writeUInt8(0xF8 or bits.readExpGolomb()) // Chroma bit depth - 8.
    writer.writeUInt16(0) // Average frame rate: unknown.
    writer.writeUInt8(((subLayers + 1) shl 3) or (isNested shl 2) or 3) // Lengths take 4 bytes.
    val types = listOf(H265_VPS, H265_SPS, H265_PPS)
    writer.writeUInt8(types.size)
    for (type in types) {
        writer.writeUInt8(0x80 or type)
        writer.writeUInt16(1)
        writer.writeUnit(units.parameterSet(VideoCodec.H265, type))
    }
    return writer.toByteArray()
}

/** Leaves out parameter sets, which travel in the configuration record, and frame delimiters. */
internal fun annexBToLengthPrefixed(codec: VideoCodec, annexB: ByteArray): ByteArray {
    val skipped = when (codec) {
        VideoCodec.H264 -> setOf(H264_SPS, H264_PPS, H264_DELIMITER)
        VideoCodec.H265 -> setOf(H265_VPS, H265_SPS, H265_PPS, H265_DELIMITER)
    }
    val writer = ByteWriter()
    for (unit in splitAnnexB(annexB)) {
        if (unit.nalType(codec) !in skipped) {
            writer.writeUInt32(unit.size.toUInt())
            writer.writeBytes(unit)
        }
    }
    return writer.toByteArray()
}

/** Returns the NAL units of [data] without their start codes (`00 00 01`, often after another `00`). */
internal fun splitAnnexB(data: ByteArray): List<ByteArray> =
    buildList {
        var unitStart = -1
        var index = 0
        while (index <= data.size) {
            val isStartCode = data.isStartCode(index)
            if ((isStartCode || index == data.size) && unitStart >= 0) {
                // A unit never ends in 0, so zeros before a start code are padding.
                var unitEnd = index
                while (unitEnd > unitStart && data[unitEnd - 1] == 0.toByte()) {
                    unitEnd--
                }
                if (unitEnd > unitStart) {
                    add(data.copyOfRange(unitStart, unitEnd))
                }
            }
            if (isStartCode) {
                index += 3
                unitStart = index
            } else {
                index++
            }
        }
    }

private fun ByteArray.isStartCode(index: Int): Boolean =
    index + 2 < size && this[index] == 0.toByte() && this[index + 1] == 0.toByte() && this[index + 2] == 1.toByte()

internal fun ByteArray.nalType(codec: VideoCodec): Int =
    when (codec) {
        VideoCodec.H264 -> this[0].toInt() and 0x1F
        VideoCodec.H265 -> (this[0].toInt() shr 1) and 0x3F
    }

private fun List<ByteArray>.parameterSet(codec: VideoCodec, type: Int): ByteArray =
    requireNotNull(firstOrNull { it.nalType(codec) == type }) { "$codec parameter set $type is missing" }

/** Encoders insert a 3 after two zeros, so that data never looks like a start code. */
private fun removeEmulationPrevention(unit: ByteArray): ByteArray {
    val writer = ByteWriter()
    var zeros = 0
    for (byte in unit) {
        if (zeros >= 2 && byte == 3.toByte()) {
            zeros = 0
            continue
        }
        zeros = if (byte == 0.toByte()) zeros + 1 else 0
        writer.writeUInt8(byte.toInt())
    }
    return writer.toByteArray()
}

private const val PROFILE_TIER_LEVEL_SIZE = 12
private const val CHROMA_444 = 3

private fun ByteWriter.writeUnit(unit: ByteArray) {
    writeUInt16(unit.size)
    writeBytes(unit)
}

private fun BitReader.readChromaFormat(): Int =
    readExpGolomb().also {
        if (it == CHROMA_444) {
            skip(1)
        }
    }

private fun BitReader.skipSubLayers(count: Int) {
    if (count == 0) {
        return
    }
    val flags = List(count) { read(1) to read(1) }
    skip((8 - count) * 2)
    for ((hasProfile, hasLevel) in flags) {
        skip(hasProfile * 88 + hasLevel * 8)
    }
}

private class BitReader(private val data: ByteArray) {
    private var position = 0

    fun read(count: Int): Int {
        var value = 0
        repeat(count) {
            require(position < data.size * 8) { "Parameter set is too short" }
            value = (value shl 1) or ((data[position / 8].toInt() shr (7 - position % 8)) and 1)
            position++
        }
        return value
    }

    fun skip(count: Int) {
        position += count
    }

    fun readExpGolomb(): Int {
        var zeros = 0
        while (read(1) == 0) {
            zeros++
        }
        require(zeros < 31) { "Invalid number in parameter set" }
        return (1 shl zeros) - 1 + read(zeros)
    }
}
