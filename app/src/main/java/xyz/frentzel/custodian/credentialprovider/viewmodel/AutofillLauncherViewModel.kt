package xyz.frentzel.custodian.credentialprovider.viewmodel

import android.app.Activity.RESULT_CANCELED
import android.app.Activity.RESULT_OK
import android.app.Application
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.activity.result.ActivityResult
import androidx.lifecycle.viewModelScope
import xyz.frentzel.custodian.credentialprovider.EntrySelectionHelper.retrieveAndRemoveEntries
import xyz.frentzel.custodian.credentialprovider.EntrySelectionHelper.retrieveRegisterInfo
import xyz.frentzel.custodian.credentialprovider.EntrySelectionHelper.retrieveSearchInfo
import xyz.frentzel.custodian.credentialprovider.EntrySelectionHelper.retrieveSpecialMode
import xyz.frentzel.custodian.credentialprovider.SpecialMode
import xyz.frentzel.custodian.credentialprovider.TypeMode
import xyz.frentzel.custodian.credentialprovider.autofill.AutofillComponent
import xyz.frentzel.custodian.credentialprovider.autofill.AutofillHelper
import xyz.frentzel.custodian.credentialprovider.autofill.AutofillHelper.retrieveAutofillComponent
import xyz.frentzel.custodian.credentialprovider.autofill.CustodianAutofillService
import xyz.frentzel.custodian.credentialprovider.passkey.data.AndroidPrivilegedApp
import xyz.frentzel.custodian.credentialprovider.passkey.util.PrivilegedAllowLists
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.database.exception.RegisterInReadOnlyDatabaseException
import xyz.frentzel.custodian.database.helper.SearchHelper
import xyz.frentzel.custodian.model.RegisterInfo
import xyz.frentzel.custodian.model.SearchInfo
import xyz.frentzel.custodian.services.ClipboardEntryNotificationService
import xyz.frentzel.custodian.settings.PreferencesUtil
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

class AutofillLauncherViewModel(application: Application): CredentialLauncherViewModel(application) {

    private var mAutofillComponent: AutofillComponent? = null

    private var mLockDatabaseAfterSelection: Boolean = false

    private val mUiState = MutableStateFlow<UIState>(UIState.Loading)
    val uiState: StateFlow<UIState> = mUiState.asStateFlow()

    fun initialize() {
        mLockDatabaseAfterSelection = PreferencesUtil.isAutofillCloseDatabaseEnable(getApplication())
    }

    override fun onResult() {
        super.onResult()
        mAutofillComponent = null
    }

    fun showAppPrivilegedDialog(temptingApp: AndroidPrivilegedApp) {
        mUiState.value = UIState.ShowAppPrivilegedDialog(temptingApp)
    }

    override fun onExceptionOccurred(e: Throwable) {
        if (e is PrivilegedAllowLists.PrivilegedException) {
            showAppPrivilegedDialog(e.temptingApp)
        } else {
            super.onExceptionOccurred(e)
        }
    }

    override suspend fun launchAction(
        intent: Intent,
        specialMode: SpecialMode,
        database: ContextualDatabase?
    ) {
        // Retrieve selection mode
        when (intent.retrieveSpecialMode()) {
            SpecialMode.SELECTION -> {
                val searchInfo = intent.retrieveSearchInfo() ?: throw IOException("Search info is null")
                mAutofillComponent = intent.retrieveAutofillComponent()
                PrivilegedAllowLists.checkPrivilegedBrowser(searchInfo, getApplication())
                // Build search param
                launchSelection(database, mAutofillComponent, searchInfo)
            }
            SpecialMode.REGISTRATION -> {
                // To register info
                val registerInfo =
                    intent.retrieveRegisterInfo()
                        ?: throw IOException("Register info is null")
                PrivilegedAllowLists.checkPrivilegedBrowser(registerInfo.searchInfo, getApplication())
                launchRegistration(database, registerInfo)
            }
            else -> {
                // Not an autofill call
                cancelResult()
            }
        }
    }

    private suspend fun launchSelection(
        database: ContextualDatabase?,
        autofillComponent: AutofillComponent?,
        searchInfo: SearchInfo
    ) {
        withContext(Dispatchers.IO) {
            if (autofillComponent == null) {
                throw IOException("Autofill component is null")
            }
            if (CustodianAutofillService.autofillAllowedFor(
                    applicationId = searchInfo.applicationId,
                    webDomain = searchInfo.webDomain,
                    context = getApplication()
                )
            ) {
                // If database is open
                SearchHelper.checkAutoSearchInfo(
                    context = getApplication(),
                    database = database,
                    searchInfo = searchInfo,
                    onItemsFound = { openedDatabase, items ->
                        // Items found
                        if (autofillComponent.compatInlineSuggestionsRequest != null) {
                            mUiState.value = UIState.ShowAutofillSuggestionMessage
                        }
                        AutofillHelper.buildResponse(
                            context = getApplication(),
                            autofillComponent = autofillComponent,
                            database = openedDatabase,
                            entriesInfo = items
                        ) { intent ->
                            setResult(intent, lockDatabase = mLockDatabaseAfterSelection)
                        }
                    },
                    onItemNotFound = { openedDatabase ->
                        // Show the database UI to select the entry
                        mCredentialUiState.value =
                            CredentialState.LaunchGroupActivityForSelection(
                                database = openedDatabase,
                                searchInfo = searchInfo,
                                typeMode = TypeMode.AUTOFILL
                            )
                    },
                    onDatabaseClosed = {
                        // If database not open
                        mCredentialUiState.value =
                            CredentialState.LaunchFileDatabaseSelectActivityForSelection(
                                searchInfo = searchInfo,
                                typeMode = TypeMode.AUTOFILL
                            )
                    }
                )
            } else {
                mUiState.value = UIState.ShowBlockRestartMessage
            }
        }
    }

    override fun manageSelectionResult(
        database: ContextualDatabase,
        activityResult: ActivityResult
    ) {
        super.manageSelectionResult(database, activityResult)
        val intent = activityResult.data
        viewModelScope.launch(CoroutineExceptionHandler { _, e ->
            Log.e(TAG, "Unable to create selection response for autofill", e)
            showError(e)
        }) {
            when (activityResult.resultCode) {
                RESULT_OK -> {
                    withContext(Dispatchers.IO) {
                        Log.d(TAG, "Autofill selection result")
                        if (intent == null)
                            throw IOException("Intent is null")
                        val entries = intent.retrieveAndRemoveEntries(database)
                        val autofillComponent = mAutofillComponent
                                ?: throw IOException("Autofill component is null")
                        withContext(Dispatchers.Main) {
                            ClipboardEntryNotificationService.launchOtpNotificationIfAllowed(
                                context = getApplication(),
                                entries = entries
                            )
                            AutofillHelper.buildResponse(
                                context = getApplication(),
                                autofillComponent = autofillComponent,
                                database = database,
                                entriesInfo = entries
                            ) { intent ->
                                setResult(intent, lockDatabase = mLockDatabaseAfterSelection)
                            }
                        }
                    }
                }
                RESULT_CANCELED -> {
                    withContext(Dispatchers.Main) {
                        cancelResult()
                    }
                }
            }
        }
    }

    // -------------
    //  Registration
    // -------------

    private fun launchRegistration(
        database: ContextualDatabase?,
        registerInfo: RegisterInfo
    ) {
        val searchInfo = registerInfo.searchInfo
        if (CustodianAutofillService.autofillAllowedFor(
                applicationId = searchInfo.applicationId,
                webDomain = searchInfo.webDomain,
                context = getApplication()
            )) {
            val readOnly = database?.isReadOnly != false
            SearchHelper.checkAutoSearchInfo(
                context = getApplication(),
                database = database,
                searchInfo = searchInfo,
                onItemsFound = { openedDatabase, _ ->
                    if (!readOnly) {
                        // Show the database UI to select the entry
                        mCredentialUiState.value =
                            CredentialState.LaunchGroupActivityForRegistration(
                                database = openedDatabase,
                                registerInfo = registerInfo,
                                typeMode = TypeMode.AUTOFILL
                            )
                    } else {
                        mCredentialUiState.value = CredentialState.ShowError(
                            RegisterInReadOnlyDatabaseException()
                        )
                    }
                },
                onItemNotFound = { openedDatabase ->
                    if (!readOnly) {
                        // Show the database UI to select the entry
                        mCredentialUiState.value =
                            CredentialState.LaunchGroupActivityForRegistration(
                                database = openedDatabase,
                                registerInfo = registerInfo,
                                typeMode = TypeMode.AUTOFILL
                            )
                    } else {
                        mCredentialUiState.value = CredentialState.ShowError(
                            RegisterInReadOnlyDatabaseException()
                        )
                    }
                },
                onDatabaseClosed = {
                    // If database not open
                    mCredentialUiState.value =
                        CredentialState.LaunchFileDatabaseSelectActivityForRegistration(
                            registerInfo = registerInfo,
                            typeMode = TypeMode.AUTOFILL
                        )
                }
            )
        } else {
            mUiState.value = UIState.ShowBlockRestartMessage
        }
    }

    override fun manageRegistrationResult(activityResult: ActivityResult) {
        viewModelScope.launch(CoroutineExceptionHandler { _, e ->
            Log.e(TAG, "Unable to create registration response for autofill", e)
            showError(e)
        }) {
            val responseIntent = Intent()
            when (activityResult.resultCode) {
                RESULT_OK -> {
                    Log.d(TAG, "Autofill registration result")
                    withContext(Dispatchers.Main) {
                        setResult(responseIntent)
                    }
                }
                RESULT_CANCELED -> {
                    withContext(Dispatchers.Main) {
                        cancelResult()
                    }
                }
            }
        }
    }

    sealed class UIState {
        object Loading: UIState()
        object ShowBlockRestartMessage: UIState()
        object ShowAutofillSuggestionMessage: UIState()
        data class ShowAppPrivilegedDialog(
            val temptingApp: AndroidPrivilegedApp
        ): UIState()
    }

    companion object {
        private val TAG = AutofillLauncherViewModel::class.java.name
    }
}