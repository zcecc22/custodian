package xyz.frentzel.custodian.view

import android.content.Context
import android.os.Parcelable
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
