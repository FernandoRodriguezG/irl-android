package io.github.fernandorodriguezg.patadeperro.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * A key that lives in Android Keystore, in secure hardware on most phones. The app can use it but never read
 * it, so a copy of the app's files is useless on another device.
 */
internal class KeystoreKey(private val alias: String) {
    @Synchronized
    fun getOrCreate(): SecretKey = store().getKey(alias, null) as SecretKey? ?: create()

    fun delete() = store().deleteEntry(alias)

    private fun store() = KeyStore.getInstance(PROVIDER).apply { load(null) }

    private fun create(): SecretKey {
        val purposes = KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        val spec = KeyGenParameterSpec.Builder(alias, purposes)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(spec)
        return generator.generateKey()
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
    }
}
