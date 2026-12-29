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
package xyz.frentzel.custodian.settings.preferencedialogfragment

import android.os.Bundle
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import xyz.frentzel.custodian.activities.legacy.DatabaseRetrieval
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.database.crypto.EncryptionAlgorithm
import xyz.frentzel.custodian.database.crypto.kdf.KdfEngine
import xyz.frentzel.custodian.tasks.ActionRunnable
import xyz.frentzel.custodian.viewmodels.DatabaseViewModel
import kotlinx.coroutines.launch

abstract class DatabaseSavePreferenceDialogFragmentCompat
    : InputPreferenceDialogFragmentCompat(), DatabaseRetrieval {

    protected val mDatabaseViewModel: DatabaseViewModel by activityViewModels()
    protected val mDatabase: ContextualDatabase?
        get() = mDatabaseViewModel.database

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    mDatabaseViewModel.databaseState.collect { database ->
                        database?.let {
                            onDatabaseRetrieved(database)
                        }
                    }
                }
                launch {
                    mDatabaseViewModel.actionState.collect { uiState ->
                        when (uiState) {
                            is DatabaseViewModel.ActionState.OnDatabaseActionFinished -> {
                                onDatabaseActionFinished(
                                    uiState.database,
                                    uiState.actionTask,
                                    uiState.result
                                )
                            }
                            else -> {}
                        }
                    }
                }
            }
        }
    }

    override fun onDatabaseActionFinished(
        database: ContextualDatabase,
        actionTask: String,
        result: ActionRunnable.Result
    ) {
        // Not used
    }

    override fun onDialogClosed(positiveResult: Boolean) {
        onDialogClosed(mDatabase, positiveResult)
    }

    open fun onDialogClosed(database: ContextualDatabase?, positiveResult: Boolean) {
        // To inherit to save element in database
    }

    protected fun saveEncryption(
        oldEncryption: EncryptionAlgorithm,
        newEncryptionAlgorithm: EncryptionAlgorithm
    ) {
        mDatabaseViewModel.saveEncryption(
            oldEncryption,
            newEncryptionAlgorithm,
            true
        )
    }

    protected fun saveKeyDerivation(
        oldKeyDerivation: KdfEngine,
        newKeyDerivation: KdfEngine
    ) {
        mDatabaseViewModel.saveKeyDerivation(
            oldKeyDerivation,
            newKeyDerivation,
            true
        )
    }

    protected fun saveMemoryUsage(
        oldNumber: Long,
        newNumber: Long
    ) {
        mDatabaseViewModel.saveMemoryUsage(
            oldNumber,
            newNumber,
            true
        )
    }

    protected fun saveParallelism(
        oldNumber: Long,
        newNumber: Long
    ) {
        mDatabaseViewModel.saveParallelism(
            oldNumber,
            newNumber,
            true
        )
    }

    protected fun saveIterations(
        oldNumber: Long,
        newNumber: Long
    ) {
        mDatabaseViewModel.saveIterations(
            oldNumber,
            newNumber,
            true
        )
    }

    companion object {
        private const val TAG = "DbSavePrefDialog"
    }
}
