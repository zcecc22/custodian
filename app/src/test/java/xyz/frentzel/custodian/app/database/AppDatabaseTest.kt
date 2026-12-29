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
    fun databaseFile() {
        val dao = database.fileDatabaseHistoryDao
        dao.addOrUpdate(FileDatabaseHistoryEntity("content://a", "A", "content://key", true, null, 1))
        dao.addOrUpdate(FileDatabaseHistoryEntity("content://b", "", null, null, false, 2))

        val a = dao.getByDatabaseUri("content://a")!!
        assertEquals("content://key", a.keyFileUri)
        assertEquals(true, a.readOnly)
        assertNull(a.userVerification)
        val b = dao.getByDatabaseUri("content://b")!!
        assertNull(b.readOnly)
        assertEquals(false, b.userVerification)

        dao.deleteKeyFileByDatabaseUri("content://a")
        assertNull(dao.getByDatabaseUri("content://a")!!.keyFileUri)
        dao.deleteAllExcept("content://b")
        assertNull(dao.getByDatabaseUri("content://a"))
        assertEquals(b, dao.getByDatabaseUri("content://b"))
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
