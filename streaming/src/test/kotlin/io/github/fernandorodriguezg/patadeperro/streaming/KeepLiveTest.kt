package io.github.fernandorodriguezg.patadeperro.streaming

import kotlinx.coroutines.runBlocking
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.milliseconds

class KeepLiveTest {
    private var attempts = 0
    private var losses = 0
    private var isStopping = false

    @Test
    fun `connects again after it was live, also if that fails several times`() {
        run { attempt, onLive ->
            if (attempt == 1 || attempt == 4) {
                onLive()
            }
            if (attempt < 5) {
                throw IOException("lost")
            }
        }
        assertEquals(5, attempts)
        assertEquals(4, losses)
    }

    @Test
    fun `does not repeat a first connection that fails`() {
        assertFailsWith<IOException> { run { _, _ -> throw IOException("wrong key") } }
        assertEquals(1, attempts)
        assertEquals(0, losses)
    }

    @Test
    fun `does not connect again when the user stops`() {
        assertFailsWith<IOException> {
            run { _, onLive ->
                onLive()
                isStopping = true
                throw IOException("lost")
            }
        }
        assertEquals(1, attempts)
    }

    private fun run(connect: (attempt: Int, onLive: () -> Unit) -> Unit) = runBlocking {
        keepLive(1.milliseconds, { isStopping }, { losses++ }) { onLive -> connect(++attempts, onLive) }
    }
}
