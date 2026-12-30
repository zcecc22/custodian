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

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.core.net.toUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import xyz.frentzel.custodian.model.CipherEncryptDatabase
import xyz.frentzel.custodian.utils.SingletonHolderParameter

/** The credential kept encrypted for device unlock */
class CipherDatabaseAction(context: Context) {

    private val cipherDatabaseDao = AppDatabase.getInstance(context.applicationContext).cipherDatabaseDao

    private val listeners = mutableListOf<CipherDatabaseListener>()

    interface CipherDatabaseListener {
        fun onCipherDatabaseRetrieved(databaseUri: Uri, cipherDatabase: CipherEncryptDatabase?)
        fun onCipherDatabaseAddedOrUpdated(cipherDatabase: CipherEncryptDatabase)
        fun onCipherDatabaseDeleted(databaseUri: Uri)
        fun onAllCipherDatabasesDeleted()
    }

    fun registerDatabaseListener(listener: CipherDatabaseListener) {
        listeners.add(listener)
    }

    fun unregisterDatabaseListener(listener: CipherDatabaseListener) {
        listeners.remove(listener)
    }

    private fun run(task: () -> Unit, notify: (CipherDatabaseListener) -> Unit) {
        CoroutineScope(Dispatchers.Main).launch {
            withContext(storedDataDispatcher) { task() }
            listeners.toList().forEach(notify)
        }
    }

    fun getCipherDatabase(databaseUri: Uri) {
        var cipherDatabase: CipherEncryptDatabase? = null
        run({
            cipherDatabase = cipherDatabaseDao.getByDatabaseUri(databaseUri.toString())?.let { entity ->
                CipherEncryptDatabase().apply {
                    this.databaseUri = entity.databaseUri.toUri()
                    this.encryptedValue = Base64.decode(entity.encryptedValue, Base64.NO_WRAP)
                    this.specParameters = Base64.decode(entity.specParameters, Base64.NO_WRAP)
                }
            }
        }) { it.onCipherDatabaseRetrieved(databaseUri, cipherDatabase) }
    }

    fun addOrUpdateCipherDatabase(cipherDatabase: CipherEncryptDatabase) {
        val databaseUri = cipherDatabase.databaseUri ?: return
        val entity = CipherDatabaseEntity(
            databaseUri.toString(),
            Base64.encodeToString(cipherDatabase.encryptedValue, Base64.NO_WRAP),
            Base64.encodeToString(cipherDatabase.specParameters, Base64.NO_WRAP),
        )
        run({ cipherDatabaseDao.addOrUpdate(entity) }) { it.onCipherDatabaseAddedOrUpdated(cipherDatabase) }
    }

    fun deleteByDatabaseUri(databaseUri: Uri) {
        run({ cipherDatabaseDao.deleteByDatabaseUri(databaseUri.toString()) }) {
            it.onCipherDatabaseDeleted(databaseUri)
        }
    }

    fun deleteAll() {
        run({ cipherDatabaseDao.deleteAll() }) { it.onAllCipherDatabasesDeleted() }
    }

    companion object : SingletonHolderParameter<CipherDatabaseAction, Context>(::CipherDatabaseAction)
}
