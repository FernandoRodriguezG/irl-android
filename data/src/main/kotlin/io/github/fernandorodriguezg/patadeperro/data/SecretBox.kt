package io.github.fernandorodriguezg.patadeperro.data

import java.security.GeneralSecurityException
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts with AES-GCM, which also detects any change to the data. The result is a version byte, the
 * nonce, and the encrypted data with its authentication tag.
 */
internal class SecretBox(private val key: () -> SecretKey) {
    fun encrypt(data: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(ALGORITHM)
        // The cipher picks a new random nonce each time. Reusing one would break AES-GCM.
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(HEADER)
        check(cipher.iv.size == NONCE_SIZE) { "Unexpected nonce size" }
        return HEADER + cipher.iv + cipher.doFinal(data)
    }

    /** Throws [DamagedDataException] if [box] was changed or encrypted with another key. */
    fun decrypt(box: ByteArray): ByteArray {
        val start = HEADER.size + NONCE_SIZE
        if (box.size < start || box[0] != HEADER[0]) {
            throw DamagedDataException()
        }
        val cipher = Cipher.getInstance(ALGORITHM)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, box, HEADER.size, NONCE_SIZE))
        cipher.updateAAD(HEADER)
        try {
            return cipher.doFinal(box, start, box.size - start)
        } catch (exception: AEADBadTagException) {
            throw DamagedDataException(exception)
        }
    }

    private companion object {
        const val ALGORITHM = "AES/GCM/NoPadding"
        const val NONCE_SIZE = 12
        const val TAG_BITS = 128
        val HEADER = byteArrayOf(1)
    }
}

/** The data can never be read again. Other security exceptions may be temporary. */
internal class DamagedDataException(cause: Throwable? = null) :
    GeneralSecurityException("The data is damaged or belongs to another key", cause)
