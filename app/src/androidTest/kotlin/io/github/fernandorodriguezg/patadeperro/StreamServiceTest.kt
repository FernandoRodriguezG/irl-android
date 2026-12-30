package io.github.fernandorodriguezg.patadeperro

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Intent
import android.os.PowerManager
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import io.github.fernandorodriguezg.patadeperro.media.VideoSize
import io.github.fernandorodriguezg.patadeperro.streaming.LiveStatus
import io.github.fernandorodriguezg.patadeperro.streaming.StreamSettings
import org.junit.After
import org.junit.Assume.assumeNotNull
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * Leaves the app and turns the screen off while live. Run it with `scripts/test-device-stream.sh`, which
 * then checks that the recording has no pause.
 */
class StreamServiceTest {
    @get:Rule
    val permission: GrantPermissionRule =
        GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.app

    @After
    fun turnScreenOn() {
        press("KEYCODE_WAKEUP")
    }

    @SuppressLint("MissingPermission") // Granted by the rule.
    @Test
    fun keepsStreamingWhenHiddenAndWithTheScreenOff() {
        val server = InstrumentationRegistry.getArguments().getString("rtmpServer")
        assumeNotNull(server)
        val intent = Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        instrumentation.startActivitySync(intent)
        SystemClock.sleep(2000)
        instrumentation.runOnMainSync {
            // Small, because the emulator has no hardware encoder.
            val settings = StreamSettings(size = VideoSize(640, 360), videoBitrate = 800_000)
            app.startStream("$server/hidden", settings)
        }
        waitFor(LiveStatus.LIVE)
        SystemClock.sleep(3000)

        instrumentation.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        SystemClock.sleep(7000)
        press("KEYCODE_SLEEP")
        SystemClock.sleep(7000)
        assertFalse(app.getSystemService(PowerManager::class.java).isInteractive, "The screen is still on")
        assertEquals(LiveStatus.LIVE, app.engine.live.value.status, app.engine.live.value.problem)

        // The script checks that the end of the recording is silent.
        instrumentation.runOnMainSync { app.engine.toggleMute() }
        SystemClock.sleep(4000)
        instrumentation.runOnMainSync {
            app.engine.stopStream()
            app.engine.toggleMute()
        }
        waitFor(LiveStatus.OFF)
        assertEquals(null, app.engine.live.value.problem)
    }

    private fun waitFor(status: LiveStatus) {
        val deadline = SystemClock.uptimeMillis() + 20_000
        while (app.engine.live.value.status != status && SystemClock.uptimeMillis() < deadline) {
            SystemClock.sleep(100)
        }
        assertEquals(status, app.engine.live.value.status, app.engine.live.value.problem)
    }

    private fun press(key: String) {
        instrumentation.uiAutomation.executeShellCommand("input keyevent $key").close()
        SystemClock.sleep(1000)
    }
}
