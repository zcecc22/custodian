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
package xyz.frentzel.custodian.password

import android.content.Context
import android.text.Editable
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import androidx.annotation.ColorRes
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.password.PasswordGenerator.Companion.BRACKET_CHARS
import xyz.frentzel.custodian.password.PasswordGenerator.Companion.DIGIT_CHARS
import xyz.frentzel.custodian.password.PasswordGenerator.Companion.MINUS_CHAR
import xyz.frentzel.custodian.password.PasswordGenerator.Companion.SPECIAL_CHARS
import xyz.frentzel.custodian.password.PasswordGenerator.Companion.UNDERLINE_CHAR

/**
 * Colours the characters of a password by type, so that look-alikes can be told apart
 */
object PasswordColors {

    private val extendedChars = PasswordGenerator.extendedChars()

    fun apply(context: Context, password: Editable) {
        password.forEachIndexed { index, char ->
            colorFromChar(char)?.let { color ->
                password.setSpan(
                    ForegroundColorSpan(context.getColor(color)),
                    index,
                    index + 1,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }
    }

    fun getColorizedPassword(context: Context, password: CharArray): Spannable {
        return SpannableStringBuilder().apply {
            password.forEach { append(it) }
            apply(context, this)
        }
    }

    @ColorRes
    private fun colorFromChar(char: Char): Int? = when (char) {
        in DIGIT_CHARS -> R.color.password_digit
        in SPECIAL_CHARS -> R.color.password_special
        in MINUS_CHAR, in UNDERLINE_CHAR, in BRACKET_CHARS -> R.color.password_separator
        in extendedChars -> R.color.password_extended
        else -> null
    }
}
