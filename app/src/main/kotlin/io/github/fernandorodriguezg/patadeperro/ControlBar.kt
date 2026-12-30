package io.github.fernandorodriguezg.patadeperro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.ElevatedFilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.fernandorodriguezg.patadeperro.media.zoomPresets
import io.github.fernandorodriguezg.patadeperro.streaming.StreamEngine
import kotlin.math.abs
import kotlin.math.roundToInt

/** Buttons that also work while live. Shows only what the selected camera supports. */
@Composable
fun ControlBar(engine: StreamEngine) {
    val state by engine.camera.collectAsStateWithLifecycle()
    val isMuted by engine.isMuted.collectAsStateWithLifecycle()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        val presets = zoomPresets(state.zoomRange)
        if (presets.size > 1) {
            for (preset in presets) {
                Toggle(
                    text = zoomLabel(preset),
                    isOn = abs(state.zoom - preset) < 0.05f,
                    onClick = { engine.setZoom(preset) },
                )
            }
        }
        if (state.hasTorch) {
            Toggle(stringResource(R.string.camera_torch), state.isTorchOn, engine::toggleTorch)
        }
        Toggle(stringResource(if (isMuted) R.string.muted else R.string.mute), isMuted, engine::toggleMute)
    }
}

@Composable
private fun Toggle(text: String, isOn: Boolean, onClick: () -> Unit) {
    ElevatedFilterChip(selected = isOn, onClick = onClick, label = { Text(text = text) })
}

@Composable
private fun zoomLabel(zoom: Float): String {
    val isWhole = abs(zoom - zoom.roundToInt()) < 0.05f
    return if (isWhole) {
        stringResource(R.string.zoom_whole, zoom.roundToInt())
    } else {
        stringResource(R.string.zoom_level, zoom)
    }
}
