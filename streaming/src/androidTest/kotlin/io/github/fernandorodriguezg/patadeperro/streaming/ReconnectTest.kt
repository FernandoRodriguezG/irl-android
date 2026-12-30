package io.github.fernandorodriguezg.patadeperro.streaming

import android.Manifest
import android.annotation.SuppressLint
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import io.github.fernandorodriguezg.patadeperro.media.VideoSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeNotNull
import org.junit.Rule
import org.junit.Test
import java.net.URI
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

/** Cuts the connection while live. Run it with `scripts/test-device-stream.sh`, which checks both recordings. */
class ReconnectTest {
    @get:Rule
    val permission: GrantPermissionRule =
        GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)

    @SuppressLint("MissingPermission") // Granted by the rule.
    @Test
    fun goesLiveAgainAfterLosingTheConnection() {
        val server = InstrumentationRegistry.getArguments().getString("rtmpServer")
        assumeNotNull(server)
        val target = URI(checkNotNull(server))
        TcpProxy(target.host, target.port).use { proxy ->
            runBlocking {
                withContext(Dispatchers.Main) {
                    val engine = StreamEngine(InstrumentationRegistry.getInstrumentation().targetContext)
                    engine.setVisible(true)
                    delay(2.seconds)
                    val settings = StreamSettings(size = VideoSize(640, 360), videoBitrate = 800_000)
                    engine.startStream("rtmp://127.0.0.1:${proxy.port}/reconnect", settings)
                    val before = engine.waitFor(LiveStatus.LIVE)
                    delay(5.seconds)

                    proxy.isBlocked = true
                    engine.waitFor(LiveStatus.RECONNECTING)
                    delay(7.seconds) // Long enough for an attempt that fails.
                    assertEquals(LiveStatus.RECONNECTING, engine.live.value.status)
                    proxy.isBlocked = false

                    val after = engine.waitFor(LiveStatus.LIVE)
                    assertEquals(before.liveSince, after.liveSince)
                    delay(5.seconds)
                    engine.stopStream()
                    assertEquals(null, engine.waitFor(LiveStatus.OFF).problem)
                    engine.setVisible(false)
                    delay(1.seconds)
                }
            }
        }
    }

    private suspend fun StreamEngine.waitFor(status: LiveStatus): LiveState =
        withTimeout(20.seconds) { live.first { it.status == status } }
}
