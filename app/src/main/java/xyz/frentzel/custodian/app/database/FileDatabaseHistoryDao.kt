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
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.getIntOrNull
import androidx.core.database.getStringOrNull

class FileDatabaseHistoryDao(private val helper: SQLiteOpenHelper) {

    /** The most recently updated first */
    fun getAll(): List<FileDatabaseHistoryEntity> {
        return query(null, "$UPDATED DESC")
    }

    fun getByDatabaseUri(databaseUri: String): FileDatabaseHistoryEntity? {
        return query(databaseUri, null).firstOrNull()
    }

    private fun query(databaseUri: String?, orderBy: String?): List<FileDatabaseHistoryEntity> {
        return helper.readableDatabase.query(
            TABLE,
            arrayOf(DATABASE_URI, DATABASE_ALIAS, KEYFILE_URI, READ_ONLY, USER_VERIFICATION, UPDATED),
            databaseUri?.let { "$DATABASE_URI = ?" }, databaseUri?.let { arrayOf(it) },
            null, null, orderBy
        ).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.toEntity()) }
        }
    }

    private fun Cursor.toEntity() = FileDatabaseHistoryEntity(
        databaseUri = getString(0),
        databaseAlias = getString(1),
        keyFileUri = getStringOrNull(2),
        readOnly = getIntOrNull(3)?.let { it != 0 },
        userVerification = getIntOrNull(4)?.let { it != 0 },
        updated = getLong(5)
    )

    fun addOrUpdate(fileDatabaseHistory: FileDatabaseHistoryEntity) {
        helper.writableDatabase.insertWithOnConflict(
            TABLE, null,
            ContentValues().apply {
                put(DATABASE_URI, fileDatabaseHistory.databaseUri)
                put(DATABASE_ALIAS, fileDatabaseHistory.databaseAlias)
                put(KEYFILE_URI, fileDatabaseHistory.keyFileUri)
                put(READ_ONLY, fileDatabaseHistory.readOnly)
                put(USER_VERIFICATION, fileDatabaseHistory.userVerification)
                put(UPDATED, fileDatabaseHistory.updated)
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    /** @return the number of deleted rows */
    fun delete(fileDatabaseHistory: FileDatabaseHistoryEntity): Int {
        return helper.writableDatabase
            .delete(TABLE, "$DATABASE_URI = ?", arrayOf(fileDatabaseHistory.databaseUri))
    }

    fun deleteKeyFileByDatabaseUri(databaseUri: String) {
        helper.writableDatabase.update(
            TABLE, ContentValues().apply { putNull(KEYFILE_URI) },
            "$DATABASE_URI = ?", arrayOf(databaseUri)
        )
    }

    fun deleteAllKeyFiles() {
        helper.writableDatabase
            .update(TABLE, ContentValues().apply { putNull(KEYFILE_URI) }, null, null)
    }

    fun deleteAll() {
        helper.writableDatabase.delete(TABLE, null, null)
    }

    companion object {
        private const val TABLE = "file_database_history"
        private const val DATABASE_URI = "database_uri"
        private const val DATABASE_ALIAS = "database_alias"
        private const val KEYFILE_URI = "keyfile_uri"
        private const val READ_ONLY = "read_only"
        private const val USER_VERIFICATION = "user_verification"
        private const val UPDATED = "updated"

        const val CREATE_TABLE = "CREATE TABLE $TABLE (" +
                "$DATABASE_URI TEXT NOT NULL PRIMARY KEY, " +
                "$DATABASE_ALIAS TEXT NOT NULL, " +
                "$KEYFILE_URI TEXT, " +
                "$READ_ONLY INTEGER, " +
                "$USER_VERIFICATION INTEGER, " +
                "$UPDATED INTEGER NOT NULL)"
    }
}
