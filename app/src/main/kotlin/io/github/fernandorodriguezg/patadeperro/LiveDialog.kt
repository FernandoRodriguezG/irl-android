package io.github.fernandorodriguezg.patadeperro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/** Asks where to stream, with the same two fields as OBS and the streaming sites. */
@Composable
fun LiveDialog(server: TextFieldState, key: TextFieldState, onStart: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.live_start)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    state = server,
                    label = { Text(text = stringResource(R.string.live_server)) },
                    placeholder = { Text(text = "rtmps://") },
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri),
                )
                // Hides the key on the screen, and tells the keyboard not to remember it.
                OutlinedSecureTextField(
                    state = key,
                    label = { Text(text = stringResource(R.string.live_key)) },
                )
                if (server.text.trim().startsWith("rtmp://", ignoreCase = true)) {
                    Text(text = stringResource(R.string.live_unencrypted), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onStart, enabled = server.text.isNotBlank() && key.text.isNotBlank()) {
                Text(text = stringResource(R.string.live_start))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.live_cancel))
            }
        },
    )
}
