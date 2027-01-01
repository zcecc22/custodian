package xyz.frentzel.custodian.database

import xyz.frentzel.custodian.utils.UUIDUtils.asHexString
import xyz.frentzel.custodian.database.element.Attachment
import xyz.frentzel.custodian.database.element.CustomData
import xyz.frentzel.custodian.database.element.CustomDataItem
import xyz.frentzel.custodian.database.element.Tags
import xyz.frentzel.custodian.database.element.icon.IconImage
import xyz.frentzel.custodian.model.DatabaseInfo
import xyz.frentzel.custodian.model.EditorFields.extraUrls
import xyz.frentzel.custodian.model.EditorFields.setOtpText
import xyz.frentzel.custodian.model.EditorFields.setUrls
import xyz.frentzel.custodian.model.EntryInfo
import xyz.frentzel.custodian.model.KeyPairEntryFields.keyPair
import xyz.frentzel.custodian.model.KeyPairEntryFields.removeKeyPair
import xyz.frentzel.custodian.model.Passkey
import xyz.frentzel.custodian.model.PasskeyEntryFields.removePasskey
import xyz.frentzel.custodian.model.PasskeyEntryFields.setPasskey
import xyz.frentzel.custodian.database.crypto.EncryptionAlgorithm
import xyz.frentzel.custodian.database.crypto.kdf.Argon2Kdf
import xyz.frentzel.custodian.database.crypto.kdf.KdfEngine
import xyz.frentzel.custodian.database.crypto.kdf.KdfFactory
import xyz.frentzel.custodian.database.crypto.kdf.Limits
import xyz.frentzel.custodian.database.element.Database
import xyz.frentzel.custodian.database.element.DateInstant.Companion.fromISO8601Format
import xyz.frentzel.custodian.database.element.DateInstant.Companion.toISO8601Format
import xyz.frentzel.custodian.database.element.Entry
import xyz.frentzel.custodian.database.element.Field
import xyz.frentzel.custodian.database.element.Group
import xyz.frentzel.custodian.database.element.MasterCredential
import xyz.frentzel.custodian.database.element.security.ProtectedString
import xyz.frentzel.custodian.database.exception.DatabaseOutputException
import xyz.frentzel.custodian.database.exception.EmptyKeyDatabaseException
import xyz.frentzel.custodian.database.exception.InvalidCredentialsDatabaseException
import xyz.frentzel.custodian.database.exception.KDFMemoryDatabaseException
import xyz.frentzel.custodian.database.exception.SignatureDatabaseException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.UUID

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

    private fun open(bytes: ByteArray, password: String = PASSWORD, limits: Limits = this.limits): DatabaseInfo {
        return DatabaseInfo().apply {
            loadData(
                databaseStream = bytes.inputStream(),
                masterCredential = credential(password),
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
            limits = limits
        )
        return output.toByteArray()
    }

    private fun Group.entry(title: String): Entry = getChildEntries().first { it.title == title }

    private fun Group.group(title: String): Group = getChildGroups().first { it.title == title }

    private fun Entry.field(name: String): Field = getExtraFields().first { it.name == name }

    private fun newDatabase(kdf: KdfEngine, algorithm: EncryptionAlgorithm): DatabaseInfo {
        return DatabaseInfo().apply {
            createData("Name", "Root")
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
    fun keePass1FileIsRefused() {
        // The two signatures of a .kdb file
        val bytes = byteArrayOf(0x03, 0xD9.toByte(), 0xA2.toByte(), 0x9A.toByte(), 0x65, 0xFB.toByte(), 0x4B, 0xB5.toByte())
        assertThrows(SignatureDatabaseException::class.java) { open(bytes.copyOf(124)) }
    }

    /**
     * vault-export.kdbx is written by Vault's own exporter (KDBX 4.0, AES-KDF, 1000 rounds).
     */
    @Test
    fun vaultExport() {
        val bytes = javaClass.getResourceAsStream("/vault-export.kdbx")!!.readBytes()
        val database = open(bytes, "correct horse battery staple")
        listOf(database, open(database.save())).forEach {
            // Vault reads KDBX 4 only, so it must not be saved as 3.1
            assertTrue(it.version, it.version.contains("KDBX4"))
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

    /**
     * vault-passkey-export.kdbx is written by Vault's exporter. Vault's tests have the other direction:
     * custodian-export.kdbx is what [entryWithEverything] saves with AES-KDF.
     */
    @Test
    fun vaultPasskeyExport() {
        val bytes = javaClass.getResourceAsStream("/vault-passkey-export.kdbx")!!.readBytes()
        val database = open(bytes, "correct horse battery staple")
        val passkey = database.getEntryInfoFrom(database.rootGroup!!.group("web").entry("example")).passkey!!
        assertEquals("example.com", passkey.relyingParty)
        assertEquals("me", passkey.username)
        assertEquals("Y3JlZA", passkey.credentialId)
        assertEquals("dXNlcg", passkey.userHandle)
        assertEquals("-----BEGIN PRIVATE KEY-----\nMIGHAgEA\nxyz\n-----END PRIVATE KEY-----\n", String(passkey.privateKeyPem))
        assertEquals(true, passkey.backupEligibility)
        assertEquals("cHJm", String(passkey.prfSecret!!))
    }

    /** vault-keypair-export.kdbx is written by Vault's exporter, with the keys of its own tests */
    @Test
    fun vaultKeyPairExport() {
        val bytes = javaClass.getResourceAsStream("/vault-keypair-export.kdbx")!!.readBytes()
        val database = open(bytes, "correct horse battery staple")
        fun DatabaseInfo.pair(title: String) = getEntryInfoFrom(rootGroup!!.group("keys").entry(title)).keyPair()
        listOf(database, open(database.save()), open(database.copyForVault())).forEach {
            val classic = it.pair("classic")!!
            assertEquals("age", classic.type)
            assertEquals("SHA256:cVv4wH41KywVLSO0VwcoO5Yj0S7txsSoLV02MDpu+ek", classic.fingerprint())
            assertEquals("AGE-SECRET-KEY-1HM2QATFNXXLPSXC4722KZR4DQZG6ECNKJZ9WM9RQ4DYRS4AAXC5QWJSRX2", String(classic.privateKey))
            val pq = it.pair("pq")!!
            assertEquals("age-pq", pq.type)
            assertEquals(1959, pq.publicKey.length)
            assertEquals("SHA256:NOkc7t+QL3P541GB9a8uL3SOKb9uWLdDrfBa5DrG8ms", pq.fingerprint())
        }
    }

    @Test
    fun deletedKeyPairIsGoneAfterSaving() {
        val pair = listOf("KEYPAIR_TYPE" to "age", "KEYPAIR_PUBLIC" to "age1x", "KEYPAIR_PRIVATE" to "AGE-SECRET-KEY-1X")
        val with = edit(entryWithEverything(KdfFactory.aesKdf)) {
            pair.forEach { (name, value) -> customFields.add(Field(name, ProtectedString(true, value))) }
        }
        pair.forEach { (name, value) -> assertEquals(value, with.everything().field(name).protectedValue.toString()) }
        val before = with.everything().fields()
        val after = edit(with.save()) { removeKeyPair() }.everything().fields()
        assertEquals(before - pair.map { it.first }.toSet(), after)
    }

    private fun entryWithEverything(kdf: KdfEngine): ByteArray {
        val database = newDatabase(kdf, EncryptionAlgorithm.AESRijndael)
        val entry = database.rootGroup!!.group("Group é").entry("Title <&>")
        passkeyFields.forEach { (name, value) -> entry.putExtraField(Field(name, ProtectedString(true, value))) }
        entry.putExtraField(Field("otp", ProtectedString(true, OTP)))
        entry.putExtraField(Field("Empty", ProtectedString(false, "")))
        entry.putExtraField(Field("Unknown", ProtectedString(true, "kept")))
        database.enableTemplates(true, "Templates")
        val template = database.rootGroup!!.group("Templates").getChildEntries().first().nodeId.id as UUID
        entry.putExtraField(Field("_etm_template_uuid", ProtectedString(false, template.asHexString()!!)))
        entry.tags = Tags("Passkey;OTP;mine")
        entry.icon = IconImage(database.getStandardIcon(5))
        entry.customData = CustomData().apply { put(CustomDataItem("key", "value")) }
        val binary = database.buildNewBinaryAttachment()!!
        binary.getGzipOutputDataStream(database.binaryCache).use { it.write("attached".toByteArray()) }
        entry.putAttachment(Attachment("a.txt", binary), database.attachmentPool)
        database.updateEntry(entry)
        return database.save()
    }

    /** Opens the entry like the editor does, applies [change] and saves the database. */
    private fun edit(bytes: ByteArray, change: EntryInfo.() -> Unit): DatabaseInfo {
        val database = open(bytes)
        val entry = database.rootGroup!!.group("Group é").entry("Title <&>")
        val info = database.getEntryInfoFrom(entry, raw = true).apply(change)
        database.updateEntry(database.updateEntry(Entry(entry), info))
        return open(database.save())
    }

    private fun DatabaseInfo.everything() = rootGroup!!.group("Group é").entry("Title <&>")

    private fun Entry.fields() = getExtraFields()
        .associate { it.name to (it.protectedValue.toString() to it.protectedValue.isProtected) }

    @Test
    fun editingKeepsWhatTheEditorDoesNotShow() {
        listOf(KdfFactory.aesKdf, argon2(Argon2Kdf.Type.ARGON2_ID)).forEach { kdf ->
            val bytes = entryWithEverything(kdf)
            val before = open(bytes).everything()
            val database = edit(bytes) { notes = "edited" }
            val after = database.everything()
            assertEquals("edited", after.notes)
            assertEquals(before.fields(), after.fields())
            passkeyFields.forEach { (name, value) -> assertEquals(value, after.field(name).protectedValue.toString()) }
            assertTrue("_etm_template_uuid" in after.fields())
            assertEquals("", after.field("Empty").protectedValue.toString())
            assertEquals(before.tags, after.tags)
            assertEquals(5, after.icon.standard.id)
            assertEquals("value", after.customData.get("key")?.value)
            assertEquals(EXPIRES, after.expiryTime.toISO8601Format())
            val attachment = after.getAttachments(database.attachmentPool).single()
            assertEquals("a.txt", attachment.name)
            assertEquals("attached", attachment.binaryData.getUnGzipInputDataStream(database.binaryCache)
                .use { String(it.readBytes()) })
        }
    }

    @Test
    fun deletedPasskeyIsGoneAfterSaving() {
        val after = edit(entryWithEverything(argon2(Argon2Kdf.Type.ARGON2_ID))) { removePasskey() }.everything()
        assertTrue(after.fields().keys.none { it.startsWith("KPEX_PASSKEY") })
        assertTrue(after.fields().keys.containsAll(listOf("otp", "Unknown", "Empty")))
        assertEquals(Tags("OTP;mine"), after.tags)
    }

    @Test
    fun replacedPasskeyLeavesNothingBehind() {
        val new = Passkey("new", "pem".toCharArray(), "id", "handle", "new.example", true, null)
        val after = edit(entryWithEverything(argon2(Argon2Kdf.Type.ARGON2_ID))) {
            assertTrue(setPasskey(new))
        }.everything()
        assertEquals("new.example", after.field("KPEX_PASSKEY_RELYING_PARTY").protectedValue.toString())
        assertTrue("KPEX_PASSKEY_PRF" !in after.fields())
        assertTrue("KPEX_PASSKEY_FLAG_BS" !in after.fields())
    }

    @Test
    fun removedOneTimeCodeIsGoneAfterSaving() {
        val after = edit(entryWithEverything(argon2(Argon2Kdf.Type.ARGON2_ID))) { assertTrue(setOtpText(" ")) }.everything()
        assertTrue("otp" !in after.fields())
        assertEquals(passkeyFields.keys, after.fields().keys.filter { it.startsWith("KPEX_") }.toSet())
    }

    @Test
    fun furtherUrlsSurviveASave() {
        listOf(KdfFactory.aesKdf, argon2(Argon2Kdf.Type.ARGON2_ID)).forEach { kdf ->
            val urls = listOf("https://a.example/?x=1&y=<é>", "https://b.example")
            val database = edit(entryWithEverything(kdf)) { setUrls("https://main.example", urls) }
            val entry = database.everything()
            assertEquals("https://main.example", entry.url)
            assertEquals(urls, database.getEntryInfoFrom(entry).extraUrls())
            assertEquals(urls, listOf("URL_1", "URL_2").map { entry.field(it).protectedValue.toString() })
        }
    }

    private fun Database.copyForVault(): ByteArray {
        val output = ByteArrayOutputStream()
        withVaultSettings {
            saveData(folder.newFile(), { output }, null, limits)
        }
        return output.toByteArray()
    }

    /** Whatever the database uses, Vault gets the one kind of file that it reads */
    @Test
    fun copyForVaultFitsVault() {
        listOf(argon2(Argon2Kdf.Type.ARGON2_ID), KdfFactory.aesKdf).forEach { kdf ->
            val database = open(newDatabase(kdf, EncryptionAlgorithm.ChaCha20).save())
            val version = database.version
            val settingsChanged = database.kdfEngine!!.getKeyRounds()

            val copy = open(database.copyForVault())
            check(copy)
            assertTrue(copy.version, copy.version.contains("KDBX4"))
            assertEquals(EncryptionAlgorithm.AESRijndael, copy.encryptionAlgorithm)
            assertEquals(KdfFactory.aesKdf.uuid, copy.kdfEngine!!.uuid)

            // The open database goes on as before
            assertEquals(version, database.version)
            assertEquals(EncryptionAlgorithm.ChaCha20, database.encryptionAlgorithm)
            val output = ByteArrayOutputStream()
            database.saveData(folder.newFile(), { output }, null, limits)
            val again = open(output.toByteArray())
            check(again)
            assertEquals(version, again.version)
            assertEquals(EncryptionAlgorithm.ChaCha20, again.encryptionAlgorithm)
            assertEquals(kdf.uuid, again.kdfEngine!!.uuid)
            assertEquals(settingsChanged, again.kdfEngine!!.getKeyRounds())
        }
    }

    @Test
    fun copyForVaultLeavesTheTemplatesOut() {
        fun titles(group: Group): List<String> = group.getChildEntries().map { it.title } +
                group.getChildGroups().flatMap { listOf(it.title) + titles(it) }
        listOf(true, false).forEach { groupIsNamed ->
            val database = newDatabase(KdfFactory.aesKdf, EncryptionAlgorithm.AESRijndael)
            database.enableTemplates(true, "Templates")
            // Made from a template, but not one
            val template = database.rootGroup!!.group("Templates").getChildEntries().first().nodeId.id as UUID
            database.rootGroup!!.group("Group é").entry("Title <&>")
                .putExtraField(Field("_etm_template_uuid", ProtectedString(false, template.asHexString()!!)))
            if (!groupIsNamed) database.enableTemplates(false, "Templates")
            val before = titles(database.rootGroup!!)
            database.save()

            val copy = open(database.copyForVault())
            check(copy)
            assertEquals(listOf("Group é", "Title <&>") + if (groupIsNamed) emptyList() else listOf("Templates"),
                titles(copy.rootGroup!!))
            assertNull(copy.templatesGroup)

            // They stay in the database itself
            assertEquals(before, titles(open(database.save()).rootGroup!!))
            assertEquals(groupIsNamed, database.templatesGroup != null)
        }
    }

    @Test
    fun copyForVaultLeavesTheKeyFileOut() {
        fun both() = MasterCredential(PASSWORD.toCharArray(), ByteArray(32) { it.toByte() })
        val output = ByteArrayOutputStream()
        val database = newDatabase(argon2(Argon2Kdf.Type.ARGON2_ID), EncryptionAlgorithm.AESRijndael)
        database.saveData(folder.newFile(), { output }, both(), limits)
        assertFalse(database.isPasswordAlone)

        check(open(database.copyForVault()))

        // The database itself still needs both
        output.reset()
        database.saveData(folder.newFile(), { output }, null, limits)
        assertThrows(InvalidCredentialsDatabaseException::class.java) { open(output.toByteArray()) }
    }

    @Test
    fun copyForVaultNeedsAPassword() {
        val database = newDatabase(KdfFactory.aesKdf, EncryptionAlgorithm.AESRijndael)
        database.saveData(folder.newFile(), { ByteArrayOutputStream() },
            MasterCredential(null, ByteArray(32) { it.toByte() }), limits)
        assertThrows(EmptyKeyDatabaseException::class.java) { database.copyForVault() }
    }

    /** A cloud app can return nothing to write to. That must not look like a save. */
    @Test
    fun copiedGroupOpensAgain() {
        val database = Database().apply {
            createData("T", "R")
            val outer = createGroup()!!.apply { title = "outer" }
            addGroupTo(outer, rootGroup!!)
            val inner = createGroup()!!.apply { title = "inner" }
            addGroupTo(inner, outer)
            listOf(outer, inner).forEach { group ->
                addEntryTo(createEntry()!!.apply { title = "in ${group.title}" }, group)
            }
            copyGroupTo(outer, rootGroup!!)
        }
        fun shape(group: Group): String =
            group.title + group.getChildEntries().map { it.title } + group.getChildGroups().map { shape(it) }
        val expected = "R[][outer[in outer][inner[in inner][]], outer (~)[in outer (~)][inner (~)[in inner (~)][]]]"
        assertEquals(expected, shape(database.rootGroup!!))
        val bytes = java.io.ByteArrayOutputStream()
        database.saveData(java.io.File.createTempFile("copy", null), { bytes }, credential(), limits)
        assertEquals(expected, shape(open(bytes.toByteArray()).rootGroup!!))
    }

    @Test
    fun failedPasswordChangeKeepsTheOldOne() {
        val database = open(entryWithEverything(KdfFactory.aesKdf))
        try {
            database.saveData(java.io.File.createTempFile("new", null), { null }, credential("new password"), limits)
            org.junit.Assert.fail("saved to nothing")
        } catch (_: xyz.frentzel.custodian.database.exception.DatabaseException) {}
        open(database.save())
    }

    /** Pasted text can hold characters that XML does not allow */
    @Test
    fun oddCharactersDoNotStopASave() {
        val odd = "a\u0000\u0008\u000B\uFFFE\uD83D\uDE00\uD83D b"
        val clean = "a\uD83D\uDE00 b"
        // A protected value is not written as text, and stays as it is
        val secret = "a\u0000\u0008\uD83D\uDE00"
        for (kdf in listOf(KdfFactory.aesKdf, argon2(Argon2Kdf.Type.ARGON2_D))) {
            val database = open(entryWithEverything(kdf))
            val group = database.createGroup()!!.apply { title = odd; notes = odd }
            database.addGroupTo(group, database.rootGroup!!)
            database.addEntryTo(database.createEntry()!!.apply {
                title = odd; username = odd; password = secret.toCharArray(); url = odd; notes = odd
                putExtraField(Field(odd, ProtectedString(false, odd)))
            }, group)
            database.name = odd
            val saved = open(database.save()).rootGroup!!.group(clean)
            assertEquals(clean, saved.notes)
            val entry = saved.entry(clean)
            assertEquals(listOf(clean, secret, clean),
                listOf(entry.username, String(entry.password), entry.url))
            assertEquals(clean, entry.field(clean).protectedValue.toString())
        }
    }

    /** A preview can read an attachment while a save reads it too */
    @Test
    fun attachmentIsReadTwiceAtTheSameTime() {
        val cache = xyz.frentzel.custodian.database.element.binary.BinaryCache()
        val binary = xyz.frentzel.custodian.database.element.binary.BinaryFile(java.io.File.createTempFile("bin", null))
        val content = ByteArray(200_000) { (it * 7).toByte() }
        binary.getOutputDataStream(cache).use { it.write(content) }
        binary.getInputDataStream(cache).use { first ->
            val start = ByteArray(1000).also { java.io.DataInputStream(first).readFully(it) }
            binary.getInputDataStream(cache).use { it.read(ByteArray(5000)) }
            org.junit.Assert.assertArrayEquals(content, start + first.readBytes())
        }
    }

    @Test
    fun saveToNothingFails() {
        val database = newDatabase(KdfFactory.aesKdf, EncryptionAlgorithm.AESRijndael)
        assertThrows(DatabaseOutputException::class.java) {
            database.saveData(folder.newFile(), { null }, credential(), limits)
        }
    }

    companion object {
        private const val OTP = "otpauth://totp/Some%20Name:me?secret=JBSWY3DPEHPK3PXP&issuer=Other&period=30&digits=6"
        private val passkeyFields = mapOf(
            "KPEX_PASSKEY_USERNAME" to "passkey user",
            "KPEX_PASSKEY_PRIVATE_KEY_PEM" to "-----BEGIN PRIVATE KEY-----\nabc\n-----END PRIVATE KEY-----",
            "KPEX_PASSKEY_CREDENTIAL_ID" to "credential id",
            "KPEX_PASSKEY_USER_HANDLE" to "handle",
            "KPEX_PASSKEY_RELYING_PARTY" to "example.com",
            "KPEX_PASSKEY_FLAG_BE" to "1",
            "KPEX_PASSKEY_FLAG_BS" to "1",
            "KPEX_PASSKEY_PRF" to "prf secret"
        )
        private const val PASSWORD = "correct horse é"
        private const val CREATED = "2001-02-03T04:05:06Z"
        private const val MODIFIED = "2024-02-29T23:59:58Z"
        private const val EXPIRES = "2031-12-31T00:00:01Z"
    }
}
