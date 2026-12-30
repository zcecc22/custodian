package xyz.frentzel.custodian.credentialprovider.passkey

import android.app.Application
import android.content.pm.SigningInfo
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import android.os.OutcomeReceiver
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.provider.BeginCreateCredentialResponse
import androidx.credentials.provider.BeginCreatePasswordCredentialRequest
import androidx.credentials.provider.BeginGetCredentialRequest
import androidx.credentials.provider.BeginGetCredentialResponse
import androidx.credentials.provider.BeginGetPasswordOption
import androidx.credentials.provider.BeginGetPublicKeyCredentialOption
import androidx.credentials.provider.CallingAppInfo
import androidx.credentials.provider.PasswordCredentialEntry
import androidx.credentials.provider.ProviderClearCredentialStateRequest
import androidx.credentials.provider.PublicKeyCredentialEntry
import androidx.test.core.app.ApplicationProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.Key
import java.security.KeyStoreSpi
import java.security.Provider
import java.security.SecureRandom
import java.security.Security
import java.security.cert.Certificate
import java.security.spec.AlgorithmParameterSpec
import java.util.Collections
import javax.crypto.KeyGeneratorSpi
import javax.crypto.spec.SecretKeySpec
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.database.crypto.kdf.Limits
import xyz.frentzel.custodian.database.element.Database
import xyz.frentzel.custodian.database.element.MasterCredential
import xyz.frentzel.custodian.model.AppOriginEntryField.setApplicationId
import xyz.frentzel.custodian.model.Passkey
import xyz.frentzel.custodian.model.PasskeyEntryFields.setPasskey

/** The system takes the first answer of a provider and waits when there is none: always give one */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProviderAnswerTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val limits = Limits(isMemorySufficient = { _, _ -> true }, parallelism = 1)
    private val caller get() = CallingAppInfo(SHOP, SigningInfo())
    private lateinit var service: PasskeyProviderService

    @Before
    fun prepare() {
        Security.addProvider(KeystoreForTests)
        shadowOf(app).grantPermissions("${app.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
        service = Robolectric.buildService(PasskeyProviderService::class.java).create().get()
        idle()
    }

    @After
    fun cleanUp() = Security.removeProvider(KeystoreForTests.name)

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun open(database: ContextualDatabase?) {
        PasskeyProviderService::class.java.getDeclaredField("mDatabase").apply { isAccessible = true }
            .set(service, database)
    }

    private fun database(
        readOnly: Boolean = false,
        database: ContextualDatabase = ContextualDatabase()
    ): ContextualDatabase {
        val bytes = ByteArrayOutputStream()
        fun credential() = MasterCredential("a".toCharArray())
        Database().apply {
            createData("T", "R", null)
            saveData(File(app.cacheDir, "p.tmp"), { bytes }, credential(), limits)
        }
        return database.apply {
            loadData(bytes.toByteArray().inputStream(), credential(), readOnly, false, app.cacheDir, limits, false, null)
            val root = rootGroup!!
            addEntryTo(updateEntry(createEntry()!!, getEntryInfoFrom(createEntry()!!).apply {
                title = "Shop"; username = "password user"; setApplicationId(SHOP)
            }), root)
            addEntryTo(updateEntry(createEntry()!!, getEntryInfoFrom(createEntry()!!).apply {
                title = "Site"
                setPasskey(Passkey("passkey user", "pem".toCharArray(), "aWQ", "aA", SITE, true, true))
            }), root)
        }
    }

    private class Answers<R : Any, E : Throwable> : OutcomeReceiver<R, E> {
        val results = mutableListOf<R>()
        val errors = mutableListOf<E>()
        override fun onResult(result: R) { results += result }
        override fun onError(error: E) { errors += error }
        fun waitForOne() {
            val end = System.currentTimeMillis() + 5000
            while (results.size + errors.size == 0 && System.currentTimeMillis() < end) {
                shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(20)
            }
            // A second one would come now
            Thread.sleep(200)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals("answers", 1, results.size + errors.size)
        }
    }

    private fun passwords() = BeginGetPasswordOption(emptySet(), Bundle(), "password")

    private fun passkeys(site: String, allowed: String = "") = BeginGetPublicKeyCredentialOption(
        Bundle(), "passkey",
        """{"challenge":"YWJj","rpId":"$site","allowCredentials":[$allowed],"userVerification":"preferred"}"""
    )

    private fun get(vararg options: androidx.credentials.provider.BeginGetCredentialOption) =
        Answers<BeginGetCredentialResponse, GetCredentialException>().also {
            service.onBeginGetCredentialRequest(
                BeginGetCredentialRequest(options.toList(), caller), CancellationSignal(), it)
            it.waitForOne()
        }

    @Test
    fun passwordsAndPasskeysComeTogether() {
        open(database())
        val entries = get(passwords(), passkeys(SITE)).results.single().credentialEntries
        assertEquals("passkey user",
            entries.filterIsInstance<PublicKeyCredentialEntry>().single().username.toString())
        assertEquals("password user",
            entries.filterIsInstance<PasswordCredentialEntry>().single().username.toString())
    }

    @Test
    fun aMissingPasskeyDoesNotHideThePasswords() {
        open(database())
        val unknown = """{"type":"public-key","id":"b3RoZXI"}"""
        val entries = get(passkeys(SITE, unknown), passwords()).results.single().credentialEntries
        assertTrue(entries.single() is PasswordCredentialEntry)
        // Alone it is an error, and the system goes on with other providers
        assertEquals(1, get(passkeys(SITE, unknown)).errors.size)
    }

    @Test
    fun aLockedDatabaseOffersToUnlock() {
        open(null)
        assertEquals(2, get(passwords(), passkeys(SITE)).results.single().credentialEntries.size)
    }

    /** Android starts the service for the request, before it has heard of the open database */
    @Test
    fun anOpenDatabaseIsFoundAtOnce() {
        val shared = database(database = ContextualDatabase.getInstance())
        try {
            open(null)
            assertEquals("password user", (get(passwords()).results.single().credentialEntries.single()
                    as PasswordCredentialEntry).username.toString())
        } finally {
            shared.clearAndClose()
        }
    }

    @Test
    fun aReadOnlyDatabaseRefusesANewPassword() {
        fun create() = Answers<BeginCreateCredentialResponse, CreateCredentialException>().also {
            service.onBeginCreateCredentialRequest(
                BeginCreatePasswordCredentialRequest(caller, Bundle()), CancellationSignal(), it)
            it.waitForOne()
        }
        open(database(readOnly = true))
        assertEquals(1, create().errors.size)
        open(database())
        assertEquals(1, create().results.single().createEntries.size)
    }

    /** Robolectric has no AndroidKeyStore. The rows of the system need one key from it. */
    private object KeystoreForTests : Provider("AndroidKeyStore", 1.0, "") {
        private fun readResolve(): Any = KeystoreForTests
        init {
            put("KeyStore.AndroidKeyStore", Store::class.java.name)
            put("KeyGenerator.HmacSHA256", Generator::class.java.name)
        }
    }

    class Generator : KeyGeneratorSpi() {
        override fun engineInit(random: SecureRandom?) {}
        override fun engineInit(params: AlgorithmParameterSpec?, random: SecureRandom?) {}
        override fun engineInit(keysize: Int, random: SecureRandom?) {}
        override fun engineGenerateKey() = SecretKeySpec(ByteArray(32), "HmacSHA256")
    }

    /** Empty, so that a key is made each time */
    class Store : KeyStoreSpi() {
        override fun engineGetKey(alias: String?, password: CharArray?) = null
        override fun engineGetCertificateChain(alias: String?) = null
        override fun engineGetCertificate(alias: String?) = null
        override fun engineGetCreationDate(alias: String?) = null
        override fun engineSetKeyEntry(alias: String?, key: Key?, password: CharArray?, chain: Array<Certificate>?) {}
        override fun engineSetKeyEntry(alias: String?, key: ByteArray?, chain: Array<Certificate>?) {}
        override fun engineSetCertificateEntry(alias: String?, cert: Certificate?) {}
        override fun engineDeleteEntry(alias: String?) {}
        override fun engineAliases() = Collections.emptyEnumeration<String>()
        override fun engineContainsAlias(alias: String?) = false
        override fun engineSize() = 0
        override fun engineIsKeyEntry(alias: String?) = false
        override fun engineIsCertificateEntry(alias: String?) = false
        override fun engineGetCertificateAlias(cert: Certificate?) = null
        override fun engineStore(stream: OutputStream?, password: CharArray?) {}
        override fun engineLoad(stream: InputStream?, password: CharArray?) {}
    }

    @Test
    fun signingOutIsAnswered() {
        var answers = 0
        service.onClearCredentialStateRequest(ProviderClearCredentialStateRequest(caller), CancellationSignal(),
            object : OutcomeReceiver<Void?, ClearCredentialException> {
                override fun onResult(result: Void?) { answers++ }
            })
        assertEquals(1, answers)
    }

    private companion object {
        const val SHOP = "com.example.shop"
        const val SITE = "example.com"
    }
}
