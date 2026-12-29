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
package xyz.frentzel.custodian.view

import android.content.Context
import android.util.AttributeSet
import android.widget.ArrayAdapter
import androidx.appcompat.widget.AppCompatMultiAutoCompleteTextView
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.database.element.Tags

/**
 * Tags as text, separated by commas, with suggestions of those already in the database
 */
class TagsEditView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = androidx.appcompat.R.attr.autoCompleteTextViewStyle
) : AppCompatMultiAutoCompleteTextView(context, attrs, defStyleAttr) {

    init {
        setTokenizer(CommaTokenizer())
        threshold = 1
    }

    var tags: Tags
        get() = Tags(text.toString())
        set(value) {
            // No suggestion for text that was not typed
            setText(value.toStringList().joinToString(", "), false)
        }

    fun addTag(tag: String) {
        tags = tags.apply { put(tag) }
    }

    fun removeTag(tag: String) {
        tags = Tags(tags.toStringList().filter { it != tag }.joinToString(","))
    }

    fun setProposals(proposals: Tags?) {
        setAdapter(ArrayAdapter(
            context,
            android.R.layout.simple_list_item_1,
            (proposals ?: Tags()).toStringList()
        ))
    }
}
