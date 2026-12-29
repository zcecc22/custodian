package xyz.frentzel.custodian.utils

import android.text.TextUtils

/**
 * Copies the text without making a String of it: a String of a secret can't be wiped.
 */
fun CharSequence.copyToCharArray(): CharArray {
    return CharArray(length).also { TextUtils.getChars(this, 0, length, it, 0) }
}
