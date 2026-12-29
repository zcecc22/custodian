/*
 * Copyright 2021 Jeremy Jamet / Kunzisoft.
 *
 * This file is part of KeePassDX.
 *
 * KeePassDX is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * KeePassDX is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with KeePassDX. If not, see <http://www.gnu.org/licenses/>.
 *
 */
package xyz.frentzel.custodian.encrypt

import xyz.frentzel.custodian.encrypt.aes.AESTransformer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Random
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

class AESTest {

    private val random = Random(1)

    private fun bytes(size: Int) = ByteArray(size).also { random.nextBytes(it) }

    private fun hex(value: String) = value.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    /** NIST SP 800-38A, F.2.5 (CBC-AES256). The padding only adds a block after it. */
    @Test
    fun testAesCbcKnownAnswer() {
        val cipher = CipherFactory.getAES(
            Cipher.ENCRYPT_MODE,
            hex("603deb1015ca71be2b73aef0857d77811f352c073b6108d72d9810a30914dff4"),
            hex("000102030405060708090a0b0c0d0e0f")
        )
        val encrypted = cipher.doFinal(hex("6bc1bee22e409f96e93d7e117393172a"))
        assertEquals(32, encrypted.size)
        assertArrayEquals(hex("f58c4c04d6e5f1ba779eabfb5f7bfbd6"), encrypted.copyOf(16))
    }

    @Test
    fun testAesRoundTrip() {
        val key = bytes(32)
        val iv = bytes(16)
        for (size in listOf(0, 1, 15, 16, 17, 511)) {
            val input = bytes(size)
            val encrypted = CipherFactory.getAES(Cipher.ENCRYPT_MODE, key, iv).doFinal(input)
            assertArrayEquals(input, CipherFactory.getAES(Cipher.DECRYPT_MODE, key, iv).doFinal(encrypted))
        }
    }

    /** The definition of AES-KDF, one round at a time. */
    private fun referenceKdf(seed: ByteArray, key: ByteArray, rounds: Int): ByteArray {
        val cipher = Cipher.getInstance("AES/ECB/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(seed, "AES"))
        var value = key
        repeat(rounds) { value = cipher.doFinal(value) }
        return HashManager.sha256(value)
    }

    @Test
    fun testAesKdfMatchesItsDefinition() {
        val seed = bytes(32)
        val key = bytes(32)
        // Around the 4096-round chunks AESTransformer works in
        for (rounds in listOf(0, 1, 2, 4095, 4096, 4097, 8192, 60000)) {
            assertArrayEquals(
                "$rounds rounds",
                referenceKdf(seed, key, rounds),
                AESTransformer.transformKey(seed, key, rounds.toULong())
            )
        }
    }
}
