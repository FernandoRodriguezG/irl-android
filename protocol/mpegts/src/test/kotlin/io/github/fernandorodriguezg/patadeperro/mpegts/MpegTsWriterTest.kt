package io.github.fernandorodriguezg.patadeperro.mpegts

import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class MpegTsWriterTest {
    private val writer = MpegTsWriter(TsVideoCodec.H264, sampleRate = 48_000, channels = 1)

    @Test
    fun `frames of every size survive`() {
        for (size in 0..600) {
            val frame = ByteArray(size) { (it * 7).toByte() }
            for (isKeyFrame in listOf(false, true)) {
                val video = payload(writer.writeVideo(0, isKeyFrame, frame), MpegTsWriter.VIDEO_PID)
                assertContentEquals(TsVideoCodec.H264.delimiter + frame, video.drop(PES_SIZE).toByteArray())
            }
            // Audio with and without a clock.
            for (timeUs in listOf(size * 1_000_000L, size * 1_000_000L + 1)) {
                val audio = payload(writer.writeAudio(timeUs, frame), MpegTsWriter.AUDIO_PID)
                assertEquals(audio.size - 6, (audio[4].toUByte().toInt() shl 8) or audio[5].toUByte().toInt())
                assertContentEquals(frame, audio.drop(PES_SIZE + 7).toByteArray())
            }
        }
    }

    @Test
    fun `counts the packets of each stream`() {
        val counters = List(20) { packets(writer.writeVideo(0, false, ByteArray(1))).single()[3].toInt() and 0x0F }
        assertEquals(List(20) { it % 16 }, counters)
    }

    @Test
    fun `key frames carry the tables and the parameter sets`() {
        writer.videoConfig = byteArrayOf(0, 0, 0, 1, 0x67)
        val data = writer.writeVideo(0, true, byteArrayOf(0, 0, 0, 1, 0x65))
        assertEquals(listOf(0, MpegTsWriter.STREAMS_PID, MpegTsWriter.VIDEO_PID), packets(data).map { pid(it) })
        val expected = TsVideoCodec.H264.delimiter + byteArrayOf(0, 0, 0, 1, 0x67, 0, 0, 0, 1, 0x65)
        assertContentEquals(expected, payload(data, MpegTsWriter.VIDEO_PID).drop(PES_SIZE).toByteArray())
    }

    @Test
    fun `time has 33 bits`() {
        // 2^33 - 1 ticks, and one more frame of 40 ms.
        val lastUs = ((1L shl 33) - 1) * 100 / 9 + 1
        assertEquals((1L shl 33) - 1, time(lastUs))
        assertEquals(3599, time(lastUs + 40_000))
    }

    @Test
    fun `sends the clock often enough`() {
        val times = List(200) { it * 1024L * 1_000_000 / 48_000 }
        val clocks = times.filter { timeUs ->
            val packet = packets(writer.writeAudio(timeUs, ByteArray(300))).first()
            packet[3].toInt() and 0x20 != 0 && packet[4] > 0 && packet[5].toInt() and 0x10 != 0
        }
        assertEquals(0, clocks.first())
        assertEquals(true, clocks.zipWithNext { a, b -> b - a }.max() <= 100_000)
    }

    @Test
    fun `calculates the checksum of MPEG`() {
        assertEquals(0x0376E6E7, crc32("123456789".toByteArray())) // The usual check value of CRC-32/MPEG-2.
    }

    @Test
    fun `refuses audio that the header cannot describe`() {
        assertFailsWith<IllegalArgumentException> { MpegTsWriter(TsVideoCodec.H264, 12_345, 1) }
        assertFailsWith<IllegalArgumentException> { MpegTsWriter(TsVideoCodec.H264, 48_000, 6) }
    }

    private fun time(timeUs: Long): Long {
        val pes = payload(writer.writeVideo(timeUs, false, ByteArray(1)), MpegTsWriter.VIDEO_PID)
        fun byte(index: Int) = pes[index].toUByte().toLong()
        val high = (byte(9) shr 1) and 7
        return (high shl 30) or (byte(10) shl 22) or ((byte(11) shr 1) shl 15) or (byte(12) shl 7) or (byte(13) shr 1)
    }

    private fun packets(data: ByteArray): List<ByteArray> {
        assertEquals(0, data.size % MpegTsWriter.PACKET_SIZE)
        return data.toList().chunked(MpegTsWriter.PACKET_SIZE) { it.toByteArray() }.onEach {
            assertEquals(0x47, it[0])
        }
    }

    private fun pid(packet: ByteArray) = ((packet[1].toInt() and 0x1F) shl 8) or packet[2].toUByte().toInt()

    private fun payload(data: ByteArray, pid: Int): ByteArray {
        val output = ByteArrayOutputStream()
        packets(data).filter { pid(it) == pid }.forEach {
            val adaptation = if (it[3].toInt() and 0x20 != 0) 1 + it[4].toUByte().toInt() else 0
            output.write(it, 4 + adaptation, it.size - 4 - adaptation)
        }
        return output.toByteArray()
    }

    private companion object {
        const val PES_SIZE = 14
    }
}
