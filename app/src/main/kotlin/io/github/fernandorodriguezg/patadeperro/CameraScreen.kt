package io.github.fernandorodriguezg.patadeperro

import android.Manifest
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.annotation.RequiresPermission
import androidx.compose.foundation.AndroidExternalSurface
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.fernandorodriguezg.patadeperro.media.VideoRenderer
import io.github.fernandorodriguezg.patadeperro.media.VideoSize
import io.github.fernandorodriguezg.patadeperro.streaming.LiveState
import io.github.fernandorodriguezg.patadeperro.streaming.LiveStats
import io.github.fernandorodriguezg.patadeperro.streaming.LiveStatus

@RequiresPermission(allOf = [Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO])
@Composable
fun CameraScreen(app: PataDePerroApplication = LocalContext.current.app) {
    val engine = app.engine
    val state by engine.camera.collectAsStateWithLifecycle()
    val live by engine.live.collectAsStateWithLifecycle()
    LifecycleStartEffect(engine) {
        engine.setVisible(true)
        onStopOrDispose { engine.setVisible(false) }
    }

    // While live the engine tries again by itself, and the user needs the Stop button.
    val problem = state.problem?.takeIf { live.status == LiveStatus.OFF }
    if (problem != null) {
        MessageScreen(
            message = problem,
            button = stringResource(R.string.camera_retry),
            onClick = engine::retryCamera,
        )
        return
    }
    var isInSettings by rememberSaveable { mutableStateOf(false) }
    if (isInSettings) {
        SettingsScreen(app, onClose = { isInSettings = false })
        return
    }
    Box(modifier = Modifier.fillMaxSize().keepScreenOn()) {
        Preview(
            renderer = engine.renderer,
            modifier = Modifier.fillMaxSize().pointerInput(engine) {
                detectTransformGestures { _, _, zoom, _ -> engine.adjustCamera { it.copy(zoom = it.zoom * zoom) } }
            },
        )
        Column(
            modifier = Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ControlBar(engine)
            MainButtons(app, live, zoom = state.controls.zoom)
        }
        Column(modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().safeDrawingPadding().padding(16.dp)) {
            LiveLabel(
                live = live,
                stats = engine.stats.collectAsStateWithLifecycle().value,
                cameraProblem = state.problem,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            if (live.status == LiveStatus.OFF) {
                FilledTonalButton(onClick = { isInSettings = true }, modifier = Modifier.align(Alignment.End)) {
                    Text(text = stringResource(R.string.settings_title))
                }
            }
        }
    }
}

@RequiresPermission(allOf = [Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO])
@Composable
private fun MainButtons(app: PataDePerroApplication, live: LiveState, zoom: Float) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.zoom_level, zoom),
            color = Color.White,
            modifier = Modifier.padding(end = 16.dp),
        )
        FilledTonalButton(onClick = app.engine::switchCamera, modifier = Modifier.padding(end = 16.dp)) {
            Text(text = stringResource(R.string.camera_switch))
        }
        LiveButton(app, live)
    }
}

@RequiresPermission(allOf = [Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO])
@Composable
private fun LiveButton(app: PataDePerroApplication, live: LiveState) {
    var isAsking by remember { mutableStateOf(false) }
    val start = { app.startStream(app.form.address(), app.streamSettings()) }
    // The stream also works without notifications. The user only loses the one with the Stop button.
    val askForNotifications = rememberLauncherForActivityResult(RequestPermission()) { start() }
    if (live.status == LiveStatus.OFF) {
        Button(onClick = { isAsking = true }) {
            Text(text = stringResource(R.string.live_start))
        }
    } else {
        Button(onClick = app.engine::stopStream, enabled = live.status != LiveStatus.STOPPING) {
            Text(text = stringResource(R.string.live_stop))
        }
    }
    if (isAsking) {
        LiveDialog(
            form = app.form,
            onStart = {
                isAsking = false
                app.saveForm()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    askForNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    start()
                }
            },
            onForget = app::forgetStream,
            onDismiss = { isAsking = false },
        )
    }
}

@Composable
private fun LiveLabel(live: LiveState, stats: LiveStats?, cameraProblem: String?, modifier: Modifier) {
    val text = when (live.status) {
        LiveStatus.OFF -> live.problem
        LiveStatus.CONNECTING -> stringResource(R.string.live_connecting)
        LiveStatus.RECONNECTING -> stringResource(R.string.live_reconnecting)
        LiveStatus.LIVE -> cameraProblem
            ?: stats?.let { stringResource(R.string.live_on_stats, it.bitrate / 1e6, it.roundTripMs.toInt()) }
            ?: stringResource(R.string.live_on)
        LiveStatus.STOPPING -> stringResource(R.string.live_stopping)
    }
    if (text != null) {
        val color = if (live.status == LiveStatus.LIVE) Color.Red else Color.Black
        Text(text = text, color = Color.White, modifier = modifier.background(color).padding(8.dp))
    }
}

@Composable
private fun Preview(renderer: VideoRenderer, modifier: Modifier) {
    val context = LocalContext.current
    DisposableEffect(renderer) {
        val stop = observeRotation(context, renderer::setDisplayRotation)
        onDispose(stop)
    }
    AndroidExternalSurface(modifier = modifier) {
        onSurface { surface, width, height ->
            renderer.setPreview(surface, VideoSize(width, height))
            surface.onChanged { newWidth, newHeight -> renderer.setPreview(surface, VideoSize(newWidth, newHeight)) }
            surface.onDestroyed { renderer.setPreview(null, VideoSize(width, height)) }
        }
    }
}

/** Android does not report a turn from one landscape to the other as a configuration change. */
private fun observeRotation(context: Context, onRotation: (Int) -> Unit): () -> Unit {
    val manager = context.getSystemService(DisplayManager::class.java)
    fun report() {
        val degrees = when (manager.getDisplay(Display.DEFAULT_DISPLAY)?.rotation) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
        onRotation(degrees)
    }
    val listener = object : DisplayManager.DisplayListener {
        override fun onDisplayChanged(displayId: Int) = report()
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
    }
    manager.registerDisplayListener(listener, null)
    report()
    return { manager.unregisterDisplayListener(listener) }
}
