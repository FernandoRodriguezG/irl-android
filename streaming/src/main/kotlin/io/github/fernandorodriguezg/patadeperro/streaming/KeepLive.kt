package io.github.fernandorodriguezg.patadeperro.streaming

import kotlinx.coroutines.delay
import java.io.IOException
import kotlin.time.Duration

/**
 * Runs [connect] until it ends by itself, and again after network problems. It has to call the function that
 * it gets as soon as the server accepts the stream.
 *
 * A first connection that fails is not repeated, because the address or the key is probably wrong, and the
 * user is still looking. Later the user may be out in the street, so it never gives up. Even a refusal can
 * be temporary: some servers need a while to notice that the old connection is gone.
 */
internal suspend fun keepLive(
    retryDelay: Duration,
    isStopping: () -> Boolean,
    onLost: (IOException) -> Unit,
    connect: suspend (onLive: () -> Unit) -> Unit,
) {
    var wasLive = false
    while (true) {
        try {
            connect { wasLive = true }
            return
        } catch (exception: IOException) {
            if (!wasLive || isStopping()) {
                throw exception
            }
            onLost(exception)
        }
        delay(retryDelay)
    }
}
