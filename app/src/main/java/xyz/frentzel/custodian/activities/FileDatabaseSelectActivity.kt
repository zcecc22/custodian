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

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.viewModels
import androidx.appcompat.widget.Toolbar
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SimpleItemAnimator
import com.google.android.material.snackbar.Snackbar
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.activities.dialogs.SetMainCredentialDialogFragment
import xyz.frentzel.custodian.activities.helpers.ExternalFileHelper
import xyz.frentzel.custodian.activities.helpers.ExternalFileHelper.createDatabaseFile
import xyz.frentzel.custodian.activities.helpers.ExternalFileHelper.registerCreateDatabaseFile
import xyz.frentzel.custodian.activities.helpers.ExternalFileHelper.registerOpenFile
import xyz.frentzel.custodian.activities.helpers.ExternalFileHelper.setOpenFileClickListener
import xyz.frentzel.custodian.activities.legacy.DatabaseModeActivity
import xyz.frentzel.custodian.adapters.FileDatabaseHistoryAdapter
import xyz.frentzel.custodian.app.database.FileDatabaseHistoryAction
import xyz.frentzel.custodian.credentialprovider.EntrySelectionHelper
import xyz.frentzel.custodian.credentialprovider.SpecialMode
import xyz.frentzel.custodian.credentialprovider.TypeMode
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.database.MainCredential
import xyz.frentzel.custodian.model.RegisterInfo
import xyz.frentzel.custodian.model.SearchInfo
import xyz.frentzel.custodian.services.DatabaseTaskNotificationService.Companion.ACTION_DATABASE_CREATE_TASK
import xyz.frentzel.custodian.services.DatabaseTaskNotificationService.Companion.ACTION_DATABASE_LOAD_TASK
import xyz.frentzel.custodian.settings.PreferencesUtil
import xyz.frentzel.custodian.tasks.ActionRunnable
import xyz.frentzel.custodian.utils.MenuUtil
import xyz.frentzel.custodian.utils.UriUtil.openUrl
import xyz.frentzel.custodian.utils.getParcelableCompat
import xyz.frentzel.custodian.view.asError
import xyz.frentzel.custodian.viewmodels.DatabaseFilesViewModel
import xyz.frentzel.custodian.viewmodels.SetMainCredentialViewModel
import kotlinx.coroutines.launch
import java.io.FileNotFoundException

class FileDatabaseSelectActivity : DatabaseModeActivity() {

    // Views
    private lateinit var coordinatorLayout: CoordinatorLayout
    private var createDatabaseButtonView: View? = null
    private var openDatabaseButtonView: View? = null

    private val databaseFilesViewModel: DatabaseFilesViewModel by viewModels()


    // Adapter to manage database history list
    private var mAdapterDatabaseHistory: FileDatabaseHistoryAdapter? = null

    private var mFileDatabaseHistoryAction: FileDatabaseHistoryAction? = null

    private var mDatabaseFileUri: Uri? = null

    private var openDatabaseFileResultLauncher: ExternalFileHelper.OpenFileResultLauncher = registerOpenFile { uri ->
        uri?.let {
            launchMainCredentialActivityWithPath(uri)
        }
    }
    private var createDatabaseFileResultLauncher: ActivityResultLauncher<String> = registerCreateDatabaseFile { uri ->
        mDatabaseFileUri = uri
        if (mDatabaseFileUri != null) {
            SetMainCredentialDialogFragment.getInstance(true)
                .show(supportFragmentManager, "passwordDialog")
        } else {
            val error = getString(R.string.error_create_database)
            Snackbar.make(coordinatorLayout, error, Snackbar.LENGTH_LONG).asError().show()
            Log.e(TAG, error)
        }
    }

    private val mSetMainCredentialViewModel: SetMainCredentialViewModel by viewModels()

    override fun manageDatabaseInfo(): Boolean  = false

    override fun errorCoordinatorView(): View = coordinatorLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        mFileDatabaseHistoryAction = FileDatabaseHistoryAction.getInstance(applicationContext)

        setContentView(R.layout.activity_file_selection)
        coordinatorLayout = findViewById(R.id.activity_file_selection_coordinator_layout)

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        toolbar.title = ""
        setSupportActionBar(toolbar)

        // Special title

        // Create database button
        createDatabaseButtonView = findViewById(R.id.create_database_button)
        createDatabaseButtonView?.setOnClickListener { createNewDatabaseFile() }

        // Open database button
        openDatabaseButtonView = findViewById(R.id.open_database_button)
        openDatabaseButtonView?.setOpenFileClickListener(this, openDatabaseFileResultLauncher)

        // History list
        val fileDatabaseHistoryRecyclerView = findViewById<RecyclerView>(R.id.file_list)
        fileDatabaseHistoryRecyclerView.layoutManager = LinearLayoutManager(this, RecyclerView.VERTICAL, false)
        // Removes blinks
        (fileDatabaseHistoryRecyclerView.itemAnimator as SimpleItemAnimator).supportsChangeAnimations = false
        // Construct adapter with listeners
        mAdapterDatabaseHistory = FileDatabaseHistoryAdapter(this)
        mAdapterDatabaseHistory?.setOnDefaultDatabaseListener { databaseFile ->
            databaseFilesViewModel.setDefaultDatabase(databaseFile)
        }
        mAdapterDatabaseHistory?.setOnFileDatabaseHistoryOpenListener { fileDatabaseHistoryEntityToOpen ->
            fileDatabaseHistoryEntityToOpen.databaseUri?.let { databaseFileUri ->
                launchMainCredentialActivity(
                    databaseFileUri,
                    fileDatabaseHistoryEntityToOpen.keyFileUri
                )
            }
        }
        mAdapterDatabaseHistory?.setOnFileDatabaseHistoryDeleteListener { fileDatabaseHistoryToDelete ->
            databaseFilesViewModel.deleteDatabaseFile(fileDatabaseHistoryToDelete)
            true
        }
        mAdapterDatabaseHistory?.setOnSaveAliasListener { fileDatabaseHistoryWithNewAlias ->
            // Update in app database
            databaseFilesViewModel.updateDatabaseFile(fileDatabaseHistoryWithNewAlias)
        }
        fileDatabaseHistoryRecyclerView.adapter = mAdapterDatabaseHistory

        // Load default database the first time
        databaseFilesViewModel.doForDefaultDatabase { databaseFileUri ->
            launchMainCredentialActivityWithPath(databaseFileUri)
        }

        // Retrieve the database URI provided by file manager after an orientation change
        if (savedInstanceState != null
                && savedInstanceState.containsKey(EXTRA_DATABASE_URI)) {
            mDatabaseFileUri = savedInstanceState.getParcelableCompat(EXTRA_DATABASE_URI)
        }

        // Observe databases
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    mSetMainCredentialViewModel.onMainCredentialAssigned.collect { mainCredential ->
                        onAssignKeyDialogPositiveClick(mainCredential)
                    }
                }
                launch {
                    databaseFilesViewModel.defaultDatabase.collect {
                        // Retrieve settings for default database
                        mAdapterDatabaseHistory?.setDefaultDatabase(it)
                    }
                }
                launch {
                    databaseFilesViewModel.databaseFilesLoaded.collect { databaseFiles ->
                        try {
                            when (databaseFiles.databaseFileAction) {
                                DatabaseFilesViewModel.DatabaseFileAction.NONE -> {
                                    mAdapterDatabaseHistory?.replaceAllDatabaseFileHistoryList(databaseFiles.databaseFileList)
                                }

                                DatabaseFilesViewModel.DatabaseFileAction.ADD -> {
                                    databaseFiles.databaseFileToActivate?.let { databaseFileToAdd ->
                                        mAdapterDatabaseHistory?.addDatabaseFileHistory(databaseFileToAdd)
                                    }
                                }

                                DatabaseFilesViewModel.DatabaseFileAction.UPDATE -> {
                                    databaseFiles.databaseFileToActivate?.let { databaseFileToUpdate ->
                                        mAdapterDatabaseHistory?.updateDatabaseFileHistory(databaseFileToUpdate)
                                    }
                                }

                                DatabaseFilesViewModel.DatabaseFileAction.DELETE -> {
                                    databaseFiles.databaseFileToActivate?.let { databaseFileToDelete ->
                                        mAdapterDatabaseHistory?.deleteDatabaseFileHistory(databaseFileToDelete)
                                    }
                                }
                            }
                            databaseFilesViewModel.consumeAction()
                        } catch (e: Exception) {
                            Log.e(TAG, "Unable to observe database action", e)
                        }
                    }
                }
            }
        }

        // Remove all the remember locations if needed
        if (PreferencesUtil.rememberDatabaseLocations(applicationContext).not()) {
            FileDatabaseHistoryAction.getInstance(applicationContext)
                .deleteAll()
        }
    }

    override fun onDatabaseRetrieved(database: ContextualDatabase) {
        launchGroupActivityIfLoaded(database)
    }

    override fun onDatabaseActionFinished(
        database: ContextualDatabase,
        actionTask: String,
        result: ActionRunnable.Result
    ) {
        if (result.isSuccess) {
            // Launch activity
            when (actionTask) {
                ACTION_DATABASE_CREATE_TASK -> {
                    GroupActivity.launch(
                        this@FileDatabaseSelectActivity,
                        database,
                        false
                    )
                }
                ACTION_DATABASE_LOAD_TASK -> {
                    launchGroupActivityIfLoaded(database)
                }
            }
        }
    }

    /**
     * Create a new database file by calling the content provider
     */
    private fun createNewDatabaseFile() {
        createDatabaseFile(createDatabaseFileResultLauncher)
    }

    private fun fileNoFoundAction(e: FileNotFoundException) {
        val error = getString(R.string.file_not_found_content)
        Log.e(TAG, error, e)
        Snackbar.make(coordinatorLayout, error, Snackbar.LENGTH_LONG).asError().show()
    }

    private fun launchMainCredentialActivity(databaseUri: Uri, keyFile: Uri?) {
        try {
            EntrySelectionHelper.doSpecialAction(
                activity = this,
                defaultAction = {
                    MainCredentialActivity.launch(
                        activity = this,
                        databaseFile = databaseUri,
                        keyFile = keyFile
                    )
                },
                searchAction = { searchInfo ->
                    MainCredentialActivity.launchForSearchResult(
                        activity = this,
                        databaseFile = databaseUri,
                        keyFile = keyFile,
                        searchInfo = searchInfo
                    )
                    onLaunchActivitySpecialMode()
                },
                selectionAction = { intentSenderMode, typeMode, searchInfo ->
                    MainCredentialActivity.launchForSelection(
                        activity = this,
                        activityResultLauncher = if (intentSenderMode)
                            mCredentialActivityResultLauncher else null,
                        databaseFile = databaseUri,
                        keyFile = keyFile,
                        typeMode = typeMode,
                        searchInfo = searchInfo
                    )
                    onLaunchActivitySpecialMode()
                },
                registrationAction = { intentSenderMode, typeMode, registerInfo ->
                    MainCredentialActivity.launchForRegistration(
                        activity = this,
                        activityResultLauncher = if (intentSenderMode)
                            mCredentialActivityResultLauncher else null,
                        databaseFile = databaseUri,
                        keyFile = keyFile,
                        typeMode = typeMode,
                        registerInfo = registerInfo
                    )
                    onLaunchActivitySpecialMode()
                }
            )
        } catch (e: FileNotFoundException) {
            fileNoFoundAction(e)
        }
    }

    private fun launchGroupActivityIfLoaded(database: ContextualDatabase) {
        if (database.loaded) {
            GroupActivity.launch(this,
                database,
                { onValidateSpecialMode() },
                { onCancelSpecialMode() },
                { onLaunchActivitySpecialMode() },
                mCredentialActivityResultLauncher
            )
        }
    }

    private fun launchMainCredentialActivityWithPath(databaseUri: Uri) {
        launchMainCredentialActivity(databaseUri, null)
    }

    override fun onResume() {
        super.onResume()

        // Define special title

        // Show open and create button or special mode
        when (mSpecialMode) {
            SpecialMode.DEFAULT -> {
                createDatabaseButtonView?.visibility = View.VISIBLE
            }
            else -> {
                // Disable create button if in selection mode or request for autofill
                createDatabaseButtonView?.visibility = View.GONE
            }
        }

        // Show recent files if allowed
        if (PreferencesUtil.showRecentFiles(this@FileDatabaseSelectActivity)) {
            databaseFilesViewModel.loadListOfDatabases()
        } else {
            mAdapterDatabaseHistory?.clearDatabaseFileHistoryList()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // to retrieve the URI of a created database after an orientation change
        outState.putParcelable(EXTRA_DATABASE_URI, mDatabaseFileUri)
    }

    private fun onAssignKeyDialogPositiveClick(mainCredential: MainCredential) {
        try {
            mDatabaseFileUri?.let { databaseUri ->
                // Create the new database
                mDatabaseViewModel.createDatabase(databaseUri, mainCredential)
            }
        } catch (e: Exception) {
            val error = getString(R.string.error_create_database_file)
            Snackbar.make(coordinatorLayout, error, Snackbar.LENGTH_LONG).asError().show()
            Log.e(TAG, error, e)
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        super.onCreateOptionsMenu(menu)

        if (mSpecialMode == SpecialMode.DEFAULT) {
            MenuUtil.defaultMenuInflater(menuInflater, menu)
        }

        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> this.openUrl(R.string.file_manager_explanation_url)
        }
        MenuUtil.onDefaultMenuOptionsItemSelected(this, item)
        return super.onOptionsItemSelected(item)
    }

    companion object {

        private const val TAG = "FileDbSelectActivity"
        private const val EXTRA_DATABASE_URI = "EXTRA_DATABASE_URI"

        /*
         * -------------------------
         * 		Standard Launch
         * -------------------------
         */

        fun launch(context: Context) {
            context.startActivity(Intent(context, FileDatabaseSelectActivity::class.java))
        }

        /*
         * -------------------------
         * 		Search Launch
         * -------------------------
         */

        fun launchForSearch(
            context: Context,
            searchInfo: SearchInfo
        ) {
            EntrySelectionHelper.startActivityForSearchModeResult(
                context = context,
                intent = Intent(context, FileDatabaseSelectActivity::class.java),
                searchInfo = searchInfo
            )
        }

        /*
         * -------------------------
         * 		Selection Launch
         * -------------------------
         */

        fun launchForSelection(
            context: Context,
            typeMode: TypeMode,
            searchInfo: SearchInfo? = null,
            activityResultLauncher: ActivityResultLauncher<Intent>?,
        ) {
            EntrySelectionHelper.startActivityForSelectionModeResult(
                context = context,
                intent = Intent(context, FileDatabaseSelectActivity::class.java),
                searchInfo = searchInfo,
                typeMode = typeMode,
                activityResultLauncher = activityResultLauncher
            )
        }

        /*
         * -------------------------
         * 		Registration Launch
         * -------------------------
         */
        fun launchForRegistration(
            context: Context,
            typeMode: TypeMode,
            registerInfo: RegisterInfo? = null,
            activityResultLauncher: ActivityResultLauncher<Intent>?,
        ) {
            EntrySelectionHelper.startActivityForRegistrationModeResult(
                context = context,
                intent = Intent(context, FileDatabaseSelectActivity::class.java),
                registerInfo = registerInfo,
                typeMode = typeMode,
                activityResultLauncher = activityResultLauncher
            )
        }
    }
}
