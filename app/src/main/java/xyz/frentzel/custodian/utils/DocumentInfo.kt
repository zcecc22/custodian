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
package xyz.frentzel.custodian.utils

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.core.net.toFile

/**
 * What is known of a file when it was read, 0 for an unknown length or date
 */
class DocumentInfo private constructor(
    val exists: Boolean,
    val name: String?,
    val length: Long,
    val lastModified: Long
) {
    companion object {

        private val TAG = DocumentInfo::class.java.name

        fun Uri.getDocumentInfo(context: Context): DocumentInfo? {
            return try {
                when {
                    withFileScheme() -> toFile().let {
                        DocumentInfo(it.exists(), it.name, it.length(), it.lastModified())
                    }
                    withContentScheme() -> fromContent(context, this)
                    else -> null
                }
            } catch (e: Exception) {
                Log.e(TAG, "Unable to get document info", e)
                DocumentInfo(false, null, 0, 0)
            }
        }

        private fun fromContent(context: Context, uri: Uri): DocumentInfo {
            // Without projection, as some providers refuse the columns they don't know
            return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                fun column(name: String): Int? = cursor.getColumnIndex(name)
                    .takeIf { it >= 0 && !cursor.isNull(it) }
                DocumentInfo(
                    exists = true,
                    name = column(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                        ?.let { cursor.getString(it) },
                    length = column(DocumentsContract.Document.COLUMN_SIZE)
                        ?.let { cursor.getLong(it) } ?: 0,
                    lastModified = column(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                        ?.let { cursor.getLong(it) } ?: 0
                )
            } ?: DocumentInfo(false, null, 0, 0)
        }
    }
}
