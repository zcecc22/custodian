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
package xyz.frentzel.custodian.icons

import androidx.annotation.DrawableRes
import xyz.frentzel.custodian.R

/**
 * The 69 built-in KeePass icons, in the order of the icon numbers stored in databases.
 */
object StandardIcons {

    private val icons = intArrayOf(
        R.drawable.icon_00, R.drawable.icon_01, R.drawable.icon_02, R.drawable.icon_03,
        R.drawable.icon_04, R.drawable.icon_05, R.drawable.icon_06, R.drawable.icon_07,
        R.drawable.icon_08, R.drawable.icon_09, R.drawable.icon_10, R.drawable.icon_11,
        R.drawable.icon_12, R.drawable.icon_13, R.drawable.icon_14, R.drawable.icon_15,
        R.drawable.icon_16, R.drawable.icon_17, R.drawable.icon_18, R.drawable.icon_19,
        R.drawable.icon_20, R.drawable.icon_21, R.drawable.icon_22, R.drawable.icon_23,
        R.drawable.icon_24, R.drawable.icon_25, R.drawable.icon_26, R.drawable.icon_27,
        R.drawable.icon_28, R.drawable.icon_29, R.drawable.icon_30, R.drawable.icon_31,
        R.drawable.icon_32, R.drawable.icon_33, R.drawable.icon_34, R.drawable.icon_35,
        R.drawable.icon_36, R.drawable.icon_37, R.drawable.icon_38, R.drawable.icon_39,
        R.drawable.icon_40, R.drawable.icon_41, R.drawable.icon_42, R.drawable.icon_43,
        R.drawable.icon_44, R.drawable.icon_45, R.drawable.icon_46, R.drawable.icon_47,
        R.drawable.icon_48, R.drawable.icon_49, R.drawable.icon_50, R.drawable.icon_51,
        R.drawable.icon_52, R.drawable.icon_53, R.drawable.icon_54, R.drawable.icon_55,
        R.drawable.icon_56, R.drawable.icon_57, R.drawable.icon_58, R.drawable.icon_59,
        R.drawable.icon_60, R.drawable.icon_61, R.drawable.icon_62, R.drawable.icon_63,
        R.drawable.icon_64, R.drawable.icon_65, R.drawable.icon_66, R.drawable.icon_67,
        R.drawable.icon_68,
    )

    /**
     * Drawable of the icon [iconId], blank if the number is unknown
     */
    @DrawableRes
    fun iconToResId(iconId: Int): Int = icons.getOrElse(iconId) { R.drawable.ic_blank_32dp }
}
