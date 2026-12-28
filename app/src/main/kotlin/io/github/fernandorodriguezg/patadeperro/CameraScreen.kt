package io.github.fernandorodriguezg.patadeperro

import android.Manifest
import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import androidx.annotation.RequiresPermission
import androidx.compose.foundation.AndroidExternalSurface
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.fernandorodriguezg.patadeperro.media.VideoRenderer
import io.github.fernandorodriguezg.patadeperro.media.VideoSize

@RequiresPermission(Manifest.permission.CAMERA)
@Composable
fun CameraScreen(viewModel: CameraViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        // Android takes the camera away from apps that are not visible, so start it again each time.
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.run() }
    }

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
            FilledTonalButton(onClick = viewModel::switchCamera) {
                Text(text = stringResource(R.string.camera_switch))
            }
        }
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
            renderer.setOutput(surface, VideoSize(width, height))
            surface.onChanged { newWidth, newHeight -> renderer.setOutput(surface, VideoSize(newWidth, newHeight)) }
            surface.onDestroyed { renderer.setOutput(null, VideoSize(width, height)) }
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
