/*
 * Copyright 2026 Jeremy Jamet / Kunzisoft.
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
package xyz.frentzel.custodian.database.action.node

import android.content.Context
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.database.element.Entry
import xyz.frentzel.custodian.database.element.EntryId

class TouchEntryRunnable(
    context: Context,
    database: ContextualDatabase,
    oldEntryId: EntryId,
    afterActionNodesFinish: AfterActionNodesFinish?,
) : ActionNodeDatabaseRunnable(
    context,
    database,
    afterActionNodesFinish,
    save = false,
    dataModified = false
) {

    private var mEntry: Entry? = null

    init {
        database.getEntryById(oldEntryId)?.let { entry ->
            mEntry = entry
        }
    }

    override fun nodeAction() {
        mEntry?.let { entry ->
            entry.touch(modified = false, touchParents = true)
            database.updateEntry(entry = entry)
        }
    }

    override fun nodeFinish(): ActionNodesValues {
        return ActionNodesValues(
            oldEntriesIds = mEntry?.nodeId?.let { listOf(it) }
        )
    }
}
