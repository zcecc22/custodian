/*
 * Copyright 2022 Jeremy Jamet / Kunzisoft.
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
package xyz.frentzel.custodian.view

import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.EditText
import android.widget.FrameLayout
import xyz.frentzel.custodian.utils.copyToCharArray
import com.google.android.material.textfield.TextInputLayout
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.password.PasswordColors

class PasswordEditView @JvmOverloads constructor(context: Context,
                                                 attrs: AttributeSet? = null,
                                                 defStyle: Int = 0)
    : FrameLayout(context, attrs, defStyle) {


    private val passwordInputLayout: TextInputLayout
    private val passwordText: EditText

    private var mViewHint: String = ""
    private var mMaxLines: Int = 3

    private var mPasswordTextWatchers: MutableList<TextWatcher> = mutableListOf()
    private var mPasswordTextWatcher: TextWatcher? = null

    init {
        context.theme.obtainStyledAttributes(
            attrs,
            R.styleable.PasswordView,
            0, 0).apply {
            try {
                mViewHint = getString(R.styleable.PasswordView_passwordHint)
                    ?: context.getString(R.string.password)
                mMaxLines = getInteger(R.styleable.PasswordView_passwordMaxLines, mMaxLines)
            } finally {
                recycle()
            }
        }

        val inflater = context.getSystemService(Context.LAYOUT_INFLATER_SERVICE) as LayoutInflater?
        inflater?.inflate(R.layout.view_password_edit, this)

        passwordInputLayout = findViewById(R.id.password_edit_input_layout)
        passwordInputLayout.hint = mViewHint
        passwordText = findViewById(R.id.password_edit_text)
        passwordText.maxLines = mMaxLines
        passwordText.applyFontVisibility()

        mPasswordTextWatcher = object : TextWatcher {
            override fun beforeTextChanged(charSequence: CharSequence, i: Int, i1: Int, i2: Int) {
                mPasswordTextWatchers.forEach {
                    it.beforeTextChanged(charSequence, i, i1, i2)
                }
            }

            override fun onTextChanged(charSequence: CharSequence, i: Int, i1: Int, i2: Int) {
                mPasswordTextWatchers.forEach {
                    it.onTextChanged(charSequence, i, i1, i2)
                }
            }

            override fun afterTextChanged(editable: Editable) {
                mPasswordTextWatchers.forEach {
                    it.afterTextChanged(editable)
                }
                PasswordColors.apply(context, editable)
            }
        }
        passwordText.addTextChangedListener(mPasswordTextWatcher)
    }

    fun addTextChangedListener(textWatcher: TextWatcher) {
        mPasswordTextWatchers.add(textWatcher)
    }

    fun removeTextChangedListener(textWatcher: TextWatcher) {
        mPasswordTextWatchers.remove(textWatcher)
    }

    var passwordCharArray: CharArray?
        get() {
            return passwordText.text.copyToCharArray()
        }
        set(value) {
            if (value == null) {
                passwordText.setText("")
            } else {
                passwordText.setText(PasswordColors.getColorizedPassword(context, value))
            }
        }

    fun clear() {
        passwordText.text.clear()
    }
}