package io.github.fernandorodriguezg.patadeperro.media

import android.Manifest
import android.graphics.PixelFormat
import android.media.ImageReader
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertNotNull
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Needs a device or emulator with a back and a front camera. */
class CameraTest {
    @get:Rule
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA)

    private val camera = Camera(InstrumentationRegistry.getInstrumentation().targetContext)
    private val screen = VideoSize(320, 320)

    /** All cameras use the same surface, one after the other, as when the user switches between them. */
    @Test
    fun showsThePictureOfEachCamera() {
        VideoRenderer().use { renderer ->
            ImageReader.newInstance(screen.width, screen.height, PixelFormat.RGBA_8888, 3).use { reader ->
                renderer.setPreview(reader.surface, screen)
                runBlocking {
                    for (facing in listOf(CameraFacing.BACK, CameraFacing.FRONT, CameraFacing.BACK)) {
                        showPicture(facing, renderer, reader)
                    }
                }
                renderer.setPreview(null, screen)
            }
        }
    }

    private suspend fun CoroutineScope.showPicture(facing: CameraFacing, renderer: VideoRenderer, reader: ImageReader) {
        val info = assertNotNull(camera.find(facing), "No $facing camera")
        renderer.setInputSize(info.size)
        val zoom = MutableStateFlow(1f)
        val capture = launch { camera.capture(info, renderer.input, zoom) }
        withTimeout(20.seconds) { waitForPicture(reader) }
        zoom.value = info.zoomRange.endInclusive
        withTimeout(10.seconds) {
            waitForPicture(reader)
            capture.cancelAndJoin()
        }
        while (true) {
            (reader.acquireLatestImage() ?: break).close()
        }
    }

    /** Waits until the center is not black any more. Without a frame the renderer only draws black. */
    private suspend fun waitForPicture(reader: ImageReader) {
        while (true) {
            val isLit = reader.acquireLatestImage()?.use { image ->
                val plane = image.planes[0]
                val offset = screen.height / 2 * plane.rowStride + screen.width / 2 * plane.pixelStride
                List(3) { plane.buffer.get(offset + it).toInt() and 0xFF }.any { it > 8 }
            }
            if (isLit == true) {
                return
            }
            delay(20.milliseconds)
        }
    }
}
