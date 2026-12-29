package xyz.frentzel.custodian.database

import androidx.annotation.StringRes

data class ProgressMessage(
    @StringRes
    var titleId: Int? = null,
    @StringRes
    var messageId: Int? = null,
    @StringRes
    var warningId: Int? = null
)
