package xyz.frentzel.custodian.settings

import android.os.Bundle
import android.view.View
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import kotlinx.coroutines.launch
import xyz.frentzel.custodian.activities.legacy.resetAppTimeoutWhenViewTouchedOrFocused
import xyz.frentzel.custodian.credentialprovider.UserVerificationActionType
import xyz.frentzel.custodian.credentialprovider.UserVerificationData
import xyz.frentzel.custodian.credentialprovider.UserVerificationHelper.Companion.checkUserVerification
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.tasks.ActionRunnable
import xyz.frentzel.custodian.viewmodels.DatabaseViewModel
import xyz.frentzel.custodian.viewmodels.SettingsViewModel
import xyz.frentzel.custodian.viewmodels.UserVerificationViewModel

/** A page of settings, some of which are in the open database */
abstract class BaseSettingsFragment : PreferenceFragmentCompat() {

    private val settingsViewModel: SettingsViewModel by activityViewModels()
    private val userVerificationViewModel: UserVerificationViewModel by activityViewModels()
    protected val databaseViewModel: DatabaseViewModel by activityViewModels()

    /** The open database, or null */
    protected val database: ContextualDatabase?
        get() = databaseViewModel.database?.takeIf { it.loaded }

    /** To fill in the preferences, also after a change */
    abstract fun showDatabase(database: ContextualDatabase?)

    /** The user may change the setting of the database with this [key] */
    abstract fun onChangeAllowed(database: ContextualDatabase, key: String)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    databaseViewModel.databaseState.collect { state ->
                        view.resetAppTimeoutWhenViewTouchedOrFocused(requireContext(), state?.loaded)
                        showDatabase(database)
                    }
                }
                launch {
                    databaseViewModel.actionState.collect { state ->
                        if (state is DatabaseViewModel.ActionState.OnDatabaseActionFinished) {
                            onDatabaseActionFinished(state.database, state.actionTask, state.result)
                            showDatabase(database)
                        }
                    }
                }
                launch {
                    userVerificationViewModel.onUserVerificationCanceled.collect { result ->
                        settingsViewModel.showError(result.error)
                    }
                }
                launch {
                    userVerificationViewModel.onUserVerificationSucceeded.collect { data ->
                        val key = data.preferenceKey
                        if (data.actionType == UserVerificationActionType.EDIT_DATABASE_SETTING && key != null) {
                            database?.let { onChangeAllowed(it, key) }
                        }
                    }
                }
            }
        }
    }

    /** Puts an old value back if it could not be saved */
    protected open fun onDatabaseActionFinished(
        database: ContextualDatabase,
        actionTask: String,
        result: ActionRunnable.Result
    ) {}

    /** Calls [onChangeAllowed], after asking who is there if the database wants that */
    protected fun requestChange(key: String) {
        val database = database?.takeIf { !it.isReadOnly } ?: return
        if (database.allowUserVerification) {
            checkUserVerification(
                userVerificationViewModel,
                UserVerificationData(
                    actionType = UserVerificationActionType.EDIT_DATABASE_SETTING,
                    database = database,
                    preferenceKey = key
                )
            )
        } else {
            onChangeAllowed(database, key)
        }
    }

    protected fun showPreferenceDialog(dialogFragment: DialogFragment) {
        // PreferenceDialogFragmentCompat has no other way to find its preference
        @Suppress("DEPRECATION")
        dialogFragment.setTargetFragment(this, 0)
        dialogFragment.show(parentFragmentManager, PREFERENCE_DIALOG_TAG)
    }

    protected fun <T : Preference> preference(keyId: Int): T = findPreference(getString(keyId))!!

    private companion object {
        const val PREFERENCE_DIALOG_TAG = "PREFERENCE_DIALOG_TAG"
    }
}
