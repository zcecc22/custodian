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
import xyz.frentzel.custodian.database.exception.MissingNodeDatabaseException
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.database.action.node.ActionNodeDatabaseRunnable
import xyz.frentzel.custodian.database.element.Entry
import xyz.frentzel.custodian.database.element.EntryId
import xyz.frentzel.custodian.utils.AppUtil.getLimits

class DeleteEntryHistoryDatabaseRunnable (
    context: Context,
    database: ContextualDatabase,
    mainEntryId: EntryId,
    private val entryHistoryPosition: Int,
    save: Boolean,
) : ActionNodeDatabaseRunnable(
    context,
    database,
    afterActionNodesFinish = null,
    save,
) {

    private var mMainEntry: Entry? = null

    init {
        database.getEntryById(mainEntryId)?.let { mainEntry ->
            mMainEntry = mainEntry
        }
    }

    override fun nodeAction() {
        database.kdfEngine?.checkLimits(context.getLimits())
        mMainEntry?.let {
            database.removeEntryHistory(it, entryHistoryPosition)
        } ?: throw MissingNodeDatabaseException()
    }
}
