package xyz.frentzel.custodian.view

import android.content.Context
import android.os.Parcel
import android.os.Parcelable
import android.util.AttributeSet
import android.util.SparseArray
import android.view.View
import android.widget.LinearLayout
import androidx.core.view.children
import androidx.core.view.isVisible
import com.google.android.material.button.MaterialButton
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.database.helper.getLocalizedType
import xyz.frentzel.custodian.model.EditorFields.extraUrls
import xyz.frentzel.custodian.model.EditorFields.otherFields
import xyz.frentzel.custodian.model.EditorFields.otpText
import xyz.frentzel.custodian.model.EditorFields.setOtpText
import xyz.frentzel.custodian.model.EditorFields.setUrls
import xyz.frentzel.custodian.model.EntryInfo
import xyz.frentzel.custodian.model.KeyPairEntryFields.keyPair
import xyz.frentzel.custodian.model.KeyPairEntryFields.removeKeyPair
import xyz.frentzel.custodian.model.PasskeyEntryFields.containsPasskey
import xyz.frentzel.custodian.model.PasskeyEntryFields.removePasskey
import xyz.frentzel.custodian.utils.readParcelableCompat

/**
 * The entry form, always the same: title, username, password, one-time code, websites and notes.
 * A passkey or key pair can only be deleted, and an expiry can only be removed. Whatever else
 * the entry holds stays in [entryInfo] as it was read, and is saved like that.
 */
class EntryEditView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0
) : LinearLayout(context, attrs, defStyle) {

    var onGeneratePasswordClickListener: (() -> Unit)? = null
    var onDeletePasskeyClickListener: (() -> Unit)? = null
    var onDeleteKeyPairClickListener: (() -> Unit)? = null

    private var entryInfo = EntryInfo()

    private val titleView = textField(R.id.entry_edit_title, R.string.entry_title)
    private val usernameView = textField(R.id.entry_edit_username, R.string.entry_user_name)
    private val passwordView = textField(R.id.entry_edit_password, R.string.entry_password, isProtected = true).apply {
        setOnActionClickListener({ onGeneratePasswordClickListener?.invoke() }, R.drawable.ic_random_white_24dp)
    }
    private val otpView = textField(R.id.entry_edit_otp, R.string.entry_otp_secret, isProtected = true)
    private val urlView = textField(R.id.entry_edit_url, R.string.entry_url)
    private val extraUrlsView = LinearLayout(context).apply {
        id = R.id.entry_edit_extra_urls
        orientation = VERTICAL
    }
    private val addUrlButton = textButton(R.id.entry_edit_url_add, R.string.entry_url_add) {
        addUrlView("").requestFocus()
    }
    private val notesView = textField(R.id.entry_edit_notes, R.string.entry_notes, lines = 0)

    private val passkeyView = PasskeyTextFieldView(context).apply {
        label = context.getString(R.string.passkey)
    }
    private val passkeySection = SectionView(context).apply {
        id = R.id.entry_edit_passkey
        addView(passkeyView)
        addView(textButton(R.id.entry_edit_passkey_delete, R.string.passkey_delete) {
            onDeletePasskeyClickListener?.invoke()
        })
    }

    private val keyTypeView = readOnlyField(R.string.key_pair)
    private val fingerprintView = readOnlyField(R.string.key_pair_fingerprint).apply { applyFontVisibility() }
    private val publicKeyView = readOnlyField(R.string.public_key).apply { applyFontVisibility() }
    private val keyPairSection = SectionView(context).apply {
        id = R.id.entry_edit_key_pair
        addView(keyTypeView)
        addView(fingerprintView)
        addView(publicKeyView)
        addView(textButton(R.id.entry_edit_key_pair_delete, R.string.key_pair_delete) {
            onDeleteKeyPairClickListener?.invoke()
        })
    }

    private val expiryView = DateTimeFieldView(context).apply {
        label = context.getString(R.string.entry_expires)
        isExpirable = true
    }
    private val expirySection = SectionView(context).apply {
        id = R.id.entry_edit_expiry
        addView(expiryView)
        addView(textButton(R.id.entry_edit_expiry_remove, R.string.entry_expiry_remove) {
            populateEntryInfo()
            entryInfo.expires = false
            populateViews()
        })
    }

    private val otherFieldsView = readOnlyField(R.string.entry_other_fields_kept)
    private val otherFieldsSection = SectionView(context).apply {
        id = R.id.entry_edit_other_fields
        addView(otherFieldsView)
    }

    init {
        orientation = VERTICAL
        addView(section(titleView))
        addView(section(usernameView, passwordView, otpView))
        addView(passkeySection)
        addView(keyPairSection)
        addView(section(urlView, extraUrlsView, addUrlButton, notesView))
        addView(expirySection)
        addView(otherFieldsSection)
        populateViews()
    }

    private fun readOnlyField(labelId: Int) = TextFieldView(context).apply {
        label = context.getString(labelId)
        setCopyButtonState(TextFieldView.ButtonState.GONE)
        setProtection(isProtected = false, isRevealedByDefault = true, needUserVerificationToReveal = false)
    }

    private fun textField(
        viewId: Int,
        labelId: Int,
        isProtected: Boolean = false,
        lines: Int = 1
    ): TextEditFieldView {
        val view = if (viewId == R.id.entry_edit_password)
            PasswordTextEditFieldView(context) else TextEditFieldView(context)
        return view.apply {
            id = viewId
            label = context.getString(labelId)
            setProtection(isProtected, isRevealedByDefault = false, needUserVerificationToReveal = false)
            setMaxLines(lines)
            applyFontVisibility()
            if (isProtected)
                textDirection = TEXT_DIRECTION_LTR
            importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO
        }
    }

    private fun section(vararg fields: View) = SectionView(context).apply {
        fields.forEachIndexed { index, field ->
            if (field is TextEditFieldView)
                field.layoutParams = fieldLayoutParams(isFirst = index == 0)
            addView(field)
        }
    }

    private fun fieldLayoutParams(isFirst: Boolean = false) =
        LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = if (isFirst) 0 else resources.getDimensionPixelSize(R.dimen.field_spacing)
        }

    /** A row for a further URL, saved with the entry unless it is blank */
    private fun addUrlView(url: String): TextEditFieldView =
        textField(View.generateViewId(), R.string.entry_url).apply {
            layoutParams = fieldLayoutParams()
            value = url.toCharArray()
            setOnActionClickListener({ extraUrlsView.removeView(this) }, R.drawable.ic_close_white_24dp)
            setActionDescription(R.string.entry_url_remove)
            extraUrlsView.addView(this)
        }

    private fun textButton(viewId: Int, textId: Int, onClick: () -> Unit) =
        MaterialButton(context, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
            id = viewId
            setText(textId)
            // Its text starts where the text above does, also if it is short
            minWidth = 0
            minimumWidth = 0
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginStart = -paddingStart
                bottomMargin = -resources.getDimensionPixelSize(R.dimen.field_spacing)
            }
            setOnClickListener { onClick() }
        }

    fun setEntryInfo(value: EntryInfo) {
        entryInfo = value
        populateViews()
    }

    /**
     * The entry with what was typed, null if the one-time code is neither a secret nor a link
     */
    fun getEntryInfo(): EntryInfo? {
        populateEntryInfo()
        val validOtp = entryInfo.setOtpText(String(otpView.value))
        otpView.error = if (validOtp) null else context.getString(R.string.error_otp_text)
        return if (validOtp) entryInfo else null
    }

    fun setPassword(password: CharArray) {
        passwordView.value = password
    }

    fun deletePasskey() {
        populateEntryInfo()
        entryInfo.removePasskey()
        populateViews()
    }

    fun deleteKeyPair() {
        populateEntryInfo()
        entryInfo.removeKeyPair()
        populateViews()
    }

    private fun populateViews(otpText: String = entryInfo.otpText()) {
        titleView.value = entryInfo.title.toCharArray()
        usernameView.value = entryInfo.username.toCharArray()
        passwordView.value = entryInfo.password
        otpView.value = otpText.toCharArray()
        urlView.value = entryInfo.url.toCharArray()
        extraUrlsView.removeAllViews()
        entryInfo.extraUrls().forEach { addUrlView(it) }
        notesView.value = entryInfo.notes.toCharArray()

        passkeySection.isVisible = entryInfo.containsPasskey()
        passkeyView.setPasskey(entryInfo.passkey)

        val keyPair = entryInfo.keyPair()
        keyPairSection.isVisible = keyPair != null
        if (keyPair != null) {
            keyTypeView.value = keyPair.getLocalizedType(resources).toCharArray()
            val fingerprint = keyPair.fingerprint()
            fingerprintView.isVisible = fingerprint != null
            fingerprintView.value = (fingerprint ?: "").toCharArray()
            publicKeyView.isVisible = keyPair.publicKey.isNotEmpty()
            publicKeyView.value = keyPair.publicKey.toCharArray()
            publicKeyView.shorten(TextFieldView.PUBLIC_KEY_LINES)
        }

        expirySection.isVisible = entryInfo.expires
        if (entryInfo.expires) {
            expiryView.activation = true
            expiryView.dateTime = entryInfo.expiryTime
        }

        val otherFields = entryInfo.otherFields()
        otherFieldsSection.isVisible = otherFields.isNotEmpty()
        otherFieldsView.value = otherFields.joinToString { it.name }.toCharArray()
    }

    /**
     * Everything but the one-time code, which may be half typed
     */
    private fun populateEntryInfo() {
        entryInfo.apply {
            title = String(titleView.value)
            username = String(usernameView.value)
            password = passwordView.value
            notes = String(notesView.value)
            setUrls(String(urlView.value), extraUrlsView.children.map {
                String((it as TextEditFieldView).value)
            }.toList())
        }
    }

    // One saved state for the whole form: the entry with its hidden fields, and the typed code
    override fun dispatchSaveInstanceState(container: SparseArray<Parcelable>) =
        dispatchFreezeSelfOnly(container)

    override fun dispatchRestoreInstanceState(container: SparseArray<Parcelable>) =
        dispatchThawSelfOnly(container)

    override fun onSaveInstanceState(): Parcelable {
        populateEntryInfo()
        return SavedState(super.onSaveInstanceState(), entryInfo, String(otpView.value))
    }

    override fun onRestoreInstanceState(state: Parcelable?) {
        if (state !is SavedState) {
            super.onRestoreInstanceState(state)
            return
        }
        super.onRestoreInstanceState(state.superState)
        entryInfo = state.entryInfo
        populateViews(state.otpText)
    }

    private class SavedState : BaseSavedState {
        val entryInfo: EntryInfo
        val otpText: String

        constructor(superState: Parcelable?, entryInfo: EntryInfo, otpText: String) : super(superState) {
            this.entryInfo = entryInfo
            this.otpText = otpText
        }

        constructor(parcel: Parcel) : super(parcel) {
            entryInfo = parcel.readParcelableCompat() ?: EntryInfo()
            otpText = parcel.readString() ?: ""
        }

        override fun writeToParcel(out: Parcel, flags: Int) {
            super.writeToParcel(out, flags)
            out.writeParcelable(entryInfo, flags)
            out.writeString(otpText)
        }

        companion object {
            @JvmField
            val CREATOR = object : Parcelable.Creator<SavedState> {
                override fun createFromParcel(parcel: Parcel) = SavedState(parcel)
                override fun newArray(size: Int) = arrayOfNulls<SavedState>(size)
            }
        }
    }
}
