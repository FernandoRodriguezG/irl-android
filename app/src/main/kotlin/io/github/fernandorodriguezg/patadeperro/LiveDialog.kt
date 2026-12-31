package io.github.fernandorodriguezg.patadeperro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/** Asks where to stream, with the same two fields as OBS and the streaming sites. */
@Composable
fun LiveDialog(form: LiveForm, onStart: () -> Unit, onForget: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.live_start)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    state = form.server,
                    label = { Text(text = stringResource(R.string.live_server)) },
                    placeholder = { Text(text = "rtmps:// srt://") },
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri),
                )
                // Hides the key on the screen, and tells the keyboard not to remember it.
                OutlinedSecureTextField(
                    state = form.key,
                    label = {
                        Text(text = stringResource(if (form.isSrt) R.string.live_stream_id else R.string.live_key))
                    },
                )
                if (form.isSrt) {
                    OutlinedSecureTextField(
                        state = form.passphrase,
                        label = { Text(text = stringResource(R.string.live_passphrase)) },
                    )
                }
                TextButton(onClick = onForget) {
                    Text(text = stringResource(R.string.live_forget))
                }
                Row(
                    modifier = Modifier.toggleable(form.isPortrait, role = Role.Switch) { form.isPortrait = it },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = stringResource(R.string.live_portrait), modifier = Modifier.weight(1f))
                    Switch(checked = form.isPortrait, onCheckedChange = null)
                }
                if (form.isUnencrypted) {
                    Text(text = stringResource(R.string.live_unencrypted), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onStart, enabled = form.isComplete) {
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
