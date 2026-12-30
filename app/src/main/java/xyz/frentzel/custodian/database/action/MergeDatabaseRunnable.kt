/*
 * Copyright 2021 Jeremy Jamet / Kunzisoft.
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
import android.net.Uri
import xyz.frentzel.custodian.app.database.HashedInputStream
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.database.MainCredential
import xyz.frentzel.custodian.database.element.MasterCredential
import xyz.frentzel.custodian.database.exception.UnknownDatabaseLocationException
import xyz.frentzel.custodian.tasks.ProgressTaskUpdater
import xyz.frentzel.custodian.utils.AppUtil.getLimits
import xyz.frentzel.custodian.utils.getUriInputStream

class MergeDatabaseRunnable(
    context: Context,
    private val mDatabaseToMergeUri: Uri?,
    private val mDatabaseToMergeMainCredential: MainCredential?,
    database: ContextualDatabase,
    save: Boolean,
    progressTaskUpdater: ProgressTaskUpdater?
) : SaveDatabaseRunnable(
    context,
    database,
    save,
    mainCredential = null,
    progressTaskUpdater = progressTaskUpdater
) {

    private var mergeMasterCredential: MasterCredential? = null

    override fun onActionRun() {
        try {
            val contentResolver = context.contentResolver
            var ownHash: ByteArray? = null
            val mergeStream = contentResolver.getUriInputStream(
                mDatabaseToMergeUri ?: database.fileUri
            )?.let { stream ->
                if (mDatabaseToMergeUri == null || mDatabaseToMergeUri == database.fileUri)
                    HashedInputStream(stream) { ownHash = it }
                else stream
            } ?: throw UnknownDatabaseLocationException()
            mergeMasterCredential = mDatabaseToMergeMainCredential?.toMasterCredential(contentResolver)
            database.apply {
                mergeData(
                    databaseToMergeStream = mergeStream,
                    databaseToMergeMasterCredential = mergeMasterCredential,
                    limits = context.getLimits(),
                    progressTaskUpdater = progressTaskUpdater
                )
                wasReloaded = true
                ownHash?.let { fileHash = it }
            }
        } catch (e: Exception) {
            setError(e)
        }
        // Save the database
        super.onActionRun()
    }

    override fun onFinishRun() {
        mergeMasterCredential?.clear()
        super.onFinishRun()
    }
}
