package xyz.frentzel.custodian.tests.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import xyz.frentzel.custodian.database.element.Field
import xyz.frentzel.custodian.database.element.security.ProtectedString
import xyz.frentzel.custodian.model.EditorFields.extraUrls
import xyz.frentzel.custodian.model.EditorFields.otherFields
import xyz.frentzel.custodian.model.EditorFields.otpText
import xyz.frentzel.custodian.model.EditorFields.setOtpText
import xyz.frentzel.custodian.model.EditorFields.setUrls
import xyz.frentzel.custodian.model.EntryInfo
import xyz.frentzel.custodian.otp.OtpEntryFields

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class EditorFieldsTest {

    private fun entry(vararg fields: Pair<String, String>) = EntryInfo().apply {
        title = "Site"
        username = "me"
        fields.forEach { (name, value) -> customFields.add(Field(name, ProtectedString(true, value))) }
    }

    private fun EntryInfo.names() = customFields.map { it.name }

    private fun EntryInfo.secret() = OtpEntryFields.parseFields { name ->
        customFields.lastOrNull { it.name == name }?.protectedValue?.charArrayValue
    }?.getBase32Secret()?.let { String(it) }

    @Test
    fun unchangedTextChangesNothing() {
        listOf(
            entry("otp" to "otpauth://hotp/a:b?secret=JBSWY3DPEHPK3PXP&counter=7"),
            entry("TOTP Seed" to "JBSWY3DPEHPK3PXP", "TOTP Settings" to "30;6"),
            entry("TimeOtp-Secret-Base32" to "JBSWY3DPEHPK3PXP", "TimeOtp-Length" to "8"),
            entry("HmacOtp-Secret" to "12345678901234567890", "HmacOtp-Counter" to "3"),
            entry("otp" to "not a secret")
        ).forEach { info ->
            val before = info.customFields.map { it.name to it.protectedValue.toString() }
            assertTrue(info.setOtpText(info.otpText()))
            assertEquals(before, info.customFields.map { it.name to it.protectedValue.toString() })
        }
    }

    @Test
    fun bareSecretAndLink() {
        entry("TOTP Seed" to "GEZDGNBVGY3TQOJQ").let {
            assertTrue(it.setOtpText("jbsw y3dp-ehpk 3pxp"))
            assertEquals(listOf("otp"), it.names())
            assertEquals("JBSWY3DPEHPK3PXP", it.secret())
        }
        entry().let {
            val link = "otpauth://totp/x:y?secret=JBSWY3DPEHPK3PXP&digits=8"
            assertTrue(it.setOtpText(link))
            assertEquals(link, it.otpText())
            assertEquals(8, it.otpModel?.digits)
        }
    }

    @Test
    fun refusedTextChangesNothing() {
        listOf("no secret!", "otpauth://hotp/a?secret=JBSWY3DPEHPK3PXP&counter=1", "otpauth://totp/a").forEach { text ->
            val info = entry("TOTP Seed" to "GEZDGNBVGY3TQOJQ")
            assertFalse(text, info.setOtpText(text))
            assertEquals(listOf("TOTP Seed"), info.names())
        }
    }

    @Test
    fun blankRemoves() {
        val info = entry("otp" to "otpauth://totp/a?secret=JBSWY3DPEHPK3PXP", "Unknown" to "kept")
        assertTrue(info.setOtpText(""))
        assertEquals(listOf("Unknown"), info.names())
        assertNull(info.otpModel)
    }

    @Test
    fun otherFieldsLeaveOutCodeAndPasskey() {
        val info = entry("otp" to "x", "KPEX_PASSKEY_FLAG_BE" to "1", "KPEX_PASSKEY_LATER" to "1", "Unknown" to "1")
        assertEquals(listOf("Unknown"), info.otherFields().map { it.name })
    }

    @Test
    fun furtherUrls() {
        val info = entry("KP2A_URL_1" to "d", "URL_10" to "b", "KP2A_URL" to "c", "URL_2" to "a", "URL_3" to "",
            "URL" to "x", "MY_URL" to "x", "URL_X" to "x")
        info.url = "main"
        assertEquals(listOf("a", "b", "c", "d"), info.extraUrls())
        assertEquals(listOf("URL", "MY_URL", "URL_X"), info.otherFields().map { it.name })

        // Another main URL leaves the fields as they were read
        val names = info.names()
        info.setUrls("new", info.extraUrls())
        assertEquals("new", info.url)
        assertEquals(names, info.names())

        info.setUrls(" ", listOf("a", " ", "c ", "c"))
        assertEquals("a", info.url)
        assertEquals(listOf("c"), info.extraUrls())
        assertEquals(listOf("URL", "MY_URL", "URL_X", "URL_1"), info.names())
        assertEquals(2, info.appOrigin!!.webOrigins.size)

        info.setUrls("a", emptyList())
        assertEquals(listOf("URL", "MY_URL", "URL_X"), info.names())
    }
}
