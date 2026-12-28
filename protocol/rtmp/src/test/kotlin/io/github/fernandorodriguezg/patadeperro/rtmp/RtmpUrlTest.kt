package io.github.fernandorodriguezg.patadeperro.rtmp

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class RtmpUrlTest {
    @Test
    fun `splits addresses like Moblin`() {
        val cases = mapOf(
            "rtmp://foo.com/app/live_key" to listOf("rtmp://foo.com/app", "app", "live_key", "1935"),
            "rtmp://foo.com/foobar" to listOf("rtmp://foo.com", "", "foobar", "1935"),
            "rtmp://foo.com/live/?foo=bar&a=b" to listOf("rtmp://foo.com/live", "live", "?foo=bar&a=b", "1935"),
            "rtmp://foo.com/live/g:32?key=1/2" to listOf("rtmp://foo.com/live", "live", "g:32?key=1/2", "1935"),
            "rtmps://foo.com/a/b/k|{}" to listOf("rtmps://foo.com/a/b", "a/b", "k|{}", "443"),
            " RTMP://[::1]:1936/app/k " to listOf("rtmp://[::1]:1936/app", "app", "k", "1936"),
        )
        for ((text, expected) in cases) {
            val url = RtmpUrl.parse(text)
            assertEquals(expected, listOf(url.connectUrl, url.app, url.streamKey, url.port.toString()), text)
        }
    }

    @Test
    fun `rejects invalid addresses without showing them`() {
        val invalid = listOf(
            "http://h/a/secret", "rtmp://h", "rtmp://h/a/", "rtmp://h:99999/a/secret", "rtmp://u:secret@h/a/k",
        )
        for (text in invalid) {
            val exception = assertFailsWith<IllegalArgumentException>(text) { RtmpUrl.parse(text) }
            assertFalse("secret" in exception.message.orEmpty())
        }
    }

    @Test
    fun `never prints the stream key`() {
        assertEquals("rtmp://h/app/<redacted>", RtmpUrl.parse("rtmp://h/app/secret?token=secret").toString())
    }
}
