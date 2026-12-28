package io.github.fernandorodriguezg.patadeperro

import android.Manifest
import android.app.UiAutomation
import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.junit.After
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Starts the real app and looks at the screen. Needs a device or emulator with a camera. */
class CameraScreenTest {
    @get:Rule
    val permission: GrantPermissionRule =
        GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)

    private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation

    @After
    fun restoreRotation() {
        automation.setRotation(UiAutomation.ROTATION_UNFREEZE)
    }

    @Test
    fun showsTheCameraWhenRotatedAndAfterReturning() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            assertPicture("after starting")
            automation.setRotation(UiAutomation.ROTATION_FREEZE_90)
            assertPicture("after rotating")
            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            assertPicture("after returning to the app")
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
        }
    }

    private fun assertPicture(moment: String) {
        SystemClock.sleep(2000) // Do not mistake the picture from before the change for a new one.
        val deadline = SystemClock.uptimeMillis() + 20_000
        while (!isCenterLit() && SystemClock.uptimeMillis() < deadline) {
            SystemClock.sleep(200)
        }
        assertTrue(isCenterLit(), "No picture $moment")
    }

    private fun isCenterLit(): Boolean {
        val screen = automation.takeScreenshot()?.copy(Bitmap.Config.ARGB_8888, false) ?: return false
        val pixel = screen.getPixel(screen.width / 2, screen.height / 2)
        return maxOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel)) > 8
    }
}
