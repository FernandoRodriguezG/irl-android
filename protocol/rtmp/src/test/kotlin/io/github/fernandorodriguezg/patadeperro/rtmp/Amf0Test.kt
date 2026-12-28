package io.github.fernandorodriguezg.patadeperro.rtmp

import com.code_intelligence.jazzer.junit.FuzzTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class Amf0Test {
    @Test
    fun `encodes a command as in the specification`() {
        val expected = hex(
            "02 0007 636f6e6e656374", // "connect"
            "00 3ff0000000000000", // 1.0
            "03 0003 617070 02 0004 6c697665 0000 09", // {app: "live"}
            "05",
        )
        val actual = Amf0.encode(
            Amf0Value.Text("connect"),
            Amf0Value.Number(1.0),
            Amf0Value.Object(mapOf("app" to Amf0Value.Text("live"))),
            Amf0Value.Null,
        )
        assertContentEquals(expected, actual)
    }

    @Test
    fun `decodes every value it encodes`() {
        val values = arrayOf(
            Amf0Value.Number(-0.5),
            Amf0Value.Bool(true),
            Amf0Value.Text("ñandú 🐾"),
            Amf0Value.Text("x".repeat(70_000)),
            Amf0Value.EcmaArray(mapOf("width" to Amf0Value.Number(1920.0))),
            Amf0Value.StrictArray(listOf(Amf0Value.Null, Amf0Value.Undefined)),
            Amf0Value.Date(1_700_000_000_000.0),
        )
        assertEquals(values.toList(), Amf0.decode(Amf0.encode(*values)))
    }

    @Test
    fun `ignores a wrong ECMA array count`() {
        val data = hex("08 00000000 0001 61 05 0000 09")
        assertEquals(listOf(Amf0Value.EcmaArray(mapOf("a" to Amf0Value.Null))), Amf0.decode(data))
    }

    @Test
    fun `rejects malformed values`() {
        val cases = mapOf(
            "truncated number" to hex("00 3ff0"),
            "string longer than the data" to hex("02 0005 61"),
            "long string of 4 GB" to hex("0c ffffffff"),
            "array of 4 billion items" to hex("0a ffffffff"),
            "object without end marker" to hex("03 0000 05"),
            "unknown type" to hex("7f"),
            "nested too deep" to hex("0a 00000001".repeat(40) + "05"),
        )
        for ((name, data) in cases) {
            assertFailsWith<RtmpProtocolException>(name) { Amf0.decode(data) }
        }
    }

    @FuzzTest(maxDuration = "45s")
    fun fuzzDecode(data: ByteArray) {
        val values = try {
            Amf0.decode(data)
        } catch (_: RtmpProtocolException) {
            return
        }
        // Whatever we accept must survive a round trip. Compared as bytes because NaN is not equal to NaN.
        val encoded = Amf0.encode(*values.toTypedArray())
        assertContentEquals(encoded, Amf0.encode(*Amf0.decode(encoded).toTypedArray()))
    }
}
