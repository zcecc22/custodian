/*
 * Copyright 2017 Brian Pellin, Jeremy Jamet / Kunzisoft.
 *
 * This file is part of KeePassDX.
 *
 *  KeePassDX is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 *
 *  KeePassDX is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with KeePassDX.  If not, see <http://www.gnu.org/licenses/>.
 *
 */
package xyz.frentzel.custodian.encrypt.aes

import xyz.frentzel.custodian.encrypt.HashManager
import java.io.IOException
import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * KeePass's AES-KDF: each 16-byte half of the key is encrypted [rounds][transformKey] times with
 * the seed as AES key, then the whole is hashed.
 */
object AESTransformer {

    private const val BLOCK = 16
    private const val CHUNK_BLOCKS = 4096

    @Throws(IOException::class)
    fun transformKey(seed: ByteArray, key: ByteArray, rounds: ULong): ByteArray {
        if (key.size != 2 * BLOCK) throw IOException("AES-KDF needs a 32-byte key")
        val transformed = ByteArray(key.size)
        try {
            transformBlock(seed, key, 0, rounds, transformed)
            transformBlock(seed, key, BLOCK, rounds, transformed)
            return HashManager.sha256(transformed)
        } catch (e: GeneralSecurityException) {
            throw IOException("Unable to transform the key", e)
        } finally {
            transformed.fill(0)
        }
    }

    /**
     * Encrypting a block again and again is AES-CBC over zeros with that block as IV: each output
     * block is the encryption of the one before. One call then covers thousands of rounds, which
     * lets the platform use the processor's AES instructions.
     */
    private fun transformBlock(
        seed: ByteArray,
        key: ByteArray,
        offset: Int,
        rounds: ULong,
        out: ByteArray
    ) {
        if (rounds == 0uL) {
            key.copyInto(out, offset, offset, offset + BLOCK)
            return
        }
        val cipher = Cipher.getInstance("AES/CBC/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(seed, "AES"),
            IvParameterSpec(key, offset, BLOCK)
        )
        val zeros = ByteArray(CHUNK_BLOCKS * BLOCK)
        val chunk = ByteArray(CHUNK_BLOCKS * BLOCK)
        var remaining = rounds
        while (remaining > 0uL) {
            val length = minOf(remaining, CHUNK_BLOCKS.toULong()).toInt() * BLOCK
            val written = cipher.update(zeros, 0, length, chunk, 0)
            check(written == length) { "AES-CBC held back output" }
            remaining -= (length / BLOCK).toULong()
            if (remaining == 0uL) {
                chunk.copyInto(out, offset, length - BLOCK, length)
            }
        }
        chunk.fill(0)
    }
}
