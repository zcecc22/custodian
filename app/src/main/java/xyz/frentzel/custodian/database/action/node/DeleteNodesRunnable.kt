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
package xyz.frentzel.custodian.database.action.node

import android.content.Context
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.database.element.Entry
import xyz.frentzel.custodian.database.element.EntryId
import xyz.frentzel.custodian.database.element.Group
import xyz.frentzel.custodian.database.element.GroupId

class DeleteNodesRunnable(
    context: Context,
    database: ContextualDatabase,
    groupsIdsToDelete: List<GroupId>,
    entriesIdsToDelete: List<EntryId>,
    private val recyclerBinTitle: String,
    save: Boolean,
    afterActionNodesFinish: AfterActionNodesFinish,
) : ActionNodeDatabaseRunnable(context, database, afterActionNodesFinish, save) {

    private var mGroupsToDelete: List<Group> = listOf()
    private var mEntriesToDelete: List<Entry> = listOf()

    init {
        mGroupsToDelete = database.getGroupsByIds(groupsIdsToDelete)
        mEntriesToDelete = database.getEntriesByIds(entriesIdsToDelete)
    }

    override fun nodeAction() {

        for(nodeToDelete in mGroupsToDelete) {
            val oldParent = nodeToDelete.parent
            nodeToDelete.touch(modified = true, touchParents = true)
            // Remove Node from parent
            if (database.canRecycle(nodeToDelete)) {
                database.recycle(nodeToDelete, recyclerBinTitle)
                nodeToDelete.setPreviousParentGroup(oldParent)
                nodeToDelete.touch(modified = true, touchParents = true)
            } else {
                database.deleteGroup(nodeToDelete)
            }
        }

        for(nodeToDelete in mEntriesToDelete) {
            val oldParent = nodeToDelete.parent
            nodeToDelete.touch(modified = true, touchParents = true)
            // Remove Node from parent
            if (database.canRecycle(nodeToDelete)) {
                database.recycle(nodeToDelete, recyclerBinTitle)
                nodeToDelete.setPreviousParentGroup(oldParent)
                nodeToDelete.touch(modified = true, touchParents = true)
            } else {
                database.deleteEntry(nodeToDelete)
            }
            // Remove the oldest attachments
            nodeToDelete.getAttachments(database.attachmentPool).forEach {
                database.removeAttachmentIfNotUsed(it)
            }
        }
    }

    override fun nodeFinish(): ActionNodesValues {
        return ActionNodesValues(
            oldGroupsIds = mGroupsToDelete.map { it.nodeId },
            oldEntriesIds = mEntriesToDelete.map { it.nodeId },
            newGroupsIds = mGroupsToDelete.map { it.nodeId },
            newEntriesIds = mEntriesToDelete.map { it.nodeId }
        )
    }
}
