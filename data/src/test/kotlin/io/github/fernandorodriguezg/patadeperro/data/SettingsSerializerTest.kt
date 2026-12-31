package io.github.fernandorodriguezg.patadeperro.data

import androidx.datastore.core.CorruptionException
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.KeyStoreException
import java.security.ProviderException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals

class SettingsSerializerTest {
    private val key = newKey()
    private val box = SecretBox { key }
    private val settings = Settings(
        stream = StreamTarget("rtmps://example.com/app", "live_secret", isPortrait = true, passphrase = "other secret"),
        quality = VideoQuality(height = 1080, fps = 60, bitrate = 6_000_000),
    )

    @Test
    fun `reads what it wrote`() {
        assertEquals(settings, read(write()))
    }

    @Test
    fun `never writes or prints the stream key`() {
        assertFalse("secret" in write().decodeToString())
        assertFalse("secret" in settings.toString())
    }

    @Test
    fun `encrypts differently every time`() {
        assertNotEquals(write().toHexString(), write().toHexString())
    }

    @Test
    fun `detects any change`() {
        val data = write()
        for (index in data.indices) {
            val changed = data.copyOf().also { it[index] = (it[index] + 1).toByte() }
            assertFailsWith<CorruptionException>("byte $index") { read(changed) }
        }
        for (size in listOf(0, 1, 12, 13, 20, data.size - 1)) {
            assertFailsWith<CorruptionException>("size $size") { read(data.copyOf(size)) }
        }
    }

    @Test
    fun `cannot be read with another key`() {
        val otherKey = newKey()
        assertFailsWith<CorruptionException> { read(write(), SecretBox { otherKey }) }
    }

    @Test
    fun `a failure of the keystore does not count as damage`() {
        for (failure in listOf(KeyStoreException("busy"), ProviderException("busy"))) {
            val exception = assertFailsWith<IOException> { read(write(), SecretBox { throw failure }) }
            assertFalse(exception is CorruptionException)
        }
    }

    @Test
    fun `accepts files of other versions but not other formats`() {
        val newer = """{"stream":{"server":"rtmp://h/app","new":1},"other":{}}"""
        assertEquals(Settings(StreamTarget("rtmp://h/app")), read(box.encrypt(newer.encodeToByteArray())))
        val exception = assertFailsWith<CorruptionException> { read(box.encrypt("live_secret".encodeToByteArray())) }
        assertFalse("secret" in exception.stackTraceToString())
    }

    private fun write(): ByteArray = runBlocking {
        ByteArrayOutputStream().also { SettingsSerializer(box).writeTo(settings, it) }.toByteArray()
    }

    private fun read(data: ByteArray, box: SecretBox = this.box): Settings = runBlocking {
        SettingsSerializer(box).readFrom(data.inputStream())
    }

    private fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
}
