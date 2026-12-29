package xyz.frentzel.custodian.view

import android.view.View
import androidx.annotation.DrawableRes

interface GenericTextFieldView: GenericFieldView {
    fun applyFontVisibility()
    fun setOnActionClickListener(onActionClickListener: View.OnClickListener? = null,
                                 @DrawableRes actionImageId: Int? = null)
}