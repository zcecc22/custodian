package xyz.frentzel.custodian.view

import android.content.Context
import android.os.Parcelable
import android.util.AttributeSet
import android.util.SparseArray
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.view.isVisible
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.database.element.Field
import xyz.frentzel.custodian.database.element.security.ProtectedString
import xyz.frentzel.custodian.database.element.template.TemplateField
import xyz.frentzel.custodian.database.helper.getLocalizedName
import xyz.frentzel.custodian.database.helper.getLocalizedType
import xyz.frentzel.custodian.model.EditorFields.extraUrls
import xyz.frentzel.custodian.model.EditorFields.otherFields
import xyz.frentzel.custodian.model.EntryInfo
import xyz.frentzel.custodian.model.FieldProtection
import xyz.frentzel.custodian.model.KeyPair
import xyz.frentzel.custodian.model.KeyPairEntryFields
import xyz.frentzel.custodian.model.KeyPairEntryFields.keyPair
import xyz.frentzel.custodian.model.PasskeyEntryFields.containsPasskeyField
import xyz.frentzel.custodian.otp.OtpElement

/**
 * An entry's fields, read-only: username, password, one-time code, passkey, key pair, websites, expiry
 * and notes, each only if it has a value. Fields that another app added are behind one closed row.
 */
class EntryFieldsView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0
) : LinearLayout(context, attrs, defStyle) {

    var onChangeFieldProtectionClickListener: ((FieldProtection) -> Unit)? = null
    var onCopyActionClickListener: ((FieldProtection) -> Unit)? = null
    var onOtpUpdatedListener: ((OtpElement?) -> Unit)? = null

    // Kept when the entry is loaded again
    private val revealedFields = mutableSetOf<String>()
    private var otherFieldsOpen = false

    private val protectedViews = mutableMapOf<String, ProtectedFieldView>()

    init {
        orientation = VERTICAL
    }

    fun setEntryInfo(entryInfo: EntryInfo) {
        removeAllViews()
        protectedViews.clear()

        addSection(
            standardField(TemplateField.LABEL_USERNAME, entryInfo.username.toCharArray()),
            standardField(TemplateField.LABEL_PASSWORD, entryInfo.password, isProtected = true),
            entryInfo.otpModel?.let { otpModel ->
                OtpTextFieldView(context).apply {
                    setOnOtpUpdatedListener(onOtpUpdatedListener)
                    setOtpModel(otpModel)
                    allowCopy()
                }
            },
            if (entryInfo.containsPasskeyField()) PasskeyTextFieldView(context).apply {
                label = context.getString(R.string.passkey)
                setPasskey(entryInfo.passkey)
            } else null
        )
        if (entryInfo.otpModel == null)
            onOtpUpdatedListener?.invoke(null)
        entryInfo.keyPair()?.let { addKeyPair(it) }
        addSection(
            standardField(TemplateField.LABEL_URL, entryInfo.url.toCharArray()),
            *entryInfo.extraUrls().map { standardField(TemplateField.LABEL_URL, it.toCharArray()) }.toTypedArray(),
            if (entryInfo.expires) DateTimeFieldView(context).apply {
                label = context.getString(R.string.entry_expires)
                isExpirable = true
                activation = true
                dateTime = entryInfo.expiryTime
            } else null,
            standardField(TemplateField.LABEL_NOTES, entryInfo.notes.toCharArray())
        )
        addOtherFields(entryInfo.otherFields())
    }

    fun setFieldProtection(value: FieldProtection) {
        val name = value.field.name
        if (value.isRevealed) {
            revealedFields.add(name)
            protectedViews[name]?.reveal()
        } else {
            revealedFields.remove(name)
            protectedViews[name]?.mask()
        }
    }

    private fun addSection(vararg fields: View?) {
        val visibleFields = fields.filterNotNull()
        if (visibleFields.isEmpty())
            return
        addView(SectionView(context).apply {
            visibleFields.forEach { addView(it) }
        })
    }

    private fun addKeyPair(keyPair: KeyPair) = addSection(
        TextFieldView(context).apply {
            label = context.getString(R.string.key_pair)
            setCopyButtonState(TextFieldView.ButtonState.GONE)
            setProtection(isProtected = false, isRevealedByDefault = true, needUserVerificationToReveal = false)
            value = keyPair.getLocalizedType(resources).toCharArray()
        },
        keyPair.fingerprint()?.let {
            fieldView(Field(context.getString(R.string.key_pair_fingerprint), ProtectedString(false, it)))
        },
        if (keyPair.publicKey.isNotEmpty())
            fieldView(Field(KeyPairEntryFields.FIELD_PUBLIC, ProtectedString(false, keyPair.publicKey)))
                .apply { shorten(TextFieldView.PUBLIC_KEY_LINES) }
        else null,
        // Hidden whatever the file says: Vault doesn't mark it in a way that is read here
        fieldView(Field(KeyPairEntryFields.FIELD_PRIVATE, ProtectedString(true, keyPair.privateKey)))
    )

    private fun standardField(
        name: String,
        value: CharArray,
        isProtected: Boolean = false
    ): View? {
        if (value.isEmpty())
            return null
        return fieldView(Field(name, ProtectedString(isProtected, value)))
    }

    private fun fieldView(field: Field): TextFieldView {
        val isPassword = field.name == TemplateField.LABEL_PASSWORD
        return (if (isPassword) PasswordTextFieldView(context) else TextFieldView(context)).apply {
            applyFontVisibility()
            label = TemplateField.getLocalizedName(context, field.name)
            onRevealChanged = {
                onChangeFieldProtectionClickListener?.invoke(
                    FieldProtection(field, isRevealed(), needUserVerificationToReveal = true)
                )
            }
            setProtection(
                isProtected = field.protectedValue.isProtected,
                isRevealedByDefault = revealedFields.contains(field.name),
                needUserVerificationToReveal = true
            )
            value = field.protectedValue.charArrayValue
            if (field.protectedValue.isProtected)
                textDirection = TEXT_DIRECTION_LTR
            allowCopy()
            protectedViews[field.name] = this
        }
    }

    private fun TextFieldView.allowCopy() {
        setCopyButtonState(TextFieldView.ButtonState.ACTIVATE)
        setCopyButtonClickListener { onCopyActionClickListener?.invoke(it) }
    }

    private fun addOtherFields(fields: List<Field>) {
        val notEmpty = fields.filter { it.protectedValue.charArrayValue.isNotEmpty() }
        if (notEmpty.isEmpty())
            return
        val section = SectionView(context)
        val views = notEmpty.map { fieldView(it) }
        fun showViews() = views.forEach { it.isVisible = otherFieldsOpen }
        section.addView(AppCompatTextView(context).apply {
            id = R.id.entry_other_fields
            setTextAppearance(R.style.CustodianStyle_TextAppearance_LabelTextStyle)
            text = context.getString(R.string.entry_other_fields, notEmpty.size)
            minHeight = resources.getDimensionPixelSize(R.dimen.button_small_size)
            gravity = Gravity.CENTER_VERTICAL
            // Tall enough to touch, without making the card taller than its text needs
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                val margin = -resources.getDimensionPixelSize(R.dimen.field_spacing)
                setMargins(0, margin, 0, margin)
            }
            setOnClickListener {
                otherFieldsOpen = !otherFieldsOpen
                showViews()
            }
        })
        views.forEach { section.addView(it) }
        showViews()
        addView(section)
    }

    // The fields are built again from the entry, so no value goes into the saved state
    override fun dispatchSaveInstanceState(container: SparseArray<Parcelable>) = Unit

    override fun dispatchRestoreInstanceState(container: SparseArray<Parcelable>) = Unit
}
