package io.github.fernandorodriguezg.patadeperro

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.fernandorodriguezg.patadeperro.data.AdaptiveBitrateMode
import io.github.fernandorodriguezg.patadeperro.data.VideoQuality

/** Changes apply to the next stream. */
@Composable
fun SettingsScreen(app: PataDePerroApplication, onClose: () -> Unit) {
    val quality = app.quality
    val supportedFps = remember(app) { VideoQuality.FRAME_RATES.filter(app.engine::isFpsSupported) }
    BackHandler(onBack = onClose)
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).safeDrawingPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(text = stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineSmall)
            Choice(
                title = stringResource(R.string.settings_resolution),
                options = VideoQuality.HEIGHTS.associateWith { stringResource(R.string.settings_height, it) },
                selected = quality.height,
                onSelect = { app.changeQuality(quality.copy(height = it)) },
            )
            Choice(
                title = stringResource(R.string.settings_fps),
                options = VideoQuality.FRAME_RATES.associateWith { stringResource(R.string.settings_fps_value, it) },
                selected = quality.fps,
                onSelect = { app.changeQuality(quality.copy(fps = it)) },
                isEnabled = { it in supportedFps },
            )
            Hint(R.string.settings_fps_hint)
            Choice(
                title = stringResource(R.string.settings_bitrate),
                options = VideoQuality.BITRATES.associateWith {
                    stringResource(R.string.settings_bitrate_value, it / 1_000_000)
                },
                selected = quality.bitrate,
                onSelect = { app.changeQuality(quality.copy(bitrate = it)) },
            )
            Hint(R.string.settings_bitrate_hint)
            AdaptiveBitrateChoice(quality, app::changeQuality)
            Row(
                modifier = Modifier.toggleable(quality.isStabilized, role = Role.Switch) {
                    app.changeQuality(quality.copy(isStabilized = it))
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = stringResource(R.string.settings_stabilization), modifier = Modifier.weight(1f))
                Switch(checked = quality.isStabilized, onCheckedChange = null)
            }
            Hint(R.string.settings_stabilization_hint)
            Button(onClick = onClose) {
                Text(text = stringResource(R.string.settings_close))
            }
        }
    }
}

@Composable
private fun AdaptiveBitrateChoice(quality: VideoQuality, onChange: (VideoQuality) -> Unit) {
    Choice(
        title = stringResource(R.string.settings_adaptive),
        options = mapOf(
            AdaptiveBitrateMode.OFF to stringResource(R.string.settings_adaptive_off),
            AdaptiveBitrateMode.SLOW to stringResource(R.string.settings_adaptive_slow),
            AdaptiveBitrateMode.FAST to stringResource(R.string.settings_adaptive_fast),
        ),
        selected = quality.adaptiveBitrate,
        onSelect = { onChange(quality.copy(adaptiveBitrate = it)) },
    )
    Hint(R.string.settings_adaptive_hint)
}

/** [options] are the values with their labels. */
@Composable
private fun <T> Choice(
    title: String,
    options: Map<T, String>,
    selected: T,
    onSelect: (T) -> Unit,
    isEnabled: (T) -> Boolean = { true },
) {
    Column {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((option, label) in options) {
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    label = { Text(text = label) },
                    enabled = isEnabled(option),
                )
            }
        }
    }
}

@Composable
private fun Hint(@StringRes text: Int) = Text(text = stringResource(text), style = MaterialTheme.typography.bodySmall)
