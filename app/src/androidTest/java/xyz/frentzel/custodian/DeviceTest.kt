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
import org.junit.After
import org.junit.Before
import org.junit.Test
import xyz.frentzel.custodian.activities.FileDatabaseSelectActivity
import xyz.frentzel.custodian.activities.GroupActivity
import xyz.frentzel.custodian.activities.MainCredentialActivity
import xyz.frentzel.custodian.database.crypto.kdf.Limits
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.database.element.MasterCredential
import xyz.frentzel.custodian.model.EntryInfo
import xyz.frentzel.custodian.settings.PreferencesUtil
import xyz.frentzel.custodian.utils.LOCK_ACTION
import xyz.frentzel.custodian.utils.sendInternalBroadcast

/** What the tests on a real Android share: a database, and the way into it. */
abstract class DeviceTest {

    protected val instrumentation = InstrumentationRegistry.getInstrumentation()
    protected val app = instrumentation.targetContext

    @Before
    fun allowNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(app.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    protected fun <T> onMain(block: () -> T): T {
        var result: Result<T>? = null
        instrumentation.runOnMainSync { result = runCatching(block) }
        return result!!.getOrThrow()
    }

    protected fun resumed(): Activity? = onMain {
        ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).firstOrNull()
    }

    /** Texts that came and went, such as an error message, for a failed test to report. */
    private val seen = linkedSetOf<String>()

    protected fun <T : Any> waitFor(what: String, seconds: Int = 60, probe: () -> T?): T {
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

    protected fun texts(view: View): List<String> = when (view) {
        is TextView -> listOf(view.text.toString())
        is ViewGroup -> (0 until view.childCount).flatMap { texts(view.getChildAt(it)) }
        else -> emptyList()
    }

    protected val databaseFile get() = File(app.filesDir, "unlock.kdbx")

    protected fun newDatabase(vararg entries: EntryInfo.() -> Unit): File {
        val file = databaseFile
        ContextualDatabase().apply {
            createData("Test", "Root", null)
            entries.forEach { fill ->
                val entry = createEntry()!!
                addEntryTo(updateEntry(entry, getEntryInfoFrom(entry).apply(fill)), rootGroup!!)
            }
            saveData(
                cacheFile = File(app.cacheDir, "unlock.tmp"),
                databaseOutputStream = { file.outputStream() },
                masterCredential = MasterCredential(PASSWORD.toCharArray()),
                limits = Limits(isMemorySufficient = { _, _ -> true }, parallelism = 2)
            )
        }
        return file
    }

    /** From the start of the app to the list of entries */
    protected fun unlock(file: File): GroupActivity {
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
        return waitFor("the unlocked database", 120) { resumed() as? GroupActivity }
            .also { Log.i("DeviceTest", "unlocked in ${SystemClock.elapsedRealtime() - began} ms") }
    }

    /** The next test starts with a closed app */
    @After
    fun lock() {
        onMain { app.sendInternalBroadcast(LOCK_ACTION) }
        waitFor("the app to close") {
            onMain {
                val monitor = ActivityLifecycleMonitorRegistry.getInstance()
                Stage.entries.filter { it != Stage.DESTROYED }.flatMap { monitor.getActivitiesInStage(it) }
                    .onEach { it.finish() }.isEmpty()
            }.takeIf { it }
        }
    }

    protected companion object {
        const val PASSWORD = "correct horse"
    }
}
