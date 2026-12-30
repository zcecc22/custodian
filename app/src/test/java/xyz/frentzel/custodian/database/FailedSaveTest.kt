package xyz.frentzel.custodian.database

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import xyz.frentzel.custodian.FreshApplication
import xyz.frentzel.custodian.database.action.LoadDatabaseRunnable
import xyz.frentzel.custodian.database.action.ReloadDatabaseRunnable
import xyz.frentzel.custodian.database.action.history.RestoreEntryHistoryDatabaseRunnable
import xyz.frentzel.custodian.database.action.node.ActionNodesValues
import xyz.frentzel.custodian.database.action.node.AddEntryRunnable
import xyz.frentzel.custodian.database.action.node.AddGroupRunnable
import xyz.frentzel.custodian.database.action.node.AfterActionNodesFinish
import xyz.frentzel.custodian.database.action.node.CopyNodesRunnable
import xyz.frentzel.custodian.database.action.node.DeleteNodesRunnable
import xyz.frentzel.custodian.database.action.node.MoveNodesRunnable
import xyz.frentzel.custodian.database.action.node.UpdateEntryRunnable
import xyz.frentzel.custodian.database.action.node.UpdateGroupRunnable
import xyz.frentzel.custodian.database.crypto.kdf.Limits
import xyz.frentzel.custodian.database.element.Database
import xyz.frentzel.custodian.database.element.Entry
import xyz.frentzel.custodian.database.element.Group
import xyz.frentzel.custodian.database.element.MasterCredential
import xyz.frentzel.custodian.tasks.ActionRunnable
import xyz.frentzel.custodian.utils.getBinaryDir

/** The user can cancel a save. Then the open database must be as it was, or a later save writes the rest. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FailedSaveTest {

    @get:Rule val fresh = FreshApplication()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val file = File(app.filesDir, "mine.kdbx")
    private val limits = Limits(isMemorySufficient = { _, _ -> true }, parallelism = 1)
    private val database = ContextualDatabase()
    private val ignore = object : AfterActionNodesFinish() {
        override fun onActionNodesFinish(result: ActionRunnable.Result, actionNodesValues: ActionNodesValues) {}
    }

    private fun Database.group(title: String, parent: Group) =
        createGroup()!!.also { it.title = title; addGroupTo(it, parent) }

    private fun Database.entry(title: String, parent: Group) =
        createEntry()!!.also { it.title = title; addEntryTo(it, parent) }

    @Before
    fun open() {
        Database().apply {
            createData("T", "R", null)
            val a = group("a", rootGroup!!)
            entry("in a", group("inner", a))
            entry("one", a)
            entry("two", group("b", rootGroup!!))
            saveData(File(app.cacheDir, "w.tmp"), { file.outputStream() }, MasterCredential("abc".toCharArray()), limits)
        }
        LoadDatabaseRunnable(app, database, Uri.fromFile(file), MainCredential("abc".toCharArray()),
            false, false, false, null).run()
        assertTrue(database.loaded)
        // Another app changed the file, and the user cancels
        file.appendBytes(byteArrayOf(0))
        database.onFileChanged = { FileChangedAnswer.CANCEL }
    }

    @After
    fun close() = database.clearAndClose(app.getBinaryDir())

    private val root get() = database.rootGroup!!
    private fun group(title: String) = root.getChildGroups().first { it.title == title }
    private fun entry(title: String, group: Group) = group.getChildEntries().first { it.title == title }

    private fun tree(group: Group): String = group.title +
            group.getChildEntries().map { it.title }.sorted() +
            group.getChildGroups().map { tree(it) }.sorted()

    /** Each thing in the tree is in the index, and knows the group that it is in */
    private fun check(group: Group) {
        group.getChildEntries().forEach { entry ->
            assertSame(entry.title, group.groupKDBX, entry.entryKDBX!!.parent)
            assertSame(entry.title, entry.entryKDBX, database.getEntryById(entry.nodeId)!!.entryKDBX)
        }
        group.getChildGroups().forEach { child ->
            assertSame(child.title, group.groupKDBX, child.groupKDBX!!.parent)
            assertSame(child.title, child.groupKDBX, database.getGroupById(child.nodeId)!!.groupKDBX)
            check(child)
        }
    }

    private fun leavesEverythingAsItWas(action: () -> ActionRunnable) {
        val before = tree(root)
        val runnable = action()
        runnable.run()
        assertFalse("says that it worked", runnable.result.isSuccess)
        assertEquals(before, tree(root))
        check(root)
    }

    @Test fun addEntry() = leavesEverythingAsItWas {
        val new = database.getEntryInfoFrom(database.createEntry()!!, raw = true).apply { title = "new" }
        AddEntryRunnable(app, database, group("a").nodeId, new, true, ignore)
    }

    @Test fun updateEntry() = leavesEverythingAsItWas {
        val info = database.getEntryInfoFrom(entry("one", group("a")), raw = true).apply { title = "changed" }
        UpdateEntryRunnable(app, database, info, true, ignore)
    }

    @Test fun updateGroup() = leavesEverythingAsItWas {
        val info = database.getGroupInfoFrom(group("a")).apply { title = "changed" }
        UpdateGroupRunnable(app, database, info, true, ignore)
    }

    @Test fun moveNodes() = leavesEverythingAsItWas {
        MoveNodesRunnable(app, database, group("b").nodeId, listOf(group("a").nodeId),
            listOf(entry("one", group("a")).nodeId), true, ignore)
    }

    @Test fun copyNodes() = leavesEverythingAsItWas {
        CopyNodesRunnable(app, database, group("b").nodeId, listOf(group("a").nodeId),
            listOf(entry("one", group("a")).nodeId), true, ignore)
    }

    private fun delete(groups: List<Group>, entries: List<Entry>) =
        DeleteNodesRunnable(app, database, groups.map { it.nodeId }, entries.map { it.nodeId }, "Bin", true, ignore)

    @Test fun recycleAnEntry() {
        database.ensureRecycleBinExists("Bin")
        leavesEverythingAsItWas { delete(emptyList(), listOf(entry("one", group("a")))) }
    }

    @Test fun recycleAGroup() {
        database.ensureRecycleBinExists("Bin")
        leavesEverythingAsItWas { delete(listOf(group("a")), emptyList()) }
    }

    @Test fun recycleFromTwoGroups() {
        database.ensureRecycleBinExists("Bin")
        leavesEverythingAsItWas { delete(emptyList(), listOf(entry("one", group("a")), entry("two", group("b")))) }
    }

    @Test fun deleteForGood() {
        database.enableRecycleBin(false, "Bin")
        leavesEverythingAsItWas { delete(listOf(group("b")), listOf(entry("one", group("a")))) }
    }

    @Test fun restoreHistory() {
        val one = entry("one", group("a"))
        one.addEntryToHistory(Entry(one, copyHistory = false).apply { title = "older" })
        leavesEverythingAsItWas { RestoreEntryHistoryDatabaseRunnable(app, database, one.nodeId, 0, true) }
    }

    /** Merged or deleted meanwhile */
    @Test fun updateAnEntryThatIsGone() {
        val gone = entry("one", group("a"))
        val info = database.getEntryInfoFrom(gone, raw = true)
        database.deleteEntry(gone)
        database.onFileChanged = { FileChangedAnswer.OVERWRITE }
        leavesEverythingAsItWas { UpdateEntryRunnable(app, database, info, true, ignore) }
    }

    /** The cloud app is offline, or the password was changed elsewhere */
    @Test fun failedReload() = leavesEverythingAsItWas {
        file.writeText("not a database")
        ReloadDatabaseRunnable(app, database, null)
    }
}
