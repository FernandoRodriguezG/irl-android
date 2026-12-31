package io.github.fernandorodriguezg.patadeperro.srt

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

class SrtUrlTest {
    @Test
    fun `parses stream id and latency`() {
        val url = SrtUrl.parse("srt://live.example.com:4000?streamid=#!::r=live/key,m=publish&latency=1500")
        assertEquals("live.example.com", url.host)
        assertEquals(4000, url.port)
        assertEquals("#!::r=live/key,m=publish", url.streamId)
        assertEquals(1500, url.latencyMs)
    }

    @Test
    fun `parses encoded, missing and empty values`() {
        assertEquals("publish:a b+c", SrtUrl.parse("SRT://[::1]:1/?streamid=publish%3Aa%20b+c").streamId)
        assertEquals("::1", SrtUrl.parse("srt://[::1]:1").host)
        for (query in listOf("", "?", "?streamid", "?streamid=", "?other=1")) {
            val url = SrtUrl.parse("srt://host:1$query")
            assertNull(url.streamId)
            assertEquals(3000, url.latencyMs)
        }
    }

    @Test
    fun `refuses addresses that cannot work`() {
        val urls = listOf(
            "srt://host",
            "srt://host:0",
            "srt://host:99999",
            "srt://user@host:1",
            "rtmp://host:1",
            "srt://host:1?latency=x",
            "srt://host:1?latency=70000",
            "srt://host:1?passphrase=secret",
            "srt://host:1?passphrase=" + "secret".repeat(14),
            "srt://host:1?pbkeylen=17",
            "srt://host:1?streamid=secret%zz",
            "srt://host:1?streamid=" + "x".repeat(513),
        )
        for (url in urls) {
            val exception = assertFailsWith<IllegalArgumentException>(url) { SrtUrl.parse(url) }
            assertFalse("secret" in exception.message.orEmpty())
        }
    }

    @Test
    fun `parses encryption`() {
        val url = SrtUrl.parse("srt://host:1?passphrase=a%20passphrase&pbkeylen=32")
        assertEquals("a passphrase" to 32, url.passphrase to url.keyLength)
        assertEquals("srt://host:1?latency=3000&pbkeylen=32", url.server)
        val plain = SrtUrl.parse("srt://host:1?passphrase=&pbkeylen=0")
        assertEquals(null to 16, plain.passphrase to plain.keyLength)
    }

    @Test
    fun `hides the secrets`() {
        val url = SrtUrl.parse("srt://host:1?streamid=secret&passphrase=secretsecret")
        assertFalse("secret" in url.toString() + url.server)
    }
}
