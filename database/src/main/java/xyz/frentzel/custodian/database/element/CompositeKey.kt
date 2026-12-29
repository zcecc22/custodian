package xyz.frentzel.custodian.database.element

import xyz.frentzel.custodian.utils.clear

data class CompositeKey(
    var passwordData: ByteArray? = null,
    var keyFileData: ByteArray? = null
) {

    /**
     * Build the master key from the composite key parts.
     * @return The SHA-256 hash of all key parts.
     */
    fun toMasterKey(): ByteArray {
        return MasterCredential.composedKeyToMasterKey(
            passwordData = passwordData,
            keyFileData = keyFileData
        )
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as CompositeKey

        if (passwordData != null) {
            if (other.passwordData == null) return false
            if (!passwordData.contentEquals(other.passwordData)) return false
        } else if (other.passwordData != null) return false
        if (keyFileData != null) {
            if (other.keyFileData == null) return false
            if (!keyFileData.contentEquals(other.keyFileData)) return false
        } else if (other.keyFileData != null) return false

        return true
    }

    override fun hashCode(): Int {
        var result = passwordData?.contentHashCode() ?: 0
        result = 31 * result + (keyFileData?.contentHashCode() ?: 0)
        return result
    }

    fun copyOf(): CompositeKey {
        return CompositeKey(
            passwordData?.copyOf(),
            keyFileData?.copyOf()
        )
    }

    fun clear() {
        passwordData?.clear()
        keyFileData?.clear()
        passwordData = null
        keyFileData = null
    }
}