package io.github.fernandorodriguezg.patadeperro.media

import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class EncodersTest {
    private val size = VideoSize(640, 360)

    @Test
    fun changesTheBitrateWhileEncoding() {
        val (high, changed) = measure(HIGH, LOW)
        // Tells an encoder that ignores the change from one that cannot reach the low bitrate at all.
        val (low) = measure(LOW)
        assertTrue(changed in 1..high / 2, "$high bit/s, changed to $changed. From the start: $low")
    }

    /** Encodes with each of the [bitrates] in turn, and returns what the encoder really used. */
    private fun measure(vararg bitrates: Int): List<Int> {
        val settings = VideoEncoderSettings(MediaFormat.MIMETYPE_VIDEO_AVC, size, fps = 30, bitrate = bitrates[0])
        val bitrate = AtomicInteger(bitrates[0])
        val bytes = AtomicInteger()
        return VideoRenderer().use { renderer ->
            renderer.setInputSize(size)
            runBlocking(Dispatchers.Default) {
                val drawing = launch { drawNoise(renderer) }
                val encoding = launch {
                    encodeVideo(renderer, settings, bitrate::get) { bytes.addAndGet(it.bytes.size) }
                }
                val results = bitrates.map {
                    bitrate.set(it)
                    delay(2.seconds) // The encoder needs a moment.
                    bytes.set(0)
                    delay(4.seconds)
                    bytes.get() * 8 / 4
                }
                encoding.cancelAndJoin()
                drawing.cancelAndJoin()
                results
            }
        }
    }

    /** Faint noise. It needs many bits, but almost none if the encoder has to save. */
    private suspend fun drawNoise(renderer: VideoRenderer) {
        val random = Random(1)
        val margin = 32
        val width = size.width + margin
        val pixels = IntArray(width * (size.height + margin)) {
            val gray = 128 + random.nextInt(-24, 24)
            Color.rgb(gray, gray, gray)
        }
        val noise = Bitmap.createBitmap(pixels, width, size.height + margin, Bitmap.Config.ARGB_8888)
        while (true) {
            val canvas = renderer.input.lockCanvas(null)
            canvas.drawBitmap(noise, -random.nextInt(margin).toFloat(), -random.nextInt(margin).toFloat(), null)
            renderer.input.unlockCanvasAndPost(canvas)
            delay(33.milliseconds)
        }
    }

    private companion object {
        const val HIGH = 3_000_000
        const val LOW = 300_000
    }
}
