package xyz.frentzel.custodian.database

import android.app.AlarmManager
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import xyz.frentzel.custodian.FreshApplication
import xyz.frentzel.custodian.database.action.LoadDatabaseRunnable
import xyz.frentzel.custodian.database.crypto.kdf.Limits
import xyz.frentzel.custodian.database.element.Database
import xyz.frentzel.custodian.database.element.MasterCredential
import xyz.frentzel.custodian.services.DatabaseTaskNotificationService
import xyz.frentzel.custodian.tasks.ActionRunnable
import xyz.frentzel.custodian.timeout.TimeoutHelper
import xyz.frentzel.custodian.utils.LOCK_ACTION
import xyz.frentzel.custodian.utils.LockReceiver
import xyz.frentzel.custodian.utils.getBinaryDir

/** A lock that comes while the database is being saved must wait for it, and not get lost */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LockTest {

    @get:Rule val fresh = FreshApplication()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val file = File(app.filesDir, "mine.kdbx")
    private val limits = Limits(isMemorySufficient = { _, _ -> true }, parallelism = 1)
    private val database = ContextualDatabase.getInstance()

    @After
    fun close() {
        TimeoutHelper.releaseTemporarilyDisableTimeout()
        database.clearAndClose(app.getBinaryDir())
    }

    private fun open() {
        Database().apply {
            createData("T", "R", null)
            saveData(File(app.cacheDir, "w.tmp"), { file.outputStream() }, MasterCredential("abc".toCharArray()), limits)
        }
        LoadDatabaseRunnable(app, database, Uri.fromFile(file), MainCredential("abc".toCharArray()),
            false, false, false, null).run()
        assertTrue(database.loaded)
    }

    @Test
    fun lockDuringASaveFollowsIt() {
        open()
        database.addEntryTo(database.createEntry()!!.apply { title = "new" }, database.rootGroup!!)

        val service = Robolectric.buildService(
            DatabaseTaskNotificationService::class.java,
            Intent(app, DatabaseTaskNotificationService::class.java)
                .setAction(DatabaseTaskNotificationService.ACTION_DATABASE_SAVE)
                .putExtra(DatabaseTaskNotificationService.SAVE_DATABASE_KEY, true)
        ).create()
        var saved: ActionRunnable.Result? = null
        service.get().ActionTaskBinder().addActionTaskListener(
            object : DatabaseTaskNotificationService.ActionTaskListener {
                override fun onActionStarted(database: ContextualDatabase, progressMessage: ProgressMessage) {
                    // Received while the save runs
                    LockReceiver { throw AssertionError("closed during the save") }
                        .onReceive(app, Intent(LOCK_ACTION))
                }
                override fun onActionUpdated(database: ContextualDatabase, progressMessage: ProgressMessage) {}
                override fun onActionStopped(database: ContextualDatabase?) {}
                override fun onActionFinished(database: ContextualDatabase, actionTask: String, result: ActionRunnable.Result) {
                    assertTrue(database.loaded)
                    saved = result
                }
            })
        service.startCommand(0, 1)

        val end = System.currentTimeMillis() + 20_000
        while ((saved == null || database.loaded) && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertTrue(saved!!.isSuccess)
        assertFalse("still open", database.loaded)
        val reopened = Database().apply {
            loadData(file.inputStream(), MasterCredential("abc".toCharArray()), false, false, app.cacheDir, limits, false, null)
        }
        assertEquals(listOf("new"), reopened.rootGroup!!.getChildEntries().map { it.title })
    }

    @Test
    fun screenOffDuringATaskStillStartsTheCountdown() {
        TimeoutHelper.temporarilyDisableTimeout()
        LockReceiver {}.onReceive(app, Intent(Intent.ACTION_SCREEN_OFF))
        assertEquals(1, shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.size)
    }
}
