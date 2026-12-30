package io.github.fernandorodriguezg.patadeperro

import android.Manifest
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ControlBarTest {
    @get:Rule(order = 0)
    val permission: GrantPermissionRule =
        GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)

    @get:Rule(order = 1)
    val screen = createAndroidComposeRule<MainActivity>()

    private val engine = InstrumentationRegistry.getInstrumentation().targetContext.app.engine

    @Test
    fun mutesAndUnmutes() {
        screen.onNodeWithText("Mute").performClick()
        screen.onNodeWithText("Muted").assertIsSelected()
        assertTrue(engine.isMuted.value)
        screen.onNodeWithText("Muted").performClick()
        assertFalse(engine.isMuted.value)
    }

    @Test
    fun zoomsWithoutLosingTheCamera() {
        screen.waitUntil(timeoutMillis = 20_000) { engine.camera.value.zoomRange.endInclusive >= 2f }
        screen.onNodeWithText("2x").performClick()
        screen.onNodeWithText("2x").assertIsSelected()
        assertEquals(2f, engine.camera.value.controls.zoom)
        Thread.sleep(1000)
        assertEquals(null, engine.camera.value.problem)
        screen.onNodeWithText("1x").performClick()
    }
}
