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
package xyz.frentzel.custodian.viewmodels

import android.content.Context
import android.net.Uri
import android.text.format.Formatter
import xyz.frentzel.custodian.utils.DocumentInfo
import xyz.frentzel.custodian.utils.DocumentInfo.Companion.getDocumentInfo
import xyz.frentzel.custodian.utils.UriUtil.takeUriPermission
import xyz.frentzel.custodian.utils.parseUri
import java.io.Serializable
import java.text.DateFormat
import java.util.Date

class FileDatabaseInfo : Serializable {

    private var context: Context
    private var documentInfo: DocumentInfo? = null
    var fileUri: Uri?
        private set

    constructor(context: Context, fileUri: Uri) {
        this.context = context
        this.fileUri = fileUri
        init()
    }

    constructor(context: Context, filePath: String) {
        this.context = context
        this.fileUri = filePath.parseUri()
        init()
    }

    fun init() {
        // Check permission
        context.contentResolver.takeUriPermission(fileUri)
        documentInfo = fileUri?.getDocumentInfo(context)
    }

    var exists: Boolean = false
        get() {
            return documentInfo?.exists ?: field
        }
        private set

    fun getLastModification(): Long? {
        return documentInfo?.lastModified
    }

    fun getLastModificationString(): String? {
        return documentInfo?.lastModified?.let {
            if (it != 0L) {
                DateFormat.getDateTimeInstance()
                        .format(Date(it))
            } else {
                null
            }
        }
    }

    fun getSize(): Long? {
        return documentInfo?.length
    }

    fun getSizeString(): String? {
        return documentInfo?.let {
            Formatter.formatFileSize(context, it.length)
        }
    }

    fun retrieveDatabaseAlias(alias: String): String? {
        return when {
            alias.isNotEmpty() -> alias
            else -> if (exists) documentInfo?.name else fileUri?.path
        }
    }
}
