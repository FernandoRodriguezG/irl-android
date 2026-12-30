package io.github.fernandorodriguezg.patadeperro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** Shows what an opened `moblin://` link would change. Nothing changes until the user accepts. */
@Composable
fun LinkDialog(app: PataDePerroApplication) {
    val problem = app.linkProblem
    val link = app.link
    if (problem != null) {
        AlertDialog(
            onDismissRequest = app::closeLink,
            title = { Text(text = stringResource(R.string.link_failed)) },
            text = { Text(text = problem) },
            confirmButton = {
                TextButton(onClick = app::closeLink) { Text(text = stringResource(R.string.settings_close)) }
            },
        )
    } else if (link != null) {
        AlertDialog(
            onDismissRequest = app::closeLink,
            title = { Text(text = stringResource(R.string.link_title)) },
            text = { Changes(link) },
            confirmButton = {
                TextButton(onClick = app::acceptLink) { Text(text = stringResource(R.string.link_accept)) }
            },
            dismissButton = {
                TextButton(onClick = app::closeLink) { Text(text = stringResource(R.string.live_cancel)) }
            },
        )
    }
}

@Composable
private fun Changes(link: LinkImport) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = stringResource(R.string.link_destination))
        Text(text = link.host, style = MaterialTheme.typography.titleMedium)
        Text(text = stringResource(R.string.link_warning))
        if (!link.address.isEncrypted) {
            Text(text = stringResource(R.string.live_unencrypted), color = MaterialTheme.colorScheme.error)
        }
        Text(text = stringResource(R.string.link_name, link.name))
        val quality = link.quality
        Text(text = stringResource(R.string.link_quality, quality.height, quality.fps, quality.bitrate / 1_000_000f))
        if (link.ignored.isNotEmpty()) {
            val labels = link.ignored.map { stringResource(it.label) }
            Text(
                text = stringResource(R.string.link_ignored, labels.joinToString()),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
