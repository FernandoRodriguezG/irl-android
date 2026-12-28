package io.github.fernandorodriguezg.patadeperro.media

import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.media.Image
import android.media.ImageReader
import org.junit.Test
import kotlin.test.assertEquals

/** Runs OpenGL on a device or emulator, with a drawing in place of the camera. */
class VideoRendererTest {
    @Test
    fun drawsUprightForEveryRotation() {
        // Clockwise from the top left, as seen on the screen.
        val colors = listOf(Color.RED, Color.GREEN, Color.BLUE, Color.WHITE)
        VideoRenderer().use { renderer ->
            renderer.setInputSize(VideoSize(SIZE, SIZE))
            for ((turns, degrees) in listOf(0, 90, 180, 270).withIndex()) {
                renderer.setDisplayRotation(degrees)
                // Each turn moves the picture one corner counterclockwise.
                val expected = List(4) { colors[(it + turns) % 4] }
                assertEquals(expected.map(Integer::toHexString), render(renderer, colors), "$degrees degrees")
            }
        }
    }

    private fun render(renderer: VideoRenderer, colors: List<Int>): List<String> =
        ImageReader.newInstance(SIZE, SIZE, PixelFormat.RGBA_8888, 3).use { reader ->
            renderer.setPreview(reader.surface, VideoSize(SIZE, SIZE))
            draw(renderer, colors)
            // The first image can still show the previous frame, so give the new one time to arrive.
            Thread.sleep(1000)
            val corners = checkNotNull(reader.acquireLatestImage()) { "Nothing was drawn" }.use { it.corners() }
            renderer.setPreview(null, VideoSize(SIZE, SIZE))
            corners
        }

    private fun draw(renderer: VideoRenderer, colors: List<Int>) {
        val canvas = renderer.input.lockCanvas(null)
        val half = SIZE / 2f
        val positions = listOf(0f to 0f, half to 0f, half to half, 0f to half)
        for ((color, position) in colors.zip(positions)) {
            val (x, y) = position
            canvas.drawRect(x, y, x + half, y + half, Paint().also { it.color = color })
        }
        renderer.input.unlockCanvasAndPost(canvas)
    }

    private fun Image.corners(): List<String> {
        val near = SIZE / 4
        val far = SIZE * 3 / 4
        return listOf(near to near, far to near, far to far, near to far).map { (x, y) ->
            val plane = planes[0]
            val offset = y * plane.rowStride + x * plane.pixelStride
            val (red, green, blue) = List(3) { plane.buffer.get(offset + it).toInt() and 0xFF }
            Integer.toHexString(Color.rgb(red, green, blue))
        }
    }

    private companion object {
        const val SIZE = 64
    }
}
