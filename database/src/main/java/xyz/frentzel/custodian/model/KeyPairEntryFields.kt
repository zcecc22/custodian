package xyz.frentzel.custodian.model

import java.security.MessageDigest
import java.util.Base64
import xyz.frentzel.custodian.database.element.Field

/**
 * An age key pair that Vault stored in an entry. Custodian shows it and can delete it, but never makes or changes one.
 * Vault's keypair.js is the specification.
 */
class KeyPair(val type: String, val publicKey: String, val privateKey: CharArray) {

    /**
     * As SSH writes it, over the text of the public key, since age has none of its own. Null if the type is unknown.
     */
    fun fingerprint(): String? {
        if (type !in KeyPairEntryFields.KNOWN_TYPES || publicKey.isEmpty())
            return null
        val hash = MessageDigest.getInstance("SHA-256").digest(publicKey.toByteArray())
        return "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(hash)
    }
}

object KeyPairEntryFields {

    // Vault's names, never to be changed
    const val FIELD_TYPE = "KEYPAIR_TYPE"
    const val FIELD_PUBLIC = "KEYPAIR_PUBLIC"
    const val FIELD_PRIVATE = "KEYPAIR_PRIVATE"

    const val TYPE_AGE_PQ = "age-pq"
    const val TYPE_AGE = "age"
    internal val KNOWN_TYPES = setOf(TYPE_AGE_PQ, TYPE_AGE)

    private val TYPE = Regex("[a-z0-9-]{1,32}")

    fun Field.isKeyPairData(): Boolean =
        name == FIELD_TYPE || name == FIELD_PUBLIC || name == FIELD_PRIVATE

    /**
     * The entry's key pair, null if it has none or one that Vault would not read either
     */
    fun EntryInfo.keyPair(): KeyPair? {
        fun value(name: String) = customFields.lastOrNull { it.name == name }?.protectedValue
        val type = value(FIELD_TYPE)?.toString() ?: return null
        val privateKey = value(FIELD_PRIVATE)?.charArrayValue ?: return null
        if (!TYPE.matches(type) || privateKey.isEmpty())
            return null
        return KeyPair(type, value(FIELD_PUBLIC)?.toString() ?: "", privateKey)
    }

    fun EntryInfo.removeKeyPair() {
        customFields.removeAll { it.isKeyPairData() }
    }
}
