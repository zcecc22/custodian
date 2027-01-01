package xyz.frentzel.custodian.model

import xyz.frentzel.custodian.database.element.Field
import xyz.frentzel.custodian.database.element.Tag
import xyz.frentzel.custodian.database.element.Tags
import xyz.frentzel.custodian.database.element.security.ProtectedString
import xyz.frentzel.custodian.model.AppOriginEntryField.WEB_DOMAIN_FIELD_NAME
import xyz.frentzel.custodian.model.EntryInfo.Companion.suffixFieldNamePosition
import xyz.frentzel.custodian.model.KeyPairEntryFields.isKeyPairData
import xyz.frentzel.custodian.model.KeyPairEntryFields.keyPair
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
 * for the passkey, the key pair, a row per further URL, and the rest read-only. The custom fields themselves stay in
 * the entry as they were read. Only [setOtpText], [setUrls] and removing the passkey or key pair change them.
 */
object EditorFields {

    // URL_1, URL_2… (KeePassDX, Vault) and KP2A_URL, KP2A_URL_1… (Keepass2Android, KeePassXC). Vault's urls.js
    // reads the same names. "URL" alone is the main one.
    private val EXTRA_URL = Regex("""(KP2A_)?URL(?:_(\d{1,9}))?""", RegexOption.IGNORE_CASE)

    /** The convention and number of a further URL's field, null for any other field */
    private fun Field.extraUrlPosition(): Pair<Int, Int>? {
        val (convention, number) = EXTRA_URL.matchEntire(name.trim())?.destructured ?: return null
        if (convention.isEmpty() && number.isEmpty()) return null
        return (if (convention.isEmpty()) 0 else 1) to (number.toIntOrNull() ?: 0)
    }

    /**
     * The URLs beyond the main one, in the order of their names, each once
     */
    fun EntryInfo.extraUrls(): List<String> = customFields
        .mapNotNull { field -> field.extraUrlPosition()?.let { it to field.protectedValue.toString().trim() } }
        .sortedWith(compareBy({ it.first.first }, { it.first.second }))
        .map { it.second }.filter { it.isNotEmpty() }.distinct()

    /**
     * Set the main URL and the further ones, which become URL_1, URL_2… without a gap, as reading stops at one.
     * Their fields stay as they were read if [extraUrls] are the same. The first one takes the place of a blank main URL.
     */
    fun EntryInfo.setUrls(mainUrl: String, extraUrls: List<String>) {
        val typed = extraUrls.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val promoted = mainUrl.isBlank() && typed.isNotEmpty()
        val newUrl = if (promoted) typed.first() else mainUrl
        val others = if (promoted) typed.drop(1) else typed
        val sameOthers = others == extraUrls()
        if (newUrl == url && sameOthers)
            return
        url = newUrl
        if (!sameOthers) {
            customFields.removeAll { it.extraUrlPosition() != null }
            others.forEachIndexed { index, value ->
                customFields.add(Field(
                    WEB_DOMAIN_FIELD_NAME + suffixFieldNamePosition(index + 1),
                    ProtectedString(false, value)
                ))
            }
        }
        appOrigin = AppOriginEntryField.parseFields(url) { name ->
            customFields.lastOrNull { it.name == name }?.protectedValue?.charArrayValue
        }
    }

    private fun Field.isOtpData(): Boolean = isOTP() && name != OTP_TOKEN_FIELD

    fun EntryInfo.containsOtp(): Boolean = customFields.any { it.isOtpData() }

    /**
     * Custom fields that are neither the one-time code, the passkey, the key pair nor a URL.
     * A key pair that can't be read stays among them, so that it doesn't disappear.
     */
    fun EntryInfo.otherFields(): List<Field> {
        val hasKeyPair = keyPair() != null
        return customFields.filterNot {
            it.isOTP() || it.isPasskey() || it.extraUrlPosition() != null || (hasKeyPair && it.isKeyPairData())
        }
    }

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
