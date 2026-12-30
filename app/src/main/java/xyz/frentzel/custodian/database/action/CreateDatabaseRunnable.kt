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
import android.net.Uri
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.database.MainCredential
import xyz.frentzel.custodian.database.crypto.kdf.KdfFactory
import xyz.frentzel.custodian.database.element.MasterCredential
import xyz.frentzel.custodian.tasks.ProgressTaskUpdater
import xyz.frentzel.custodian.utils.AppUtil.getKdfLimits
import xyz.frentzel.custodian.utils.clear
import xyz.frentzel.custodian.utils.getBinaryDir

class CreateDatabaseRunnable(
    context: Context,
    private val mDatabase: ContextualDatabase,
    private val databaseUri: Uri,
    private val databaseName: String,
    private val rootName: String,
    private val templateGroupName: String?,
    val mainCredential: MainCredential,
    progressTaskUpdater: ProgressTaskUpdater? = null,
) : SaveDatabaseRunnable(
    context,
    mDatabase,
    save = true,
    mainCredential,
    progressTaskUpdater = progressTaskUpdater
) {
    override fun onStartRun() {
        try {
            // Create new database record
            mDatabase.apply {
                this.fileUri = databaseUri
                this.fileHash = null
                createData(databaseName, rootName, templateGroupName)
            }
        } catch (e: Exception) {
            mDatabase.clearAndClose(context.getBinaryDir())
            setError(e)
        }

        super.onStartRun()
    }

    override fun onActionRun() {
        if (result.isSuccess) {
            progressTaskUpdater?.benchmarking()
            try {
                // Perform a security benchmark for a new database creation.
                var kdfEngine = database.kdfEngine
                if (kdfEngine == null) {
                    kdfEngine = KdfFactory.defaultKdf
                }
                kdfEngine.randomize()

                var masterCredential: MasterCredential? = null
                var masterKey: ByteArray? = null
                try {
                    masterCredential = mainCredential.toMasterCredential(context.contentResolver)
                    masterKey = masterCredential.toMasterKey(database.passwordEncoding)
                    // Calculate max memory directly from the device
                    kdfEngine.optimizeByBenchmark(
                        masterKey = masterKey,
                        limits = context.getKdfLimits()
                    )
                } finally {
                    masterKey?.clear()
                    masterCredential?.clear()
                }
            } catch (e: Exception) {
                setError(e)
            }
        }
        super.onActionRun()
    }

    override fun onFinishRun() {
        if (result.isSuccess) {
            mDatabase.loaded = true
        }
        super.onFinishRun()
    }
}
