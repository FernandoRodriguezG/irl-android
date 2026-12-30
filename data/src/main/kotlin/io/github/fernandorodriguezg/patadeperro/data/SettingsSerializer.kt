package io.github.fernandorodriguezg.patadeperro.data

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.security.ProviderException

/** Encrypts the whole file, so that no future setting can be stored in the clear by mistake. */
internal class SettingsSerializer(private val box: SecretBox) : Serializer<Settings> {
    override val defaultValue = Settings()

    override suspend fun readFrom(input: InputStream): Settings =
        try {
            JSON.decodeFromString(box.decrypt(input.readBytes()).decodeToString())
        } catch (exception: DamagedDataException) {
            // DataStore answers this one by starting over with the default settings.
            throw CorruptionException("The settings are damaged", exception)
        } catch (exception: GeneralSecurityException) {
            // Android Keystore can fail for a moment. That must not delete anything.
            throw IOException("The settings cannot be decrypted now", exception)
        } catch (exception: ProviderException) {
            throw IOException("The settings cannot be decrypted now", exception)
        } catch (@Suppress("SwallowedException") exception: SerializationException) {
            // Its message quotes the text, which holds the stream key.
            throw CorruptionException("The settings have an unknown format")
        }

    override suspend fun writeTo(t: Settings, output: OutputStream) {
        val data = JSON.encodeToString(t).encodeToByteArray()
        try {
            output.write(box.encrypt(data))
        } catch (exception: GeneralSecurityException) {
            throw IOException("The settings cannot be encrypted", exception)
        } catch (exception: ProviderException) {
            throw IOException("The settings cannot be encrypted", exception)
        }
    }

    private companion object {
        val JSON = Json { ignoreUnknownKeys = true }
    }
}
