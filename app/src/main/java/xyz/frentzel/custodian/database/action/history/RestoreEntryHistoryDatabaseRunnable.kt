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
package xyz.frentzel.custodian.database.action.history

import android.content.Context
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.database.action.node.UpdateEntryRunnable
import xyz.frentzel.custodian.database.element.Entry
import xyz.frentzel.custodian.database.element.EntryId
import xyz.frentzel.custodian.tasks.ActionRunnable
import xyz.frentzel.custodian.utils.AppUtil.getLimits

class RestoreEntryHistoryDatabaseRunnable (
    private val context: Context,
    private val database: ContextualDatabase,
    entryId: EntryId,
    private val entryHistoryPosition: Int,
    private val save: Boolean,
) : ActionRunnable() {

    private var updateEntryRunnable: UpdateEntryRunnable? = null
    private var mMainEntry: Entry? = null

    init {
        database.getEntryById(entryId)?.let { entry ->
            mMainEntry = entry
        }
    }

    override fun onStartRun() {
        try {
            database.kdfEngine?.checkLimits(context.getLimits())
            mMainEntry?.let { mainEntry ->
                val historyToRestore = database.getEntryInfoFrom(
                    entry = mainEntry.getHistory()[entryHistoryPosition],
                    raw = true
                )
                // Update the entry with the fresh formatted entry to restore
                updateEntryRunnable = UpdateEntryRunnable(
                    context = context,
                    database = database,
                    newEntry = historyToRestore,
                    save = save,
                    afterActionNodesFinish = null,
                )

                updateEntryRunnable?.onStartRun()
            } ?: setError("Entry to restore cannot be null")
        } catch (e: Exception) {
            setError(e)
        }
    }

    override fun onActionRun() {
        updateEntryRunnable?.onActionRun()
    }

    override fun onFinishRun() {
        updateEntryRunnable?.onFinishRun()
    }
}
