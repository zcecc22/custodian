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
package xyz.frentzel.custodian.activities.dialogs

import android.os.Bundle
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.biometric.AuthenticationPrompt
import xyz.frentzel.custodian.credentialprovider.UserVerificationHelper.Companion.ALLOWED_AUTHENTICATORS
import xyz.frentzel.custodian.view.toastError
import xyz.frentzel.custodian.viewmodels.UserVerificationViewModel
import androidx.fragment.app.activityViewModels

/**
 * Headless dialog fragment to verify the user with a biometric or the device credential.
 * The prompt is shown again after a configuration change.
 */
class CheckDeviceCredentialDialogFragment : DatabaseDialogFragment() {

    private val userVerificationViewModel: UserVerificationViewModel by activityViewModels()

    private var authenticationPrompt: AuthenticationPrompt? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val dataToVerify = userVerificationViewModel.dataToVerify ?: run {
            dismiss()
            return
        }
        val context = requireContext()

        authenticationPrompt = AuthenticationPrompt(
            context,
            onSucceeded = {
                userVerificationViewModel.onUserVerificationSucceeded(dataToVerify)
                dismissAllowingStateLoss()
            },
            onNotRecognized = {
                // The prompt says so and allows another attempt
            },
            onClosed = { error ->
                error?.let { context.toastError(SecurityException(it.toString())) }
                userVerificationViewModel.onUserVerificationFailed(dataToVerify)
                dismissAllowingStateLoss()
            }
        ).apply {
            show(
                title = getString(R.string.user_verification_required_title),
                description = dataToVerify.originName?.let {
                    getString(R.string.user_verification_required_description_precise, it)
                } ?: getString(R.string.user_verification_required_description),
                authenticators = ALLOWED_AUTHENTICATORS
            )
        }
    }

    override fun onDestroy() {
        authenticationPrompt?.cancel()
        super.onDestroy()
    }

    companion object {
        fun getInstance(): CheckDeviceCredentialDialogFragment {
            return CheckDeviceCredentialDialogFragment()
        }
    }
}
