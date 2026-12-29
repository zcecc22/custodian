/*
 * Copyright 2024 Jeremy Jamet / Kunzisoft.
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
import android.util.AttributeSet
import androidx.core.widget.doAfterTextChanged
import xyz.frentzel.custodian.password.PasswordColors


class PasswordTextEditFieldView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0
) : TextEditFieldView(context, attrs, defStyle) {

    init {
        valueView.doAfterTextChanged { editable ->
            editable?.let { PasswordColors.apply(context, it) }
        }
    }

    override var value: CharArray
        get() = super.value
        set(value) {
            valueView.setText(PasswordColors.getColorizedPassword(context, value))
        }
}
