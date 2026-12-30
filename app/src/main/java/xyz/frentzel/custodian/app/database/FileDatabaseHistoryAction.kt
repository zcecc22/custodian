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
package xyz.frentzel.custodian.app.database

import xyz.frentzel.custodian.model.DatabaseFile
import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import xyz.frentzel.custodian.settings.PreferencesUtil
import xyz.frentzel.custodian.utils.SingletonHolderParameter
import xyz.frentzel.custodian.utils.UriUtil.releaseUriPermission
import xyz.frentzel.custodian.utils.UriUtil.takeUriPermission
import xyz.frentzel.custodian.utils.parseUri
import xyz.frentzel.custodian.viewmodels.FileDatabaseInfo

/** One after the other, in the order they came: a late "forget the key file" would drop the new one */
internal val storedDataDispatcher = Dispatchers.IO.limitedParallelism(1)

/**
 * What the app remembers about its one database: where it is, its key file and how it was opened.
 */
class FileDatabaseHistoryAction(private val applicationContext: Context) {

    private val databaseFileHistoryDao = AppDatabase.getInstance(applicationContext).fileDatabaseHistoryDao
    private val cipherDatabaseDao = AppDatabase.getInstance(applicationContext).cipherDatabaseDao

    private val permissionLock = Any()

    private fun launchIO(task: () -> Unit) {
        CoroutineScope(storedDataDispatcher).launch {
            try {
                task()
            } catch (e: Exception) {
                Log.e(TAG, "Unable to update the database file information", e)
            }
        }
    }

    fun getDatabaseFile(databaseUri: Uri, databaseFileResult: (DatabaseFile) -> Unit) {
        CoroutineScope(Dispatchers.Main).launch {
            databaseFileResult.invoke(withContext(storedDataDispatcher) {
                val entity = databaseFileHistoryDao.getByDatabaseUri(databaseUri.toString())
                val fileDatabaseInfo = FileDatabaseInfo(applicationContext, databaseUri)
                DatabaseFile(
                    databaseUri = databaseUri,
                    keyFileUri = entity?.keyFileUri?.parseUri(),
                    readOnly = entity?.readOnly,
                    userVerification = entity?.userVerification,
                    name = fileDatabaseInfo.name,
                    exists = fileDatabaseInfo.exists
                )
            })
        }
    }

    /**
     * Makes [databaseUri] the database of the app. Call it only once the file is unlocked or created.
     * Everything kept about another file goes: its permission, key file and device unlock.
     */
    fun setDatabase(databaseUri: Uri, keyFileUri: Uri?) {
        val isAnother = PreferencesUtil.getDatabaseUri(applicationContext) != databaseUri
        synchronized(permissionLock) {
            PreferencesUtil.setDatabaseUri(applicationContext, databaseUri)
            applicationContext.contentResolver.takeUriPermission(databaseUri)
        }
        if (isAnother)
            PreviousVersion.delete(applicationContext)
        launchIO {
            val uri = databaseUri.toString()
            val known = databaseFileHistoryDao.getByDatabaseUri(uri)
            databaseFileHistoryDao.addOrUpdate(FileDatabaseHistoryEntity(
                databaseUri = uri,
                databaseAlias = "",
                keyFileUri = keyFileUri?.toString(),
                readOnly = known?.readOnly,
                userVerification = known?.userVerification
                    ?: PreferencesUtil.isUserVerificationModeEnabledByDefault(applicationContext),
                updated = System.currentTimeMillis()
            ))
            databaseFileHistoryDao.deleteAllExcept(uri)
            cipherDatabaseDao.deleteAllExcept(uri)
            releaseOtherPermissions()
        }
    }

    /** Remembers how the file was opened, if it is the database of the app */
    fun setOpeningMode(databaseUri: Uri, readOnly: Boolean? = null, userVerification: Boolean? = null) {
        launchIO {
            databaseFileHistoryDao.getByDatabaseUri(databaseUri.toString())?.let { known ->
                databaseFileHistoryDao.addOrUpdate(known.copy(
                    readOnly = readOnly ?: known.readOnly,
                    userVerification = userVerification ?: known.userVerification
                ))
            }
        }
    }

    fun deleteKeyFileByDatabaseUri(databaseUri: Uri) {
        launchIO { databaseFileHistoryDao.deleteKeyFileByDatabaseUri(databaseUri.toString()) }
    }

    /** Gives back the access to files that were only opened once, such as for a merge */
    fun releaseUnnecessaryPermissions() {
        launchIO { releaseOtherPermissions() }
    }

    /** Not while [setDatabase] changes the file, or this would release the access to the new one */
    private fun releaseOtherPermissions(): Unit = synchronized(permissionLock) {
        val databaseUri = PreferencesUtil.getDatabaseUri(applicationContext)
        val known = databaseUri?.let { databaseFileHistoryDao.getByDatabaseUri(it.toString()) }
        // Just changed, and its key file isn't stored yet: the job that stores it also cleans up
        if (databaseUri != null && known == null) return
        val keyFileUri = known?.keyFileUri?.parseUri()
        val resolver = applicationContext.contentResolver
        resolver.persistedUriPermissions
            .map { it.uri }
            .filter { it != databaseUri && it != keyFileUri }
            .forEach { resolver.releaseUriPermission(it) }
    }

    companion object : SingletonHolderParameter<FileDatabaseHistoryAction, Context>(::FileDatabaseHistoryAction) {
        private val TAG = FileDatabaseHistoryAction::class.java.name
    }
}
