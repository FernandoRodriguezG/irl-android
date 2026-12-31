package io.github.fernandorodriguezg.patadeperro.srt

import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import java.io.File
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Publishes real video to a real server. Run it with `scripts/test-srt-interop.sh`, which starts the server
 * and then checks what the server recorded.
 */
@EnabledIfEnvironmentVariable(named = "INTEROP_MEDIA", matches = ".+")
class SrtInteropTest {
    private val media = File(System.getenv("INTEROP_MEDIA").orEmpty())

    @Test
    fun `publishes H264 and AAC`() = publish("h264.ts", "h264")

    @Test
    fun `publishes H265 and AAC`() = publish("h265.ts", "h265")

    @Test
    fun `publishes encrypted`() = publish("h264.ts", "encrypted", options = "&passphrase=$PASSPHRASE")

    @Test
    fun `publishes encrypted with a long key`() =
        publish("h265.ts", "encrypted256", options = "&passphrase=$PASSPHRASE&pbkeylen=32")

    @Test
    fun `reports a wrong or missing passphrase`() {
        for (options in listOf("&passphrase=wrong-passphrase", "")) {
            assertFailsWith<SrtException> { publish("h264.ts", "encrypted", options = options) }
        }
    }

    @Test
    fun `recovers lost packets`() {
        LossyRelay(PORT, loss = 0.1).use { relay ->
            publish("h264.ts", "lossy", relay.port)
            println("Lost ${relay.lost} packets")
            assertTrue(relay.lost.get() > 20)
        }
    }

    @Test
    fun `reports a stream that the server refuses`() {
        assertFailsWith<SrtException> { publish("h264.ts", "forbidden") }
    }

    private fun publish(file: String, name: String, port: Int = PORT, options: String = "") = runBlocking {
        val chunks = media.resolve(file).readBytes().toList().chunked(1316) { it.toByteArray() }
        val channel = Channel<ByteArray>(Channel.UNLIMITED)
        withTimeout(20.seconds) {
            val url = SrtUrl.parse("srt://127.0.0.1:$port?streamid=publish:$name&latency=500$options")
            val client = async { SrtClient().publish(url, channel) }
            for (chunk in chunks) {
                channel.send(chunk)
                delay(DURATION / chunks.size)
            }
            channel.close()
            client.await()
        }
    }

    private companion object {
        const val PASSPHRASE = "test%20passphrase"
        const val PORT = 18_890
        val DURATION = 3000.milliseconds
    }
}
