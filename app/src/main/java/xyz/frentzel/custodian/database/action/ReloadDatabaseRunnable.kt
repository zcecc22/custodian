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
package xyz.frentzel.custodian.database.action

import android.content.Context
import xyz.frentzel.custodian.app.database.HashedInputStream
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.database.exception.UnknownDatabaseLocationException
import xyz.frentzel.custodian.tasks.ActionRunnable
import xyz.frentzel.custodian.tasks.ProgressTaskUpdater
import xyz.frentzel.custodian.utils.AppUtil.getLimits
import xyz.frentzel.custodian.utils.getBinaryDir
import xyz.frentzel.custodian.utils.getUriInputStream

class ReloadDatabaseRunnable(
    private val context: Context,
    private val mDatabase: ContextualDatabase,
    private val progressTaskUpdater: ProgressTaskUpdater?
) : ActionRunnable() {

    private val binaryDir = context.getBinaryDir()
    var afterReloadDatabase : ((Result) -> Unit)? = null

    override fun onActionRun() {
        try {
            var hash: ByteArray? = null
            mDatabase.apply {
                val databaseStream = context.contentResolver.getUriInputStream(fileUri)
                    ?: throw UnknownDatabaseLocationException()
                reloadData(
                    databaseStream = HashedInputStream(databaseStream) { hash = it },
                    limits = context.getLimits(),
                    progressTaskUpdater = progressTaskUpdater,
                    // Only now, as a file that can't be read must not empty the open database
                    beforeReplace = { clearIndexesAndBinaries(binaryDir) }
                )
                wasReloaded = true
                fileHash = hash
                indicateUpToDateData()
            }
        } catch (e: Exception) {
            setError(e)
        }
    }

    override fun onFinishRun() {
        afterReloadDatabase?.invoke(result)
    }
}
