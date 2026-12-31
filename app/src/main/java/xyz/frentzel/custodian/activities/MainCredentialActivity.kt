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
package xyz.frentzel.custodian.activities

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.Toolbar
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.isVisible
import androidx.fragment.app.commit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.snackbar.Snackbar
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.activities.helpers.ExternalFileHelper
import xyz.frentzel.custodian.activities.helpers.ExternalFileHelper.registerOpenFile
import xyz.frentzel.custodian.activities.helpers.ExternalFileHelper.setOpenFileClickListener
import xyz.frentzel.custodian.activities.legacy.DatabaseModeActivity
import xyz.frentzel.custodian.app.database.FileDatabaseHistoryAction
import xyz.frentzel.custodian.biometric.DeviceUnlockFragment
import xyz.frentzel.custodian.biometric.deviceUnlockError
import xyz.frentzel.custodian.credentialprovider.EntrySelectionHelper
import xyz.frentzel.custodian.credentialprovider.SpecialMode
import xyz.frentzel.custodian.credentialprovider.TypeMode
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.database.MainCredential
import xyz.frentzel.custodian.database.element.Database.Companion.DEFAULT_PASSWORD_ENCODING
import xyz.frentzel.custodian.database.exception.DuplicateUuidDatabaseException
import xyz.frentzel.custodian.database.exception.FileNotFoundDatabaseException
import xyz.frentzel.custodian.database.exception.InvalidCredentialsDatabaseException
import xyz.frentzel.custodian.model.CipherDecryptDatabase
import xyz.frentzel.custodian.model.CipherEncryptDatabase
import xyz.frentzel.custodian.model.CredentialStorage
import xyz.frentzel.custodian.model.RegisterInfo
import xyz.frentzel.custodian.model.SearchInfo
import xyz.frentzel.custodian.services.DatabaseTaskNotificationService.Companion.ACTION_DATABASE_LOAD_TASK
import xyz.frentzel.custodian.services.DatabaseTaskNotificationService.Companion.CIPHER_DATABASE_KEY
import xyz.frentzel.custodian.services.DatabaseTaskNotificationService.Companion.DATABASE_URI_KEY
import xyz.frentzel.custodian.services.DatabaseTaskNotificationService.Companion.MAIN_CREDENTIAL_KEY
import xyz.frentzel.custodian.services.DatabaseTaskNotificationService.Companion.READ_ONLY_KEY
import xyz.frentzel.custodian.services.DatabaseTaskNotificationService.Companion.USER_VERIFICATION_KEY
import xyz.frentzel.custodian.settings.PreferencesUtil
import xyz.frentzel.custodian.tasks.ActionRunnable
import xyz.frentzel.custodian.utils.MenuUtil
import xyz.frentzel.custodian.utils.getParcelableCompat
import xyz.frentzel.custodian.utils.getParcelableExtraCompat
import xyz.frentzel.custodian.view.MainCredentialView
import xyz.frentzel.custodian.view.asError
import xyz.frentzel.custodian.viewmodels.DeviceUnlockViewModel
import xyz.frentzel.custodian.viewmodels.MainCredentialViewModel
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.nio.CharBuffer


class MainCredentialActivity : DatabaseModeActivity() {

    // Views
    private var toolbar: Toolbar? = null
    private var filenameView: TextView? = null
    private var deviceUnlockButton: View? = null
    private lateinit var mainCredentialView: MainCredentialView
    private var confirmButtonView: Button? = null
    private var infoContainerView: ViewGroup? = null
    private lateinit var coordinatorLayout: CoordinatorLayout
    private var deviceUnlockFragment: DeviceUnlockFragment? = null

    private val mMainCredentialViewModel: MainCredentialViewModel by viewModels()
    private val mDeviceUnlockViewModel: DeviceUnlockViewModel by viewModels()


    // Manage keyfile selection
    private var openFileResultLauncher: ExternalFileHelper.OpenFileResultLauncher = registerOpenFile { uri ->
        uri?.let {
            mainCredentialView.populateKeyFileView(uri)
        }
    }

    override fun manageDatabaseInfo(): Boolean  = false

    override fun errorCoordinatorView(): View = coordinatorLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_main_credential)

        toolbar = findViewById(R.id.toolbar)
        setSupportActionBar(toolbar)
        // The name of the file is in its own view
        supportActionBar?.setDisplayShowTitleEnabled(false)

        filenameView = findViewById(R.id.filename)
        deviceUnlockButton = findViewById(R.id.fragment_device_unlock_container_view)
        mainCredentialView = findViewById(R.id.activity_password_credentials)
        confirmButtonView = findViewById(R.id.activity_password_open_button)
        infoContainerView = findViewById(R.id.activity_password_info_container)
        coordinatorLayout = findViewById(R.id.activity_password_coordinator_layout)

        mainCredentialView.keyFileSelectionView.setOpenFileClickListener(this, openFileResultLauncher)

        findViewById<View>(R.id.activity_password_try_again_button).setOnClickListener {
            loadDatabaseFile()
        }
        findViewById<View>(R.id.activity_password_choose_file_button).apply {
            // Autofill and passkeys wait for an answer from this database
            isVisible = mSpecialMode == SpecialMode.DEFAULT
            setOnClickListener {
                FileDatabaseSelectActivity.launchToChooseAnother(this@MainCredentialActivity)
            }
        }

        getUriFromIntent(intent)

        // Listen password checkbox to init advanced unlock and confirmation button
        mainCredentialView.onConditionToStoreCredentialChanged = { _, verified ->
            mDeviceUnlockViewModel.checkConditionToStoreCredential(condition = verified)
            mMainCredentialViewModel.onConditionChanged(mainCredentialView.isFill())
        }

        // Encapsulate function to load database
        fun loadDatabase() {
            mDeviceUnlockViewModel.usedStoredCredential = false
            mMainCredentialViewModel.loadDatabase(
                mainCredential = mainCredentialView.getMainCredential(),
                specialMode = mSpecialMode
            )
        }

        // To validate with the keyboard
        mainCredentialView.onValidateListener = {
            loadDatabase()
        }
        // Define listener for validate button
        confirmButtonView?.setOnClickListener {
            loadDatabase()
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    mMainCredentialViewModel.databaseFileUIState.collect { state ->
                        infoContainerView?.isVisible = state.showFileRevokedErrorMessage
                        filenameView?.text = state.fileName
                        state.keyFileUri?.let {
                            mainCredentialView.populateKeyFileView(it)
                        }
                        // Enable or not the open button if setting is checked
                        confirmButtonView?.isEnabled = state.confirmButtonEnabled
                        invalidateOptionsMenu()
                        mainCredentialView.focusPasswordFieldAndOpenKeyboard()
                    }
                }
                launch {
                    mMainCredentialViewModel.databaseFileEvent.collect { event ->
                        when (event) {
                            is MainCredentialViewModel.DatabaseFileEvent.ClearCredentialsView -> {
                                clearCredentialsViews(
                                    clearKeyFile = event.clearKeyFile
                                )
                            }
                            is MainCredentialViewModel.DatabaseFileEvent.LoadDatabase -> {
                                mDatabaseViewModel.loadDatabase(
                                    databaseUri = event.databaseUri,
                                    mainCredential = event.mainCredential,
                                    readOnly = event.readOnly,
                                    allowUserVerification = event.allowUserVerification,
                                    cipherEncryptDatabase = event.cipherEncryptDatabase
                                )
                            }
                            is MainCredentialViewModel.DatabaseFileEvent.OpenGroup -> {
                                clearCredentialsViews(
                                    clearKeyFile = true
                                )
                                GroupActivity.launch(
                                    this@MainCredentialActivity,
                                    event.database,
                                    onValidateSpecialMode = { onValidateSpecialMode() },
                                    onCancelSpecialMode = { onCancelSpecialMode() },
                                    onLaunchActivitySpecialMode = { onLaunchActivitySpecialMode() },
                                    mCredentialActivityResultLauncher
                                )
                            }
                            is MainCredentialViewModel.DatabaseFileEvent.ShowErrorSaveReadOnlyDatabase -> {
                                Snackbar.make(coordinatorLayout,
                                    R.string.error_save_read_only,
                                    Snackbar.LENGTH_LONG).asError().show()
                            }
                            is MainCredentialViewModel.DatabaseFileEvent.ShowLoadDatabaseDuplicateUuidMessage -> {
                                AlertDialog.Builder(this@MainCredentialActivity).apply {
                                    val message = getString(R.string.contains_duplicate_uuid) +
                                            "\n\n" + getString(R.string.contains_duplicate_uuid_procedure)
                                    setMessage(message)
                                    setPositiveButton(getString(android.R.string.ok)) { _, _ ->
                                        event.databaseUri?.let { databaseFileUri ->
                                            mDatabaseViewModel.loadDatabase(
                                                databaseUri = databaseFileUri,
                                                mainCredential = event.mainCredential,
                                                readOnly = event.readOnly,
                                                allowUserVerification = event.allowUserVerification,
                                                cipherEncryptDatabase = event.cipherEncryptDatabase,
                                                fixDuplicateUuid = true,
                                            )
                                        }
                                    }
                                    setNegativeButton(getString(android.R.string.cancel)) { _, _ -> }
                                    create().show()
                                }
                            }
                            is MainCredentialViewModel.DatabaseFileEvent.ShowWarningDatabaseAlreadyOpened -> {
                                Toast.makeText(this@MainCredentialActivity,
                                    R.string.warning_database_already_opened,
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                }
                launch {
                    mDeviceUnlockViewModel.let { deviceUnlockViewModel ->
                        deviceUnlockViewModel.uiState.collect { uiState ->
                            // New value received
                            uiState.credentialRequiredCipher?.let { cipher ->
                                deviceUnlockViewModel.encryptCredential(
                                    credential = getCredentialForEncryption(),
                                    cipher = cipher
                                )
                            }
                            uiState.cipherEncryptDatabase?.let { cipherEncryptDatabase ->
                                onCredentialEncrypted(cipherEncryptDatabase)
                                deviceUnlockViewModel.consumeCredentialEncrypted()
                            }
                            uiState.cipherDecryptDatabase?.let { cipherDecryptDatabase ->
                                onCredentialDecrypted(cipherDecryptDatabase)
                                deviceUnlockViewModel.consumeCredentialDecrypted()
                            }
                            uiState.exception?.let { error ->
                                Snackbar.make(
                                    coordinatorLayout,
                                    deviceUnlockError(error, this@MainCredentialActivity),
                                    Snackbar.LENGTH_LONG
                                ).asError().show()
                                deviceUnlockViewModel.exceptionShown()
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()

        // Here and not in onCreate, as the setting can change while this screen waits
        mDeviceUnlockViewModel.connect(mMainCredentialViewModel.databaseFileUri)
        // Init Biometric elements only if allowed
        if (PreferencesUtil.isDeviceUnlockEnable(this)) {
            deviceUnlockFragment = supportFragmentManager
                .findFragmentByTag(UNLOCK_FRAGMENT_TAG) as? DeviceUnlockFragment?
            if (deviceUnlockFragment == null) {
                deviceUnlockFragment = DeviceUnlockFragment().also {
                    supportFragmentManager.commit {
                        replace(
                            R.id.fragment_device_unlock_container_view,
                            it,
                            UNLOCK_FRAGMENT_TAG
                        )
                    }
                }
            }
        }

        mMainCredentialViewModel.onConditionChanged(mainCredentialView.isFill())

        loadDatabaseFile()
    }

    private fun loadDatabaseFile() {
        mMainCredentialViewModel.loadDatabaseFile(
            mainCredential = mainCredentialView.getMainCredential(),
            specialMode = mSpecialMode,
            typeMode = mTypeMode
        )
    }

    override fun onDatabaseRetrieved(database: ContextualDatabase) {
        super.onDatabaseRetrieved(database)
        // Trying to load another database
        mMainCredentialViewModel.onDatabaseRetrieved(database)
    }

    override fun onDatabaseActionFinished(
        database: ContextualDatabase,
        actionTask: String,
        result: ActionRunnable.Result
    ) {
        super.onDatabaseActionFinished(database, actionTask, result)
        when (actionTask) {
            ACTION_DATABASE_LOAD_TASK -> {
                if (result.isSuccess) {
                    mMainCredentialViewModel.onDatabaseRetrieved(database)
                } else {
                    mainCredentialView.requestPasswordFocus()
                    // Manage special exceptions
                    when (result.exception) {
                        is DuplicateUuidDatabaseException -> {
                            // Relaunch loading if we need to fix UUID
                            result.data?.let { resultData ->
                                mMainCredentialViewModel.showLoadDatabaseDuplicateUuidMessage(
                                    databaseUri = resultData.getParcelableCompat(DATABASE_URI_KEY),
                                    mainCredential = resultData.getParcelableCompat(MAIN_CREDENTIAL_KEY) ?: MainCredential(),
                                    readOnly = resultData.getBoolean(READ_ONLY_KEY),
                                    allowUserVerification = resultData.getBoolean(USER_VERIFICATION_KEY),
                                    cipherEncryptDatabase = resultData.getParcelableCompat(CIPHER_DATABASE_KEY)
                                )
                            }
                        }
                        is InvalidCredentialsDatabaseException -> {
                            val credential: MainCredential? =
                                result.data?.getParcelableCompat(MAIN_CREDENTIAL_KEY)
                            // With a key file, that can be the wrong one as well
                            if (mDeviceUnlockViewModel.usedStoredCredential
                                && credential?.keyFileUri == null) {
                                mDeviceUnlockViewModel.deleteEncryptedDatabaseKey()
                                Snackbar.make(coordinatorLayout,
                                    R.string.device_unlock_password_outdated,
                                    Snackbar.LENGTH_LONG).asError().show()
                            }
                        }
                        is FileNotFoundDatabaseException -> {
                            // Say so, and keep the choice: it can be a short outage
                            loadDatabaseFile()
                        }
                    }
                }
            }
        }
        result.clear()
    }

    /** Back from a file that was chosen but not unlocked: the choice before it still counts */
    override fun onDatabaseBackPressed() {
        val databaseUri = PreferencesUtil.getDatabaseUri(this)
        when {
            mSpecialMode != SpecialMode.DEFAULT
                    || databaseUri == mMainCredentialViewModel.databaseFileUri ->
                super.onDatabaseBackPressed()
            databaseUri != null ->
                launch(this, databaseFile = databaseUri, keyFile = null, newTask = true)
            else -> {
                FileDatabaseSelectActivity.launch(this)
                finish()
            }
        }
    }

    private fun getUriFromIntent(intent: Intent?) {
        fillCredentials(
            intent?.getParcelableExtraCompat(KEY_FILENAME),
            intent?.getParcelableExtraCompat(KEY_KEYFILE)
        )
        try {
            intent?.removeExtra(KEY_KEYFILE)
        } catch (_: Exception) {}
    }

    private fun fillCredentials(
        databaseUri: Uri?,
        keyFileUri: Uri?
    ) {
        mMainCredentialViewModel.assignDatabaseUri(databaseUri)
        mainCredentialView.populateKeyFileView(keyFileUri)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        getUriFromIntent(intent)
    }

    private val credentialStorageListener = object: MainCredentialView.CredentialStorageListener {
        override fun passwordToStore(password: CharArray?): ByteArray? {
            if (password == null) return null
            val byteBuffer = DEFAULT_PASSWORD_ENCODING.encode(
                CharBuffer.wrap(password)
            )
            val bytes = ByteArray(byteBuffer.remaining())
            byteBuffer.get(bytes)
            return bytes
        }

        override fun keyfileToStore(keyfile: Uri?): ByteArray? {
            // TODO create byte array to store keyfile
            return null
        }
    }

    private fun getCredentialForEncryption(): ByteArray {
        return mainCredentialView.retrieveCredentialForStorage(credentialStorageListener)
            ?: byteArrayOf()
    }

    private fun onCredentialEncrypted(cipherEncryptDatabase: CipherEncryptDatabase) {
        mDeviceUnlockViewModel.usedStoredCredential = false
        // Load the database if password is registered with biometric
        mMainCredentialViewModel.loadDatabase(
            mainCredential = mainCredentialView.getMainCredential(),
            specialMode = mSpecialMode,
            cipherEncryptDatabase = cipherEncryptDatabase
        )
    }

    private fun onCredentialDecrypted(cipherDecryptDatabase: CipherDecryptDatabase) {
        mDeviceUnlockViewModel.usedStoredCredential = true
        // Load the database if password is retrieve from biometric
        // Retrieve from biometric
        val tempMainCredential = mainCredentialView.getMainCredential()
        when (cipherDecryptDatabase.credentialStorage) {
            CredentialStorage.PASSWORD -> {
                val charBuffer = DEFAULT_PASSWORD_ENCODING.decode(
                    ByteBuffer.wrap(cipherDecryptDatabase.decryptedValue)
                )
                val password = CharArray(charBuffer.remaining())
                charBuffer.get(password)
                tempMainCredential.password = password
            }
            CredentialStorage.KEY_FILE -> {
                // TODO advanced unlock key file
            }
        }
        mMainCredentialViewModel.loadDatabase(
            mainCredential = tempMainCredential,
            specialMode = mSpecialMode
        )
    }

    private fun clearCredentialsViews(
        clearKeyFile: Boolean
    ) {
        mainCredentialView.populatePasswordTextView(null)
        if (clearKeyFile) {
            mainCredentialView.populateKeyFileView(null)
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        val inflater = menuInflater
        // Read menu
        inflater.inflate(R.menu.open_file, menu)
        if (mMainCredentialViewModel.isReadOnlyToggleAllowed()) {
            changeDatabaseReadModeIcon(menu.findItem(R.id.menu_open_file_read_mode_key))
        } else {
            menu.removeItem(R.id.menu_open_file_read_mode_key)
        }

        if (mMainCredentialViewModel.isUserVerificationToggleAllowed()) {
            changeUserVerificationModeIcon(
                menu.findItem(R.id.menu_open_file_user_verification_mode_key)
            )
        } else {
            menu.removeItem(R.id.menu_open_file_user_verification_mode_key)
        }

        if (mSpecialMode == SpecialMode.DEFAULT) {
            MenuUtil.defaultMenuInflater(inflater, menu)
        }

        super.onCreateOptionsMenu(menu)


        return true
    }

    private fun changeDatabaseReadModeIcon(readOnlyMenuItem: MenuItem) {
        if (mMainCredentialViewModel.readOnly) {
            readOnlyMenuItem.setTitle(R.string.menu_file_selection_read_only)
            readOnlyMenuItem.setIcon(R.drawable.ic_read_only_white_24dp)
        } else {
            readOnlyMenuItem.setTitle(R.string.menu_open_file_read_and_write)
            readOnlyMenuItem.setIcon(R.drawable.ic_read_write_white_24dp)
        }
    }

    private fun changeUserVerificationModeIcon(userVerificationMenuItem: MenuItem) {
        if (mMainCredentialViewModel.userVerificationMode) {
            userVerificationMenuItem.setTitle(R.string.menu_user_verification_enabled)
            userVerificationMenuItem.setIcon(R.drawable.ic_user_verification_enabled_white_24dp)
        } else {
            userVerificationMenuItem.setTitle(R.string.menu_user_verification_disabled)
            userVerificationMenuItem.setIcon(R.drawable.ic_user_verification_disabled_white_24dp)
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {

        when (item.itemId) {
            R.id.menu_open_file_read_mode_key -> {
                mMainCredentialViewModel.toggleReadOnly()
                changeDatabaseReadModeIcon(item)
                // Save the read-only state to database
                mMainCredentialViewModel.databaseFileUri?.let { databaseUri ->
                    FileDatabaseHistoryAction.getInstance(applicationContext)
                        .setOpeningMode(databaseUri, readOnly = mMainCredentialViewModel.readOnly)
                }
            }
            R.id.menu_open_file_user_verification_mode_key -> {
                mMainCredentialViewModel.toggleUserVerificationMode()
                changeUserVerificationModeIcon(item)
                // Save the user verification state to database
                mMainCredentialViewModel.databaseFileUri?.let { databaseUri ->
                    FileDatabaseHistoryAction.getInstance(applicationContext)
                        .setOpeningMode(databaseUri, userVerification = mMainCredentialViewModel.userVerificationMode)
                }
            }
            else -> MenuUtil.onDefaultMenuOptionsItemSelected(this, item)
        }

        return super.onOptionsItemSelected(item)
    }

    override fun onEnterAnimationComplete() {
        super.onEnterAnimationComplete()
        mDeviceUnlockViewModel.setScreenSettled(true)
    }

    override fun onStop() {
        super.onStop()
        // A rotation has no opening animation
        if (!isChangingConfigurations)
            mDeviceUnlockViewModel.setScreenSettled(false)
    }

    override fun onDestroy() {
        super.onDestroy()
        mDeviceUnlockViewModel.disconnect()
    }

    companion object {

        private val TAG = MainCredentialActivity::class.java.name

        private const val UNLOCK_FRAGMENT_TAG = "UNLOCK_FRAGMENT_TAG"

        private const val KEY_FILENAME = "fileName"
        private const val KEY_KEYFILE = "keyFile"



        private fun buildAndLaunchIntent(
            activity: Activity,
            databaseFile: Uri,
            keyFile: Uri?,
            intentBuildLauncher: (Intent) -> Unit
        ) {
            val intent = Intent(activity, MainCredentialActivity::class.java)
            intent.putExtra(KEY_FILENAME, databaseFile)
            if (keyFile != null)
                intent.putExtra(KEY_KEYFILE, keyFile)
            intentBuildLauncher.invoke(intent)
        }

        /*
         * -------------------------
         * 		Standard Launch
         * -------------------------
         */

        fun launch(
            activity: Activity,
            databaseFile: Uri,
            keyFile: Uri?,
            newTask: Boolean = false
        ) {
            buildAndLaunchIntent(activity, databaseFile, keyFile) { intent ->
                if (newTask)
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                activity.startActivity(intent)
            }
        }

        /*
         * -------------------------
         * 		Share Launch
         * -------------------------
         */

        fun launchForSearchResult(
            activity: Activity,
            databaseFile: Uri,
            keyFile: Uri?,
            searchInfo: SearchInfo
        ) {
            buildAndLaunchIntent(activity, databaseFile, keyFile) { intent ->
                EntrySelectionHelper.startActivityForSearchModeResult(
                    context = activity,
                    intent = intent,
                    searchInfo = searchInfo
                )
            }
        }

        /*
         * -------------------------
         * 		Selection Launch
         * -------------------------
         */

        fun launchForSelection(
            activity: Activity,
            databaseFile: Uri,
            keyFile: Uri?,
            typeMode: TypeMode,
            searchInfo: SearchInfo?,
            activityResultLauncher: ActivityResultLauncher<Intent>?
        ) {
            buildAndLaunchIntent(activity, databaseFile, keyFile) { intent ->
                EntrySelectionHelper.startActivityForSelectionModeResult(
                    context = activity,
                    intent = intent,
                    typeMode = typeMode,
                    searchInfo = searchInfo,
                    activityResultLauncher = activityResultLauncher
                )
            }
        }

        /*
         * -------------------------
         *      Registration Launch
         * -------------------------
         */

        fun launchForRegistration(
            activity: Activity,
            databaseFile: Uri,
            keyFile: Uri?,
            typeMode: TypeMode,
            registerInfo: RegisterInfo?,
            activityResultLauncher: ActivityResultLauncher<Intent>?
        ) {
            buildAndLaunchIntent(activity, databaseFile, keyFile) { intent ->
                EntrySelectionHelper.startActivityForRegistrationModeResult(
                    context = activity,
                    intent = intent,
                    typeMode = typeMode,
                    registerInfo = registerInfo,
                    activityResultLauncher = activityResultLauncher,
                )
            }
        }
    }
}
