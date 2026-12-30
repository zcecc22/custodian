package xyz.frentzel.custodian.login

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Intent
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.os.bundleOf
import org.junit.After
import org.junit.Before
import org.junit.Test
import xyz.frentzel.custodian.DeviceTest
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.credentialprovider.autofill.CustodianAutofillService
import xyz.frentzel.custodian.credentialprovider.passkey.PasskeyProviderService
import xyz.frentzel.custodian.model.AppOriginEntryField.setApplicationId

/** Another app signs in, through the dialogs of the system, with what is in the database */
class SignInTest : DeviceTest() {

    private val loginApp = instrumentation.context.packageName

    @Before
    fun becomeTheProvider() {
        val automation = instrumentation.uiAutomation
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
        val provider = ComponentName(app, PasskeyProviderService::class.java).flattenToString()
        shell("settings put secure credential_service $provider")
        shell("settings put secure credential_service_primary $provider")
        shell("settings put secure autofill_service " +
                ComponentName(app, CustodianAutofillService::class.java).flattenToString())
        val keyboard = ComponentName(loginApp, PlainKeyboard::class.java.name).flattenToShortString()
        shell("ime enable $keyboard")
        shell("ime set $keyboard")
    }

    @After
    fun stepBack() {
        listOf("credential_service", "credential_service_primary", "autofill_service")
            .forEach { shell("settings delete secure $it") }
        shell("ime reset")
        shell("am force-stop $loginApp")
    }

    private fun shell(command: String) =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .use { String(it.readBytes()) }

    private fun nodes(): Sequence<AccessibilityNodeInfo> = sequence {
        val queue = ArrayDeque(instrumentation.uiAutomation.windows.mapNotNull { it.root })
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            yield(node)
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
        }
    }

    private fun screen() = nodes().mapNotNull { it.text ?: it.contentDescription }.toList()

    /** Waits for a text that matches one of [patterns] on any window, also those of the system */
    private fun find(vararg patterns: String): AccessibilityNodeInfo = try {
        waitFor(patterns.joinToString(" or ")) {
            // A slow emulator can cover the screen with this
            if (nodes().any { it.text?.endsWith("isn't responding") == true })
                nodes().firstOrNull { it.text == "Wait" }?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            nodes().firstOrNull { node ->
                val text = (node.text ?: node.contentDescription)?.toString()
                text != null && patterns.any { Regex(it).containsMatchIn(text) }
            }
        }
    } catch (e: AssertionError) {
        throw AssertionError("${e.message}, all windows: ${screen()}")
    }

    /** Taps where it is, as a finger does: not every row of the system says that it can be tapped */
    private fun tap(vararg patterns: String) {
        val node = find(*patterns)
        // Sheets slide in
        var bounds = Rect().also(node::getBoundsInScreen)
        while (true) {
            Thread.sleep(500)
            node.refresh()
            val now = Rect().also(node::getBoundsInScreen)
            if (now == bounds) break
            bounds = now
        }
        shell("input tap ${bounds.centerX()} ${bounds.centerY()}")
    }

    private fun openLogin() {
        app.startActivity(Intent().setClassName(loginApp, LoginActivity::class.java.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        find("^Sign in$")
    }

    private fun unlockWithLogin() = unlock(newDatabase({
        title = "Login"
        username = "password user"
        password = SECRET.toCharArray()
        setApplicationId(loginApp)
    }))

    /**
     * Android gives a provider 3 seconds. The first request also starts Custodian's service,
     * which takes longer on a slow emulator, so that one may be asked again.
     */
    private fun signIn(user: String) {
        tap("^Sign in$")
        repeat(5) {
            if (find("^error:", user).text.startsWith("error:")) tap("^Sign in$") else return tap(user)
        }
    }

    @Test
    fun signInWithAPassword() {
        unlockWithLogin()
        openLogin()
        signIn("password user")
        // Without a screen lock, Custodian asks for the start of the master password
        find("^${app.getString(R.string.first_chars)}$").performAction(
            AccessibilityNodeInfo.ACTION_SET_TEXT,
            bundleOf(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE to PASSWORD.take(4))
        )
        tap("^${app.getString(R.string.check)}$")
        find("^password:password user/$SECRET$")
    }

    @Test
    fun createAPasskeyAndSignInWithIt() {
        unlockWithLogin()
        openLogin()
        tap("^Create passkey$")
        tap("^Continue$")
        // Custodian asks where to put it
        find("^Save mode")
        tap("^${app.getString(R.string.content_description_add_node)}$")
        tap("^${app.getString(R.string.add_entry)}$")
        tap("^${app.getString(R.string.validate)}$")
        find("^created:.*\"id\"")
        signIn("passkey user")
        find("^passkey:.*\"signature\"")
    }

    @Test
    fun autofillFillsTheForm() {
        unlockWithLogin()
        openLogin()
        tap("^Username$")
        tap("password user")
        // The password field is filled, and the suggestions are gone
        find("^•+$")
        tap("^Show fields$")
        find("^fields:password user/$SECRET$")
    }

    private companion object {
        const val SECRET = "s3cret"
    }
}
