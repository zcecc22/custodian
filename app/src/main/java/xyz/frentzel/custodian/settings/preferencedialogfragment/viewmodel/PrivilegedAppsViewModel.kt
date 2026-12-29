package xyz.frentzel.custodian.settings.preferencedialogfragment.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import xyz.frentzel.custodian.credentialprovider.passkey.data.AndroidPrivilegedApp
import xyz.frentzel.custodian.credentialprovider.passkey.util.PrivilegedAllowLists.deletePrivilegedAppsFile
import xyz.frentzel.custodian.credentialprovider.passkey.util.PrivilegedAllowLists.retrieveCustomPrivilegedApps
import xyz.frentzel.custodian.credentialprovider.passkey.util.PrivilegedAllowLists.saveCustomPrivilegedApps
import xyz.frentzel.custodian.utils.AppUtil.getInstalledBrowsersWithSignatures
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PrivilegedAppsViewModel(application: Application): AndroidViewModel(application) {

    private val _uiState = MutableStateFlow<UiState>(UiState.Loading)
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    fun retrievePrivilegedAppsToSelect() {
        viewModelScope.launch {
            val customPrivilegedApps = retrieveCustomPrivilegedApps(getApplication())
            val browserApps = getApplication<Application>().getInstalledBrowsersWithSignatures()
            _uiState.value = UiState.OnPrivilegedAppsToSelectRetrieved(
                privilegedApps = browserApps,
                selected = customPrivilegedApps
            )
        }
    }

    fun saveSelectedPrivilegedApp(privilegedApps: List<AndroidPrivilegedApp>) {
        viewModelScope.launch {
            if (privilegedApps.isNotEmpty())
                saveCustomPrivilegedApps(getApplication(), privilegedApps)
            else
                deletePrivilegedAppsFile(getApplication())
        }
    }

    sealed class UiState {

        object Loading : UiState()
        data class OnPrivilegedAppsToSelectRetrieved(
            val privilegedApps: List<AndroidPrivilegedApp>,
            val selected: List<AndroidPrivilegedApp>
        ) : UiState()
    }
}