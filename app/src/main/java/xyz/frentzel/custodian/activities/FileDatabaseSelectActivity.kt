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
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.viewModels
import androidx.appcompat.widget.Toolbar
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.activities.dialogs.SetMainCredentialDialogFragment
import xyz.frentzel.custodian.activities.helpers.ExternalFileHelper
import xyz.frentzel.custodian.activities.helpers.ExternalFileHelper.createDatabaseFile
import xyz.frentzel.custodian.activities.helpers.ExternalFileHelper.registerCreateDatabaseFile
import xyz.frentzel.custodian.activities.helpers.ExternalFileHelper.registerOpenFile
import xyz.frentzel.custodian.activities.helpers.ExternalFileHelper.setOpenFileClickListener
import xyz.frentzel.custodian.activities.legacy.DatabaseModeActivity
import xyz.frentzel.custodian.credentialprovider.EntrySelectionHelper
import xyz.frentzel.custodian.credentialprovider.SpecialMode
import xyz.frentzel.custodian.credentialprovider.TypeMode
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.model.RegisterInfo
import xyz.frentzel.custodian.model.SearchInfo
import xyz.frentzel.custodian.services.DatabaseTaskNotificationService.Companion.ACTION_DATABASE_CREATE_TASK
import xyz.frentzel.custodian.settings.PreferencesUtil
import xyz.frentzel.custodian.tasks.ActionRunnable
import xyz.frentzel.custodian.utils.MenuUtil
import xyz.frentzel.custodian.utils.getParcelableCompat
import xyz.frentzel.custodian.viewmodels.SetMainCredentialViewModel

/**
 * The entry point of the app, also for autofill and passkeys. It goes straight to the one database,
 * and only shows itself to choose or create that database.
 */
class FileDatabaseSelectActivity : DatabaseModeActivity() {

    private var coordinatorLayout: View? = null
    private var createDatabaseButtonView: View? = null

    /** The file that was just created, until its credential is set */
    private var mDatabaseFileUri: Uri? = null

    private val mSetMainCredentialViewModel: SetMainCredentialViewModel by viewModels()

    private val openDatabaseFileResultLauncher: ExternalFileHelper.OpenFileResultLauncher = registerOpenFile { uri ->
        uri?.let { launchMainCredentialActivity(it) }
    }

    private val createDatabaseFileResultLauncher: ActivityResultLauncher<String> = registerCreateDatabaseFile { uri ->
        // Null if the user went back
        mDatabaseFileUri = uri
        if (uri != null) {
            SetMainCredentialDialogFragment.getInstance(true)
                .show(supportFragmentManager, "passwordDialog")
        }
    }

    override fun manageDatabaseInfo(): Boolean = false

    override fun errorCoordinatorView(): View? = coordinatorLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val chooseAnother = intent.getBooleanExtra(CHOOSE_ANOTHER_KEY, false)
        val databaseUri = PreferencesUtil.getDatabaseUri(this)
        if (databaseUri != null && !chooseAnother) {
            when {
                // Only here to hand over the result of the screens above
                savedInstanceState != null -> {}
                // The app is already open under this screen
                mSpecialMode == SpecialMode.DEFAULT && !isTaskRoot -> finish()
                else -> launchMainCredentialActivity(databaseUri)
            }
            return
        }

        setContentView(R.layout.activity_file_selection)
        coordinatorLayout = findViewById(R.id.activity_file_selection_coordinator_layout)

        setSupportActionBar(findViewById<Toolbar>(R.id.toolbar).apply { title = "" })
        supportActionBar?.setDisplayHomeAsUpEnabled(chooseAnother)

        createDatabaseButtonView = findViewById<View>(R.id.create_database_button).apply {
            setOnClickListener { createDatabaseFile(createDatabaseFileResultLauncher) }
        }
        findViewById<View>(R.id.open_database_button)
            .setOpenFileClickListener(this, openDatabaseFileResultLauncher)

        mDatabaseFileUri = savedInstanceState?.getParcelableCompat(EXTRA_DATABASE_URI)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                mSetMainCredentialViewModel.onMainCredentialAssigned.collect { mainCredential ->
                    mDatabaseFileUri?.let { mDatabaseViewModel.createDatabase(it, mainCredential) }
                }
            }
        }
    }

    override fun onDatabaseActionFinished(
        database: ContextualDatabase,
        actionTask: String,
        result: ActionRunnable.Result
    ) {
        if (result.isSuccess && actionTask == ACTION_DATABASE_CREATE_TASK) {
            // Opens the database, as it is loaded
            database.fileUri?.let { launchMainCredentialActivity(it) }
        }
    }

    private fun launchMainCredentialActivity(databaseUri: Uri) {
        EntrySelectionHelper.doSpecialAction(
            activity = this,
            defaultAction = {
                // The only screen of the task: back leaves the app
                MainCredentialActivity.launch(
                    activity = this,
                    databaseFile = databaseUri,
                    keyFile = null,
                    newTask = true
                )
            },
            searchAction = { searchInfo ->
                MainCredentialActivity.launchForSearchResult(
                    activity = this,
                    databaseFile = databaseUri,
                    keyFile = null,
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
                    keyFile = null,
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
                    keyFile = null,
                    typeMode = typeMode,
                    registerInfo = registerInfo
                )
                onLaunchActivitySpecialMode()
            }
        )
    }

    override fun onResume() {
        super.onResume()
        // Autofill and passkeys need a database that has entries
        createDatabaseButtonView?.isVisible = mSpecialMode == SpecialMode.DEFAULT
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // to retrieve the URI of a created database after an orientation change
        outState.putParcelable(EXTRA_DATABASE_URI, mDatabaseFileUri)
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
            android.R.id.home -> finish()
            else -> MenuUtil.onDefaultMenuOptionsItemSelected(this, item)
        }
        return super.onOptionsItemSelected(item)
    }

    companion object {

        private const val EXTRA_DATABASE_URI = "EXTRA_DATABASE_URI"
        private const val CHOOSE_ANOTHER_KEY = "CHOOSE_ANOTHER_KEY"

        /*
         * -------------------------
         * 		Standard Launch
         * -------------------------
         */

        fun launch(context: Context) {
            context.startActivity(Intent(context, FileDatabaseSelectActivity::class.java))
        }

        /** To replace the database of the app, which stays until the new one is unlocked */
        fun launchToChooseAnother(context: Context) {
            context.startActivity(
                Intent(context, FileDatabaseSelectActivity::class.java)
                    .putExtra(CHOOSE_ANOTHER_KEY, true)
            )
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
