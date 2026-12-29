/*
 * Copyright 2020 Jeremy Jamet / Kunzisoft.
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
package xyz.frentzel.custodian.settings

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.commit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.activities.FileDatabaseSelectActivity
import xyz.frentzel.custodian.activities.legacy.DatabaseLockActivity
import xyz.frentzel.custodian.timeout.TimeoutHelper
import xyz.frentzel.custodian.utils.LOCK_ACTION
import xyz.frentzel.custodian.utils.sendInternalBroadcast
import xyz.frentzel.custodian.view.showError
import xyz.frentzel.custodian.viewmodels.SetMainCredentialViewModel
import xyz.frentzel.custodian.viewmodels.SettingsViewModel

class SettingsActivity : DatabaseLockActivity() {

    private val mSettingsViewModel: SettingsViewModel by viewModels()
    private val mSetMainCredentialViewModel: SetMainCredentialViewModel by viewModels()

    private var coordinatorLayout: View? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_toolbar)
        coordinatorLayout = findViewById(R.id.toolbar_coordinator)
        setSupportActionBar(findViewById(R.id.toolbar))
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        if (savedInstanceState == null) {
            supportFragmentManager.commit { add(R.id.fragment_container, SettingsFragment()) }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    mSetMainCredentialViewModel.onMainCredentialAssigned.collect { mainCredential ->
                        assignMainCredential(mainCredential)
                    }
                }
                launch {
                    mSettingsViewModel.settingsState.collect { settingsState ->
                        if (settingsState is SettingsViewModel.SettingsState.ShowError) {
                            coordinatorLayout?.showError(settingsState.error)
                            mSettingsViewModel.errorShown()
                        }
                    }
                }
            }
        }
    }

    override fun viewToInvalidateTimeout(): View? = coordinatorLayout

    override fun errorCoordinatorView(): View? = coordinatorLayout

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            onDatabaseBackPressed()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onDatabaseBackPressed() {
        if (supportFragmentManager.backStackEntryCount == 0) {
            super.onDatabaseBackPressed()
        } else {
            supportFragmentManager.popBackStack()
        }
    }

    fun showEncryption() {
        supportFragmentManager.commit {
            setCustomAnimations(R.anim.slide_in_right, R.anim.slide_out_left,
                R.anim.slide_in_left, R.anim.slide_out_right)
            replace(R.id.fragment_container, EncryptionSettingsFragment())
            addToBackStack(null)
        }
    }

    /** The open database is locked first. It stays the database of the app until another is unlocked. */
    fun chooseDatabaseFile() {
        if (mDatabase?.loaded != true) {
            FileDatabaseSelectActivity.launchToChooseAnother(this)
            return
        }
        AlertDialog.Builder(this)
            .setMessage(
                if (mDatabase?.dataModifiedSinceLastLoading == true) R.string.discard_changes
                else R.string.database_file_change_lock
            )
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.lock) { _, _ ->
                sendInternalBroadcast(LOCK_ACTION)
                FileDatabaseSelectActivity.launchToChooseAnother(this)
            }
            .show()
    }

    companion object {

        fun launch(activity: Activity, timeoutEnable: Boolean) {
            val intent = Intent(activity, SettingsActivity::class.java)
            intent.putExtra(TIMEOUT_ENABLE_KEY, timeoutEnable)
            if (!timeoutEnable) {
                activity.startActivity(intent)
            } else if (TimeoutHelper.checkTimeAndLockIfTimeout(activity)) {
                activity.startActivity(intent)
            }
        }
    }
}
