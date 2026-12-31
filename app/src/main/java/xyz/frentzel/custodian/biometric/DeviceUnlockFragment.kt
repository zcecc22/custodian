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

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.core.view.MenuProvider
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.view.DeviceUnlockView
import xyz.frentzel.custodian.view.hideByFading
import xyz.frentzel.custodian.view.showByFading
import xyz.frentzel.custodian.viewmodels.DeviceUnlockPromptMode
import xyz.frentzel.custodian.viewmodels.DeviceUnlockViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class DeviceUnlockFragment: Fragment() {

    private var mDeviceUnlockView: DeviceUnlockView? = null

    private val mDeviceUnlockViewModel: DeviceUnlockViewModel by activityViewModels()

    private var mAuthenticationPrompt: AuthenticationPrompt? = null
    private var mOpenPromptJob: Job? = null

    // Only to fix multiple fingerprint menu #332
    private var mAllowDeviceUnlockMenu = false

    private val menuProvider: MenuProvider = object: MenuProvider {
        override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
            // biometric menu
            if (mAllowDeviceUnlockMenu)
                menuInflater.inflate(R.menu.device_unlock, menu)
        }

        override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
            when (menuItem.itemId) {
                R.id.menu_keystore_remove_key ->
                    deleteEncryptedDatabaseKey()
            }
            return false
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        super.onCreateView(inflater, container, savedInstanceState)

        val rootView = inflater.inflate(R.layout.fragment_device_unlock, container, false)

        mDeviceUnlockView = rootView.findViewById(R.id.device_unlock_view)

        return rootView
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Init device unlock prompt
        mAuthenticationPrompt = AuthenticationPrompt(
            requireContext(),
            onSucceeded = { result ->
                mDeviceUnlockViewModel.onAuthenticationSucceeded(result)
                mDeviceUnlockViewModel.biometricPromptClosed()
            },
            onNotRecognized = {
                mDeviceUnlockViewModel.setException(
                    SecurityException(getString(R.string.device_unlock_not_recognized))
                )
            },
            onClosed = { error ->
                mDeviceUnlockViewModel.biometricPromptClosed()
                error?.let {
                    Log.e(TAG, "Authentication error: $it")
                    mDeviceUnlockViewModel.setException(SecurityException(it.toString()))
                }
            }
        )

        activity?.addMenuProvider(menuProvider, viewLifecycleOwner)

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                mDeviceUnlockViewModel.uiState.collect { uiState ->
                    // Change mode
                    toggleDeviceCredentialMode(uiState.newDeviceUnlockMode)
                    // Prompt
                    manageDeviceCredentialPrompt(uiState.cryptoPromptState)
                    // Advanced menu
                    mAllowDeviceUnlockMenu = uiState.allowDeviceUnlockMenu
                    activity?.invalidateOptionsMenu()
                }
            }
        }
    }

    fun cancelBiometricPrompt() {
        mOpenPromptJob?.cancel()
        lifecycleScope.launch(Dispatchers.Main) {
            mAuthenticationPrompt?.cancel()
        }
    }

    private fun toggleDeviceCredentialMode(deviceUnlockMode: DeviceUnlockMode) {
        lifecycleScope.launch(Dispatchers.Main) {
            try {
                when (deviceUnlockMode) {
                    DeviceUnlockMode.BIOMETRIC_UNAVAILABLE -> setNotAvailableMode()
                    DeviceUnlockMode.BIOMETRIC_SECURITY_UPDATE_REQUIRED -> setSecurityUpdateRequiredMode()
                    DeviceUnlockMode.DEVICE_CREDENTIAL_OR_BIOMETRIC_NOT_CONFIGURED -> setNotConfiguredMode()
                    DeviceUnlockMode.KEY_MANAGER_UNAVAILABLE -> setKeyManagerNotAvailableMode()
                    DeviceUnlockMode.WAIT_CREDENTIAL -> setWaitCredentialMode()
                    DeviceUnlockMode.STORE_CREDENTIAL -> setStoreCredentialMode()
                    DeviceUnlockMode.EXTRACT_CREDENTIAL -> setExtractCredentialMode()
                }
            } catch (e: Exception) {
                mDeviceUnlockViewModel.setException(e)
            }
        }
    }

    private fun manageDeviceCredentialPrompt(
        state: DeviceUnlockPromptMode
    ) {
        mDeviceUnlockViewModel.cryptoPrompt?.let { prompt ->
            when (state) {
                DeviceUnlockPromptMode.SHOW -> {
                    openPrompt(prompt)
                    mDeviceUnlockViewModel.promptShown()
                }
                DeviceUnlockPromptMode.CLOSE -> {
                    cancelBiometricPrompt()
                    mDeviceUnlockViewModel.biometricPromptClosed()
                }
                else -> {}
            }
        }
    }

    private fun openPrompt(cryptoPrompt: DeviceUnlockCryptoPrompt) {
        mOpenPromptJob?.cancel()
        mOpenPromptJob = lifecycleScope.launch(Dispatchers.Main) {
            mDeviceUnlockViewModel.awaitScreenSettled()
            try {
                mAuthenticationPrompt?.show(
                    title = getString(cryptoPrompt.titleId),
                    description = cryptoPrompt.descriptionId?.let { getString(it) },
                    authenticators = DeviceUnlockManager.AUTHENTICATORS,
                    cipher = cryptoPrompt.cipher
                )
            } catch (e: Exception) {
                Log.e(TAG, "Unable to open prompt", e)
                mDeviceUnlockViewModel.setException(e)
            }
        }
    }

    private fun setNotAvailableMode() {
        showViews(false)
        mDeviceUnlockView?.setDeviceUnlockButtonViewClickListener(null)
    }

    private fun openBiometricSetting() {
        mDeviceUnlockView?.setDeviceUnlockButtonViewClickListener {
            try {
                context?.startActivity(Intent(Settings.ACTION_BIOMETRIC_ENROLL)
                        .putExtra(
                            Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
                            DeviceUnlockManager.AUTHENTICATORS
                        ))
            } catch (_: Exception) {
                context?.startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }
    }

    private fun setSecurityUpdateRequiredMode() {
        showViews(true)
        setDeviceUnlockedTitleView(R.string.biometric_security_update_required)
        openBiometricSetting()
    }

    private fun setNotConfiguredMode() {
        showViews(true)
        setDeviceUnlockedTitleView(R.string.configure_biometric)
        openBiometricSetting()
    }

    private fun setKeyManagerNotAvailableMode() {
        showViews(true)
        setDeviceUnlockedTitleView(R.string.keystore_not_accessible)
        openBiometricSetting()
    }

    private fun setWaitCredentialMode() {
        showViews(true)
        setDeviceUnlockedTitleView(R.string.unavailable)
        context?.let { context ->
            mDeviceUnlockView?.setDeviceUnlockButtonViewClickListener {
                mDeviceUnlockViewModel.setException(SecurityException(
                    context.getString(R.string.credential_before_click_device_unlock_button)
                ))
            }
        }
    }

    private fun setStoreCredentialMode() {
        showViews(true)
        setDeviceUnlockedTitleView(R.string.unlock_and_link_biometric)
        mDeviceUnlockView?.setDeviceUnlockButtonViewClickListener { _ ->
            mDeviceUnlockViewModel.showPrompt()
        }
    }

    private fun setExtractCredentialMode() {
        showViews(true)
        setDeviceUnlockedTitleView(R.string.unlock)
        mDeviceUnlockView?.setDeviceUnlockButtonViewClickListener { _ ->
            mDeviceUnlockViewModel.showPrompt()
        }
    }

    fun deleteEncryptedDatabaseKey() {
        mDeviceUnlockViewModel.deleteEncryptedDatabaseKey()
    }

    private fun showViews(show: Boolean) {
        if (show) {
            if (mDeviceUnlockView?.visibility != View.VISIBLE)
                mDeviceUnlockView?.showByFading()
        }
        else {
            if (mDeviceUnlockView?.visibility == View.VISIBLE)
                mDeviceUnlockView?.hideByFading()
        }
    }

    private fun setDeviceUnlockedTitleView(textId: Int) {
        mDeviceUnlockView?.setTitle(textId)
    }

    override fun onPause() {
        super.onPause()
        cancelBiometricPrompt()
        mDeviceUnlockViewModel.clearData()
    }

    override fun onDestroyView() {
        mDeviceUnlockView = null
        super.onDestroyView()
    }

    companion object {
        private val TAG = DeviceUnlockFragment::class.java.name
    }
}