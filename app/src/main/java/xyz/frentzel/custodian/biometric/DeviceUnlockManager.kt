/*
 * Copyright 2020 Jeremy Jamet / Kunzisoft.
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
package xyz.frentzel.custodian.biometric

import android.app.KeyguardManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Log
import android.widget.Toast
import androidx.core.content.ContextCompat
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.app.database.CipherDatabaseAction
import java.security.KeyStore
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class DeviceUnlockManager(private var appContext: Context) {

    private var keyStore: KeyStore? = null
    private var keyGenerator: KeyGenerator? = null
    private var cipher: Cipher? = null

    init {
        if (isDeviceSecure(appContext)) {
            try {
                this.keyStore = KeyStore.getInstance(DEVICE_UNLOCK_KEYSTORE)
                this.keyGenerator = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES,
                    DEVICE_UNLOCK_KEYSTORE
                )
                this.cipher = Cipher.getInstance(TRANSFORMATION)
                if (keyStore == null) {
                    throw SecurityException("Unable to initialize the keystore")
                }
                if (keyGenerator == null) {
                    throw SecurityException("Unable to initialize the key generator")
                }
                if (cipher == null) {
                    throw SecurityException("Unable to initialize the cipher")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Unable to initialize the device unlock manager", e)
                throw e
            }
        } else {
            throw SecurityException("Device not secure enough")
        }
    }

    @Synchronized private fun getSecretKey(
        allowCreate: Boolean
    ): SecretKey? {
        try {
            // Create new key if needed
            keyStore?.let { keyStore ->
                keyStore.load(null)
                try {
                    if (!keyStore.containsAlias(KEY_ALIAS)) {
                        if (!allowCreate) {
                            return null
                        }
                        // Set the alias of the entry in Android KeyStore where the key will appear
                        // and the constraints (purposes) in the constructor of the Builder
                        preferStrongBox(
                            available = appContext.packageManager.hasSystemFeature(
                                PackageManager.FEATURE_STRONGBOX_KEYSTORE
                            )
                        ) { strongBox ->
                            keyGenerator?.init(
                                KeyGenParameterSpec.Builder(
                                    KEY_ALIAS,
                                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                                )
                                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                                    // Authenticate with a biometric or the screen lock
                                    // to authorize every use of the key
                                    .setUserAuthenticationRequired(true)
                                    .setUserAuthenticationParameters(
                                        0,
                                        KeyProperties.AUTH_BIOMETRIC_STRONG
                                                or KeyProperties.AUTH_DEVICE_CREDENTIAL
                                    )
                                    .setIsStrongBoxBacked(strongBox)
                                    .build()
                            )
                            keyGenerator?.generateKey()
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Unable to create a key in keystore for alias $KEY_ALIAS", e)
                    throw e
                }
                return keyStore.getKey(KEY_ALIAS, null) as SecretKey?
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unable to retrieve the key in keystore for alias $KEY_ALIAS", e)
            throw e
        }
        return null
    }

    @Synchronized fun initEncryptData(actionIfCypherInit: (cryptoPrompt: DeviceUnlockCryptoPrompt) -> Unit) {
        initEncryptData(true, actionIfCypherInit)
    }

    @Synchronized private fun initEncryptData(
        firstLaunch: Boolean,
        actionIfCypherInit: (cryptoPrompt: DeviceUnlockCryptoPrompt) -> Unit
    ) {
        try {
            getSecretKey(
                allowCreate = true
            )?.let { secretKey ->
                val cipher = Cipher.getInstance(TRANSFORMATION)
                this.cipher = cipher
                cipher.init(Cipher.ENCRYPT_MODE, secretKey)
                actionIfCypherInit.invoke(
                    DeviceUnlockCryptoPrompt(
                        type = DeviceUnlockCryptoPromptType.CREDENTIAL_ENCRYPTION,
                        cipher = cipher,
                        titleId = R.string.device_unlock_prompt_store_credential_title,
                        descriptionId = R.string.device_unlock_prompt_store_credential_message
                    )
                )
            }
        } catch (unrecoverableKeyException: UnrecoverableKeyException) {
            Log.e(TAG, "Unable to initialize encrypt data", unrecoverableKeyException)
            if (firstLaunch) {
                deleteAllEntryKeysInKeystoreForBiometric(appContext)
                initEncryptData(false, actionIfCypherInit)
            } else {
                throw unrecoverableKeyException
            }
        } catch (invalidKeyException: KeyPermanentlyInvalidatedException) {
            Log.e(TAG, "Unable to initialize encrypt data", invalidKeyException)
            if (firstLaunch) {
                deleteAllEntryKeysInKeystoreForBiometric(appContext)
                initEncryptData(false, actionIfCypherInit)
            } else {
                throw invalidKeyException
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unable to initialize encrypt data", e)
            throw e
        }
    }

    @Synchronized fun encryptData(
        value: ByteArray,
        cipher: Cipher?,
        handleEncryptedResult: (encryptedValue: ByteArray, ivSpec: ByteArray) -> Unit
    ) {
        try {
            val encrypted = cipher?.doFinal(value) ?: byteArrayOf()
            val iv = cipher?.iv ?: byteArrayOf()
            handleEncryptedResult.invoke(encrypted, iv)
        } catch (e: Exception) {
            Log.e(TAG, "Unable to encrypt data", e)
            throw e
        }
    }

    @Synchronized fun initDecryptData(
        ivSpecValue: ByteArray,
        actionIfCypherInit: (cryptoPrompt: DeviceUnlockCryptoPrompt) -> Unit
    ) {
        initDecryptData(ivSpecValue, true, actionIfCypherInit)
    }

    @Synchronized private fun initDecryptData(
        ivSpecValue: ByteArray,
        firstLaunch: Boolean,
        actionIfCypherInit: (cryptoPrompt: DeviceUnlockCryptoPrompt) -> Unit
    ) {
        try {
            getSecretKey(
                allowCreate = false
            )?.let { secretKey ->
                val cipher = Cipher.getInstance(TRANSFORMATION)
                this.cipher = cipher
                val spec = GCMParameterSpec(GCM_TAG_BITS, ivSpecValue)
                cipher.init(Cipher.DECRYPT_MODE, secretKey, spec)
                actionIfCypherInit.invoke(
                    DeviceUnlockCryptoPrompt(
                        type = DeviceUnlockCryptoPromptType.CREDENTIAL_DECRYPTION,
                        cipher = cipher,
                        titleId = R.string.device_unlock_prompt_extract_credential_title,
                        descriptionId = R.string.device_unlock_prompt_extract_credential_message
                    )
                )
            } ?: run {
                throw KeyPermanentlyInvalidatedException("Key $KEY_ALIAS not found in keystore")
            }
        } catch (unrecoverableKeyException: UnrecoverableKeyException) {
            Log.e(TAG, "Unable to initialize decrypt data", unrecoverableKeyException)
            if (firstLaunch) {
                deleteAllEntryKeysInKeystoreForBiometric(appContext)
                initDecryptData(ivSpecValue, false, actionIfCypherInit)
            } else {
                throw unrecoverableKeyException
            }
        } catch (invalidKeyException: KeyPermanentlyInvalidatedException) {
            Log.e(TAG, "Unable to initialize decrypt data", invalidKeyException)
            if (firstLaunch) {
                deleteAllEntryKeysInKeystoreForBiometric(appContext)
                initDecryptData(ivSpecValue, false, actionIfCypherInit)
            } else {
                throw invalidKeyException
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unable to initialize decrypt data", e)
            throw e
        }
    }

    @Synchronized fun decryptData(
        encryptedValue: ByteArray,
        cipher: Cipher?,
        handleDecryptedResult: (decryptedValue: ByteArray) -> Unit
    ) {
        try {
            // actual decryption here
            cipher?.doFinal(encryptedValue)?.let { decrypted ->
                handleDecryptedResult.invoke(decrypted)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unable to decrypt data", e)
            throw e
        }
    }

    @Synchronized fun deleteKeystoreKey() {
        try {
            keyStore?.load(null)
            for (alias in listOf(KEY_ALIAS, OLD_KEY_ALIAS)) {
                if (keyStore?.containsAlias(alias) == true) {
                    keyStore?.deleteEntry(alias)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unable to delete entry key in keystore", e)
            throw e
        }
    }

    companion object {

        private val TAG = DeviceUnlockManager::class.java.name

        /**
         * Makes a key in the security chip. Some chips are there but refuse this kind of key, and
         * then the normal keystore, which is protected by the processor, takes it.
         */
        fun <T> preferStrongBox(available: Boolean, generate: (strongBox: Boolean) -> T): T {
            if (available) {
                try {
                    return generate(true)
                } catch (e: ProviderException) { // StrongBoxUnavailableException is one
                    Log.w(TAG, "The security chip refuses the key", e)
                }
            }
            return generate(false)
        }

        private const val DEVICE_UNLOCK_KEYSTORE = "AndroidKeyStore"
        // The first alias, without the suffix, was for a biometric alone or the screen lock alone
        private const val OLD_KEY_ALIAS = "xyz.frentzel.custodian.deviceUnlock"
        private const val KEY_ALIAS = "$OLD_KEY_ALIAS.any"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128

        /** Any of these opens the database: a fingerprint, a face, or the PIN of the phone */
        const val AUTHENTICATORS = BIOMETRIC_STRONG or DEVICE_CREDENTIAL

        fun canAuthenticate(context: Context): Int {
            return context.getSystemService(BiometricManager::class.java)
                ?.canAuthenticate(AUTHENTICATORS)
                ?: BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE
        }

        private fun isDeviceSecure(context: Context): Boolean {
            return ContextCompat.getSystemService(context, KeyguardManager::class.java)
                ?.isDeviceSecure ?: false
        }

        /**
         * Remove entry key in keystore
         */
        fun deleteEntryKeyInKeystoreForBiometric(
            appContext: Context
        ) {
            DeviceUnlockManager(appContext).apply {
                deleteKeystoreKey()
            }
        }

        fun deleteAllEntryKeysInKeystoreForBiometric(appContext: Context) {
            try {
                deleteEntryKeyInKeystoreForBiometric(appContext)
            } catch (e: Exception) {
                Toast.makeText(appContext,
                    deviceUnlockError(e, appContext),
                    Toast.LENGTH_SHORT).show()
            } finally {
                CipherDatabaseAction.getInstance(appContext).deleteAll()
            }
        }
    }
}

fun deviceUnlockError(error: Throwable, context: Context): String {
    return if (error is UnrecoverableKeyException
        || error is KeyPermanentlyInvalidatedException) {
        context.getString(R.string.device_unlock_invalid_key)
    } else
        error.cause?.localizedMessage
            ?: error.localizedMessage
            ?: error.toString()
}
