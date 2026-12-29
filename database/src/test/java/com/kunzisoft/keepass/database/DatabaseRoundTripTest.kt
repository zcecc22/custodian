package com.kunzisoft.keepass.database

import com.kunzisoft.keepass.database.crypto.EncryptionAlgorithm
import com.kunzisoft.keepass.database.crypto.kdf.Argon2Kdf
import com.kunzisoft.keepass.database.crypto.kdf.KdfEngine
import com.kunzisoft.keepass.database.crypto.kdf.KdfFactory
import com.kunzisoft.keepass.database.crypto.kdf.Limits
import com.kunzisoft.keepass.database.element.Database
import com.kunzisoft.keepass.database.element.DateInstant.Companion.fromISO8601Format
import com.kunzisoft.keepass.database.element.DateInstant.Companion.toISO8601Format
import com.kunzisoft.keepass.database.element.Entry
import com.kunzisoft.keepass.database.element.Field
import com.kunzisoft.keepass.database.element.Group
import com.kunzisoft.keepass.database.element.MasterCredential
import com.kunzisoft.keepass.database.element.database.DatabaseKDB
import com.kunzisoft.keepass.database.element.security.ProtectedString
import com.kunzisoft.keepass.database.exception.InvalidCredentialsDatabaseException
import com.kunzisoft.keepass.database.exception.KDFMemoryDatabaseException
import com.kunzisoft.keepass.database.file.output.DatabaseOutputKDB
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

/**
 * What a database holds must survive a save and a reopen, in each file format
 * and with each cipher and key derivation.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DatabaseRoundTripTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val limits = Limits(isMemorySufficient = { _, _ -> true }, parallelism = 4)

    private fun credential(password: String = PASSWORD) = MasterCredential(password.toCharArray())

    private fun open(bytes: ByteArray, password: String = PASSWORD, limits: Limits = this.limits): Database {
        return Database().apply {
            loadData(
                databaseStream = bytes.inputStream(),
                masterCredential = credential(password),
                challengeResponseRetriever = { _, _ -> throw AssertionError("No hardware key") },
                readOnly = false,
                allowUserVerification = false,
                cacheDirectory = folder.root,
                limits = limits,
                fixDuplicateUUID = false,
                progressTaskUpdater = null
            )
        }
    }

    private fun Database.save(limits: Limits = this@DatabaseRoundTripTest.limits): ByteArray {
        val output = ByteArrayOutputStream()
        saveData(
            cacheFile = folder.newFile(),
            databaseOutputStream = { output },
            masterCredential = credential(),
            challengeResponseRetriever = { _, _ -> throw AssertionError("No hardware key") },
            limits = limits
        )
        return output.toByteArray()
    }

    private fun Group.entry(title: String): Entry = getChildEntries().first { it.title == title }

    private fun Group.group(title: String): Group = getChildGroups().first { it.title == title }

    private fun Entry.field(name: String): Field = getExtraFields().first { it.name == name }

    private fun newDatabase(kdf: KdfEngine, algorithm: EncryptionAlgorithm): Database {
        return Database().apply {
            createData("Name", "Root", null)
            kdfEngine = kdf
            encryptionAlgorithm = algorithm
            val group = createGroup()!!.apply { title = "Group é" }
            addGroupTo(group, rootGroup!!)
            val entry = createEntry()!!.apply {
                title = "Title <&>"
                username = "me"
                password = "pässword 密码".toCharArray()
                url = "https://example.com/?a=1&b=2"
                notes = "line1\nline2"
                foregroundColor = 0xFF123456.toInt()
                backgroundColor = 0xFFABCDEF.toInt()
                putExtraField(Field("KPEX_PASSKEY_USERNAME", ProtectedString(false, "passkey user")))
                putExtraField(Field("KPEX_PASSKEY_PRIVATE_KEY_PEM", ProtectedString(true, "private key")))
                putExtraField(Field("KPEX_PASSKEY_CREDENTIAL_ID", ProtectedString(true, "credential id")))
            }
            addEntryTo(entry, group)
            entry.creationTime = CREATED.fromISO8601Format()
            entry.lastModificationTime = MODIFIED.fromISO8601Format()
            entry.expires = true
            entry.expiryTime = EXPIRES.fromISO8601Format()
            updateEntry(entry)
        }
    }

    private fun check(database: Database) {
        val entry = database.rootGroup!!.group("Group é").entry("Title <&>")
        assertEquals("Name", database.name)
        assertEquals("me", entry.username)
        assertEquals("pässword 密码", String(entry.password))
        assertEquals("https://example.com/?a=1&b=2", entry.url)
        assertEquals("line1\nline2", entry.notes)
        assertEquals(0xFF123456.toInt(), entry.foregroundColor)
        assertEquals(0xFFABCDEF.toInt(), entry.backgroundColor)
        assertEquals("passkey user", entry.field("KPEX_PASSKEY_USERNAME").protectedValue.toString())
        assertEquals("private key", entry.field("KPEX_PASSKEY_PRIVATE_KEY_PEM").protectedValue.toString())
        assertTrue(entry.field("KPEX_PASSKEY_PRIVATE_KEY_PEM").protectedValue.isProtected)
        assertEquals("credential id", entry.field("KPEX_PASSKEY_CREDENTIAL_ID").protectedValue.toString())
        assertEquals(CREATED, entry.creationTime.toISO8601Format())
        assertEquals(MODIFIED, entry.lastModificationTime.toISO8601Format())
        assertTrue(entry.expires)
        assertEquals(EXPIRES, entry.expiryTime.toISO8601Format())
    }

    private fun roundTrip(kdf: KdfEngine, version: String) {
        EncryptionAlgorithm.entries.forEach { algorithm ->
            val first = newDatabase(kdf, algorithm).save()
            val reopened = open(first)
            check(reopened)
            assertEquals(algorithm, reopened.encryptionAlgorithm)
            assertEquals(kdf.uuid, reopened.kdfEngine?.uuid)
            assertTrue(reopened.version, reopened.version.contains(version))
            // Edit and save a file that was opened, not created
            reopened.rootGroup!!.group("Group é").entry("Title <&>").let {
                it.username = "changed"
                reopened.updateEntry(it)
            }
            val edited = open(reopened.save()).rootGroup!!.group("Group é").entry("Title <&>")
            assertEquals("changed", edited.username)
            assertEquals("pässword 密码", String(edited.password))
        }
    }

    private fun argon2(type: Argon2Kdf.Type) = Argon2Kdf(type).apply {
        setKeyRounds(2uL)
        setMemoryUsage(1024uL * 1024uL)
        setParallelism(2)
    }

    @Test
    fun kdbx3WithAesKdf() = roundTrip(KdfFactory.aesKdf, "3.1")

    @Test
    fun kdbx4WithArgon2d() = roundTrip(argon2(Argon2Kdf.Type.ARGON2_D), "4")

    @Test
    fun kdbx4WithArgon2id() = roundTrip(argon2(Argon2Kdf.Type.ARGON2_ID), "4")

    @Test
    fun wrongPasswordIsRefused() {
        val bytes = newDatabase(argon2(Argon2Kdf.Type.ARGON2_ID), EncryptionAlgorithm.AESRijndael).save()
        assertThrows(InvalidCredentialsDatabaseException::class.java) { open(bytes, "wrong") }
    }

    @Test
    fun tooMuchArgon2MemoryIsRefused() {
        val bytes = newDatabase(argon2(Argon2Kdf.Type.ARGON2_ID), EncryptionAlgorithm.AESRijndael).save()
        val small = Limits(isMemorySufficient = { wanted, _ -> wanted < 1024uL }, parallelism = 4)
        assertThrows(KDFMemoryDatabaseException::class.java) { open(bytes, limits = small) }
    }

    @Test
    fun kdb() {
        val source = DatabaseKDB()
        val group = source.createGroup().apply {
            nodeId = source.newGroupId()
            title = "Group"
        }
        source.addGroupTo(group, source.rootGroup)
        val entry = source.createEntry().apply {
            nodeId = source.newEntryId()
            title = "Title"
            username = "me"
            password = "password".toCharArray()
            url = "https://example.com"
            notes = "notes"
        }
        source.addEntryTo(entry, group)
        entry.creationTime = CREATED.fromISO8601Format()
        val output = ByteArrayOutputStream()
        DatabaseOutputKDB(source).writeDatabase(output) { source.deriveMasterKey(credential()) }

        val reopened = open(output.toByteArray())
        val again = open(reopened.save())
        listOf(reopened, again).forEach { database ->
            val read = database.rootGroup!!.group("Group").entry("Title")
            assertEquals("me", read.username)
            assertEquals("password", String(read.password))
            assertEquals("https://example.com", read.url)
            assertEquals("notes", read.notes)
            assertEquals(CREATED, read.creationTime.toISO8601Format())
        }
    }

    /**
     * vault-export.kdbx is written by Vault's own exporter (KDBX 4.0, AES-KDF, 1000 rounds).
     */
    @Test
    fun vaultExport() {
        val bytes = javaClass.getResourceAsStream("/vault-export.kdbx")!!.readBytes()
        val database = open(bytes, "correct horse battery staple")
        listOf(database, open(database.save())).forEach {
            val root = it.rootGroup!!
            assertEquals("Vault", root.title)
            assertEquals("1234", String(root.entry("bank").password))
            val entry = root.group("email").entry("example")
            assertEquals("me", entry.username)
            assertEquals("p<&>\"1é", String(entry.password))
            assertEquals("https://mail.example.com/", entry.url)
            assertEquals("line1\nline2", entry.notes)
            assertTrue(entry.field("otp").protectedValue.toString().contains("secret=JBSWY3DPEHPK3PXP"))
            assertEquals("2026-11-20T10:11:12Z", entry.lastModificationTime.toISO8601Format())
        }
    }

    companion object {
        private const val PASSWORD = "correct horse é"
        private const val CREATED = "2001-02-03T04:05:06Z"
        private const val MODIFIED = "2024-02-29T23:59:58Z"
        private const val EXPIRES = "2031-12-31T00:00:01Z"
    }
}
