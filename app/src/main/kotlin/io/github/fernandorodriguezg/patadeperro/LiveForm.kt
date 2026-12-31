package io.github.fernandorodriguezg.patadeperro

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.fernandorodriguezg.patadeperro.data.StreamTarget
import io.github.fernandorodriguezg.patadeperro.streaming.StreamAddress

/** What the user fills in to go live. */
@Stable
class LiveForm {
    val server = TextFieldState()
    val key = TextFieldState()
    val passphrase = TextFieldState()
    var isPortrait by mutableStateOf(false)

    val isComplete: Boolean
        get() = server.text.isNotBlank() && (isSrt || key.text.isNotBlank())

    /** Its key is the stream id, which some servers do not need. */
    val isSrt: Boolean
        get() = StreamAddress.isSrt(server.text.toString())

    val isUnencrypted: Boolean
        get() = isSrt && passphrase.text.isEmpty() || server.text.trim().startsWith("rtmp://", ignoreCase = true)

    fun fill(target: StreamTarget) {
        server.setTextAndPlaceCursorAtEnd(target.server)
        key.setTextAndPlaceCursorAtEnd(target.key)
        passphrase.setTextAndPlaceCursorAtEnd(target.passphrase)
        isPortrait = target.isPortrait
    }

    fun toTarget() = StreamTarget(
        server = server.text.trim().toString(),
        key = key.text.trim().toString(),
        isPortrait = isPortrait,
        passphrase = passphrase.text.toString(),
    )

    /** The full address. It holds the secrets, so never show or log it. */
    fun address(): String = StreamAddress.join(server.text.toString(), key.text.toString(), passphrase.text.toString())

    /** SRT addresses are often copied with the secrets inside. Moves them to the fields that hide them. */
    fun hideSecrets() {
        if (isSrt) {
            val address = try {
                StreamAddress.parse(address())
            } catch (@Suppress("SwallowedException") exception: IllegalArgumentException) {
                return // Going live shows the problem.
            }
            fill(StreamTarget(address.server, address.key, isPortrait, address.passphrase))
        }
    }
}
