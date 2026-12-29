package xyz.frentzel.custodian.design

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.widget.ScrollView
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import xyz.frentzel.custodian.activities.AboutActivity
import xyz.frentzel.custodian.activities.FileDatabaseSelectActivity
import xyz.frentzel.custodian.activities.KeyGeneratorActivity
import xyz.frentzel.custodian.database.element.Field
import xyz.frentzel.custodian.database.element.security.ProtectedString
import xyz.frentzel.custodian.model.EditorFields.setOtpText
import xyz.frentzel.custodian.model.EntryInfo
import xyz.frentzel.custodian.model.Passkey
import xyz.frentzel.custodian.settings.SettingsActivity
import xyz.frentzel.custodian.view.EntryEditView
import xyz.frentzel.custodian.view.EntryFieldsView

/**
 * Saves screens that need no database as PNGs in `app/build/screenshots`, to review the design by
 * eye. Nothing is compared. Runs only with `-Pcustodian.screenshots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// 32: Robolectric lacks a package manager call that newer versions need
@Config(sdk = [32], qualifiers = "w411dp-h891dp-xhdpi")
class ScreenshotTest {

    @Before
    fun onlyOnRequest() {
        assumeTrue(System.getProperty("custodian.screenshots") != null)
        // The system grants it at install, Robolectric does not
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions("${app.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
    }

    private fun <T : Activity> save(name: String, activity: Class<T>) {
        val controller = Robolectric.buildActivity(
            activity, Intent(ApplicationProvider.getApplicationContext(), activity)).setup()
        shadowOf(Looper.getMainLooper()).idle()
        saveView(name, controller.get().window.decorView)
    }

    /** The entry's views alone, as their screens need an open database */
    private fun saveEntry(name: String, build: (Activity) -> View) {
        val activity = Robolectric.buildActivity(AboutActivity::class.java).setup().get()
        activity.setContentView(ScrollView(activity).apply { addView(build(activity)) })
        shadowOf(Looper.getMainLooper()).idle()
        saveView(name, activity.window.decorView)
    }

    private val entry = EntryInfo().apply {
        title = "Example"
        username = "me@example.org"
        password = "correct horse".toCharArray()
        url = "https://example.org"
        notes = "Main account"
        passkey = Passkey("me@example.org", CharArray(0), "id", "user", "example.org", null, null)
        mapOf("KPEX_PASSKEY_RELYING_PARTY" to "example.org", "Recovery code" to "1234").forEach { (name, value) ->
            customFields.add(Field(name, ProtectedString(true, value)))
        }
        setOtpText("JBSWY3DPEHPK3PXP")
    }

    private fun saveView(name: String, view: View) {
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val folder = File("build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun about() = save("about", AboutActivity::class.java)
    @Test fun files() = save("files", FileDatabaseSelectActivity::class.java)
    @Test fun generator() = save("generator", KeyGeneratorActivity::class.java)
    @Test fun entry() = saveEntry("entry") { EntryFieldsView(it).apply { setEntryInfo(entry) } }
    @Test fun editor() = saveEntry("editor") { EntryEditView(it).apply { setEntryInfo(entry) } }
    @Test fun settings() = save("settings", SettingsActivity::class.java)
}
