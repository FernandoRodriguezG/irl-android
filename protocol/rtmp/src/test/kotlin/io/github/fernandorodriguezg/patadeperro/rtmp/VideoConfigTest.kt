package io.github.fernandorodriguezg.patadeperro.rtmp

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** The parameter sets come from x264 and x265, and the expected records from FFmpeg. */
class VideoConfigTest {
    @Test
    fun `builds the same H264 record as FFmpeg`() {
        assertContentEquals(hex(H264_RECORD), h264Config(hex(H264_SETS)))
    }

    @Test
    fun `builds the same H265 record as FFmpeg`() {
        assertContentEquals(hex(H265_RECORD), h265Config(hex(H265_SETS)))
    }

    @Test
    fun `fails if a parameter set is missing or cut`() {
        assertFailsWith<IllegalArgumentException> { h264Config(hex("00000001 65 88")) }
        assertFailsWith<IllegalArgumentException> { h264Config(hex("00000001 67 64 00000001 68 ee")) }
    }

    @Test
    fun `splits units with short and long start codes`() {
        val units = splitAnnexB(hex("00000001 0910 000001 6588 0000 000001 41"))
        assertEquals(listOf("0910", "6588", "41"), units.map { it.toHexString() })
        assertEquals(emptyList(), splitAnnexB(hex("0000")))
    }

    @Test
    fun `frames keep only picture data`() {
        val annexB = hex("00000001 0910 00000001 67 00000001 68 000001 6588")
        val frame = FlvTag.videoFrame(VideoCodec.H264, 40u, true, annexB)
        assertEquals("1701000000" + "00000002" + "6588", frame.payload.toHexString())
        val hevc = FlvTag.videoFrame(VideoCodec.H265, 40u, false, hex("00000001 460150 00000001 0201aa"))
        assertEquals("a168766331000000" + "00000003" + "0201aa", hevc.payload.toHexString())
    }

    private companion object {
        const val H264_RECORD =
            "0164000dffe100186764000dacb202833f3e0220000003002000000781e2854901000668ebc3cb22" +
                "c0fdf8f800"
        const val H264_SETS =
            "000000016764000dacb202833f3e0220000003002000000781e285490000000168ebc3cb22c0"
        const val H265_RECORD =
            "0101600000009000000000003cf000fcfdf8f800000f03a00001001840010c01ffff016000000300" +
                "90000003000003003c928090a10001002942010101600000030090000003000003003ca00a080b9f" +
                "7964a924caf0168080000003008000000f04a2000100074401c172b46240"
        const val H265_SETS =
            "0000000140010c01ffff01600000030090000003000003003c928090000000014201010160000003" +
                "0090000003000003003ca00a080b9f7964a924caf0168080000003008000000f04000000014401c1" +
                "72b46240"
    }
}
