package io.github.fernandorodriguezg.patadeperro

import android.Manifest
import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import androidx.annotation.RequiresPermission
import androidx.compose.foundation.AndroidExternalSurface
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.fernandorodriguezg.patadeperro.media.VideoRenderer
import io.github.fernandorodriguezg.patadeperro.media.VideoSize

@RequiresPermission(allOf = [Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO])
@Composable
fun CameraScreen(viewModel: CameraViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        // Android takes the camera away from apps that are not visible, so start it again each time.
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.run() }
    }

    // Android silences the microphone of hidden apps. The streaming service will lift this limit.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.stopStream() }

    val problem = state.problem
    if (problem != null) {
        MessageScreen(
            message = problem,
            button = stringResource(R.string.camera_retry),
            onClick = { attempt++ },
        )
        return
    }
    Box(modifier = Modifier.fillMaxSize().keepScreenOn()) {
        Preview(
            renderer = viewModel.renderer,
            modifier = Modifier.fillMaxSize().pointerInput(viewModel) {
                detectTransformGestures { _, _, zoom, _ -> viewModel.changeZoom(zoom) }
            },
        )
        Row(
            modifier = Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.zoom_level, state.zoom),
                color = Color.White,
                modifier = Modifier.padding(end = 16.dp),
            )
            FilledTonalButton(onClick = viewModel::switchCamera, modifier = Modifier.padding(end = 16.dp)) {
                Text(text = stringResource(R.string.camera_switch))
            }
            LiveButton(viewModel)
        }
        LiveLabel(viewModel, modifier = Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(16.dp))
    }
}

@RequiresPermission(Manifest.permission.RECORD_AUDIO)
@Composable
private fun LiveButton(viewModel: CameraViewModel) {
    val live by viewModel.live.collectAsStateWithLifecycle()
    var isAsking by remember { mutableStateOf(false) }
    if (live.status == LiveStatus.OFF) {
        Button(onClick = { isAsking = true }) {
            Text(text = stringResource(R.string.live_start))
        }
    } else {
        Button(onClick = viewModel::stopStream, enabled = live.status != LiveStatus.STOPPING) {
            Text(text = stringResource(R.string.live_stop))
        }
    }
    if (isAsking) {
        LiveDialog(
            server = viewModel.server,
            key = viewModel.streamKey,
            onStart = {
                isAsking = false
                viewModel.startStream()
            },
            onDismiss = { isAsking = false },
        )
    }
}

@Composable
private fun LiveLabel(viewModel: CameraViewModel, modifier: Modifier) {
    val live by viewModel.live.collectAsStateWithLifecycle()
    val text = when (live.status) {
        LiveStatus.OFF -> live.problem
        LiveStatus.CONNECTING -> stringResource(R.string.live_connecting)
        LiveStatus.LIVE -> stringResource(R.string.live_on)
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
