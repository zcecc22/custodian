package xyz.frentzel.custodian.database

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import xyz.frentzel.custodian.app.database.PreviousVersion
import xyz.frentzel.custodian.database.action.LoadDatabaseRunnable
import xyz.frentzel.custodian.database.action.MergeDatabaseRunnable
import xyz.frentzel.custodian.database.action.SaveDatabaseRunnable
import xyz.frentzel.custodian.database.crypto.kdf.Limits
import xyz.frentzel.custodian.database.element.Database
import xyz.frentzel.custodian.database.element.MasterCredential
import xyz.frentzel.custodian.database.exception.FileChangedDatabaseException
import xyz.frentzel.custodian.tasks.ActionRunnable
import xyz.frentzel.custodian.utils.getBinaryDir

/** A save must not lose what is in the file, nor say that it worked when it didn't */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SaveTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val file = File(app.filesDir, "mine.kdbx")
    private val previous get() = PreviousVersion.file(app)
    private val limits = Limits(isMemorySufficient = { _, _ -> true }, parallelism = 1)
    private var questions = 0

    @Before
    fun prepare() {
        PreviousVersion.delete(app)
        write("first")
    }

    private fun Database.add(title: String) =
        addEntryTo(createEntry()!!.apply { this.title = title }, rootGroup!!)

    private fun titles(database: Database) = database.rootGroup!!.getChildEntries().map { it.title }.toSet()

    /** What another app, or a sync, does */
    private fun write(vararg titles: String) {
        val bytes = file.takeIf { it.exists() }?.readBytes()
        val database = if (bytes == null) Database().apply { createData("T", "R", null) } else read(file)
        titles.forEach { database.add(it) }
        database.saveData(File(app.cacheDir, "w.tmp"), { file.outputStream() }, credential(PASSWORD), limits)
    }

    private fun credential(password: String) = MasterCredential(password.toCharArray())

    private fun read(file: File, password: String = PASSWORD) = Database().apply {
        loadData(file.inputStream(), credential(password), false, false, app.cacheDir, limits, false, null)
    }

    private fun load(answer: FileChangedAnswer? = null) = ContextualDatabase().also { database ->
        val runnable = LoadDatabaseRunnable(app, database, Uri.fromFile(file),
            MainCredential(PASSWORD.toCharArray()), false, false, false, null)
        runnable.run()
        assertTrue(runnable.result.isSuccess)
        database.onFileChanged = { questions++; answer!! }
    }

    private fun ActionRunnable.finish() = apply { run() }.result

    private fun save(database: ContextualDatabase, credential: MainCredential? = null) =
        SaveDatabaseRunnable(app, database, true, credential).finish()

    @Test
    fun savesWithoutAQuestionAndKeepsThePreviousVersion() {
        val database = load()
        repeat(3) { i ->
            val before = file.readBytes()
            database.add("entry $i")
            assertTrue(save(database).isSuccess)
            assertArrayEquals(before, previous.readBytes())
        }
        assertEquals(setOf("first", "entry 0", "entry 1", "entry 2"), titles(read(file)))
        assertEquals(0, questions)
        assertEquals(listOf(previous.name), previous.parentFile!!.list()!!.toList())
    }

    @Test
    fun mergeKeepsBothSides() {
        val database = load(FileChangedAnswer.MERGE)
        database.add("mine")
        write("synced")
        assertTrue(save(database).isSuccess)
        assertEquals(setOf("first", "mine", "synced"), titles(read(file)))
        // And that is the version it knows from now on
        assertTrue(save(database).isSuccess)
        assertEquals(1, questions)
    }

    @Test
    fun overwriteKeepsTheOtherVersionAside() {
        val database = load(FileChangedAnswer.OVERWRITE)
        database.add("mine")
        write("synced")
        assertTrue(save(database).isSuccess)
        assertEquals(setOf("first", "mine"), titles(read(file)))
        assertEquals(setOf("first", "synced"), titles(read(previous)))
    }

    @Test
    fun cancelWritesNothing() {
        val database = load(FileChangedAnswer.CANCEL)
        database.add("mine")
        write("synced")
        val synced = file.readBytes()
        repeat(2) {
            val result = save(database)
            assertFalse(result.isSuccess)
            assertTrue(result.exception is FileChangedDatabaseException)
        }
        assertArrayEquals(synced, file.readBytes())
        assertFalse(previous.exists())
        assertEquals(2, questions)
    }

    @Test
    fun mergeActionThenSavesWithoutAQuestion() {
        val database = load()
        database.add("mine")
        write("synced")
        assertTrue(MergeDatabaseRunnable(app, null, null, database, true, null).finish().isSuccess)
        assertEquals(setOf("first", "mine", "synced"), titles(read(file)))
        assertEquals(0, questions)
    }

    @Test
    fun failedMergeActionDoesNotCountAsRead() {
        val database = load(FileChangedAnswer.CANCEL)
        file.writeText("not a database at all")
        assertFalse(MergeDatabaseRunnable(app, null, null, database, true, null).finish().isSuccess)
        assertFalse(save(database).isSuccess)
        assertEquals(1, questions)
    }

    @Test
    fun brokenSaveLeavesThePreviousVersion() {
        val database = load()
        val before = file.readBytes()
        database.add("mine")
        // The folder is gone, as when a cloud app is removed
        val gone = Uri.fromFile(File(app.filesDir, "gone/mine.kdbx"))
        database.fileUri = gone
        assertFalse(save(database).isSuccess)
        database.fileUri = Uri.fromFile(file)
        assertTrue(save(database).isSuccess)
        assertArrayEquals(before, previous.readBytes())
    }

    @Test
    fun previousVersionOutlivesLockAndUnlock() {
        val database = load()
        val before = file.readBytes()
        assertTrue(save(database).isSuccess)
        database.clearAndClose(app.getBinaryDir())
        load()
        assertArrayEquals(before, previous.readBytes())
    }

    @Test
    fun newPasswordForgetsThePreviousVersion() {
        val database = load()
        assertTrue(save(database).isSuccess)
        assertTrue(previous.exists())
        assertTrue(save(database, MainCredential("other".toCharArray())).isSuccess)
        assertFalse(previous.exists())
        assertEquals(setOf("first"), titles(read(file, "other")))
    }

    private companion object {
        const val PASSWORD = "correct horse"
    }
}
