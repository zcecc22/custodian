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
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import xyz.frentzel.custodian.utils.SingletonHolderParameter

/**
 * The database file of the app, and the credential kept encrypted for device unlock
 */
class AppDatabase private constructor(context: Context)
    : SQLiteOpenHelper(context.applicationContext, NAME, null, VERSION) {

    val fileDatabaseHistoryDao = FileDatabaseHistoryDao(this)
    val cipherDatabaseDao = CipherDatabaseDao(this)

    override fun onConfigure(db: SQLiteDatabase) {
        // Overwrite deleted rows, which can hold an encrypted credential
        db.rawQuery("PRAGMA secure_delete = ON", null).use { it.moveToFirst() }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(FileDatabaseHistoryDao.CREATE_TABLE)
        db.execSQL(CipherDatabaseDao.CREATE_TABLE)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Only one version so far
    }

    companion object : SingletonHolderParameter<AppDatabase, Context>(::AppDatabase) {
        private const val NAME = "app.db"
        private const val VERSION = 1
    }
}
