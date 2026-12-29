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
 */
package xyz.frentzel.custodian.activities

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.MenuItem
import android.view.View
import android.widget.ProgressBar
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.activities.dialogs.DiscardChangesDialogFragment
import xyz.frentzel.custodian.activities.dialogs.OverwriteDataDialogFragment
import xyz.frentzel.custodian.activities.legacy.DatabaseLockActivity
import xyz.frentzel.custodian.credentialprovider.EntrySelectionHelper
import xyz.frentzel.custodian.credentialprovider.EntrySelectionHelper.buildSpecialModeResponseAndSetResult
import xyz.frentzel.custodian.credentialprovider.EntrySelectionHelper.retrieveRegisterInfo
import xyz.frentzel.custodian.credentialprovider.EntrySelectionHelper.retrieveSearchInfo
import xyz.frentzel.custodian.credentialprovider.TypeMode
import xyz.frentzel.custodian.credentialprovider.passkey.util.PasskeyHelper.buildPasskeyResponseAndSetResult
import xyz.frentzel.custodian.credentialprovider.passkey.util.PasswordHelper.buildPasswordResponseAndSetResult
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.database.element.EntryId
import xyz.frentzel.custodian.database.element.GroupId
import xyz.frentzel.custodian.database.element.node.NodeId
import xyz.frentzel.custodian.model.EntryInfo
import xyz.frentzel.custodian.model.RegisterInfo
import xyz.frentzel.custodian.model.SearchInfo
import xyz.frentzel.custodian.services.DatabaseTaskNotificationService.Companion.ACTION_DATABASE_CREATE_ENTRY_TASK
import xyz.frentzel.custodian.services.DatabaseTaskNotificationService.Companion.ACTION_DATABASE_UPDATE_ENTRY_TASK
import xyz.frentzel.custodian.services.DatabaseTaskNotificationService.Companion.getNewEntry
import xyz.frentzel.custodian.tasks.ActionRunnable
import xyz.frentzel.custodian.timeout.TimeoutHelper
import xyz.frentzel.custodian.utils.getParcelableExtraCompat
import xyz.frentzel.custodian.view.ToolbarAction
import xyz.frentzel.custodian.view.WindowInsetPosition
import xyz.frentzel.custodian.view.applyWindowInsets
import xyz.frentzel.custodian.view.hideByFading
import xyz.frentzel.custodian.view.setTransparentNavigationBar
import xyz.frentzel.custodian.view.showByFading
import xyz.frentzel.custodian.view.updateButtonPaddingEnd
import xyz.frentzel.custodian.view.updateButtonPaddingStart
import xyz.frentzel.custodian.viewmodels.EntryEditViewModel
import kotlinx.coroutines.launch
import java.util.EnumSet

class EntryEditActivity : DatabaseLockActivity() {

    // Views
    private var container: View? = null
    private var coordinatorError: CoordinatorLayout? = null
    private var coordinatorLayout: CoordinatorLayout? = null
    private var scrollView: NestedScrollView? = null
    private var entryEditAddToolBar: ToolbarAction? = null
    private var validateButton: View? = null
    private var lockView: View? = null
    private var loadingView: ProgressBar? = null

    private val mEntryEditViewModel: EntryEditViewModel by viewModels()
    private var mKeyGeneratorResultLauncher = KeyGeneratorActivity.registerForGeneratedKeyResult(this) { keyGenerated ->
        keyGenerated?.let { mEntryEditViewModel.selectPassword(it) }
    }

    override fun manageDatabaseInfo(): Boolean = true

    override fun errorCoordinatorView(): View? = coordinatorError

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_entry_edit)

        // Bottom Bar
        entryEditAddToolBar = findViewById(R.id.entry_edit_bottom_bar)
        container = findViewById(R.id.activity_entry_edit_container)
        coordinatorError = findViewById(R.id.error_coordinator)
        coordinatorLayout = findViewById(R.id.entry_edit_coordinator_layout)
        scrollView = findViewById(R.id.entry_edit_scroll)
        scrollView?.scrollBarStyle = View.SCROLLBARS_INSIDE_INSET
        lockView = findViewById(R.id.lock_button)
        validateButton = findViewById(R.id.entry_edit_validate)
        loadingView = findViewById(R.id.loading)

        setSupportActionBar(entryEditAddToolBar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)
        supportActionBar?.setDisplayShowTitleEnabled(false)

        // To apply fit window with transparency
        setTransparentNavigationBar(applyToStatusBar = true) {
            container?.applyWindowInsets(EnumSet.of(
                WindowInsetPosition.TOP_MARGINS,
                WindowInsetPosition.BOTTOM_MARGINS,
                WindowInsetPosition.START_MARGINS,
                WindowInsetPosition.END_MARGINS,
            ))
        }

        mEntryEditViewModel.loadEntry(
            // Entry is retrieve, it's an entry to update
            entryId = intent.getParcelableExtraCompat<EntryId>(KEY_ENTRY),
            // Parent is retrieve, it's a new entry to create
            parentId = intent.getParcelableExtraCompat<GroupId>(KEY_PARENT),
            // Register info from search
            registerInfo = intent.retrieveRegisterInfo()
                ?: intent.retrieveSearchInfo()?.toRegisterInfo()
        )

        // Lock button
        lockView?.setOnClickListener { lockAndExit() }
        // Save button
        validateButton?.setOnClickListener { mEntryEditViewModel.requestEntryValidation() }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    mEntryEditViewModel.loaded.collect { loaded ->
                        if (loaded)
                            loadingView?.hideByFading()
                        else
                            loadingView?.showByFading()
                    }
                }
                launch {
                    mEntryEditViewModel.entryEditEvents.collect { event ->
                        when (event) {
                            is EntryEditViewModel.EntryEditEvent.RequestPassword -> {
                                KeyGeneratorActivity.launch(
                                    context = this@EntryEditActivity,
                                    resultLauncher = mKeyGeneratorResultLauncher
                                )
                            }
                            is EntryEditViewModel.EntryEditEvent.CreateEntry -> {
                                // Build new entry from the entry info retrieved
                                createEntry(
                                    parentId = event.parentId,
                                    entryInfo = event.newEntry
                                )
                            }
                            is EntryEditViewModel.EntryEditEvent.UpdateEntry -> {
                                updateEntry(event.entry)
                            }
                            is EntryEditViewModel.EntryEditEvent.CloseEntry -> {
                                when(event.closeType) {
                                    EntryEditViewModel.CloseType.DATABASE_BACK_PRESSED -> {
                                        super@EntryEditActivity.onDatabaseBackPressed()
                                    }
                                    EntryEditViewModel.CloseType.CANCEL_SPECIAL_MODE -> {
                                        super@EntryEditActivity.onCancelSpecialMode()
                                        finish()
                                    }
                                }
                            }
                            is EntryEditViewModel.EntryEditEvent.ScrollTo -> {
                                val offset = findViewById<View>(R.id.entry_edit_content).top
                                // Calculate position less 24px from top to show title
                                scrollView?.smoothScrollTo(
                                    0,
                                    (event.viewPosition + offset - 24).coerceAtLeast(0)
                                )
                            }
                            is EntryEditViewModel.EntryEditEvent.AskToDiscardChanges -> {
                                DiscardChangesDialogFragment.newInstance(event.closeType)
                                    .show(supportFragmentManager, "discardChangesDialog")
                            }
                            is EntryEditViewModel.EntryEditEvent.ShowOverwriteMessage -> {
                                OverwriteDataDialogFragment.newInstance()
                                    .show(supportFragmentManager, "overwriteDataDialog")
                            }
                            else -> {}
                        }
                    }
                }
            }
        }
    }

    override fun viewToInvalidateTimeout(): View? = coordinatorLayout

    override fun finishActivityIfReloadRequested(): Boolean = true

    override fun onDatabaseRetrieved(database: ContextualDatabase) {
        super.onDatabaseRetrieved(database)
        mEntryEditViewModel.onDatabaseLoaded(database)
    }

    override fun onDatabaseActionFinished(
        database: ContextualDatabase,
        actionTask: String,
        result: ActionRunnable.Result
    ) {
        super.onDatabaseActionFinished(database, actionTask, result)
        mEntryEditViewModel.unlockAction()
        when (actionTask) {
            ACTION_DATABASE_CREATE_ENTRY_TASK,
            ACTION_DATABASE_UPDATE_ENTRY_TASK -> {
                try {
                    if (result.isSuccess) {
                        result.data?.getNewEntry(database)?.let { entry ->
                            EntrySelectionHelper.doSpecialAction(
                                activity = this,
                                defaultAction = {
                                    // Finish naturally
                                    finishForEntryResult(entry)
                                },
                                searchAction = {
                                    // Nothing when search retrieved
                                },
                                selectionAction = { _, typeMode, _ ->
                                    when(typeMode) {
                                        TypeMode.DEFAULT -> {}
                                        TypeMode.AUTOFILL ->
                                            entryValidatedForAutofill(entry)
                                        TypeMode.PASSWORD ->
                                            entryValidatedForPassword(entry)
                                        TypeMode.PASSKEY ->
                                            entryValidatedForPasskey(entry)
                                    }
                                },
                                registrationAction = { _, typeMode, _ ->
                                    when(typeMode) {
                                        TypeMode.DEFAULT ->
                                            entryValidatedForSave(entry)
                                        TypeMode.AUTOFILL ->
                                            entryValidatedForAutofill(entry)
                                        TypeMode.PASSWORD ->
                                            entryValidatedForPassword(entry)
                                        TypeMode.PASSKEY ->
                                            entryValidatedForPasskey(entry)
                                    }
                                }
                            )
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Unable to retrieve entry after database action", e)
                }
            }
        }
    }

    private fun entryValidatedForSave(entry: EntryInfo) {
        onValidateSpecialMode()
        finishForEntryResult(entry)
    }

    private fun entryValidatedForAutofill(entry: EntryInfo) {
        // Build Autofill response with the entry selected
        this.buildSpecialModeResponseAndSetResult(
            entryInfo = entry,
            extras = buildEntryResult(entry)
        )
        onValidateSpecialMode()
    }

    private fun entryValidatedForPassword(entry: EntryInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            this.buildPasswordResponseAndSetResult(
                entryInfo = entry,
                extras = buildEntryResult(entry)
            )
        }
        onValidateSpecialMode()
    }

    private fun entryValidatedForPasskey(entry: EntryInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            this.buildPasskeyResponseAndSetResult(
                entryInfo = entry,
                extras = buildEntryResult(entry) // To update the previous screen
            )
        }
        onValidateSpecialMode()
    }

    override fun onResume() {
        super.onResume()

        // Padding for the lock button
        entryEditAddToolBar?.updateButtonPaddingStart()
        entryEditAddToolBar?.updateButtonPaddingEnd()

        // Keep the screen on
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> {
                onDatabaseBackPressed()
            }
        }

        return super.onOptionsItemSelected(item)
    }

    override fun onDatabaseBackPressed() {
        mEntryEditViewModel.askToClose(
            EntryEditViewModel.CloseType.DATABASE_BACK_PRESSED
        )
    }

    override fun onCancelSpecialMode() {
        mEntryEditViewModel.askToClose(
            EntryEditViewModel.CloseType.CANCEL_SPECIAL_MODE
        )
    }

    private fun buildEntryResult(entry: EntryInfo): Bundle {
        return Bundle().apply {
            putParcelable(ADD_OR_UPDATE_ENTRY_KEY, entry.nodeId)
        }
    }

    private fun finishForEntryResult(entry: EntryInfo) {
        // Assign entry callback as a result
        try {
            val bundle = buildEntryResult(entry)
            val intentEntry = Intent()
            intentEntry.putExtras(bundle)
            setResult(RESULT_OK, intentEntry)
            super.finish()
        } catch (e: Exception) {
            // Exception when parcelable can't be done
            Log.e(TAG, "Cant add entry as result", e)
        }
    }

    enum class RegistrationType {
        UPDATE, CREATE
    }

    companion object {

        private val TAG = EntryEditActivity::class.java.name

        // Keys for current Activity
        private const val KEY_ENTRY = "entry"
        private const val KEY_PARENT = "parent"
        const val ADD_OR_UPDATE_ENTRY_KEY = "ADD_OR_UPDATE_ENTRY_KEY"

        fun registerForEntryResult(
            activity: FragmentActivity,
            entryAddedOrUpdatedListener: (EntryId?) -> Unit
        ): ActivityResultLauncher<Intent> {
            return activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                if (result.resultCode == RESULT_OK) {
                    entryAddedOrUpdatedListener.invoke(
                        result.data?.getParcelableExtraCompat(ADD_OR_UPDATE_ENTRY_KEY)
                    )
                } else {
                    entryAddedOrUpdatedListener.invoke(null)
                }
            }
        }

        /**
         * Launch EntryEditActivity to update an existing entry or to add a new entry in an existing group
         */
        fun launch(
            activity: Activity,
            database: ContextualDatabase,
            registrationType: RegistrationType,
            nodeId: NodeId<*>,
            activityResultLauncher: ActivityResultLauncher<Intent>
        ) {
            if (database.loaded && !database.isReadOnly) {
                if (TimeoutHelper.checkTimeAndLockIfTimeout(activity)) {
                    val intent = Intent(activity, EntryEditActivity::class.java)
                    when (registrationType) {
                        RegistrationType.UPDATE -> intent.putExtra(KEY_ENTRY, nodeId)
                        RegistrationType.CREATE -> intent.putExtra(KEY_PARENT, nodeId)
                    }
                    activityResultLauncher.launch(intent)
                }
            }
        }

        /**
         * Launch EntryEditActivity to add a new entry in special selection
         */
        fun launchForSelection(
            context: Context,
            database: ContextualDatabase,
            typeMode: TypeMode,
            groupId: GroupId,
            searchInfo: SearchInfo? = null,
            activityResultLauncher: ActivityResultLauncher<Intent>? = null,
        ) {
            if (database.loaded && !database.isReadOnly) {
                if (TimeoutHelper.checkTimeAndLockIfTimeout(context)) {
                    val intent = Intent(context, EntryEditActivity::class.java)
                    intent.putExtra(KEY_PARENT, groupId)
                    EntrySelectionHelper.startActivityForSelectionModeResult(
                        context = context,
                        intent = intent,
                        typeMode = typeMode,
                        searchInfo = searchInfo,
                        activityResultLauncher = activityResultLauncher
                    )
                }
            }
        }

        /**
         * Launch EntryEditActivity to update an updated entry or register a new entry (from autofill)
         */
        fun launchForRegistration(
            context: Context,
            database: ContextualDatabase,
            nodeId: NodeId<*>,
            registerInfo: RegisterInfo? = null,
            typeMode: TypeMode,
            registrationType: RegistrationType,
            activityResultLauncher: ActivityResultLauncher<Intent>? = null,
        ) {
            if (database.loaded && !database.isReadOnly) {
                if (TimeoutHelper.checkTimeAndLockIfTimeout(context)) {
                    val intent = Intent(context, EntryEditActivity::class.java)
                    when (registrationType) {
                        RegistrationType.UPDATE -> intent.putExtra(KEY_ENTRY, nodeId)
                        RegistrationType.CREATE -> intent.putExtra(KEY_PARENT, nodeId)
                    }
                    EntrySelectionHelper.startActivityForRegistrationModeResult(
                        context,
                        activityResultLauncher,
                        intent,
                        registerInfo,
                        typeMode
                    )
                }
            }
        }
    }
}
