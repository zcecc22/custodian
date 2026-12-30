package xyz.frentzel.custodian.activities

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import xyz.frentzel.custodian.FreshApplication
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.app.database.AppDatabase
import xyz.frentzel.custodian.app.database.CipherDatabaseEntity
import xyz.frentzel.custodian.app.database.FileDatabaseHistoryAction
import xyz.frentzel.custodian.credentialprovider.TypeMode
import xyz.frentzel.custodian.model.RegisterInfo
import xyz.frentzel.custodian.model.SearchInfo
import xyz.frentzel.custodian.settings.PreferencesUtil

/** The app works from one database: chosen once, then always opened, whatever starts the app */
@RunWith(RobolectricTestRunner::class)
// 32: Robolectric lacks a package manager call that newer versions need
@Config(sdk = [32])
class OneDatabaseTest {

    @get:Rule
    val freshApplication = FreshApplication()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val database = Uri.fromFile(File(app.filesDir, "mine.kdbx").apply { writeText("x") })
    private val other = Uri.parse("content://files/other.kdbx")

    @Before
    fun prepare() {
        shadowOf(app).grantPermissions("${app.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
        PreferenceManager.getDefaultSharedPreferences(app).edit().clear().commit()
    }

    /** Any activity, to start others from */
    private val caller by lazy { Robolectric.buildActivity(Activity::class.java).get() }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun waitUntil(condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 5000
        while (!condition()) {
            assertTrue("waited 5 s", System.currentTimeMillis() < end)
            idle()
            Thread.sleep(20)
        }
    }

    private fun start(intent: Intent): FileDatabaseSelectActivity =
        Robolectric.buildActivity(FileDatabaseSelectActivity::class.java, intent).setup().get().also { idle() }

    private fun nextUnlockScreen(): Uri? {
        val intent = shadowOf(app).nextStartedActivity ?: return null
        assertEquals(MainCredentialActivity::class.java.name, intent.component?.className)
        @Suppress("DEPRECATION")
        return intent.getParcelableExtra("fileName")
    }

    @Test
    fun firstStartAsksForTheDatabase() {
        val welcome = start(Intent(app, FileDatabaseSelectActivity::class.java))
        assertEquals(View.VISIBLE, welcome.findViewById<View>(R.id.open_database_button).visibility)
        assertEquals(View.VISIBLE, welcome.findViewById<View>(R.id.create_database_button).visibility)
        assertNull(nextUnlockScreen())
    }

    @Test
    fun everyStartGoesToTheDatabase() {
        PreferencesUtil.setDatabaseUri(app, database)
        val launches = listOf<() -> Unit>(
            { FileDatabaseSelectActivity.launch(caller) },
            { FileDatabaseSelectActivity.launchForSearch(caller, SearchInfo()) },
            { FileDatabaseSelectActivity.launchForSelection(caller, TypeMode.AUTOFILL, SearchInfo(), null) },
            { FileDatabaseSelectActivity.launchForSelection(caller, TypeMode.PASSKEY, SearchInfo(), null) },
            { FileDatabaseSelectActivity.launchForRegistration(caller, TypeMode.PASSKEY, RegisterInfo(SearchInfo()), null) }
        )
        launches.forEachIndexed { index, launch ->
            launch()
            val activity = start(shadowOf(app).nextStartedActivity)
            assertNull("launch $index", activity.findViewById<View>(R.id.open_database_button))
            assertEquals("launch $index", database, nextUnlockScreen())
        }
    }

    @Test
    fun choosingAnotherChangesNothingYet() {
        PreferencesUtil.setDatabaseUri(app, database)
        FileDatabaseSelectActivity.launchToChooseAnother(caller)
        val welcome = start(shadowOf(app).nextStartedActivity)
        assertNotNull(welcome.findViewById<View>(R.id.open_database_button))

        // The other file is picked, but not unlocked
        val unlock = unlockScreen(other)
        assertEquals(database, PreferencesUtil.getDatabaseUri(app))
        while (shadowOf(app).nextStartedActivity != null) { /* earlier ones */ }
        unlock.onDatabaseBackPressed()
        assertEquals(database, nextUnlockScreen())
        assertEquals(database, PreferencesUtil.getDatabaseUri(app))
    }

    private fun unlockScreen(uri: Uri): MainCredentialActivity =
        Robolectric.buildActivity(
            MainCredentialActivity::class.java,
            Intent(app, MainCredentialActivity::class.java).putExtra("fileName", uri)
        ).setup().get().also { idle() }

    @Test
    fun unreachableFileStaysTheDatabase() {
        val file = File(app.filesDir, "gone.kdbx")
        val uri = Uri.fromFile(file)
        PreferencesUtil.setDatabaseUri(app, uri)
        val unlock = unlockScreen(uri)
        val message = unlock.findViewById<View>(R.id.activity_password_info_container)
        waitUntil { message.visibility == View.VISIBLE }
        assertEquals(uri, PreferencesUtil.getDatabaseUri(app))

        // It is back
        file.writeText("x")
        unlock.findViewById<View>(R.id.activity_password_try_again_button).performClick()
        waitUntil { message.visibility == View.GONE }
    }

    @Test
    fun anUnlockedFileReplacesEverythingOfTheOldOne() {
        val key = Uri.parse("content://files/old.key")
        val old = Uri.parse("content://files/old.kdbx")
        val resolver = app.contentResolver
        listOf(key, old).forEach { resolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val files = AppDatabase.getInstance(app).fileDatabaseHistoryDao
        val ciphers = AppDatabase.getInstance(app).cipherDatabaseDao
        val action = FileDatabaseHistoryAction.getInstance(app)

        action.setDatabase(old, key)
        waitUntil { files.getByDatabaseUri(old.toString())?.keyFileUri == key.toString() }
        ciphers.addOrUpdate(CipherDatabaseEntity(old.toString(), "value", "iv"))

        action.setDatabase(other, null)
        waitUntil { resolver.persistedUriPermissions.none { it.uri == old || it.uri == key } }
        assertEquals(other, PreferencesUtil.getDatabaseUri(app))
        assertTrue(resolver.persistedUriPermissions.any { it.uri == other })
        assertNotNull(files.getByDatabaseUri(other.toString()))
        assertNull(files.getByDatabaseUri(old.toString()))
        assertNull(ciphers.getByDatabaseUri(old.toString()))
    }

}
