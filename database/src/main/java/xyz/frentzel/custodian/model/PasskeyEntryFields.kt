package xyz.frentzel.custodian.model

import xyz.frentzel.custodian.database.element.Field
import xyz.frentzel.custodian.database.element.Tag
import xyz.frentzel.custodian.database.element.Tags
import xyz.frentzel.custodian.database.element.security.ProtectedString
import xyz.frentzel.custodian.database.element.security.ProtectedString.Companion.toBooleanCompat
import xyz.frentzel.custodian.database.element.security.ProtectedString.Companion.toFieldValue

object PasskeyEntryFields {

    // field names from KeypassXC are used, all with this prefix
    private const val FIELD_PREFIX = "KPEX_PASSKEY_"
    const val FIELD_USERNAME = "KPEX_PASSKEY_USERNAME"

    const val FIELD_PRIVATE_KEY = "KPEX_PASSKEY_PRIVATE_KEY_PEM"
    const val FIELD_CREDENTIAL_ID = "KPEX_PASSKEY_CREDENTIAL_ID"
    const val FIELD_USER_HANDLE = "KPEX_PASSKEY_USER_HANDLE"
    const val FIELD_RELYING_PARTY = "KPEX_PASSKEY_RELYING_PARTY"
    const val FIELD_FLAG_BE = "KPEX_PASSKEY_FLAG_BE"
    const val FIELD_FLAG_BS = "KPEX_PASSKEY_FLAG_BS"
    const val FIELD_PRF = "KPEX_PASSKEY_PRF"

    const val PASSKEY_FIELD = "Passkey"
    const val PASSKEY_TAG = "Passkey"

    /**
     * Parse fields of an entry to retrieve a Passkey
     */
    fun parseFields(getField: (id: String) -> CharArray?): Passkey? {
        val usernameField = getField(FIELD_USERNAME)
        val privateKeyField = getField(FIELD_PRIVATE_KEY)
        val credentialIdField = getField(FIELD_CREDENTIAL_ID)
        val userHandleField = getField(FIELD_USER_HANDLE)
        val relyingPartyField = getField(FIELD_RELYING_PARTY)
        // Optional fields
        val backupEligibilityField = getField(FIELD_FLAG_BE)?.let { String(it).toBooleanCompat() }
        val backupStateField = getField(FIELD_FLAG_BS)?.let { String(it).toBooleanCompat() }
        val prfField = getField(FIELD_PRF)

        if (usernameField == null
            || privateKeyField == null
            || credentialIdField == null
            || userHandleField == null
            || relyingPartyField == null)
            return null
        return Passkey(
            username = String(usernameField),
            privateKeyPem = privateKeyField,
            credentialId = String(credentialIdField),
            userHandle = String(userHandleField),
            relyingParty = String(relyingPartyField),
            backupEligibility = backupEligibilityField,
            backupState = backupStateField,
            prfSecret = prfField
        )
    }

    fun EntryInfo.containsPasskey(): Boolean {
        return customFields.any { it.isPasskeyData() }
    }

    /**
     * As [containsPasskey], or the generated field that stands for the passkey
     */
    fun EntryInfo.containsPasskeyField(): Boolean {
        return customFields.any { it.isPasskey() }
    }

    /**
     * Remove the passkey from an entry: its fields, its tag and the object they were read into
     */
    fun EntryInfo.removePasskey() {
        customFields.removeAll { it.isPasskey() }
        tags = Tags(tags).apply { remove(Tag(PASSKEY_TAG)) }
        passkey = null
    }

    /**
     * Set a passkey in an entry,
     * return true if data has been overwritten
     */
    fun EntryInfo.setPasskey(passkey: Passkey?, addTag: Boolean = true): Boolean {
        var overwrite = false
        if (passkey != null) {
            if (containsPasskey())
                overwrite = true
            // Nothing of a replaced passkey may stay, such as a PRF secret the new one doesn't have
            customFields.removeAll { it.isPasskey() }
            this.passkey = passkey
            if (addTag)
                tags.put(PASSKEY_TAG)
            if (this.username.isEmpty())
                this.username = passkey.username
            addOrReplaceField(
                Field(
                    FIELD_USERNAME,
                    ProtectedString(enableProtection = false, passkey.username)
                )
            )
            addOrReplaceField(
                Field(
                    FIELD_PRIVATE_KEY,
                    ProtectedString(enableProtection = true, passkey.privateKeyPem)
                )
            )
            addOrReplaceField(
                Field(
                    FIELD_CREDENTIAL_ID,
                    ProtectedString(enableProtection = true, passkey.credentialId)
                )
            )
            addOrReplaceField(
                Field(
                    FIELD_USER_HANDLE,
                    ProtectedString(enableProtection = true, passkey.userHandle)
                )
            )
            addOrReplaceField(
                Field(
                    FIELD_RELYING_PARTY,
                    ProtectedString(enableProtection = false, passkey.relyingParty)
                )
            )
            passkey.backupEligibility?.let { backupEligibility ->
                addOrReplaceField(
                    Field(
                        FIELD_FLAG_BE,
                        ProtectedString(enableProtection = false,
                            backupEligibility.toFieldValue())
                    )
                )
            }
            passkey.backupState?.let { backupState ->
                addOrReplaceField(
                    Field(
                        FIELD_FLAG_BS,
                        ProtectedString(enableProtection = false,
                            backupState.toFieldValue())
                    )
                )
            }
            passkey.prfSecret?.let { prfSecret ->
                addOrReplaceField(
                    Field(
                        FIELD_PRF,
                        ProtectedString(enableProtection = true, prfSecret)
                    )
                )
            }
        }
        return overwrite
    }

    /**
     * Build new generated fields in a new list from [fieldsToParse] in parameter,
     * Remove parameters fields use to generate auto fields
     */
    fun generateAutoFields(fieldsToParse: List<Field>): MutableList<Field> {
        // Remove parameter fields
        val newCustomFields = fieldsToParse.filterNot { it.isPasskeyData() }.toMutableList()
        // Empty auto generated Passkey field
        if (fieldsToParse.any { it.isPasskeyData() })
            newCustomFields.add(
                Field(
                    name = PASSKEY_FIELD,
                    value = ProtectedString(enableProtection = false)
                )
            )
        return newCustomFields
    }

    /**
     * Detect if the current field is stored passkey data, also a kind that a later KeePassXC adds
     */
    fun Field.isPasskeyData(): Boolean {
        return name.startsWith(FIELD_PREFIX)
    }

    /**
     * Detect if the current field is stored passkey data or the generated field that stands for it
     */
    fun Field.isPasskey(): Boolean {
        return isPasskeyData() || name == PASSKEY_FIELD
    }

    /**
     * Detect if the current field is a Passkey credential id
     */
    fun Field.isCredentialId(): Boolean {
        return name == FIELD_CREDENTIAL_ID
    }

    /**
     * Detect if the current field is a Passkey relying party
     */
    fun Field.isRelyingParty(): Boolean {
        return name == FIELD_RELYING_PARTY
    }
}