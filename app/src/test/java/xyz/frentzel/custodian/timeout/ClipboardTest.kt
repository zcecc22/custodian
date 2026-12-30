package xyz.frentzel.custodian.timeout

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowClipboardManager
import xyz.frentzel.custodian.FreshApplication

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClipboardTest {

    @get:Rule val fresh = FreshApplication()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val clipboard = app.getSystemService(ClipboardManager::class.java)

    private fun pass(seconds: Long) = shadowOf(Looper.getMainLooper()).idleFor(seconds, TimeUnit.SECONDS)

    /** As Android does it for an app that is not in front */
    @Implements(ClipboardManager::class)
    class BackgroundClipboard : ShadowClipboardManager() {
        @Implementation override fun getPrimaryClip(): ClipData? = null
        @Implementation override fun hasPrimaryClip(): Boolean = false
        @Implementation override fun clearPrimaryClip() { cleared = true }
        companion object { var cleared = false }
    }

    @Test
    @Config(shadows = [BackgroundClipboard::class])
    fun clearedAlsoBehindAnotherApp() {
        BackgroundClipboard.cleared = false
        app.timeoutCopyToClipboard("Password", "secret")
        pass(5)
        assertFalse(BackgroundClipboard.cleared)
        pass(60)
        assertTrue(BackgroundClipboard.cleared)
    }

    @Test
    fun otherTextStays() {
        app.timeoutCopyToClipboard("Password", "secret")
        clipboard.setPrimaryClip(ClipData.newPlainText("", "a shopping list"))
        pass(60)
        assertEquals("a shopping list", clipboard.primaryClip!!.getItemAt(0).text)
    }
}
