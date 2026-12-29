package xyz.frentzel.custodian

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import xyz.frentzel.custodian.activities.FileDatabaseSelectActivity
import xyz.frentzel.custodian.activities.GroupActivity
import xyz.frentzel.custodian.activities.MainCredentialActivity
import xyz.frentzel.custodian.database.crypto.kdf.Limits
import xyz.frentzel.custodian.database.element.Database
import xyz.frentzel.custodian.database.element.MasterCredential
import xyz.frentzel.custodian.settings.PreferencesUtil
import xyz.frentzel.custodian.utils.LOCK_ACTION
import xyz.frentzel.custodian.utils.sendInternalBroadcast

/** The way through the app on a real Android: unlock a database, see its entry, lock it. */
class UnlockTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext

    @Before
    fun allowNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(app.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun <T> onMain(block: () -> T): T {
        var result: Result<T>? = null
        instrumentation.runOnMainSync { result = runCatching(block) }
        return result!!.getOrThrow()
    }

    private fun resumed(): Activity? = onMain {
        ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).firstOrNull()
    }

    /** Texts that came and went, such as an error message, for a failed test to report. */
    private val seen = linkedSetOf<String>()

    private fun <T : Any> waitFor(what: String, seconds: Int = 60, probe: () -> T?): T {
        val end = SystemClock.elapsedRealtime() + seconds * 1000
        while (SystemClock.elapsedRealtime() < end) {
            probe()?.let { return it }
            resumed()?.let { activity -> seen += onMain { texts(activity.window.decorView) } }
            SystemClock.sleep(100)
        }
        val activity = resumed()
        val shown = onMain { activity?.let { texts(it.window.decorView) } }
        throw AssertionError("waited $seconds s for $what, on screen: $activity with $shown, seen: $seen")
    }

    private fun texts(view: View): List<String> = when (view) {
        is TextView -> listOf(view.text.toString())
        is ViewGroup -> (0 until view.childCount).flatMap { texts(view.getChildAt(it)) }
        else -> emptyList()
    }

    private fun newDatabase(): File {
        val file = File(app.filesDir, "unlock.kdbx")
        Database().apply {
            createData("Test", "Root", null)
            addEntryTo(createEntry()!!.apply { title = TITLE }, rootGroup!!)
            saveData(
                cacheFile = File(app.cacheDir, "unlock.tmp"),
                databaseOutputStream = { file.outputStream() },
                masterCredential = MasterCredential(PASSWORD.toCharArray()),
                limits = Limits(isMemorySufficient = { _, _ -> true }, parallelism = 2)
            )
        }
        return file
    }

    @Test
    fun savedDatabaseOpens() {
        val opened = Database().apply {
            loadData(
                databaseStream = newDatabase().inputStream(),
                masterCredential = MasterCredential(PASSWORD.toCharArray()),
                readOnly = false,
                allowUserVerification = false,
                cacheDirectory = app.cacheDir,
                limits = Limits(isMemorySufficient = { _, _ -> true }, parallelism = 2),
                fixDuplicateUUID = false,
                progressTaskUpdater = null
            )
        }
        assertEquals(listOf(TITLE), opened.rootGroup!!.getChildEntries().map { it.title })
    }

    @Test
    fun unlockAndLock() {
        val file = newDatabase()
        // Once a database is chosen, the start goes straight to it
        PreferencesUtil.setDatabaseUri(app, Uri.fromFile(file))
        app.startActivity(
            Intent(app, FileDatabaseSelectActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        val unlock = waitFor("the unlock screen") { resumed() as? MainCredentialActivity }
        val button = waitFor("the unlock button") {
            onMain { unlock.findViewById<View>(R.id.activity_password_open_button)?.takeIf { it.isShown } }
        }
        onMain { unlock.findViewById<TextView>(R.id.password_text_view).text = PASSWORD }

        val began = SystemClock.elapsedRealtime()
        onMain { button.performClick() }
        val group = waitFor("the unlocked database", 120) { resumed() as? GroupActivity }
        Log.i("UnlockTest", "unlocked in ${SystemClock.elapsedRealtime() - began} ms")
        waitFor("the entry in the list") {
            onMain { texts(group.window.decorView).takeIf { TITLE in it } }
        }

        onMain { app.sendInternalBroadcast(LOCK_ACTION) }
        waitFor("the database to close") { true.takeIf { onMain { group.isFinishing || group.isDestroyed } } }
    }

    @Test
    fun systemServicesAreOffered() {
        val services = { action: String ->
            app.packageManager.queryIntentServices(Intent(action).setPackage(app.packageName), 0)
        }
        assertEquals(1, services("android.service.autofill.AutofillService").size)
        assertEquals(1, services("android.service.credentials.CredentialProviderService").size)
        assertNotNull(app.packageManager.getLaunchIntentForPackage(app.packageName))
    }

    private companion object {
        const val TITLE = "An entry to find"
        const val PASSWORD = "correct horse"
    }
}
