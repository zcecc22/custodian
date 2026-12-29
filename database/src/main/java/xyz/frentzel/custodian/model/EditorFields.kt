package xyz.frentzel.custodian.model

import xyz.frentzel.custodian.database.element.Field
import xyz.frentzel.custodian.database.element.Tag
import xyz.frentzel.custodian.database.element.Tags
import xyz.frentzel.custodian.database.element.security.ProtectedString
import xyz.frentzel.custodian.model.PasskeyEntryFields.isPasskey
import xyz.frentzel.custodian.otp.OtpElement
import xyz.frentzel.custodian.otp.OtpEntryFields
import xyz.frentzel.custodian.otp.OtpEntryFields.OTP_FIELD
import xyz.frentzel.custodian.otp.OtpEntryFields.OTP_TAG
import xyz.frentzel.custodian.otp.OtpEntryFields.OTP_TOKEN_FIELD
import xyz.frentzel.custodian.otp.OtpEntryFields.isOTP
import xyz.frentzel.custodian.otp.OtpType

/**
 * What the entry editor shows of an entry's custom fields: one text for the one-time code, one row
 * for the passkey, and the rest read-only. The custom fields themselves stay in the entry as they
 * were read. Only [setOtpText] and removing the passkey change them.
 */
object EditorFields {

    private fun Field.isOtpData(): Boolean = isOTP() && name != OTP_TOKEN_FIELD

    fun EntryInfo.containsOtp(): Boolean = customFields.any { it.isOtpData() }

    /**
     * Custom fields that are neither the one-time code nor the passkey
     */
    fun EntryInfo.otherFields(): List<Field> =
        customFields.filterNot { it.isOTP() || it.isPasskey() }

    /**
     * The one-time code's secret as an editable text: the stored otpauth:// link,
     * or one built from the older field names. Empty if there is none.
     */
    fun EntryInfo.otpText(): String {
        val stored = customFields.lastOrNull { it.name == OTP_FIELD }?.protectedValue?.toString()
        if (stored != null && OtpEntryFields.isOTPUri(stored))
            return stored
        val element = OtpEntryFields.parseFields { name ->
            customFields.lastOrNull { it.name == name }?.protectedValue?.charArrayValue
        }
        return element?.let { OtpEntryFields.buildOtpField(it, title, username).protectedValue.toString() }
            ?: stored
            ?: ""
    }

    /**
     * Read a typed secret (base32) or a time-based otpauth:// link, null if it is neither
     */
    fun parseOtpText(text: String): OtpElement? {
        val value = text.trim()
        val element = if (value.startsWith("otpauth:", ignoreCase = true)) {
            OtpEntryFields.parseOTPUri(value)
        } else {
            try {
                OtpElement().apply {
                    setBase32Secret(value.filterNot { it.isWhitespace() || it == '-' }
                        .uppercase().toCharArray())
                }
            } catch (_: Exception) {
                null
            }
        }
        return element?.takeIf { it.type == OtpType.TOTP && it.secret?.isNotEmpty() == true }
    }

    /**
     * Replace the one-time code by the typed [text], or remove it if the text is blank.
     * Nothing changes if [text] is what [otpText] returned.
     * @return false if the text is not a one-time code secret, and nothing changes
     */
    fun EntryInfo.setOtpText(text: String): Boolean {
        val value = text.trim()
        if (value == otpText().trim())
            return true
        if (value.isEmpty()) {
            customFields.removeAll { it.isOTP() }
            tags = Tags(tags).apply { remove(Tag(OTP_TAG)) }
            otpModel = null
            return true
        }
        val element = parseOtpText(value) ?: return false
        customFields.removeAll { it.isOTP() }
        customFields.add(
            if (value.startsWith("otpauth:", ignoreCase = true))
                Field(OTP_FIELD, ProtectedString(true, value))
            else
                OtpEntryFields.buildOtpField(element, title, username)
        )
        tags = Tags(tags).apply { put(OTP_TAG) }
        otpModel = element.otpModel
        return true
    }
}
