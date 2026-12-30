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
package xyz.frentzel.custodian.timeout

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.util.Log
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.lifecycleScope
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.settings.PreferencesUtil
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TAG = "ClipboardHelper"
private const val DEFAULT_LABEL = ""

/** Only the last copy counts, or the timer of an older one would clear it too soon */
private var clearJob: Job? = null

private fun Context.clipboardManager() = ContextCompat.getSystemService(
    applicationContext,
    ClipboardManager::class.java
)

/**
 * Whether the clipboard surely holds something else than [value]. Android lets only the app in front
 * read it, and after copying that is mostly another one: then nobody can tell, and it must be cleared.
 */
private fun Context.clipboardHoldsOther(value: String): Boolean {
    val data = clipboardManager()?.primaryClip ?: return false
    return data.itemCount > 0
            && data.getItemAt(0).coerceToText(applicationContext)?.toString() != value
}

/**
 * Copy value to clipboard and clear it after a timeout.
 * @param label The label of the clipboard entry.
 * @param value The value to copy.
 * @param sensitive Whether the value is sensitive.
 */
fun Context.timeoutCopyToClipboard(
    label: String,
    value: CharSequence,
    sensitive: Boolean = true
) {
    try {
        copyToClipboard(label, value, sensitive)
    } catch (e: Exception) {
        Log.e(TAG, "Unable to copy to clipboard", e)
        Toast.makeText(
            applicationContext,
            applicationContext.getString(R.string.clipboard_error_title),
            Toast.LENGTH_LONG
        ).show()
        return
    }

    clearJob?.cancel()
    val clipboardTimeout = PreferencesUtil.getClipboardTimeout(applicationContext)
    if (clipboardTimeout > 0) {
        val valueString = value.toString()
        clearJob = ProcessLifecycleOwner.get().lifecycleScope.launch {
            delay(clipboardTimeout)
            if (!clipboardHoldsOther(valueString)) {
                cleanClipboard()
            }
        }
    }
}

/**
 * Copy value to clipboard and clear it after a timeout.
 * @param label The label of the clipboard entry.
 * @param value The value to copy.
 * @param sensitive Whether the value is sensitive.
 */
fun Context.timeoutCopyToClipboard(
    label: String,
    value: CharArray?,
    sensitive: Boolean = true
) {
    if (value == null) return
    timeoutCopyToClipboard(label, String(value), sensitive)
}

/**
 * Copy value to clipboard.
 * @param label The label of the clipboard entry.
 * @param value The value to copy.
 * @param sensitive Whether the value is sensitive.
 */
fun Context.copyToClipboard(
    label: String,
    value: CharSequence,
    sensitive: Boolean = true
) {
    clipboardManager()?.setPrimaryClip(
        ClipData.newPlainText(DEFAULT_LABEL, value).apply {
            description.extras = PersistableBundle().apply {
                putBoolean("android.content.extra.IS_SENSITIVE", sensitive)
            }
        },
    )
    if (label.isNotEmpty() && Build.VERSION.SDK_INT < Build.VERSION_CODES.S_V2) {
        Toast.makeText(
            applicationContext,
            applicationContext.getString(R.string.copy_field, label),
            Toast.LENGTH_LONG
        ).show()
    }
}

/**
 * Copy value to clipboard.
 * @param label The label of the clipboard entry.
 * @param value The value to copy.
 * @param sensitive Whether the value is sensitive.
 */
fun Context.copyToClipboard(
    label: String,
    value: CharArray?,
    sensitive: Boolean = true
) {
    if (value == null) return
    copyToClipboard(label, String(value), sensitive)
}

/**
 * Clean the clipboard.
 */
fun Context.cleanClipboard() {
    try {
        clipboardManager()?.clearPrimaryClip()
    } catch (e: Exception) {
        Log.e(TAG, "Unable to clean the clipboard", e)
    }
}
