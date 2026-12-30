package io.github.fernandorodriguezg.patadeperro

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import io.github.fernandorodriguezg.patadeperro.data.StreamTarget
import io.github.fernandorodriguezg.patadeperro.data.VideoQuality
import org.junit.After
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals

/** Opens links as a browser does, through Android. */
@OptIn(ExperimentalTestApi::class)
class LinkDialogTest {
    @get:Rule(order = 0)
    val permission: GrantPermissionRule =
        GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)

    @get:Rule(order = 1)
    val screen = createAndroidComposeRule<MainActivity>()

    private val app = InstrumentationRegistry.getInstrumentation().targetContext.app

    @After
    fun restoreDefaults() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            app.forgetStream()
            app.changeQuality(VideoQuality())
        }
    }

    @Test
    fun changesNothingUntilAccepted() {
        open()
        screen.onNodeWithText("Cancel").performClick()
        assertEquals(StreamTarget(), app.form.toTarget())
        assertEquals(VideoQuality(), app.quality)

        open()
        screen.onNodeWithText("Use this server").performClick()
        assertEquals(StreamTarget("rtmps://live.example.com/app", "live_1"), app.form.toTarget())
        assertEquals(1080, app.quality.height)
    }

    private fun open() {
        val json = """{"streams":[{"name":"Test","url":"rtmps://live.example.com/app/live_1",""" +
            """"video":{"resolution":"1920x1080"}}]}"""
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("moblin://?" + Uri.encode(json)))
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .setPackage(app.packageName)
        app.startActivity(intent)
        screen.waitUntilExactlyOneExists(hasText("live.example.com:443"), timeoutMillis = 10_000)
    }
}
