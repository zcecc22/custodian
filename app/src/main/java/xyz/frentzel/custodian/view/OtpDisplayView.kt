/*
 * Copyright 2026 Jeremy Jamet / Kunzisoft.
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
import android.util.Log
import android.view.LayoutInflater
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.database.element.template.TemplateField
import xyz.frentzel.custodian.database.helper.getLocalizedName
import xyz.frentzel.custodian.model.OtpModel
import xyz.frentzel.custodian.otp.OtpElement
import xyz.frentzel.custodian.timeout.copyToClipboard

/**
 * View to display an OTP token and its progress.
 * A click copies the token to the clipboard.
 */
class OtpDisplayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val otpIcon: ImageView
    private val otpProgress: OtpProgressView
    private val otpTokenView: TextView


    private var otpElement: OtpElement? = null


    init {
        LayoutInflater.from(context).inflate(R.layout.view_otp_display, this, true)
        otpIcon = findViewById(R.id.otp_icon)
        otpProgress = findViewById(R.id.otp_progress)
        otpTokenView = findViewById(R.id.otp_token)
    }

    /**
     * Copy the current OTP token to the clipboard.
     */
    fun copyTokenToClipboard() {
        otpElement?.token?.let { token ->
            try {
                context.copyToClipboard(
                    label = TemplateField.getLocalizedName(context, TemplateField.LABEL_TOKEN),
                    value = token,
                    sensitive = true
                )
            } catch (e: Exception) {
                Log.e(TAG, "Unable to copy the OTP token", e)
            }
        }
    }

    /**
     * Show the token view (visible).
     */
    fun showToken() {
        otpIcon.visibility = INVISIBLE
        otpTokenView.showByFading()
        otpProgress.visibility = VISIBLE
    }

    /**
     * Set the OTP model and update the view.
     * @param otpModel The OTP model to display.
     */
    fun setOtpModel(otpModel: OtpModel?) {
        otpModel?.let { model ->
            val otpElement = OtpElement(model)
            this.otpElement = otpElement
            if (otpElement.token.isNotEmpty()) {
                otpProgress.apply {
                    this.onOtpUpdated = { populateOtpToken() }
                    this.otpElement = otpElement
                    visibility = VISIBLE
                    otpIcon.visibility = GONE
                }
                visibility = VISIBLE
                populateOtpToken()
            } else {
                visibility = GONE
            }
        } ?: run {
            visibility = GONE
        }

        setOnClickListener {
            copyTokenToClipboard()
        }
    }

    /**
     * Update the token view with the current OTP element.
     */
    private fun populateOtpToken() {
        otpElement?.let { otpElement ->
            otpTokenView.apply {
                showToken()
                text = String(otpElement.tokenFormatted)
                textDirection = TEXT_DIRECTION_LTR
            }
        }
    }
    
    /**
     * Set the text color of the OTP token.
     * @param color The color to set.
     */
    fun setTokenTextColor(color: Int) {
        otpTokenView.setTextColor(color)
    }
    
    /**
     * Set the progress indicator color.
     * @param color The color to set.
     */
    fun setProgressIndicatorColor(color: Int) {
        otpIcon.setColorFilter(color)
        otpProgress.setProgressColor(color)
    }

    companion object {
        private val TAG = OtpDisplayView::class.java.name
    }
}
