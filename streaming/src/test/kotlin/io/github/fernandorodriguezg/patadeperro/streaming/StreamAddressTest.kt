package io.github.fernandorodriguezg.patadeperro.streaming

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class StreamAddressTest {
    @Test
    fun `splits addresses and joins them again`() {
        val addresses = mapOf(
            "rtmps://live.example.com/app/key?x=1/2" to ("rtmps://live.example.com/app" to "key?x=1/2"),
            "srt://h:5000?streamid=a%26b%20c%2B" to ("srt://h:5000?latency=3000" to "a&b c+"),
            "srt://[::1]:5000?latency=500&streamid=#!::r=x,m=publish" to
                ("srt://[::1]:5000?latency=500" to "#!::r=x,m=publish"),
            "srt://h:5000" to ("srt://h:5000?latency=3000" to ""),
        )
        for ((text, parts) in addresses) {
            val address = StreamAddress.parse(text)
            assertEquals(parts, address.server to address.key)
            val again = StreamAddress.parse(StreamAddress.join(address.server, address.key))
            assertEquals(parts, again.server to again.key)
        }
    }

    @Test
    fun `joins what the user types`() {
        assertEquals("rtmp://h/app/key", StreamAddress.join(" rtmp://h/app/ ", " key "))
        assertEquals("srt://h:1?streamid=key", StreamAddress.join("srt://h:1", "key"))
        assertEquals("srt://h:1?streamid=old", StreamAddress.join("srt://h:1?streamid=old", ""))
        assertEquals("new", StreamAddress.parse(StreamAddress.join("srt://h:1?streamid=old", "new")).key)
    }

    @Test
    fun `keeps the passphrase apart`() {
        val address = StreamAddress.parse("srt://h:1?passphrase=a%26%20passphrase&streamid=id")
        assertEquals("srt://h:1?latency=3000", address.server)
        assertEquals("a& passphrase", address.passphrase)
        assertTrue(address.isEncrypted)
        val joined = StreamAddress.join(address.server, address.key, address.passphrase)
        assertEquals("srt://h:1?latency=3000&streamid=id&passphrase=a%26%20passphrase", joined)
    }

    @Test
    fun `refuses other protocols`() {
        for (text in listOf("srtla://h:1", "https://h/a/k", "")) {
            assertFailsWith<IllegalArgumentException>(text) { StreamAddress.parse(text) }
        }
    }
}
