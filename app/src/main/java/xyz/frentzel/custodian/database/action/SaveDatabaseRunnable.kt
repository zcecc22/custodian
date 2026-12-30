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
import xyz.frentzel.custodian.database.element.MasterCredential
import xyz.frentzel.custodian.database.exception.DatabaseException
import xyz.frentzel.custodian.tasks.ActionRunnable
import xyz.frentzel.custodian.tasks.ProgressTaskUpdater
import xyz.frentzel.custodian.utils.AppUtil.getLimits
import xyz.frentzel.custodian.utils.clear
import xyz.frentzel.custodian.utils.getUriOutputStream
import java.io.File
import java.io.OutputStream
import java.security.DigestOutputStream
import xyz.frentzel.custodian.app.database.PreviousVersion
import xyz.frentzel.custodian.app.database.fileDigest
import xyz.frentzel.custodian.database.FileChangedAnswer
import xyz.frentzel.custodian.database.exception.FileChangedDatabaseException

open class SaveDatabaseRunnable(
    protected var context: Context,
    protected var database: ContextualDatabase,
    private var save: Boolean,
    private var mainCredential: MainCredential?, // If null, uses composite Key
    private var databaseCopyUri: Uri? = null,
    private var copyForVault: Boolean = false,
    private var dataModified: Boolean = !save,
    protected var progressTaskUpdater: ProgressTaskUpdater? = null
) : ActionRunnable() {

    private var mMasterCredential: MasterCredential? = null
    /** The file had changed, and what was in it is now also in the open database */
    protected var merged = false
        private set
    var afterSaveDatabase: ((Result) -> Unit)? = null

    override fun onStartRun() {}

    override fun onActionRun() {
        database.checkVersion()
        // Save database in all cases if it's a copy
        if ((databaseCopyUri != null || save) && result.isSuccess) {
            try {
                val contentResolver = context.contentResolver
                mMasterCredential = mainCredential?.toMasterCredential(contentResolver)
                val copyUri = databaseCopyUri
                if (copyUri == null) {
                    saveToOwnFile()
                } else if (copyForVault) {
                    database.withVaultSettings {
                        write { contentResolver.getUriOutputStream(copyUri) }
                    }
                } else {
                    write { contentResolver.getUriOutputStream(copyUri) }
                }
            } catch (e: Exception) {
                setError(e)
            }
        } else if (dataModified) {
            database.indicateNotSavedData()
        }
    }

    private fun write(outputStream: () -> OutputStream?) {
        // Build temp database file to avoid file corruption if error
        database.saveData(
            cacheFile = File.createTempFile("db_", ".tmp", context.cacheDir),
            databaseOutputStream = outputStream,
            masterCredential = mMasterCredential,
            limits = context.getLimits()
        )
    }

    /** Never over a version of the file that the app doesn't know, unless the user says so */
    private fun saveToOwnFile() {
        val knownHash = database.fileHash
        if (knownHash != null) {
            database.fileUri?.let { PreviousVersion.prepare(context, it) }?.let { (copy, hash) ->
                if (!hash.contentEquals(knownHash))
                    settleFileChange(copy, hash)
            }
        }
        val digest = fileDigest()
        try {
            write {
                // A save that breaks off leaves a broken file, but the version before it is safe
                PreviousVersion.keep(context)
                context.contentResolver.getUriOutputStream(database.fileUri)?.let { stream ->
                    database.fileHash = null
                    DigestOutputStream(stream, digest)
                }
            }
        } finally {
            PreviousVersion.discardPrepared(context)
        }
        database.fileHash = digest.digest()
        // The old password must not open a version that the app kept
        if (mainCredential != null)
            PreviousVersion.delete(context)
        database.indicateUpToDateData()
    }

    private fun settleFileChange(currentFile: File, currentHash: ByteArray) {
        when (database.onFileChanged?.invoke() ?: FileChangedAnswer.CANCEL) {
            FileChangedAnswer.MERGE -> {
                try {
                    database.mergeData(
                        databaseToMergeStream = currentFile.inputStream(),
                        databaseToMergeMasterCredential = null,
                        limits = context.getLimits(),
                        progressTaskUpdater = progressTaskUpdater
                    )
                } catch (e: DatabaseException) {
                    PreviousVersion.discardPrepared(context)
                    throw e
                }
                database.fileHash = currentHash
                database.wasReloaded = true
                merged = true
                // Until the save that follows ends well
                database.indicateNotSavedData()
            }
            FileChangedAnswer.OVERWRITE -> {}
            FileChangedAnswer.CANCEL -> {
                PreviousVersion.discardPrepared(context)
                throw FileChangedDatabaseException()
            }
        }
    }

    override fun onFinishRun() {
        // Need to call super.onFinishRun() in child class
        mMasterCredential?.clear()
        afterSaveDatabase?.invoke(result)
    }
}
