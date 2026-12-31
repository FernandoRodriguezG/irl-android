package io.github.fernandorodriguezg.patadeperro.srt

import java.security.SecureRandom
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@OptIn(ExperimentalStdlibApi::class)
class EncryptionTest {
    @Test
    fun `wraps keys like the examples of RFC 3394`() {
        val wrappingKey = ByteArray(32) { it.toByte() }
        val data = ByteArray(16) { (it * 0x11).toByte() }
        assertEquals(
            "1fa68b0a8112b447aef34bd8fb5a7b829d3e862371d2cfe5",
            wrapKey(wrappingKey.copyOf(16), data).toHexString(),
        )
        assertEquals(
            "28c9f404c4b810f4cbccb35cfb87f8263f5786e2d80ed326cbc7f0e71a99f43bfb988b9b7a02dd21",
            wrapKey(wrappingKey, data + wrappingKey.copyOf(16)).toHexString(),
        )
    }

    @Test
    fun `every packet and every connection is encrypted differently`() {
        val data = ByteArray(1316)
        val first = Encryption("a passphrase", 16, SecureRandom())
        val second = Encryption("a passphrase", 16, SecureRandom())
        val results = listOf(first to 1, first to 2, second to 1).map { (it, sequence) ->
            it.apply(sequence, data, 0, 1316)
        }
        assertEquals(3, results.map { it.toHexString() }.toSet().size)
        assertContentEquals(data, first.apply(1, results[0], 0, 1316))
        assertFalse(first.keyMaterial.contentEquals(second.keyMaterial))
    }
}
