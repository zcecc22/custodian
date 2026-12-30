package xyz.frentzel.custodian.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import xyz.frentzel.custodian.database.element.Attachment
import xyz.frentzel.custodian.database.element.DateInstant
import xyz.frentzel.custodian.database.element.database.DatabaseKDBX
import xyz.frentzel.custodian.database.element.entry.EntryKDBX
import xyz.frentzel.custodian.database.element.group.GroupKDBX
import xyz.frentzel.custodian.database.element.node.NodeIdUUID
import xyz.frentzel.custodian.database.merge.DatabaseKDBXMerger
import java.time.Instant
import java.util.UUID

/** Two versions of the same database, changed on two devices */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MergeTest {

    private val rootId = UUID.randomUUID()

    private fun at(minute: Int) = DateInstant(Instant.parse("2026-01-01T10:%02d:00Z".format(minute)))

    private fun database() = DatabaseKDBX("D", "Root").apply {
        val root = rootGroup!!
        removeGroupIndex(root)
        root.nodeId = NodeIdUUID(rootId)
        addGroupIndex(root)
    }

    private fun DatabaseKDBX.group(id: UUID, parent: GroupKDBX, minute: Int = 0) = createGroup().also {
        it.nodeId = NodeIdUUID(id)
        it.title = id.toString()
        addGroupTo(it, parent)
        it.lastModificationTime = at(minute)
    }

    private fun DatabaseKDBX.entry(id: UUID, parent: GroupKDBX, minute: Int = 0) = createEntry().also {
        it.nodeId = NodeIdUUID(id)
        it.title = id.toString()
        addEntryTo(it, parent)
        it.lastModificationTime = at(minute)
    }

    private fun DatabaseKDBX.file(name: String, content: String): Attachment {
        val binary = buildNewBinaryAttachment(smallSize = true, compression = false, protection = false)
        binary.getOutputDataStream(binaryCache).use { it.write(content.toByteArray()) }
        return Attachment(name, binary)
    }

    private fun DatabaseKDBX.files(entry: EntryKDBX) = entry.getAttachments(attachmentPool).associate {
        it.name to String(it.binaryData.getInputDataStream(binaryCache).use { stream -> stream.readBytes() })
    }

    private fun DatabaseKDBX.reachableGroups(): Set<UUID> {
        fun below(group: GroupKDBX): List<UUID> = listOf(group.id) + group.getChildGroups().flatMap { below(it) }
        return below(rootGroup!!).toSet()
    }

    @Test(timeout = 20_000)
    fun nestedGroupsDeletedElsewhere() {
        val (a, b, c) = List(3) { UUID.randomUUID() }
        val kept = UUID.randomUUID()
        val mine = database().apply {
            val inner = group(c, group(b, group(a, rootGroup!!)))
            entry(kept, inner, minute = 5)
        }
        val theirs = database().apply { listOf(a, b, c).forEach { addDeletedObject(it) } }

        DatabaseKDBXMerger(mine).merge(theirs)

        assertEquals(setOf(rootId), mine.reachableGroups())
        // Not deleted there, so it moves to the nearest group that is left
        assertEquals(listOf(kept), mine.rootGroup!!.getChildEntries().map { it.id })
    }

    /** An export from Vault names neither group */
    @Test
    fun ownBinAndTemplatesAreKept() {
        val (bin, templates) = List(2) { UUID.randomUUID() }
        val mine = database().apply {
            recycleBinUUID = group(bin, rootGroup!!).id
            entryTemplatesGroup = group(templates, rootGroup!!).id
            recycleBinChanged = at(1)
            entryTemplatesGroupChanged = at(1)
        }

        DatabaseKDBXMerger(mine).merge(database())

        assertEquals(bin, mine.recycleBinUUID)
        assertEquals(templates, mine.entryTemplatesGroup)
    }

    @Test
    fun historyKeepsItsOwnAttachments() {
        val id = UUID.randomUUID()
        val mine = database().apply {
            entry(UUID.randomUUID(), rootGroup!!).putAttachment(file("mine.txt", "mine"), attachmentPool)
        }
        val theirs = database().apply {
            val entry = entry(id, rootGroup!!, minute = 5)
            entry.addEntryToHistory(EntryKDBX().apply {
                updateWith(entry, copyHistory = false, updateParents = false)
                putAttachment(file("old.txt", "old"), attachmentPool)
                lastModificationTime = at(1)
            })
            entry.putAttachment(file("new.txt", "new"), attachmentPool)
        }

        DatabaseKDBXMerger(mine).merge(theirs)

        val merged = mine.getEntryById(NodeIdUUID(id))!!
        assertEquals(mapOf("new.txt" to "new"), mine.files(merged))
        assertEquals(mapOf("old.txt" to "old"), mine.files(merged.getHistory().single()))
    }

    @Test
    fun groupsMovedIntoEachOtherStayInTheTree() {
        val (a, b) = List(2) { UUID.randomUUID() }
        // Here A went into B, there B went into A, later
        val mine = database().apply { group(a, group(b, rootGroup!!, minute = 1), minute = 2) }
        val theirs = database().apply { group(b, group(a, rootGroup!!, minute = 1), minute = 3) }

        DatabaseKDBXMerger(mine).merge(theirs)

        assertEquals(setOf(rootId, a, b), mine.reachableGroups())
    }

    @Test
    fun anEntryDeletedElsewhereGoes() {
        val id = UUID.randomUUID()
        val mine = database().apply { entry(id, rootGroup!!) }
        DatabaseKDBXMerger(mine).merge(database().apply { addDeletedObject(id) })
        assertNull(mine.getEntryById(NodeIdUUID(id)))
        assertEquals(listOf(id), mine.deletedObjects.map { it.uuid })
    }

    @Test
    fun aGroupDeletedHereDoesNotComeBack() {
        val (group, entry) = List(2) { UUID.randomUUID() }
        val mine = database().apply { listOf(group, entry).forEach { addDeletedObject(it) } }
        val theirs = database().apply { entry(entry, group(group, rootGroup!!)) }
        DatabaseKDBXMerger(mine).merge(theirs)
        assertEquals(setOf(rootId), mine.reachableGroups())
    }

    /** A file holds whole seconds, the open database milliseconds */
    @Test
    fun anUnchangedEntryGetsNoHistory() {
        val id = UUID.randomUUID()
        val mine = database().apply {
            entry(id, rootGroup!!).lastModificationTime = DateInstant(Instant.parse("2026-01-01T10:00:00.500Z"))
        }
        val file = database().apply { entry(id, rootGroup!!) }
        repeat(2) { DatabaseKDBXMerger(mine).merge(file) }
        assertEquals(0, mine.getEntryById(NodeIdUUID(id))!!.getHistory().size)
    }

    /** The name was "Recycle bin" before: the same group is used again */
    @Test
    fun aRecycleBinIsFoundByNameInAnyCase() {
        val id = UUID.randomUUID()
        val mine = database().apply { group(id, rootGroup!!).title = "Recycle bin" }
        mine.ensureRecycleBinExists("Recycle Bin")
        assertEquals(id, mine.recycleBin!!.id)
        assertEquals("Recycle bin", mine.recycleBin!!.title)
    }
}
