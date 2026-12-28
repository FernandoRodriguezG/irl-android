package io.github.fernandorodriguezg.patadeperro

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

private val PERMISSIONS = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)

/** Shows [content] once the user allows the camera and the microphone. */
@Composable
fun CapturePermissions(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    fun isAllowed(permission: String) =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    fun areAllowed() = PERMISSIONS.all { isAllowed(it) }

    var allowed by remember { mutableStateOf(areAllowed()) }
    // After a second refusal Android stops asking, and only the system settings can allow it.
    var isBlocked by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(RequestMultiplePermissions()) {
        allowed = areAllowed()
        isBlocked = activity != null && PERMISSIONS.any {
            !isAllowed(it) && !ActivityCompat.shouldShowRequestPermissionRationale(activity, it)
        }
    }
    // The user may come back from the settings.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = areAllowed() }

    if (allowed) {
        content()
        return
    }
    MessageScreen(
        message = stringResource(R.string.permission_reason),
        button = stringResource(if (isBlocked) R.string.permission_settings else R.string.permission_allow),
    ) {
        if (isBlocked) {
            val app = Uri.fromParts("package", context.packageName, null)
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))
        } else {
            request.launch(PERMISSIONS)
        }
    }
}

@Composable
fun MessageScreen(message: String, button: String, onClick: () -> Unit) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text = message, textAlign = TextAlign.Center)
            Button(onClick = onClick) {
                Text(text = button)
            }
        }
    }
}
