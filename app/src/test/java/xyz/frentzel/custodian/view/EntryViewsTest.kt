package xyz.frentzel.custodian.view

import android.content.Context
import android.os.Parcelable
import android.text.method.PasswordTransformationMethod
import android.util.SparseArray
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.database.element.Field
import xyz.frentzel.custodian.database.element.security.ProtectedString
import xyz.frentzel.custodian.model.EditorFields.setOtpText
import xyz.frentzel.custodian.model.EntryInfo
import xyz.frentzel.custodian.model.FieldProtection

/** The entry's form and its read-only page: a passkey is one row, and nothing hidden gets lost */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EntryViewsTest {

    private val context =
        ContextThemeWrapper(ApplicationProvider.getApplicationContext<Context>(), R.style.Theme_Custodian)

    private fun entry() = EntryInfo().apply {
        title = "Example"
        username = "me"
        password = "secret".toCharArray()
        url = "https://example.org"
        notes = "a note"
        customFields.addAll(PASSKEY.map { (name, value) -> Field(name, ProtectedString(true, value)) })
        customFields.add(Field("KP2A_URL", ProtectedString(false, "https://b.example")))
        customFields.add(Field("URL_1", ProtectedString(false, "https://a.example")))
        customFields.add(Field("Recovery", ProtectedString(true, "1234")))
        customFields.add(Field("Empty", ProtectedString(false, "")))
        setOtpText("JBSWY3DPEHPK3PXP")
    }

    /** As read from Vault's export, where the private key isn't protected */
    private fun entryWithKeyPair() = entry().apply {
        customFields.addAll(KEY_PAIR.map { (name, value) -> Field(name, ProtectedString(false, value)) })
    }

    private fun texts(view: View): List<String> = when (view) {
        is TextView -> listOf(view.text.toString(), view.hint?.toString() ?: "")
        is ViewGroup -> (0 until view.childCount).flatMap { texts(view.getChildAt(it)) }
        else -> emptyList()
    }

    private fun assertNoRawFields(view: View) {
        val shown = texts(view)
        PASSKEY.forEach { (name, value) ->
            assertFalse(name, shown.any { it.contains(name) })
            if (name.endsWith("PEM") || name.endsWith("ID"))
                assertFalse("value of $name", shown.any { it.contains(value) })
        }
    }

    @Test
    fun rawPasskeyFieldsAreNeverShown() {
        assertNoRawFields(EntryEditView(context).apply { setEntryInfo(entry()) })
        assertNoRawFields(EntryFieldsView(context).apply { setEntryInfo(entry()) })
    }

    @Test
    fun untouchedFormReturnsTheEntryAsItWas() {
        val entry = entry()
        val form = EntryEditView(context).apply { setEntryInfo(EntryInfo(entry)) }
        val saved = form.getEntryInfo()!!
        assertEquals(entry, saved)
        assertEquals(entry.customFields.map { it.name to it.protectedValue.toString() },
            saved.customFields.map { it.name to it.protectedValue.toString() })
    }

    @Test
    fun furtherUrlsAreRowsWithoutTheirFieldNames() {
        val form = EntryEditView(context).apply { setEntryInfo(entry()) }
        listOf(form, EntryFieldsView(context).apply { setEntryInfo(entry()) }).forEach { view ->
            val shown = texts(view)
            assertTrue(shown.none { it.contains("KP2A") || it.contains("URL_") })
            assertTrue(shown.containsAll(listOf("https://a.example", "https://b.example")))
        }
        val rows = form.findViewById<ViewGroup>(R.id.entry_edit_extra_urls)
        rows.removeViewAt(0)
        form.findViewById<View>(R.id.entry_edit_url_add).performClick()
        (rows.getChildAt(1) as TextEditFieldView).value = "https://c.example".toCharArray()
        form.findViewById<View>(R.id.entry_edit_url_add).performClick()
        val saved = form.getEntryInfo()!!
        assertEquals("https://example.org", saved.url)
        assertEquals(listOf("URL_1" to "https://b.example", "URL_2" to "https://c.example"),
            saved.customFields.filter { "URL" in it.name }.map { it.name to it.protectedValue.toString() })
    }

    @Test
    fun deletedPasskeyLeavesNothingAndKeepsTheRest() {
        val form = EntryEditView(context).apply { setEntryInfo(entry()) }
        assertEquals(View.VISIBLE, form.findViewById<View>(R.id.entry_edit_passkey).visibility)
        form.deletePasskey()
        assertEquals(View.GONE, form.findViewById<View>(R.id.entry_edit_passkey).visibility)
        val names = form.getEntryInfo()!!.customFields.map { it.name }
        assertTrue(names.none { it.startsWith("KPEX_") })
        assertTrue(names.containsAll(listOf("Recovery", "Empty", "otp")))
    }

    private fun textViews(view: View): List<TextView> = when (view) {
        is TextView -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { textViews(view.getChildAt(it)) }
        else -> emptyList()
    }

    @Test
    fun keyPairIsShownWithItsPrivateKeyHidden() {
        val form = EntryEditView(context).apply { setEntryInfo(entryWithKeyPair()) }
        val page = EntryFieldsView(context).apply { setEntryInfo(entryWithKeyPair()) }
        listOf(form, page).forEach { view ->
            val shown = texts(view)
            assertTrue(shown.none { it.contains("KEYPAIR_") })
            assertTrue(shown.containsAll(listOf(context.getString(R.string.key_pair_age), KEY_PAIR["KEYPAIR_PUBLIC"],
                "SHA256:cVv4wH41KywVLSO0VwcoO5Yj0S7txsSoLV02MDpu+ek")))
        }
        val private = KEY_PAIR["KEYPAIR_PRIVATE"]!!
        assertTrue(texts(form).none { it.contains(private) })
        val hidden = textViews(page).single { it.text.toString() == private }
        assertTrue(hidden.transformationMethod is PasswordTransformationMethod)
        assertFalse(hidden.isTextSelectable)

        var asked: FieldProtection? = null
        page.onChangeFieldProtectionClickListener = { asked = it }
        hidden.performClick()
        assertTrue(asked!!.needUserVerificationToReveal && asked.field.protectedValue.isProtected)
        page.setFieldProtection(asked.apply { isRevealed = true })
        assertNull(hidden.transformationMethod)
    }

    @Test
    fun longPublicKeyIsCutButCopiedWhole() {
        val long = "age1pq1" + "q".repeat(1952)
        val page = EntryFieldsView(context).apply {
            setEntryInfo(entryWithKeyPair().apply {
                customFields.single { it.name == "KEYPAIR_PUBLIC" }.protectedValue = ProtectedString(false, long)
            })
        }
        val view = textViews(page).single { it.text.toString() == long }
        assertEquals(TextFieldView.PUBLIC_KEY_LINES, view.maxLines)
        var copied: FieldProtection? = null
        page.onCopyActionClickListener = { copied = it }
        (view.parent as TextFieldView).getCopyButtonView()!!.performClick()
        assertEquals(long, copied!!.field.protectedValue.toString())
    }

    @Test
    fun keyPairStaysUnlessItIsDeleted() {
        fun fields(entry: EntryInfo) = entry.customFields.map { it.name to it.protectedValue.toString() }
        val before = EntryEditView(context).apply { id = 1; setEntryInfo(entryWithKeyPair()) }
        val state = SparseArray<Parcelable>().also { before.saveHierarchyState(it) }
        val form = EntryEditView(context).apply { id = 1; restoreHierarchyState(state) }
        assertEquals(fields(entryWithKeyPair()), fields(form.getEntryInfo()!!))

        assertEquals(View.VISIBLE, form.findViewById<View>(R.id.entry_edit_key_pair).visibility)
        form.deleteKeyPair()
        assertEquals(View.GONE, form.findViewById<View>(R.id.entry_edit_key_pair).visibility)
        assertEquals(fields(entry()), fields(form.getEntryInfo()!!))
    }

    @Test
    fun rotationKeepsHiddenFieldsAndHalfTypedCode() {
        val before = EntryEditView(context).apply {
            id = 1
            setEntryInfo(entry())
            findViewById<TextEditFieldView>(R.id.entry_edit_title).value = "New".toCharArray()
            findViewById<TextEditFieldView>(R.id.entry_edit_otp).value = "not a code!".toCharArray()
        }
        val state = SparseArray<Parcelable>().also { before.saveHierarchyState(it) }
        val after = EntryEditView(context).apply { id = 1; restoreHierarchyState(state) }

        val otp = after.findViewById<TextEditFieldView>(R.id.entry_edit_otp)
        assertEquals("not a code!", String(otp.value))
        // Refused, not saved without its code
        assertNull(after.getEntryInfo())
        otp.value = "".toCharArray()
        val saved = after.getEntryInfo()
        assertNotNull(saved)
        assertEquals("New", saved!!.title)
        assertEquals(PASSKEY.keys, saved.customFields.map { it.name }.filter { it.startsWith("KPEX_") }.toSet())
        assertTrue(saved.customFields.none { it.name == "otp" })
    }

    private companion object {
        // Made for Vault's tests only
        val KEY_PAIR = mapOf(
            "KEYPAIR_TYPE" to "age",
            "KEYPAIR_PUBLIC" to "age1yuslyumewnzzytdkv6eagvjtgx83lrtkl3yfl7mhc9adn5arny7qyh3a67",
            "KEYPAIR_PRIVATE" to "AGE-SECRET-KEY-1HM2QATFNXXLPSXC4722KZR4DQZG6ECNKJZ9WM9RQ4DYRS4AAXC5QWJSRX2"
        )
        val PASSKEY = mapOf(
            "KPEX_PASSKEY_USERNAME" to "me@example.org",
            "KPEX_PASSKEY_PRIVATE_KEY_PEM" to "-----BEGIN PRIVATE KEY-----AAAA",
            "KPEX_PASSKEY_CREDENTIAL_ID" to "credential-id",
            "KPEX_PASSKEY_USER_HANDLE" to "user-handle",
            "KPEX_PASSKEY_RELYING_PARTY" to "example.org",
            "KPEX_PASSKEY_FLAG_BE" to "1",
            "KPEX_PASSKEY_FLAG_BS" to "1"
        )
    }
}
