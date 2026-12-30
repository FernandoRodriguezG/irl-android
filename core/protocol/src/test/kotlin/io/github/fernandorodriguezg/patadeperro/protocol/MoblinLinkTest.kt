package io.github.fernandorodriguezg.patadeperro.protocol

import com.code_intelligence.jazzer.junit.FuzzTest
import java.net.URLEncoder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class MoblinLinkTest {
    private val readmeExample =
        """moblin://?{"streams":[{"name":"BELABOX%20UK","url":"srtla://uk.srt.belabox.net:5000""" +
            """?streamid=9812098rh9hf8942hid","video":{"codec":"H.265/HEVC"},"audio":{"codec":"OPUS",""" +
            """"bitrate":128000},"obs":{"webSocketUrl":"ws://123.22.32.112:5465","webSocketPassword":"foobar"}}]}"""

    @Test
    fun `reads the example of Moblin's README`() {
        val link = MoblinLink.parse(readmeExample)
        val stream = assertNotNull(link.streams).single()
        assertEquals("BELABOX UK", stream.name)
        assertEquals("srtla://uk.srt.belabox.net:5000?streamid=9812098rh9hf8942hid", stream.url)
        assertEquals(MoblinLink.VideoCodec.H265, stream.video?.codec)
        assertEquals(MoblinLink.AudioCodec.OPUS, stream.audio?.codec)
        assertNotNull(stream.obs)
        assertNull(link.remoteControl)
    }

    @Test
    fun `reads encoded links`() {
        val json = """{"streams":[{"name":"a+b ñ","url":"rtmp://h/a/k","video":{"fps":60,"bitrate":50000}}],"new":1}"""
        val encoded = "MOBLIN://?" + URLEncoder.encode(json, "UTF-8").replace("+", "%20")
        val stream = assertNotNull(MoblinLink.parse(encoded).streams).single()
        assertEquals("a+b ñ", stream.name)
        assertEquals(60, stream.video?.fps)
    }

    @Test
    fun `brackets in text are not nesting`() {
        val url = "rtmp://h/a/k" + "[{".repeat(50)
        val link = MoblinLink.parse("""moblin://?{"streams":[{"name":"\"[","url":"$url"}]}""")
        assertEquals(url, assertNotNull(link.streams).single().url)
    }

    @Test
    fun `rejects invalid links without showing them`() {
        val video = """moblin://?{"streams":[{"name":"a","url":"rtmp://h/a/secret","video":%s}]}"""
        val invalid = listOf(
            "", "moblin://", "moblin://?", "https://?{}", "moblin://h/secret?{}", "moblin://?%zz", "moblin://?secret",
            """moblin://?{"streams":[{"name":"secret"}]}""", """moblin://?{"streams":"secret"}""",
            video.format("""{"fps":24}"""), video.format("""{"bitrate":49999}"""),
            video.format("""{"bitrate":50000001}"""), video.format("""{"bitrate":99999999999}"""),
            video.format("""{"resolution":"1234x5"}"""), video.format("""{"codec":"VP8"}"""),
            "moblin://?{}" + " ".repeat(70_000), "moblin://?" + "[".repeat(60_000),
            """moblin://?{"quickButtons":""" + "[".repeat(60_000),
        )
        for (link in invalid) {
            val exception = assertFailsWith<MoblinLinkException>(link.take(80)) { MoblinLink.parse(link) }
            assertFalse("secret" in exception.stackTraceToString())
        }
    }

    /** Whatever the text is, the only exception is the documented one. */
    @FuzzTest(maxDuration = "2m")
    fun fuzzParse(data: ByteArray) {
        for (link in listOf(data.decodeToString(), "moblin://?" + data.decodeToString())) {
            try {
                MoblinLink.parse(link)
            } catch (_: MoblinLinkException) {
                // Expected for most inputs.
            }
        }
    }
}
