package io.github.fernandorodriguezg.patadeperro.data

import android.content.Context
import androidx.datastore.dataStoreFile
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** Uses the real Android Keystore. */
class SettingsStoreTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val settings = Settings(StreamTarget("rtmps://example.com/app", "live_secret", isPortrait = true))

    @After
    fun deleteAll() {
        context.dataStoreFile(NAME).delete()
        KeystoreKey(NAME).delete()
    }

    @Test
    fun remembersSettingsEncrypted() {
        assertEquals(Settings(), withStore { it.settings.first() })
        withStore { it.update { settings } }
        assertEquals(settings, withStore { it.settings.first() })
        assertFalse("secret" in context.dataStoreFile(NAME).readBytes().decodeToString())
    }

    @Test
    fun keyCannotLeaveTheKeystore() {
        assertNull(KeystoreKey(NAME).getOrCreate().encoded)
    }

    @Test
    fun startsOverIfTheKeyIsLost() {
        withStore { it.update { settings } }
        KeystoreKey(NAME).delete()
        assertEquals(Settings(), withStore { it.settings.first() })
        withStore { it.update { settings } }
        assertEquals(settings, withStore { it.settings.first() })
    }

    /** Opens the file anew each time, as after a restart of the app. */
    private fun <T> withStore(block: suspend (SettingsStore) -> T): T = runBlocking {
        val job = Job()
        try {
            block(SettingsStore(context, NAME, CoroutineScope(Dispatchers.IO + job)))
        } finally {
            job.cancelAndJoin()
        }
    }

    private companion object {
        const val NAME = "test"
    }
}
