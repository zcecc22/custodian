package xyz.frentzel.custodian.app.database

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppDatabaseTest {

    private val database = AppDatabase.getInstance(ApplicationProvider.getApplicationContext())

    @Test
    fun fileHistory() {
        val dao = database.fileDatabaseHistoryDao
        dao.deleteAll()
        dao.addOrUpdate(FileDatabaseHistoryEntity("content://a", "A", "content://key", true, null, 1))
        dao.addOrUpdate(FileDatabaseHistoryEntity("content://b", "", null, null, false, 2))
        assertEquals(listOf("content://b", "content://a"), dao.getAll().map { it.databaseUri })

        val a = dao.getByDatabaseUri("content://a")!!
        assertEquals("A", a.databaseAlias)
        assertEquals("content://key", a.keyFileUri)
        assertEquals(true, a.readOnly)
        assertNull(a.userVerification)
        val b = dao.getByDatabaseUri("content://b")!!
        assertNull(b.readOnly)
        assertEquals(false, b.userVerification)

        dao.addOrUpdate(FileDatabaseHistoryEntity("content://a", "A2", "content://key", false, true, 3))
        assertEquals(listOf("A2", ""), dao.getAll().map { it.databaseAlias })
        dao.deleteKeyFileByDatabaseUri("content://a")
        assertNull(dao.getByDatabaseUri("content://a")!!.keyFileUri)
        assertEquals(1, dao.delete(b))
        assertEquals(0, dao.delete(b))
        assertNull(dao.getByDatabaseUri("content://b"))
    }

    @Test
    fun ciphers() {
        val dao = database.cipherDatabaseDao
        dao.deleteAll()
        assertNull(dao.getByDatabaseUri("content://a"))
        dao.addOrUpdate(CipherDatabaseEntity("content://a", "value", "iv"))
        dao.addOrUpdate(CipherDatabaseEntity("content://a", "value2", "iv2"))
        dao.addOrUpdate(CipherDatabaseEntity("content://b", "value3", "iv3"))
        assertEquals("value2", dao.getByDatabaseUri("content://a")!!.encryptedValue)
        assertEquals("iv2", dao.getByDatabaseUri("content://a")!!.specParameters)
        dao.deleteByDatabaseUri("content://a")
        assertNull(dao.getByDatabaseUri("content://a"))
        dao.deleteAll()
        assertNull(dao.getByDatabaseUri("content://b"))
    }
}
