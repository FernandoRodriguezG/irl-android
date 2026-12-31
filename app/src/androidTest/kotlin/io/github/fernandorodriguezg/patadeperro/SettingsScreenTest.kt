package io.github.fernandorodriguezg.patadeperro

import android.Manifest
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import io.github.fernandorodriguezg.patadeperro.data.VideoQuality
import io.github.fernandorodriguezg.patadeperro.media.VideoSize
import io.github.fernandorodriguezg.patadeperro.protocol.AdaptiveBitrate
import org.junit.After
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Uses the buttons of the app, like a person. */
class SettingsScreenTest {
    @get:Rule(order = 0)
    val permission: GrantPermissionRule =
        GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)

    @get:Rule(order = 1)
    val screen = createAndroidComposeRule<MainActivity>()

    private val app = InstrumentationRegistry.getInstrumentation().targetContext.app

    @After
    fun restoreDefaults() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync { app.changeQuality(VideoQuality()) }
    }

    @Test
    fun chosenQualityIsUsedAndStaysSelected() {
        screen.onNodeWithText("Settings").performClick()
        screen.onNodeWithText("720p").assertIsSelected()
        screen.onNodeWithText("1080p").performClick()
        screen.onNodeWithText("6 Mbit/s").performScrollTo().performClick()
        screen.onNodeWithText("Slow").performScrollTo().performClick()
        screen.onNodeWithText("Stabilization").performScrollTo().performClick()
        screen.onNodeWithText("Done").performScrollTo().performClick()

        val settings = app.streamSettings()
        assertEquals(VideoSize(1920, 1080), settings.size)
        assertEquals(6_000_000, settings.videoBitrate)
        assertEquals(AdaptiveBitrate.Speed.SLOW, settings.adaptiveBitrate)
        assertTrue(app.engine.camera.value.controls.isStabilized)

        screen.onNodeWithText("Settings").performClick()
        screen.onNodeWithText("1080p").assertIsSelected()
        screen.onNodeWithText("6 Mbit/s").assertIsSelected()
    }
}
