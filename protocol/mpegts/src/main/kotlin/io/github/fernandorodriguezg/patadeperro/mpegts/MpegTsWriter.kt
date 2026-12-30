package io.github.fernandorodriguezg.patadeperro.mpegts

import java.io.ByteArrayOutputStream

/*
 * Follows MpegTsWriter.swift and its siblings in Moblin (MIT, Copyright (c) 2023 Erik Moqvist).
 */

/** [streamType] is from ISO/IEC 13818-1. The [delimiter] has to start every frame. */
enum class TsVideoCodec(internal val streamType: Int, delimiter: List<Int>) {
    H264(0x1B, listOf(0, 0, 0, 1, 0x09, 0xF0)),
    H265(0x24, listOf(0, 0, 0, 1, 0x46, 0x01, 0x50)),
    ;

    internal val delimiter = delimiter.map { it.toByte() }.toByteArray()
}

/**
 * Packs H.264 or H.265 and AAC-LC in an MPEG transport stream, the format that SRT servers expect. Every
 * function returns whole packets of [PACKET_SIZE] bytes, to be sent in the same order.
 *
 * Frames have to come in the order in which they are shown, so without B-frames.
 */
class MpegTsWriter(private val videoCodec: TsVideoCodec, sampleRate: Int, private val channels: Int) {
    private val sampleRateIndex = SAMPLE_RATES.indexOf(sampleRate)
    private val counters = mutableMapOf<Int, Int>()
    private var lastClockUs: Long? = null

    /** The parameter sets, with start codes. They are repeated in every key frame, so viewers can join later. */
    var videoConfig: ByteArray = ByteArray(0)

    init {
        require(sampleRateIndex >= 0) { "Unsupported sample rate $sampleRate" }
        require(channels in 1..2) { "Unsupported number of channels $channels" }
    }

    /** [frame] has start codes, as Android's encoders return it. Key frames also describe the whole stream. */
    fun writeVideo(timeUs: Long, isKeyFrame: Boolean, frame: ByteArray): ByteArray {
        val output = ByteArrayOutputStream()
        if (isKeyFrame) {
            output.writeTable(PROGRAMS_PID, programs())
            output.writeTable(STREAMS_PID, streams())
        }
        val config = if (isKeyFrame) videoConfig else ByteArray(0)
        val content = videoCodec.delimiter + config + frame
        // 0 means unknown, for frames that are too large. The receiver then has to wait for the next frame to
        // know that this one is complete.
        val length = (PES_OPTIONAL_SIZE + content.size).takeIf { it <= 0xFFFF } ?: 0
        val data = pesHeader(VIDEO_STREAM_ID, timeUs, length) + content
        output.writePackets(VIDEO_PID, data, if (isKeyFrame) byteArrayOf(RANDOM_ACCESS) else null)
        return output.toByteArray()
    }

    /** [frame] is raw AAC, without ADTS header. */
    fun writeAudio(timeUs: Long, frame: ByteArray): ByteArray {
        val adts = adtsHeader(frame.size)
        val length = PES_OPTIONAL_SIZE + adts.size + frame.size
        val data = pesHeader(AUDIO_STREAM_ID, timeUs, length) + adts + frame
        val output = ByteArrayOutputStream()
        output.writePackets(AUDIO_PID, data, clockField(timeUs))
        return output.toByteArray()
    }

    /** The receiver's clock has to be corrected at least every 100 ms. Audio frames are regular, so they do it. */
    private fun clockField(timeUs: Long): ByteArray? {
        val last = lastClockUs
        if (last != null && timeUs - last in 0 until CLOCK_INTERVAL_US) {
            return null
        }
        lastClockUs = timeUs
        val clock = ticks(timeUs)
        return byteArrayOf(
            HAS_CLOCK,
            (clock shr 25).toByte(),
            (clock shr 17).toByte(),
            (clock shr 9).toByte(),
            (clock shr 1).toByte(),
            ((clock shl 7) or 0x7E).toByte(),
            0,
        )
    }

    /** [field] is the adaptation field of the first packet, without its length. */
    private fun ByteArrayOutputStream.writePackets(pid: Int, data: ByteArray, field: ByteArray?) {
        var offset = 0
        while (offset < data.size) {
            val isFirst = offset == 0
            var adaptation = if (isFirst && field != null) byteArrayOf(field.size.toByte()) + field else ByteArray(0)
            val size = minOf(data.size - offset, PAYLOAD_SIZE - adaptation.size)
            adaptation = stuff(adaptation, PAYLOAD_SIZE - size)
            writeHeader(pid, isFirst, adaptation.isNotEmpty())
            write(adaptation)
            write(data, offset, size)
            offset += size
        }
    }

    /** The last packet of a frame is filled up through its adaptation field, because it has no length. */
    private fun stuff(adaptation: ByteArray, size: Int): ByteArray {
        if (adaptation.size == size) {
            return adaptation
        }
        val stuffed = ByteArray(size) { STUFFING }
        stuffed[0] = (size - 1).toByte()
        if (size > 1) {
            stuffed[1] = 0 // No flags.
        }
        adaptation.copyInto(stuffed, 1, minOf(1, adaptation.size))
        return stuffed
    }

    private fun ByteArrayOutputStream.writeTable(pid: Int, table: ByteArray) {
        writeHeader(pid, isStart = true, hasAdaptation = false)
        write(0) // The table starts right here.
        write(table)
        repeat(PAYLOAD_SIZE - 1 - table.size) { write(STUFFING.toInt()) }
    }

    private fun ByteArrayOutputStream.writeHeader(pid: Int, isStart: Boolean, hasAdaptation: Boolean) {
        val counter = counters[pid] ?: 0
        counters[pid] = (counter + 1) and 0x0F
        write(SYNC_BYTE)
        write((if (isStart) 0x40 else 0) or (pid shr 8))
        write(pid)
        write((if (hasAdaptation) 0x30 else 0x10) or counter)
    }

    private fun streams(): ByteArray = table(
        id = 2,
        0xE0 or (AUDIO_PID shr 8), AUDIO_PID, // Has the clock.
        0xF0, 0,
        videoCodec.streamType, 0xE0 or (VIDEO_PID shr 8), VIDEO_PID, 0xF0, 0,
        AAC_STREAM_TYPE, 0xE0 or (AUDIO_PID shr 8), AUDIO_PID, 0xF0, 0,
    )

    private fun adtsHeader(frameSize: Int): ByteArray {
        val size = ADTS_SIZE + frameSize
        return byteArrayOf(
            0xFF.toByte(),
            0xF1.toByte(), // MPEG-4, without checksum.
            (0x40 or (sampleRateIndex shl 2)).toByte(), // AAC-LC.
            ((channels shl 6) or (size shr 11)).toByte(),
            (size shr 3).toByte(),
            ((size shl 5) or 0x1F).toByte(),
            0xFC.toByte(),
        )
    }

    companion object {
        const val PACKET_SIZE = 188
        internal const val STREAMS_PID = 4095
        internal const val VIDEO_PID = 256
        internal const val AUDIO_PID = 257
        private const val PAYLOAD_SIZE = PACKET_SIZE - 4
        private const val PROGRAMS_PID = 0
        private const val SYNC_BYTE = 0x47
        private const val STUFFING: Byte = -1
        private const val RANDOM_ACCESS: Byte = 0x40
        private const val HAS_CLOCK: Byte = 0x10
        private const val VIDEO_STREAM_ID = 0xE0
        private const val AUDIO_STREAM_ID = 0xC0
        private const val AAC_STREAM_TYPE = 0x0F
        private const val PES_OPTIONAL_SIZE = 8
        private const val ADTS_SIZE = 7
        private const val CLOCK_INTERVAL_US = 75_000L
        private val SAMPLE_RATES =
            listOf(96_000, 88_200, 64_000, 48_000, 44_100, 32_000, 24_000, 22_050, 16_000, 12_000, 11_025, 8_000)

        private fun programs(): ByteArray = table(id = 0, 0, 1, 0xE0 or (STREAMS_PID shr 8), STREAMS_PID)

        /** Both tables have the same frame: a length, five fixed bytes, the content and a checksum. */
        private fun table(id: Int, vararg content: Int): ByteArray {
            val length = 5 + content.size + 4
            val header = intArrayOf(id, 0xB0 or (length shr 8), length, 0, 1, 0xC1, 0, 0)
            val table = (header + content).map { it.toByte() }.toByteArray()
            val checksum = crc32(table)
            return table + ByteArray(4) { (checksum shr (24 - 8 * it)).toByte() }
        }

        private fun pesHeader(streamId: Int, timeUs: Long, length: Int): ByteArray {
            val time = ticks(timeUs)
            return byteArrayOf(
                0, 0, 1, streamId.toByte(),
                (length shr 8).toByte(), length.toByte(),
                0x80.toByte(), 0x80.toByte(), 5, // Only the time when it is shown.
                (0x21 or ((time shr 29).toInt() and 0x0E)).toByte(),
                (time shr 22).toByte(),
                ((time shr 14) or 1).toByte(),
                (time shr 7).toByte(),
                ((time shl 1) or 1).toByte(),
            )
        }

        /** Time in units of 1/90,000 s. It has 33 bits, so it starts again after 26 hours. */
        private fun ticks(timeUs: Long): Long = (timeUs * 9 / 100) and 0x1_FFFF_FFFFL
    }
}

/** The variant of MPEG-2, which `java.util.zip.CRC32` does not have. */
internal fun crc32(data: ByteArray): Int {
    var crc = -1
    for (byte in data) {
        crc = crc xor (byte.toInt() shl 24)
        repeat(8) { crc = if (crc < 0) (crc shl 1) xor 0x04C11DB7 else crc shl 1 }
    }
    return crc
}
