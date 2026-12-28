package io.github.fernandorodriguezg.patadeperro

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** What the user fills in to go live. Kept only in memory until there is encrypted storage. */
@Stable
class LiveForm {
    val server = TextFieldState()
    val key = TextFieldState()
    var isPortrait by mutableStateOf(false)

    val isComplete: Boolean
        get() = server.text.isNotBlank() && key.text.isNotBlank()

    val isUnencrypted: Boolean
        get() = server.text.trim().startsWith("rtmp://", ignoreCase = true)

    /** The full address. It holds the stream key, so never show or log it. */
    fun address(): String = "${server.text.trim().trimEnd('/')}/${key.text.trim()}"
}
