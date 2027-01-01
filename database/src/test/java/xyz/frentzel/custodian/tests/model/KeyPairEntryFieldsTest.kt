package xyz.frentzel.custodian.tests.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import xyz.frentzel.custodian.database.element.Database
import xyz.frentzel.custodian.database.element.Field
import xyz.frentzel.custodian.database.element.security.ProtectedString
import xyz.frentzel.custodian.database.search.SearchHelper
import xyz.frentzel.custodian.database.search.SearchParameters
import xyz.frentzel.custodian.model.EditorFields.otherFields
import xyz.frentzel.custodian.model.EntryInfo
import xyz.frentzel.custodian.model.KeyPairEntryFields.keyPair
import xyz.frentzel.custodian.model.KeyPairEntryFields.removeKeyPair

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KeyPairEntryFieldsTest {

    private fun fields(type: String?, public: String?, private: String?) = listOf(
        "KEYPAIR_TYPE" to type, "KEYPAIR_PUBLIC" to public, "KEYPAIR_PRIVATE" to private, "Unknown" to "kept"
    ).mapNotNull { (name, value) -> value?.let { Field(name, ProtectedString(false, it)) } }

    private fun entry(type: String?, public: String?, private: String?) =
        EntryInfo().apply { customFields.addAll(fields(type, public, private)) }

    @Test
    fun readsAPairWithVaultsFingerprint() {
        val pair = entry("age", PUBLIC, PRIVATE).keyPair()!!
        assertEquals("age", pair.type)
        assertEquals(PUBLIC, pair.publicKey)
        assertEquals(PRIVATE, String(pair.privateKey))
        // The same value as in Vault's keypair.test.mjs
        assertEquals("SHA256:cVv4wH41KywVLSO0VwcoO5Yj0S7txsSoLV02MDpu+ek", pair.fingerprint())
    }

    @Test
    fun unknownTypeIsAPairWithoutFingerprint() {
        assertEquals("later", entry("later", "x", "y").keyPair()!!.type)
        assertNull(entry("later", "x", "y").keyPair()!!.fingerprint())
        assertNull(entry("age", null, PRIVATE).keyPair()!!.fingerprint())
    }

    @Test
    fun whatIsNoPairStaysAmongTheOtherFields() {
        assertEquals(listOf("Unknown"), entry("age", PUBLIC, PRIVATE).otherFields().map { it.name })
        listOf(entry(null, PUBLIC, PRIVATE), entry("age", PUBLIC, null), entry("age", PUBLIC, ""), entry("<b>", PUBLIC, PRIVATE))
            .forEach {
                assertNull(it.keyPair())
                assertEquals(it.customFields, it.otherFields())
            }
    }

    @Test
    fun removingKeepsTheRest() {
        val info = entry("age", PUBLIC, PRIVATE).apply { removeKeyPair() }
        assertEquals(listOf("Unknown"), info.customFields.map { it.name })
    }

    @Test
    fun searchSkipsIt() {
        val entry = Database().apply { createData("Name", "Root") }.createEntry()!!
        fields("age", PUBLIC, PRIVATE).forEach { entry.putExtraField(it) }
        fun finds(query: String) =
            SearchHelper.searchInEntry(entry, SearchParameters().apply { searchQuery = query })
        assertTrue(finds("kept"))
        listOf("age", PUBLIC, PRIVATE, "SECRET-KEY").forEach { assertFalse(it, finds(it)) }
    }

    private companion object {
        // Made for Vault's tests only
        const val PUBLIC = "age1yuslyumewnzzytdkv6eagvjtgx83lrtkl3yfl7mhc9adn5arny7qyh3a67"
        const val PRIVATE = "AGE-SECRET-KEY-1HM2QATFNXXLPSXC4722KZR4DQZG6ECNKJZ9WM9RQ4DYRS4AAXC5QWJSRX2"
    }
}
