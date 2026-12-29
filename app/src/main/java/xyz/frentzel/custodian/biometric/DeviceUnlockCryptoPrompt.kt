package xyz.frentzel.custodian.biometric

import androidx.annotation.StringRes
import javax.crypto.Cipher

data class DeviceUnlockCryptoPrompt(
    var type: DeviceUnlockCryptoPromptType,
    var cipher: Cipher,
    @StringRes var titleId: Int,
    @StringRes var descriptionId: Int? = null
)

enum class DeviceUnlockCryptoPromptType {
    CREDENTIAL_ENCRYPTION, CREDENTIAL_DECRYPTION
}
