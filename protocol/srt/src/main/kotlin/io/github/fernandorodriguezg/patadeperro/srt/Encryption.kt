package io.github.fernandorodriguezg.patadeperro.srt

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypts one connection with AES in counter mode, as SRT defines it. The stream has a random key, and the
 * [passphrase] only protects that key while it travels in the handshake.
 *
 * SRT has no protection against changed packets in this mode. Whoever can change them can damage the
 * picture, but not read it.
 *
 * The key is never changed while connected. The counter depends on the sequence number, which repeats after
 * 2^31 packets. That is more than two weeks, even at 15 Mbit/s.
 */
internal class Encryption(passphrase: String, keyLength: Int, random: SecureRandom) {
    private val salt = ByteArray(SALT_SIZE).also(random::nextBytes)
    private val key = ByteArray(keyLength).also(random::nextBytes)
    private val cipher = Cipher.getInstance("AES/CTR/NoPadding")
    private val keySpec = SecretKeySpec(key, "AES")

    /** What the server needs, together with the passphrase, to find out the key. */
    val keyMaterial: ByteArray

    init {
        // Only the second half of the salt, says the protocol.
        val spec = PBEKeySpec(passphrase.toCharArray(), salt.copyOfRange(SALT_SIZE / 2, SALT_SIZE), 2048, keyLength * 8)
        val wrappingKey = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
        val wrapped = wrapKey(wrappingKey, key)
        keyMaterial = ByteBuffer.allocate(HEADER.size + SALT_SIZE + wrapped.size)
            .put(HEADER)
            .put(salt)
            .put(wrapped)
            .array()
        keyMaterial[HEADER.size - 1] = (keyLength / 4).toByte()
    }

    /** Encrypts or decrypts, which is the same in this mode. The size does not change. */
    fun apply(sequence: Int, data: ByteArray, offset: Int, size: Int): ByteArray {
        val counter = ByteBuffer.allocate(16).put(salt, 0, 14)
        counter.putInt(10, counter.getInt(10) xor sequence)
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, IvParameterSpec(counter.array()))
        return cipher.doFinal(data, offset, size)
    }

    private companion object {
        const val SALT_SIZE = 16

        /** Version 1, signature, first of two keys, AES in counter mode, MPEG-TS over SRT, sizes in words. */
        val HEADER = byteArrayOf(0x12, 0x20, 0x29, 1, 0, 0, 0, 0, 2, 0, 2, 0, 0, 0, 4, 0)
    }
}

/** Encrypts a key with another one, as in RFC 3394. */
internal fun wrapKey(wrappingKey: ByteArray, key: ByteArray): ByteArray {
    val cipher = Cipher.getInstance("AESWrap")
    cipher.init(Cipher.WRAP_MODE, SecretKeySpec(wrappingKey, "AES"))
    return cipher.wrap(SecretKeySpec(key, "AES"))
}
