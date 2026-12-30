package io.github.fernandorodriguezg.patadeperro

import io.github.fernandorodriguezg.patadeperro.data.VideoQuality
import io.github.fernandorodriguezg.patadeperro.protocol.MoblinLinkException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class LinkImportTest {
    private val current = VideoQuality(height = 540, fps = 30, bitrate = 2_000_000, isStabilized = true)

    @Test
    fun `takes what the app supports and lists the rest`() {
        val link = parse(
            """{"streams":[{"name":"a","url":"rtmp://other/a/k"},{"name":"b","url":" rtmps://live.example.com/app/k?x=1/2",
            "selected":true,"video":{"resolution":"1920x1080","fps":50,"bitrate":4500000,"codec":"H.264/AVC"}}],
            "remoteControl":{"password":"p"}}""",
        )
        assertEquals("b", link.name)
        assertEquals("live.example.com:443", link.host)
        assertEquals("rtmps://live.example.com/app", link.address.server)
        assertEquals("k?x=1/2", link.address.key)
        assertEquals(VideoQuality(1080, 30, 4_500_000, isStabilized = true), link.quality)
        val ignored = setOf(IgnoredSetting.OTHER_STREAMS, IgnoredSetting.FPS, IgnoredSetting.REMOTE_CONTROL)
        assertEquals(ignored, link.ignored)
    }

    @Test
    fun `keeps the current quality if the link has none`() {
        assertEquals(current, parse(stream("rtmp://h/a/k")).quality)
    }

    @Test
    fun `takes SRT addresses`() {
        val link = parse("""{"streams":[{"name":"a","url":"srt://h:5000?streamid=id","srt":{"latency":2000}}]}""")
        assertEquals("h:5000", link.host)
        assertEquals("srt://h:5000?latency=3000" to "id", link.address.server to link.address.key)
        assertEquals(setOf(IgnoredSetting.SRT), link.ignored)
    }

    @Test
    fun `rejects addresses that could deceive the user`() {
        val addresses = listOf(
            "rtmps://live.twitch.tv@evil.example/app/secret", // Goes to evil.example.
            "rtmps://live.twitch.tv\u202e/app/secret", // Changes the reading direction.
            "rtmps://live.tw\u0456tch.tv/app/secret", // Has a Cyrillic letter.
            "rtmps://live.twitch.tv/\u200bapp/secret", // Has an invisible character.
            "srtla://h:5000?streamid=secret", "srt://h?streamid=secret", "https://h/a/secret", "rtmp://h", "",
        )
        for (address in addresses) {
            val exception = assertFailsWith<MoblinLinkException>(address) { parse(stream(address)) }
            assertFalse("secret" in exception.stackTraceToString())
        }
    }

    @Test
    fun `cleans the name`() {
        val name = "Twitch\u202e\\n\\nServer: safe" + "x".repeat(100)
        assertEquals("TwitchServer safe" + "x".repeat(23), parse(stream("rtmp://h/a/k", name)).name)
    }

    @Test
    fun `rejects links without a stream`() {
        assertFailsWith<MoblinLinkException> { parse("""{"quickButtons":{}}""") }
    }

    private fun stream(url: String, name: String = "a") = """{"streams":[{"name":"$name","url":"$url"}]}"""

    private fun parse(json: String) = LinkImport.parse("moblin://?$json", current)
}
