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
package xyz.frentzel.custodian.credentialprovider.activity

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.activities.FileDatabaseSelectActivity
import xyz.frentzel.custodian.activities.GroupActivity
import xyz.frentzel.custodian.activities.legacy.DatabaseModeActivity
import xyz.frentzel.custodian.credentialprovider.EntrySelectionHelper.addRegisterInfo
import xyz.frentzel.custodian.credentialprovider.EntrySelectionHelper.addSearchInfo
import xyz.frentzel.custodian.credentialprovider.EntrySelectionHelper.addSpecialMode
import xyz.frentzel.custodian.credentialprovider.EntrySelectionHelper.getRegisterInfo
import xyz.frentzel.custodian.credentialprovider.EntrySelectionHelper.getSearchInfo
import xyz.frentzel.custodian.credentialprovider.EntrySelectionHelper.getSpecialMode
import xyz.frentzel.custodian.credentialprovider.EntrySelectionHelper.setActivityResult
import xyz.frentzel.custodian.credentialprovider.SpecialMode
import xyz.frentzel.custodian.credentialprovider.autofill.AutofillComponent
import xyz.frentzel.custodian.credentialprovider.autofill.AutofillHelper.addAutofillComponent
import xyz.frentzel.custodian.credentialprovider.autofill.AutofillHelper.retrieveAutofillComponent
import xyz.frentzel.custodian.credentialprovider.viewmodel.AutofillLauncherViewModel
import xyz.frentzel.custodian.credentialprovider.viewmodel.CredentialLauncherViewModel
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.model.RegisterInfo
import xyz.frentzel.custodian.model.SearchInfo
import xyz.frentzel.custodian.utils.AppUtil.randomRequestCode
import xyz.frentzel.custodian.view.showAppPrivilegedDialog
import xyz.frentzel.custodian.view.toastError
import kotlinx.coroutines.launch

class AutofillLauncherActivity : DatabaseModeActivity() {

    private val autofillLauncherViewModel: AutofillLauncherViewModel by viewModels()

    private var mAutofillSelectionActivityResultLauncher: ActivityResultLauncher<Intent>? =
        this.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            autofillLauncherViewModel.manageSelectionResult(it)
        }

    private var mAutofillRegistrationActivityResultLauncher: ActivityResultLauncher<Intent>? =
        this.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            autofillLauncherViewModel.manageRegistrationResult(it)
        }

    override fun applyCustomStyle(): Boolean = false

    override fun finishActivityIfReloadRequested(): Boolean = false

    override fun manageDatabaseInfo(): Boolean  = false

    override fun onCreate(savedInstanceState: Bundle?) {
        // To apply the bypass https://github.com/Kunzisoft/KeePassDX/issues/2238
        // before managing intent in super class
        intent.retrieveSelectionBundle()?.apply {
            intent.addSpecialMode(getSpecialMode())
            intent.addSearchInfo(getSearchInfo())
            intent.addRegisterInfo(getRegisterInfo())
            intent.addAutofillComponent(retrieveAutofillComponent())
        }
        super.onCreate(savedInstanceState)
        autofillLauncherViewModel.initialize()
        lifecycleScope.launch {
            // Initialize the parameters
            autofillLauncherViewModel.uiState.collect { uiState ->
                when (uiState) {
                    AutofillLauncherViewModel.UIState.Loading -> {}
                    is AutofillLauncherViewModel.UIState.ShowBlockRestartMessage -> {
                        showBlockRestartMessage()
                        autofillLauncherViewModel.cancelResult()
                    }
                    is AutofillLauncherViewModel.UIState.ShowAutofillSuggestionMessage -> {
                        showAutofillSuggestionMessage()
                    }
                    is AutofillLauncherViewModel.UIState.ShowAppPrivilegedDialog -> {
                        showAppPrivilegedDialog(
                            temptingApp = uiState.temptingApp,
                            onAccept = {
                                autofillLauncherViewModel.addCustomPrivilegedApp(
                                    intent = intent,
                                    specialMode = mSpecialMode,
                                    database = mDatabase,
                                    temptingApp = uiState.temptingApp
                                )
                            },
                            onCancel = {
                                autofillLauncherViewModel.cancelResult()
                            }
                        )
                    }
                }
            }
        }
        lifecycleScope.launch {
            // Retrieve the UI
            autofillLauncherViewModel.credentialUiState.collect { uiState ->
                when (uiState) {
                    is CredentialLauncherViewModel.CredentialState.Loading -> {}
                    is CredentialLauncherViewModel.CredentialState.LaunchGroupActivityForSelection -> {
                        GroupActivity.launchForSelection(
                            context = this@AutofillLauncherActivity,
                            database = uiState.database,
                            searchInfo = uiState.searchInfo,
                            typeMode = uiState.typeMode,
                            activityResultLauncher = mAutofillSelectionActivityResultLauncher,
                        )
                    }
                    is CredentialLauncherViewModel.CredentialState.LaunchGroupActivityForRegistration -> {
                        GroupActivity.launchForRegistration(
                            context = this@AutofillLauncherActivity,
                            database = uiState.database,
                            registerInfo = uiState.registerInfo,
                            typeMode = uiState.typeMode,
                            activityResultLauncher = mAutofillRegistrationActivityResultLauncher
                        )
                    }
                    is CredentialLauncherViewModel.CredentialState.LaunchFileDatabaseSelectActivityForSelection -> {
                        FileDatabaseSelectActivity.launchForSelection(
                            context = this@AutofillLauncherActivity,
                            searchInfo = uiState.searchInfo,
                            typeMode = uiState.typeMode,
                            activityResultLauncher = mAutofillSelectionActivityResultLauncher
                        )
                    }
                    is CredentialLauncherViewModel.CredentialState.LaunchFileDatabaseSelectActivityForRegistration -> {
                        FileDatabaseSelectActivity.launchForRegistration(
                            context = this@AutofillLauncherActivity,
                            registerInfo = uiState.registerInfo,
                            typeMode = uiState.typeMode,
                            activityResultLauncher = mAutofillRegistrationActivityResultLauncher,
                        )
                    }
                    is CredentialLauncherViewModel.CredentialState.SetActivityResult -> {
                        setActivityResult(
                            lockDatabase = uiState.lockDatabase,
                            resultCode = uiState.resultCode,
                            data = uiState.data
                        )
                    }
                    is CredentialLauncherViewModel.CredentialState.ShowError -> {
                        toastError(uiState.error)
                        autofillLauncherViewModel.cancelResult()
                    }
                }
            }
        }
    }

    override fun onUnknownDatabaseRetrieved(database: ContextualDatabase?) {
        super.onUnknownDatabaseRetrieved(database)
        autofillLauncherViewModel.launchActionIfNeeded(intent, mSpecialMode, database)
    }

    private fun showBlockRestartMessage() {
        // If item not allowed, show a toast
        Toast.makeText(
            applicationContext,
            R.string.autofill_block_restart,
            Toast.LENGTH_LONG
        ).show()
    }

    private fun showAutofillSuggestionMessage() {
        Toast.makeText(
            applicationContext,
            R.string.autofill_inline_suggestions_keyboard,
            Toast.LENGTH_SHORT
        ).show()
    }

    companion object {

        private const val KEY_PENDING_INTENT_BUNDLE = "xyz.frentzel.custodian.extra.BUNDLE"
        private val TAG = AutofillLauncherActivity::class.java.name

        fun Intent.retrieveSelectionBundle(): Bundle? {
            return this.getBundleExtra(KEY_PENDING_INTENT_BUNDLE)
        }

        fun getPendingIntentForSelection(
            context: Context,
            searchInfo: SearchInfo? = null,
            autofillComponent: AutofillComponent
        ): PendingIntent? {
            try {
                // Doesn't work with direct extra Parcelable in Android 11 (don't know why?)
                // https://github.com/Kunzisoft/KeePassDX/issues/2238
                // Wrap into a bundle to bypass the problem
                val tempBundle = Bundle().apply {
                    addSpecialMode(SpecialMode.SELECTION)
                    addSearchInfo(searchInfo)
                    addAutofillComponent(autofillComponent)
                }
                return PendingIntent.getActivity(
                    context,
                    randomRequestCode(),
                    Intent(context, AutofillLauncherActivity::class.java).apply {
                        putExtra(KEY_PENDING_INTENT_BUNDLE, tempBundle)
                    },
                    PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_CANCEL_CURRENT
                )
            } catch (e: RuntimeException) {
                Log.e(TAG, "Unable to create pending intent for selection", e)
                return null
            }
        }

        fun getPendingIntentForRegistration(
            context: Context,
            registerInfo: RegisterInfo
        ): PendingIntent? {
            try {
                // Bypass intent issue
                val tempBundle = Bundle().apply {
                    addSpecialMode(SpecialMode.REGISTRATION)
                    addRegisterInfo(registerInfo)
                }
                return PendingIntent.getActivity(
                    context,
                    randomRequestCode(),
                    Intent(context, AutofillLauncherActivity::class.java).apply {
                        putExtra(KEY_PENDING_INTENT_BUNDLE, tempBundle)
                    },
                    PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_CANCEL_CURRENT
                )
            } catch (e: RuntimeException) {
                Log.e(TAG, "Unable to create pending intent for registration", e)
                return null
            }
        }
    }
}
