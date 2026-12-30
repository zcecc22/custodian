package xyz.frentzel.custodian.credentialprovider.viewmodel

import android.app.Activity.RESULT_CANCELED
import android.app.Activity.RESULT_OK
import android.app.Application
import android.content.Intent
import android.util.Log
import androidx.activity.result.ActivityResult
import androidx.core.net.toUri
import androidx.lifecycle.viewModelScope
import xyz.frentzel.custodian.credentialprovider.EntrySelectionHelper.retrieveNodeId
import xyz.frentzel.custodian.credentialprovider.EntrySelectionHelper.retrieveSearchInfo
import xyz.frentzel.custodian.credentialprovider.SpecialMode
import xyz.frentzel.custodian.credentialprovider.TypeMode
import xyz.frentzel.custodian.credentialprovider.passkey.data.AndroidPrivilegedApp
import xyz.frentzel.custodian.credentialprovider.passkey.util.PrivilegedAllowLists
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.database.exception.RegisterInReadOnlyDatabaseException
import xyz.frentzel.custodian.database.helper.SearchHelper
import xyz.frentzel.custodian.model.SearchInfo
import xyz.frentzel.custodian.otp.OtpEntryFields
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class EntrySelectionViewModel(application: Application): CredentialLauncherViewModel(application) {

    private val mUiState = MutableStateFlow<UIState>(UIState.Loading)
    val uiState: StateFlow<UIState> = mUiState.asStateFlow()

    override fun launchActionIfNeeded(
        intent: Intent,
        specialMode: SpecialMode,
        database: ContextualDatabase?
    ) {
        // Launch with database when a nodeId is present
        if ((database != null && database.loaded) || intent.retrieveNodeId() == null) {
            super.launchActionIfNeeded(intent, specialMode, database)
        }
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
        val searchInfo: SearchInfo? = intent.retrieveSearchInfo()
        if (searchInfo != null) {
            PrivilegedAllowLists.checkPrivilegedBrowser(searchInfo, getApplication())
            launch(database, searchInfo)
        } else {
            // To manage share
            var sharedWebDomain: String? = null
            var otpString: String? = null

            when (intent.action) {
                Intent.ACTION_SEND -> {
                    if ("text/plain" == intent.type) {
                        // Retrieve web domain or OTP
                        intent.getStringExtra(Intent.EXTRA_TEXT)?.let { extra ->
                            if (OtpEntryFields.isOTPUri(extra))
                                otpString = extra
                            else
                                sharedWebDomain = extra.toUri().host
                        }
                    }
                    launchSelection(database, sharedWebDomain, otpString)
                }
                Intent.ACTION_VIEW -> {
                    // Retrieve OTP
                    intent.dataString?.let { extra ->
                        if (OtpEntryFields.isOTPUri(extra))
                            otpString = extra
                    }
                    launchSelection(database, null, otpString)
                }
                else -> {
                    if (database != null && database.loaded) {
                        mUiState.value = UIState.LaunchGroupActivityForSearch(
                            database = database,
                            searchInfo = SearchInfo()
                        )
                    } else {
                        mUiState.value = UIState.LaunchFileDatabaseSelectForSearch(
                            searchInfo = SearchInfo()
                        )
                    }
                }
            }
        }
    }

    // -------------
    //  Selection
    // -------------

    private fun launchSelection(
        database: ContextualDatabase?,
        sharedWebDomain: String?,
        otpString: String?
    ) {
        // Build domain search param
        val searchInfo = SearchInfo().apply {
            this.webDomain = sharedWebDomain
            this.otpString = otpString
        }
        launch(database, searchInfo)
    }

    private fun launch(
        database: ContextualDatabase?,
        searchInfo: SearchInfo
    ) {
        SearchHelper.checkAutoSearchInfo(
            context = getApplication(),
            knownDatabase = database,
            searchInfo = searchInfo,
            onItemsFound = { openedDatabase, _ ->
                launchInDatabase(openedDatabase, searchInfo)
            },
            onItemNotFound = { openedDatabase ->
                launchInDatabase(openedDatabase, searchInfo)
            },
            onDatabaseClosed = {
                // If database not open
                if (searchInfo.otpString != null) {
                    mCredentialUiState.value = CredentialState.LaunchFileDatabaseSelectActivityForRegistration(
                        registerInfo = searchInfo.toRegisterInfo(),
                        typeMode = TypeMode.DEFAULT
                    )
                } else {
                    mUiState.value = UIState.LaunchFileDatabaseSelectForSearch(
                        searchInfo = searchInfo
                    )
                }
            }
        )
    }

    private fun launchInDatabase(
        database: ContextualDatabase,
        searchInfo: SearchInfo
    ) {
        if (searchInfo.otpString == null) {
            mUiState.value = UIState.LaunchGroupActivityForSearch(
                database = database,
                searchInfo = searchInfo
            )
        } else if (!database.isReadOnly) {
            mCredentialUiState.value = CredentialState.LaunchGroupActivityForRegistration(
                database = database,
                registerInfo = searchInfo.toRegisterInfo(),
                typeMode = TypeMode.DEFAULT
            )
        } else {
            mCredentialUiState.value = CredentialState.ShowError(
                RegisterInReadOnlyDatabaseException()
            )
        }
    }

    override fun manageRegistrationResult(activityResult: ActivityResult) {
        super.manageRegistrationResult(activityResult)
        viewModelScope.launch(CoroutineExceptionHandler { _, e ->
            Log.e(TAG, "Unable to save the shared value", e)
            showError(e)
        }) {
            when (activityResult.resultCode) {
                RESULT_OK -> {
                    // Empty data result
                    // TODO Show Toast indicating value is saved
                    withContext(Dispatchers.Main) {
                        setResult(Intent(), lockDatabase = false)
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
        data class LaunchFileDatabaseSelectForSearch(
            val searchInfo: SearchInfo
        ): UIState()
        data class LaunchGroupActivityForSearch(
            val database: ContextualDatabase,
            val searchInfo: SearchInfo
        ): UIState()
        data class ShowAppPrivilegedDialog(
            val temptingApp: AndroidPrivilegedApp
        ): UIState()
    }

    companion object {
        private val TAG = EntrySelectionViewModel::class.java.name
    }
}