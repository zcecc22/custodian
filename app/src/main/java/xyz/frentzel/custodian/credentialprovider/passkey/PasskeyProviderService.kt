/*
 * Copyright 2025 Jeremy Jamet / Kunzisoft.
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
package xyz.frentzel.custodian.credentialprovider.passkey

import android.app.PendingIntent
import android.graphics.BlendMode
import android.graphics.drawable.Icon
import android.os.Build
import android.os.CancellationSignal
import android.os.OutcomeReceiver
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.CreateCredentialUnknownException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.provider.BeginCreateCredentialRequest
import androidx.credentials.provider.BeginCreateCredentialResponse
import androidx.credentials.provider.BeginCreatePasswordCredentialRequest
import androidx.credentials.provider.BeginCreatePublicKeyCredentialRequest
import androidx.credentials.provider.BeginGetCredentialRequest
import androidx.credentials.provider.BeginGetCredentialResponse
import androidx.credentials.provider.BeginGetPasswordOption
import androidx.credentials.provider.BeginGetPublicKeyCredentialOption
import androidx.credentials.provider.CallingAppInfo
import androidx.credentials.provider.CreateEntry
import androidx.credentials.provider.CredentialEntry
import androidx.credentials.provider.CredentialProviderService
import androidx.credentials.provider.PasswordCredentialEntry
import androidx.credentials.provider.ProviderClearCredentialStateRequest
import androidx.credentials.provider.PublicKeyCredentialEntry
import xyz.frentzel.custodian.encrypt.Base64Helper.Companion.b64Encode
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.credentialprovider.EntrySelectionHelper.buildIcon
import xyz.frentzel.custodian.credentialprovider.SpecialMode
import xyz.frentzel.custodian.credentialprovider.activity.PasskeyLauncherActivity
import xyz.frentzel.custodian.credentialprovider.activity.PasswordLauncherActivity
import xyz.frentzel.custodian.credentialprovider.passkey.data.PublicKeyCredentialCreationOptions
import xyz.frentzel.custodian.credentialprovider.passkey.data.PublicKeyCredentialRequestOptions
import xyz.frentzel.custodian.credentialprovider.passkey.data.UserVerificationRequirement
import xyz.frentzel.custodian.credentialprovider.passkey.util.PassHelper.getOrigin
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.database.DatabaseTaskProvider
import xyz.frentzel.custodian.database.exception.RegisterInReadOnlyDatabaseException
import xyz.frentzel.custodian.database.helper.SearchHelper
import xyz.frentzel.custodian.model.EntryInfo
import xyz.frentzel.custodian.model.SearchInfo
import xyz.frentzel.custodian.utils.AppUtil.buildSearchInfo
import xyz.frentzel.custodian.view.toastError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.Instant

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
class PasskeyProviderService : CredentialProviderService() {

    private val job = SupervisorJob()
    private val lifecycleScope = CoroutineScope(Dispatchers.Main + job)

    private var mDatabaseTaskProvider: DatabaseTaskProvider? = null
    private var mDatabase: ContextualDatabase? = null
    private lateinit var defaultIcon: Icon

    override fun onCreate() {
        super.onCreate()

        mDatabaseTaskProvider = DatabaseTaskProvider(this)
        mDatabaseTaskProvider?.registerProgressTask()
        mDatabaseTaskProvider?.onDatabaseRetrieved = { database ->
            this.mDatabase = database
        }

        defaultIcon = Icon.createWithResource(
            this@PasskeyProviderService,
            R.mipmap.ic_launcher_round
        ).apply {
            setTintBlendMode(BlendMode.DST)
        }
    }

    override fun onDestroy() {
        mDatabaseTaskProvider?.unregisterProgressTask()
        super.onDestroy()
        job.cancel()
    }

    override fun onBeginGetCredentialRequest(
        request: BeginGetCredentialRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<BeginGetCredentialResponse, GetCredentialException>
    ) {
        answer(
            callback = callback,
            error = { GetCredentialUnknownException() }
        ) {
            BeginGetCredentialResponse(findCredentials(request))
        }
    }

    /** The system takes one answer for each request, and waits if there is none. */
    private fun <Response, Failure : Throwable> answer(
        callback: OutcomeReceiver<Response, Failure>,
        error: (Throwable) -> Failure,
        response: suspend () -> Response
    ) {
        // Immediate: a search that has nothing to wait for answers before this returns
        lifecycleScope.launch(Dispatchers.Main.immediate) {
            val result = runCatching { response() }
            result.onSuccess { callback.onResult(it) }
            result.onFailure { e ->
                if (e is CancellationException) throw e
                Log.e(TAG, "Unable to answer the credential request", e)
                toastError(e)
                callback.onError(error(e))
            }
        }
    }

    /** Of all options together. One without a match only matters if nothing else is found. */
    private suspend fun findCredentials(request: BeginGetCredentialRequest): List<CredentialEntry> {
        var failure: Exception? = null
        val entries = request.beginGetCredentialOptions.flatMap { option ->
            try {
                when (option) {
                    is BeginGetPasswordOption -> findPasswords(option, request.callingAppInfo)
                    is BeginGetPublicKeyCredentialOption -> findPasskeys(option)
                    else -> throw IOException("unknown type of beginGetCredentialOption")
                }
            } catch (e: IOException) {
                failure = failure ?: e
                emptyList()
            }
        }
        if (entries.isEmpty()) failure?.let { throw it }
        return entries
    }

    override fun onBeginCreateCredentialRequest(
        request: BeginCreateCredentialRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<BeginCreateCredentialResponse, CreateCredentialException>,
    ) {
        answer(
            callback = callback,
            error = { CreateCredentialUnknownException(it.localizedMessage) }
        ) {
            BeginCreateCredentialResponse(listOf(
                when (request) {
                    is BeginCreatePasswordCredentialRequest -> createPasswordEntry(request)
                    is BeginCreatePublicKeyCredentialRequest -> createPasskeyEntry(request)
                    else -> throw IOException("unknown type of BeginCreateCredentialRequest")
                }
            ))
        }
    }

    override fun onClearCredentialStateRequest(
        request: ProviderClearCredentialStateRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<Void?, ClearCredentialException>
    ) {
        // Nothing to clear, but the app that signs out waits for the answer
        callback.onResult(null)
    }

    /*
     * * * * PASSWORD * * * *
     */

    private suspend fun buildPasswordSearchInfo(callingAppInfo: CallingAppInfo?): SearchInfo {
        var searchInfo = SearchInfo()
        getOrigin(callingAppInfo = callingAppInfo, context = applicationContext) { appOrigin ->
            searchInfo = buildSearchInfo(
                applicationId = appOrigin.androidOrigins.firstOrNull()?.packageName,
                webDomain = appOrigin.webOrigins.firstOrNull()?.origin
            )
        }
        return searchInfo
    }

    private suspend fun search(searchInfo: SearchInfo) =
        SearchHelper.autoSearch(this, mDatabase, searchInfo)

    private suspend fun findPasswords(
        option: BeginGetPasswordOption,
        callingAppInfo: CallingAppInfo?
    ): List<CredentialEntry> {
        val searchInfo = buildPasswordSearchInfo(callingAppInfo)
        val found = search(searchInfo)
        val database = found.database
        if (database != null && found.items.isNotEmpty()) {
            return found.items.mapNotNull { entry ->
                PasswordLauncherActivity.getPendingIntent(
                    context = applicationContext,
                    specialMode = SpecialMode.SELECTION,
                    nodeId = entry.nodeId,
                    searchInfo = searchInfo,
                    userVerifiedWithAuth = false
                )?.let { pendingIntent ->
                    PasswordCredentialEntry(
                        context = applicationContext,
                        username = entry.username.ifEmpty {
                            getString(R.string.credential_provider_database_username)
                        },
                        icon = iconOf(entry, database),
                        pendingIntent = pendingIntent,
                        beginGetPasswordOption = option,
                        displayName = entry.getVisualTitle(),
                        isAutoSelectAllowed = true
                    )
                }
            }
        }
        // Choose one in the open database, or unlock it first
        return listOfNotNull(
            PasswordLauncherActivity.getPendingIntent(
                context = applicationContext,
                specialMode = SpecialMode.SELECTION,
                searchInfo = searchInfo,
                userVerifiedWithAuth = database == null
            )?.let { pendingIntent ->
                PasswordCredentialEntry(
                    context = applicationContext,
                    username = getString(R.string.credential_provider_database_username),
                    displayName = getString(
                        if (database == null) R.string.credential_provider_locked_database_description
                        else R.string.password_selection_description
                    ),
                    icon = defaultIcon,
                    pendingIntent = pendingIntent,
                    beginGetPasswordOption = option,
                    lastUsedTime = Instant.now(),
                    isAutoSelectAllowed = true
                )
            }
        )
    }

    private fun iconOf(entry: EntryInfo, database: ContextualDatabase): Icon =
        entry.buildIcon(this, database)?.apply {
            setTintBlendMode(BlendMode.DST)
        } ?: defaultIcon

    /** The row that starts a creation, in the open database or after its unlock */
    private fun createEntry(
        database: ContextualDatabase?,
        pendingIntent: PendingIntent?,
        description: Int
    ): CreateEntry {
        if (database?.isReadOnly == true)
            throw RegisterInReadOnlyDatabaseException()
        return CreateEntry(
            accountName = mDatabase?.name?.takeIf { it.isNotBlank() }
                ?: getString(R.string.credential_provider_database_username),
            icon = defaultIcon,
            pendingIntent = pendingIntent ?: throw IOException("No intent for the creation"),
            description = getString(
                if (database == null) R.string.credential_provider_locked_database_description
                else description
            )
        )
    }

    private suspend fun createPasswordEntry(request: BeginCreatePasswordCredentialRequest): CreateEntry {
        val searchInfo = buildPasswordSearchInfo(request.callingAppInfo)
        val database = search(searchInfo).database
        return createEntry(
            database = database,
            pendingIntent = PasswordLauncherActivity.getPendingIntent(
                context = applicationContext,
                specialMode = SpecialMode.REGISTRATION,
                searchInfo = searchInfo,
                userVerifiedWithAuth = database == null
            ),
            description = R.string.password_creation_description
        )
    }

    /*
     * * * * PASSKEY * * * *
     */

    private suspend fun findPasskeys(option: BeginGetPublicKeyCredentialOption): List<CredentialEntry> {
        val request = PublicKeyCredentialRequestOptions(option.requestJson)
        val credentialIds = request.allowCredentials.map { b64Encode(it.id) }
        val searchInfo = SearchInfo().apply {
            relyingParty = request.rpId
            this.credentialIds = credentialIds
        }
        val found = search(searchInfo)
        val database = found.database
        if (database != null && found.items.isNotEmpty()) {
            return found.items.mapNotNull { entry ->
                PasskeyLauncherActivity.getPendingIntent(
                    context = applicationContext,
                    specialMode = SpecialMode.SELECTION,
                    nodeId = entry.nodeId,
                    searchInfo = searchInfo,
                    appOrigin = entry.appOrigin,
                    userVerification = request.userVerification,
                    userVerifiedWithAuth = false
                )?.let { pendingIntent ->
                    PublicKeyCredentialEntry(
                        context = applicationContext,
                        username = entry.passkey?.username ?: "Unknown",
                        icon = iconOf(entry, database),
                        pendingIntent = pendingIntent,
                        beginGetPublicKeyCredentialOption = option,
                        displayName = entry.getVisualTitle(),
                        isAutoSelectAllowed = true
                    )
                }
            }
        }
        // The site only takes passkeys that this database doesn't have
        if (database != null && credentialIds.isNotEmpty())
            throw IOException(getString(R.string.error_passkey_credential_id, request.rpId, credentialIds))
        // Choose one in the open database, or unlock it first
        return listOfNotNull(
            if (database == null) {
                PasskeyLauncherActivity.getPendingIntent(
                    context = applicationContext,
                    specialMode = SpecialMode.SELECTION,
                    searchInfo = searchInfo,
                    userVerifiedWithAuth = true
                )
            } else {
                PasskeyLauncherActivity.getPendingIntent(
                    context = applicationContext,
                    specialMode = SpecialMode.SELECTION,
                    searchInfo = searchInfo,
                    userVerification = request.userVerification,
                    userVerifiedWithAuth = false
                )
            }?.let { pendingIntent ->
                PublicKeyCredentialEntry(
                    context = applicationContext,
                    username = getString(R.string.credential_provider_database_username),
                    displayName = getString(
                        if (database == null) R.string.credential_provider_locked_database_description
                        else R.string.passkey_selection_description
                    ),
                    icon = defaultIcon,
                    pendingIntent = pendingIntent,
                    beginGetPublicKeyCredentialOption = option,
                    lastUsedTime = Instant.now(),
                    isAutoSelectAllowed = true
                )
            }
        )
    }

    private suspend fun createPasskeyEntry(request: BeginCreatePublicKeyCredentialRequest): CreateEntry {
        val options = PublicKeyCredentialCreationOptions(
            requestJson = request.requestJson,
            clientDataHash = request.clientDataHash
        )
        val searchInfo = SearchInfo().apply { relyingParty = options.relyingPartyEntity.id }
        val database = search(searchInfo).database
        return createEntry(
            database = database,
            pendingIntent = if (database == null) {
                PasskeyLauncherActivity.getPendingIntent(
                    context = applicationContext,
                    specialMode = SpecialMode.REGISTRATION,
                    searchInfo = searchInfo,
                    userVerifiedWithAuth = true
                )
            } else {
                PasskeyLauncherActivity.getPendingIntent(
                    context = applicationContext,
                    specialMode = SpecialMode.REGISTRATION,
                    searchInfo = searchInfo,
                    userVerification = options.authenticatorSelection.userVerification,
                    userVerifiedWithAuth = false
                )
            },
            description = R.string.passkey_creation_description
        )
    }

    companion object {
        private val TAG = PasskeyProviderService::class.java.simpleName
    }
}
