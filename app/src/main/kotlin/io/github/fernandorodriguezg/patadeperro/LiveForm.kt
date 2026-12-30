package io.github.fernandorodriguezg.patadeperro

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.fernandorodriguezg.patadeperro.data.StreamTarget

/** What the user fills in to go live. */
@Stable
class LiveForm {
    val server = TextFieldState()
    val key = TextFieldState()
    var isPortrait by mutableStateOf(false)

    val isComplete: Boolean
        get() = server.text.isNotBlank() && key.text.isNotBlank()

    val isUnencrypted: Boolean
        get() = server.text.trim().startsWith("rtmp://", ignoreCase = true)

    fun fill(target: StreamTarget) {
        server.setTextAndPlaceCursorAtEnd(target.server)
        key.setTextAndPlaceCursorAtEnd(target.key)
        isPortrait = target.isPortrait
    }

    fun toTarget() = StreamTarget(server.text.trim().toString(), key.text.trim().toString(), isPortrait)

    /** The full address. It holds the stream key, so never show or log it. */
    fun address(): String = "${server.text.trim().trimEnd('/')}/${key.text.trim()}"
}
