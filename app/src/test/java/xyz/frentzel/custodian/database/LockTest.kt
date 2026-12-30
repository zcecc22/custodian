package xyz.frentzel.custodian.database

import android.app.AlarmManager
import android.app.Application
import android.app.Service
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

    private fun command(action: String) =
        Intent(app, DatabaseTaskNotificationService::class.java).setAction(action)

    @Test
    fun tasksRunOneAfterTheOther() {
        open()
        val id = database.createGroup()!!.apply { title = "old" }.also { database.addGroupTo(it, database.rootGroup!!) }.nodeId
        val controller = Robolectric.buildService(DatabaseTaskNotificationService::class.java).create()
        val finished = mutableListOf<String>()
        controller.get().ActionTaskBinder().addActionTaskListener(
            object : DatabaseTaskNotificationService.ActionTaskListener {
                override fun onActionStarted(database: ContextualDatabase, progressMessage: ProgressMessage) {
                    if (finished.isEmpty()) LockReceiver { throw AssertionError("closed too early") }.onReceive(app, Intent(LOCK_ACTION))
                }
                override fun onActionUpdated(database: ContextualDatabase, progressMessage: ProgressMessage) {}
                override fun onActionStopped(database: ContextualDatabase?) {}
                override fun onActionFinished(database: ContextualDatabase, actionTask: String, result: ActionRunnable.Result) {
                    assertTrue("closed before $actionTask", database.loaded)
                    assertTrue(actionTask, result.isSuccess)
                    finished += actionTask
                }
            })
        val rename = DatabaseTaskNotificationService.ACTION_DATABASE_UPDATE_GROUP_TASK
        val touch = DatabaseTaskNotificationService.ACTION_DATABASE_TOUCH_GROUP_TASK
        controller.get().onStartCommand(command(rename)
            .putExtra(DatabaseTaskNotificationService.GROUP_KEY,
                database.getGroupInfoFrom(database.getGroupById(id)!!).apply { title = "renamed" })
            .putExtra(DatabaseTaskNotificationService.SAVE_DATABASE_KEY, true), 0, 1)
        controller.get().onStartCommand(command(touch)
            .putExtra(DatabaseTaskNotificationService.GROUP_ID_KEY, id), 0, 2)
        controller.get().onStartCommand(command(DatabaseTaskNotificationService.ACTION_DATABASE_SAVE)
            .putExtra(DatabaseTaskNotificationService.SAVE_DATABASE_KEY, true), 0, 3)

        val end = System.currentTimeMillis() + 20_000
        while (database.loaded && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertEquals(listOf(rename, touch, DatabaseTaskNotificationService.ACTION_DATABASE_SAVE), finished)
        assertFalse("still open", database.loaded)
        val reopened = Database().apply {
            loadData(file.inputStream(), MasterCredential("abc".toCharArray()), false, false, app.cacheDir, limits, false, null)
        }
        assertEquals(listOf("renamed"), reopened.rootGroup!!.getChildGroups().map { it.title })
    }

    /** After a crash Android would send them again, and creating the database empties the file */
    @Test
    fun commandsAreNotRepeatedAfterACrash() {
        val service = Robolectric.buildService(DatabaseTaskNotificationService::class.java).create().get()
        listOf(
            DatabaseTaskNotificationService.ACTION_DATABASE_CREATE_TASK,
            DatabaseTaskNotificationService.ACTION_DATABASE_SAVE,
            DatabaseTaskNotificationService.ACTION_DATABASE_LOAD_TASK,
        ).forEach { assertEquals(it, Service.START_NOT_STICKY, service.onStartCommand(command(it), 0, 1)) }
        shadowOf(Looper.getMainLooper()).idle()
    }
}
