package xyz.frentzel.custodian.design

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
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
import xyz.frentzel.custodian.settings.SettingsActivity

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
        val view = controller.get().window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val folder = File("build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun about() = save("about", AboutActivity::class.java)
    @Test fun files() = save("files", FileDatabaseSelectActivity::class.java)
    @Test fun generator() = save("generator", KeyGeneratorActivity::class.java)
    @Test fun settings() = save("settings", SettingsActivity::class.java)
}
