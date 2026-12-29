/*
 * Copyright 2019 Jeremy Jamet / Kunzisoft.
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

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import xyz.frentzel.custodian.R
import javax.crypto.Cipher

/**
 * The system prompt for a biometric or the credential of the device.
 * All callbacks are on the main thread, none comes after [cancel].
 */
class AuthenticationPrompt(
    private val context: Context,
    private val onSucceeded: (BiometricPrompt.AuthenticationResult) -> Unit,
    /** An attempt was not recognized, the prompt stays open */
    private val onNotRecognized: () -> Unit,
    /** The prompt is closed, with an error if the user did not close it */
    private val onClosed: (error: CharSequence?) -> Unit
) {
    private var cancellationSignal: CancellationSignal? = null

    /**
     * @param cipher Unlocked by the authentication
     */
    fun show(
        title: String,
        description: String?,
        authenticators: Int,
        cipher: Cipher? = null
    ) {
        cancel()
        val signal = CancellationSignal()
        cancellationSignal = signal

        val prompt = BiometricPrompt.Builder(context).apply {
            setTitle(title)
            if (!description.isNullOrEmpty())
                setDescription(description)
            setConfirmationRequired(false)
            setAllowedAuthenticators(authenticators)
            // Refused by the system when the device credential is the way out
            if (authenticators and BiometricManager.Authenticators.DEVICE_CREDENTIAL == 0) {
                setNegativeButton(
                    context.getString(android.R.string.cancel),
                    context.mainExecutor
                ) { _, _ -> close(signal, null) }
            }
        }.build()

        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                if (cancellationSignal === signal) {
                    cancellationSignal = null
                    onSucceeded(result)
                }
            }

            override fun onAuthenticationFailed() {
                if (cancellationSignal === signal)
                    onNotRecognized()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                close(signal, when (errorCode) {
                    BiometricPrompt.BIOMETRIC_ERROR_CANCELED,
                    BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED -> null
                    else -> errString ?: context.getString(R.string.device_unlock_not_recognized)
                })
            }
        }

        if (cipher != null) {
            prompt.authenticate(
                BiometricPrompt.CryptoObject(cipher), signal, context.mainExecutor, callback
            )
        } else {
            prompt.authenticate(signal, context.mainExecutor, callback)
        }
    }

    private fun close(signal: CancellationSignal, error: CharSequence?) {
        if (cancellationSignal === signal) {
            cancellationSignal = null
            onClosed(error)
        }
    }

    fun cancel() {
        cancellationSignal?.let { signal ->
            cancellationSignal = null
            signal.cancel()
        }
    }
}
