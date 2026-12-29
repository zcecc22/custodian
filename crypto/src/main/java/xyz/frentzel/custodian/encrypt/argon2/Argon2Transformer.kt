package xyz.frentzel.custodian.encrypt.argon2

import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters

object Argon2Transformer {

    private const val HASH_LENGTH = 32

    /**
     * @param memory in KiB. It is allocated on the Java heap: check that it fits before calling.
     */
    fun transformKey(
        type: Argon2Type,
        password: ByteArray,
        salt: ByteArray,
        parallelism: UInt,
        memory: UInt,
        iterations: UInt,
        version: Int
    ): ByteArray {
        val parameters = Argon2Parameters.Builder(
            when (type) {
                Argon2Type.ARGON2_I -> Argon2Parameters.ARGON2_i
                Argon2Type.ARGON2_D -> Argon2Parameters.ARGON2_d
                Argon2Type.ARGON2_ID -> Argon2Parameters.ARGON2_id
            }
        )
            .withVersion(version)
            .withSalt(salt)
            .withParallelism(parallelism.toInt())
            .withMemoryAsKB(memory.toInt())
            .withIterations(iterations.toInt())
            .build()
        val hash = ByteArray(HASH_LENGTH)
        Argon2BytesGenerator().apply { init(parameters) }.generateBytes(password, hash)
        return hash
    }
}
