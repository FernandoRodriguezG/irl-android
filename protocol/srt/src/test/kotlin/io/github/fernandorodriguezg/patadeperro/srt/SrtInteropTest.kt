package io.github.fernandorodriguezg.patadeperro.srt

import io.github.fernandorodriguezg.patadeperro.protocol.AdaptiveBitrate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import java.io.File
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration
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

    /** The bitrate of the data follows [AdaptiveBitrate], as the encoder does in the app. */
    @Test
    fun `adapts to a slow network`() = SlowRelay(PORT, bitrate = 20_000_000).use { relay ->
        val adaptive = AdaptiveBitrate(TARGET, AdaptiveBitrate.Speed.FAST)
        val data = media.resolve("h264.ts").readBytes()
        val channel = Channel<ByteArray>(Channel.UNLIMITED)
        runBlocking {
            val url = SrtUrl.parse("srt://127.0.0.1:${relay.port}?streamid=publish:slow&latency=2000")
            val client = launch(Dispatchers.IO) {
                SrtClient().publish(url, channel, { adaptive.update(it.roundTripMs, it.packetsInFlight, it.bitrate) })
            }
            // Returns the average bitrate, without the first half.
            var sent = 0L
            suspend fun run(duration: Duration): Double {
                val bitrates = List((duration / STEP).toInt()) {
                    repeat((adaptive.bitrate * STEP.inWholeMilliseconds / 8000 / 1316).toInt() + 1) {
                        val start = (sent++ * 1316 % (data.size / 1316 * 1316)).toInt()
                        channel.send(data.copyOfRange(start, start + 1316))
                    }
                    delay(STEP)
                    adaptive.bitrate
                }
                return bitrates.drop(bitrates.size / 2).average()
            }
            val fast = run(12.seconds)
            relay.bitrate = 1_000_000
            val slow = run(16.seconds)
            relay.bitrate = 20_000_000
            val fastAgain = run(16.seconds)
            println("Adaptive bitrate: $fast, $slow, $fastAgain")
            client.cancelAndJoin()
            assertTrue(fast > TARGET * 0.8)
            assertTrue(slow in 100_000.0..1_100_000.0)
            assertTrue(fastAgain > TARGET * 0.8)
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
        const val TARGET = 3_000_000
        val DURATION = 3000.milliseconds
        val STEP = 50.milliseconds
    }
}
