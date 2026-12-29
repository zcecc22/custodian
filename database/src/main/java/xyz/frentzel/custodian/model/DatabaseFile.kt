package xyz.frentzel.custodian.model

import android.net.Uri

/** What is known about the database file before it is opened */
data class DatabaseFile(
    val databaseUri: Uri,
    val keyFileUri: Uri?,
    val readOnly: Boolean?,
    val userVerification: Boolean?,
    val name: String,
    val exists: Boolean
)
