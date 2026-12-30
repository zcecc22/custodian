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
import xyz.frentzel.custodian.database.action.SaveDatabaseRunnable

abstract class ActionNodeDatabaseRunnable(
    context: Context,
    database: ContextualDatabase,
    private val afterActionNodesFinish: AfterActionNodesFinish?,
    save: Boolean,
    dataModified: Boolean = !save,
) : SaveDatabaseRunnable(
    context,
    database,
    save,
    mainCredential = null,
    dataModified = dataModified
) {

    /**
     * Function do to a node action
     */
    abstract fun nodeAction()

    private var undo: (() -> Unit)? = null

    override fun onStartRun() {
        undo = database.undoPoint()
        try {
            nodeAction()
        } catch (e: Exception) {
            setError(e)
        }
        super.onStartRun()
    }

    /**
     * The groups and entries of this action. A failed one is already undone.
     */
    open fun nodeFinish(): ActionNodesValues = ActionNodesValues()

    override fun onFinishRun() {
        // The open database must be as the file, or a later save would write what the user cancelled.
        // After a merge it stays, with what came from the other version.
        if (!result.isSuccess && !merged)
            undo?.invoke()
        undo = null
        super.onFinishRun()
        afterActionNodesFinish?.apply {
            onActionNodesFinish(result, nodeFinish())
        }
    }
}
