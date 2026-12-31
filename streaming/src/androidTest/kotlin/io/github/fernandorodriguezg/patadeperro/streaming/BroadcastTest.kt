package io.github.fernandorodriguezg.patadeperro.streaming

import android.Manifest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import io.github.fernandorodriguezg.patadeperro.media.Camera
import io.github.fernandorodriguezg.patadeperro.media.CameraControls
import io.github.fernandorodriguezg.patadeperro.media.CameraFacing
import io.github.fernandorodriguezg.patadeperro.media.VideoRenderer
import io.github.fernandorodriguezg.patadeperro.media.VideoSize
import io.github.fernandorodriguezg.patadeperro.protocol.AdaptiveBitrate
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeNotNull
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * Streams the camera and microphone to a real server. Run it with `scripts/test-device-stream.sh`, which
 * starts the server and then checks what the server recorded.
 */
class BroadcastTest {
    @get:Rule
    val permission: GrantPermissionRule =
        GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)

    @Test
    fun streamsCameraAndMicrophone() = stream("rtmpServer", "/h264")

    @Test
    fun streamsOverEncryptedSrt() =
        stream("srtServer", "?streamid=publish:srt&latency=500&passphrase=test%20passphrase")

    private fun stream(argument: String, path: String) {
        val server = InstrumentationRegistry.getArguments().getString(argument)
        assumeNotNull(server)
        val address = StreamAddress.parse(server + path)
        val camera = Camera(InstrumentationRegistry.getInstrumentation().targetContext)
        val info = checkNotNull(camera.find(CameraFacing.BACK))
        var isLive = false
        VideoRenderer().use { renderer ->
            renderer.setInputSize(info.size)
            runBlocking {
                val capture = launch { camera.capture(info, renderer.input, flowOf(CameraControls())) }
                delay(2.seconds)
                val stop = Job()
                withTimeout(60.seconds) {
                    // Small, because the emulator has no hardware encoder.
                    val settings = StreamSettings(
                        size = VideoSize(640, 360),
                        videoBitrate = 800_000,
                        adaptiveBitrate = AdaptiveBitrate.Speed.FAST,
                    )
                    broadcast(address, settings, renderer, StreamControls(stop)) {
                        isLive = true
                        launch {
                            delay(10.seconds)
                            stop.complete()
                        }
                    }
                }
                capture.cancelAndJoin()
            }
        }
        assertTrue(isLive)
    }
}
