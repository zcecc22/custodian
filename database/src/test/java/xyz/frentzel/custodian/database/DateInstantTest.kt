package xyz.frentzel.custodian.database

import android.os.Parcel
import xyz.frentzel.custodian.database.element.DateInstant
import xyz.frentzel.custodian.database.element.DateInstant.Companion.fromDotNetSeconds
import xyz.frentzel.custodian.database.element.DateInstant.Companion.fromISO8601Format
import xyz.frentzel.custodian.database.element.DateInstant.Companion.toDotNetSeconds
import xyz.frentzel.custodian.database.element.DateInstant.Companion.toISO8601Format
import xyz.frentzel.custodian.utils.bytes5ToDate
import xyz.frentzel.custodian.utils.dateTo5Bytes
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.TimeZone

/**
 * Dates are stored in the database files: every format must stay as other KeePass apps know it
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DateInstantTest {

    private val zone = TimeZone.getDefault()

    @Before
    fun setZone() = TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))

    @After
    fun resetZone() = TimeZone.setDefault(zone)

    @Test
    fun iso8601() {
        val date = "2024-02-29T23:59:58Z".fromISO8601Format()
        assertEquals(1709251198000L, date.toMilliseconds())
        assertEquals("2024-02-29T23:59:58Z", date.toISO8601Format())
        assertEquals("1601-01-01T00:00:00Z", "1601-01-01T00:00:00Z".fromISO8601Format().toISO8601Format())
        assertEquals("0001-01-01T00:00:00Z", "0001-01-01T00:00:00Z".fromISO8601Format().toISO8601Format())
        // Without the leading zeros
        assertEquals("2024-01-05T01:02:03Z", "2024-1-5T1:2:3Z".fromISO8601Format().toISO8601Format())
    }

    @Test
    fun invalidIso8601IsNow() {
        val before = System.currentTimeMillis() / 1000 * 1000 // dates have whole seconds
        val date = "yesterday".fromISO8601Format().toMilliseconds()
        assertTrue(date in before..System.currentTimeMillis())
    }

    @Test
    fun dotNetSeconds() {
        assertEquals(0L, 62135596800L.fromDotNetSeconds().toMilliseconds())
        assertEquals(1709251198000L, 63844847998L.fromDotNetSeconds().toMilliseconds())
        assertEquals(63844847998L, 63844847998L.fromDotNetSeconds().toDotNetSeconds())
        // Corrupted dates
        assertEquals(0L, 0L.fromDotNetSeconds().toMilliseconds())
        assertEquals(0L, (-5L).fromDotNetSeconds().toMilliseconds())
        Long.MAX_VALUE.fromDotNetSeconds()
    }

    @Test
    fun neverExpires() {
        assertEquals("2999-11-28T23:59:59Z", DateInstant.NEVER_EXPIRES.toISO8601Format())
        assertEquals(94636425599L, DateInstant.NEVER_EXPIRES.toDotNetSeconds())
    }

    @Test
    fun kdbDatesAreLocal() {
        val date = "2008-01-02T03:04:05Z".fromISO8601Format()
        assertEquals(22, date.getHour())
        val bytes = dateTo5Bytes(date)
        assertArrayEquals(byteArrayOf(0x1f, 0x60, 0x43, 0x61, 0x05), bytes)
        assertEquals("2008-01-02T03:04:05Z", bytes5ToDate(bytes).toISO8601Format())
    }

    @Test
    fun customFieldText() {
        assertText("2024-02-29T23:59Z", DateInstant.Type.DATE_TIME, 1709251140000L)
        assertText("2024-02-29Z", DateInstant.Type.DATE, 1709164800000L)
        assertText("23:59Z", DateInstant.Type.TIME, 86340000L)
    }

    private fun assertText(text: String, type: DateInstant.Type, millis: Long) {
        // The type is found from the text when it differs from the expected one
        DateInstant.Type.entries.forEach { expected ->
            val date = DateInstant(text, expected)
            assertEquals(type, date.type)
            assertEquals(millis, date.toMilliseconds())
            assertEquals(text, date.toString())
        }
    }

    @Test(expected = Exception::class)
    fun invalidTextIsRefused() {
        DateInstant("tomorrow")
    }

    @Test
    fun pickedDateAndTimeAreLocal() {
        val date = "2024-01-31T15:00:42Z".fromISO8601Format()
        date.setDate(2024, 2, 29)
        assertEquals("2024-02-29T15:00:42Z", date.toISO8601Format())
        date.setTime(23, 5)
        assertEquals("2024-03-01T04:05:42Z", date.toISO8601Format())
        assertEquals(listOf(2024, 2, 29, 23, 5, 42), date.run {
            listOf(getYear(), getMonth(), getDay(), getHour(), getMinute(), getSecond())
        })
    }

    @Test
    fun expiry() {
        assertTrue("2024-01-31T15:00:42Z".fromISO8601Format().isCurrentlyExpire())
        assertFalse(DateInstant.NEVER_EXPIRES.isCurrentlyExpire())
        assertFalse(DateInstant.IN_ONE_MONTH_DATE.isCurrentlyExpire())
        assertFalse(DateInstant(DateInstant.Type.DATE).isCurrentlyExpire())
    }

    @Test
    fun parcel() {
        val parcel = Parcel.obtain()
        val date = DateInstant("2024-02-29Z", DateInstant.Type.DATE)
        date.writeToParcel(parcel, 0)
        parcel.setDataPosition(0)
        val copy = DateInstant(parcel)
        assertEquals(date, copy)
        assertTrue(date.isEquals(copy))
        parcel.recycle()
    }
}
