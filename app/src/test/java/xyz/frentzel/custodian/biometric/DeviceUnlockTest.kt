package xyz.frentzel.custodian.biometric

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.lifecycle.ViewModelProvider
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.security.ProviderException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import xyz.frentzel.custodian.FreshApplication
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.activities.MainCredentialActivity
import xyz.frentzel.custodian.viewmodels.DeviceUnlockViewModel

@RunWith(RobolectricTestRunner::class)
// 32: see OneDatabaseTest
@Config(sdk = [32])
class DeviceUnlockTest {

    @get:Rule
    val freshApplication = FreshApplication()

    private val app = ApplicationProvider.getApplicationContext<Application>()

    private fun enable(enabled: Boolean) {
        PreferenceManager.getDefaultSharedPreferences(app).edit()
            .putBoolean(app.getString(R.string.device_unlock_enable_key), enabled).commit()
    }

    /** The settings are one tap away from the unlock screen, and Back returns to the same screen */
    @Test
    fun theUnlockScreenFollowsTheSetting() {
        shadowOf(app).grantPermissions("${app.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
        enable(false)
        val uri = Uri.fromFile(File(app.filesDir, "a.kdbx").apply { writeText("x") })
        val screen = Robolectric.buildActivity(
            MainCredentialActivity::class.java,
            Intent(app, MainCredentialActivity::class.java).putExtra("fileName", uri)
        ).setup()
        fun comeBackWith(enabled: Boolean) {
            screen.pause().stop()
            enable(enabled)
            screen.restart().start().resume()
            shadowOf(Looper.getMainLooper()).idle()
        }
        val model = ViewModelProvider(screen.get())[DeviceUnlockViewModel::class.java]
        assertNull(model.databaseUri)
        comeBackWith(true)
        assertEquals(uri, model.databaseUri)
        comeBackWith(false)
        assertNull(model.databaseUri)
    }

    /** The prompt waits for the opening animation, but not forever if Android never announces its end */
    @Test
    fun thePromptWaitsForTheScreen() {
        val model = DeviceUnlockViewModel(app)
        val main = shadowOf(Looper.getMainLooper())
        var shown = 0
        fun ask() = CoroutineScope(Dispatchers.Main).launch {
            model.awaitScreenSettled()
            shown++
        }
        ask()
        main.idle()
        assertEquals(0, shown)
        model.setScreenSettled(true)
        main.idle()
        assertEquals(1, shown)
        model.setScreenSettled(false)
        ask()
        main.idleFor(Duration.ofSeconds(2))
        assertEquals(2, shown)
        // Waited once, so the next one is at once
        ask()
        main.idle()
        assertEquals(3, shown)
    }

    @Test
    fun aRefusingSecurityChipIsNotTheEnd() {
        val tries = mutableListOf<Boolean>()
        assertEquals("key", DeviceUnlockManager.preferStrongBox(true) { strongBox ->
            tries += strongBox
            if (strongBox) throw ProviderException("no")
            "key"
        })
        assertEquals(listOf(true, false), tries)
        // Without a chip, the first error counts
        assertThrows(ProviderException::class.java) {
            DeviceUnlockManager.preferStrongBox(false) { throw ProviderException("no") }
        }
    }
}
