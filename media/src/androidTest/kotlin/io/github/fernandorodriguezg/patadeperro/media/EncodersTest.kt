package io.github.fernandorodriguezg.patadeperro.media

import android.graphics.Bitmap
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
    @Test
    fun changesTheBitrateWhileEncoding() {
        val size = VideoSize(640, 360)
        val settings = VideoEncoderSettings(MediaFormat.MIMETYPE_VIDEO_AVC, size, fps = 30, bitrate = 3_000_000)
        val bitrate = AtomicInteger(settings.bitrate)
        val bytes = AtomicInteger()
        VideoRenderer().use { renderer ->
            renderer.setInputSize(size)
            runBlocking(Dispatchers.Default) {
                val drawing = launch { drawNoise(renderer, size) }
                val encoding = launch {
                    encodeVideo(renderer, settings, bitrate::get) { bytes.addAndGet(it.bytes.size) }
                }
                delay(4.seconds)
                val high = bytes.getAndSet(0)
                bitrate.set(300_000)
                delay(2.seconds) // The encoder needs a moment.
                bytes.set(0)
                delay(4.seconds)
                val low = bytes.get()
                encoding.cancelAndJoin()
                drawing.cancelAndJoin()
                assertTrue(low in 1..high / 2, "$high bytes, then $low")
            }
        }
    }

    /** Moving noise, so that the encoder needs all the bits that it gets. */
    private suspend fun drawNoise(renderer: VideoRenderer, size: VideoSize) {
        val random = Random(1)
        val pixels = IntArray(size.width * size.height / 16) { random.nextInt() or (0xFF shl 24) }
        val noise = Bitmap.createBitmap(pixels, size.width / 4, size.height / 4, Bitmap.Config.ARGB_8888)
        while (true) {
            val canvas = renderer.input.lockCanvas(null)
            canvas.scale(5f, 5f)
            canvas.drawBitmap(noise, -random.nextFloat() * 20, -random.nextFloat() * 10, null)
            renderer.input.unlockCanvasAndPost(canvas)
            delay(33.milliseconds)
        }
    }
}
