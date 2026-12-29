package xyz.frentzel.custodian.encrypt

import xyz.frentzel.custodian.encrypt.argon2.Argon2Transformer
import xyz.frentzel.custodian.encrypt.argon2.Argon2Type
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class Argon2Test {

    @Test
    fun testKnownHashes() {
        val password = "password".toByteArray()
        val salt = "saltsaltsaltsalt".toByteArray() // 16 bytes

        val iterations = 2u
        val memory = 1024u * 64u // 64 MB
        val parallelism = 2u
        val version = 0x13 // Argon2 v1.3

        val hash1 = Argon2Transformer.transformKey(
            type = Argon2Type.ARGON2_I,
            password = password,
            salt = salt,
            parallelism = parallelism,
            memory = memory,
            iterations = iterations,
            version = version
        )
        assertArrayEquals("Hashing same data should produce same result",
            hash1,
            byteArrayOf(117, -12, 108, 66, -5, 112, 41, -126, 110, 97, 16, -87, -101, 39, 60, -69, 74, -118, 28, -124, -9, -90, 34, 31, -94, -104, -36, -82, -72, 20, -17, 13)
        )

        val hash2 = Argon2Transformer.transformKey(
            type = Argon2Type.ARGON2_D,
            password = password,
            salt = salt,
            parallelism = parallelism,
            memory = memory,
            iterations = iterations,
            version = version
        )
        assertArrayEquals("Hashing same data should produce same result",
            hash2,
            byteArrayOf(42, 112, 71, -4, -1, -22, 7, -25, 113, 75, -61, -18, -91, 108, 2, -70, -115, 14, -112, 70, -45, -61, -94, 58, 40, -124, 43, -94, -90, -15, 30, 72)
        )

        val hash3 = Argon2Transformer.transformKey(
            type = Argon2Type.ARGON2_ID,
            password = password,
            salt = salt,
            parallelism = parallelism,
            memory = memory,
            iterations = iterations,
            version = version
        )
        assertArrayEquals("Hashing same data should produce same result",
            hash3,
            byteArrayOf(-74, -16, 14, -62, -79, 70, 44, 6, 91, 46, 85, 97, 90, 47, 67, 36, -61, 96, -45, -35, -59, 16, -104, 101, 5, -63, -53, -85, 116, -116, -18, 47)
        )
    }

    /** RFC 9106 has only vectors with a secret and associated data, which KeePass never sets, so
     * these are the reference implementation's own (phc-winner-argon2, src/test.c). */
    @Test
    fun testReferenceVectors() {
        fun hash(type: Argon2Type, version: Int, parallelism: UInt) = Argon2Transformer.transformKey(
            type = type,
            password = "password".toByteArray(),
            salt = "somesalt".toByteArray(),
            parallelism = parallelism,
            memory = 256u,
            iterations = 2u,
            version = version
        ).joinToString("") { "%02x".format(it) }

        assertEquals(
            "89e9029f4637b295beb027056a7336c414fadd43f6b208645281cb214a56452f",
            hash(Argon2Type.ARGON2_I, 0x13, 1u)
        )
        assertEquals(
            "4ff5ce2769a1d7f4c8a491df09d41a9fbe90e5eb02155a13e4c01e20cd4eab61",
            hash(Argon2Type.ARGON2_I, 0x13, 2u)
        )
        assertEquals(
            "9dfeb910e80bad0311fee20f9c0e2b12c17987b4cac90c2ef54d5b3021c68bfe",
            hash(Argon2Type.ARGON2_ID, 0x13, 1u)
        )
        assertEquals(
            "6d093c501fd5999645e0ea3bf620d7b8be7fd2db59c20d9fff9539da2bf57037",
            hash(Argon2Type.ARGON2_ID, 0x13, 2u)
        )
        assertEquals(
            "fd4dd83d762c49bdeaf57c47bdcd0c2f1babf863fdeb490df63ede9975fccf06",
            hash(Argon2Type.ARGON2_I, 0x10, 1u)
        )
    }
}
