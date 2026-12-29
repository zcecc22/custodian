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

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class CipherDatabaseDao(private val helper: SQLiteOpenHelper) {

    fun getByDatabaseUri(databaseUri: String): CipherDatabaseEntity? {
        return helper.readableDatabase.query(
            TABLE, arrayOf(ENCRYPTED_VALUE, SPEC_PARAMETERS),
            "$DATABASE_URI = ?", arrayOf(databaseUri), null, null, null
        ).use { cursor ->
            if (cursor.moveToFirst())
                CipherDatabaseEntity(databaseUri, cursor.getString(0), cursor.getString(1))
            else null
        }
    }

    fun addOrUpdate(cipherDatabase: CipherDatabaseEntity) {
        helper.writableDatabase.insertWithOnConflict(
            TABLE, null,
            ContentValues().apply {
                put(DATABASE_URI, cipherDatabase.databaseUri)
                put(ENCRYPTED_VALUE, cipherDatabase.encryptedValue)
                put(SPEC_PARAMETERS, cipherDatabase.specParameters)
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun deleteByDatabaseUri(databaseUri: String) {
        helper.writableDatabase.delete(TABLE, "$DATABASE_URI = ?", arrayOf(databaseUri))
    }

    fun deleteAllExcept(databaseUri: String) {
        helper.writableDatabase.delete(TABLE, "$DATABASE_URI <> ?", arrayOf(databaseUri))
    }

    fun deleteAll() {
        helper.writableDatabase.delete(TABLE, null, null)
    }

    companion object {
        private const val TABLE = "cipher_database"
        private const val DATABASE_URI = "database_uri"
        private const val ENCRYPTED_VALUE = "encrypted_value"
        private const val SPEC_PARAMETERS = "specs_parameters"

        const val CREATE_TABLE = "CREATE TABLE $TABLE (" +
                "$DATABASE_URI TEXT NOT NULL PRIMARY KEY, " +
                "$ENCRYPTED_VALUE TEXT NOT NULL, " +
                "$SPEC_PARAMETERS TEXT NOT NULL)"
    }
}
