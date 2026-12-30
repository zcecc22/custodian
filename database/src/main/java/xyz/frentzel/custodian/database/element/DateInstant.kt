/*
 * Copyright 2019 Jeremy Jamet / Kunzisoft.
 *
 * This file is part of KeePassDX.
 *
 *  KeePassDX is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 *
 *  KeePassDX is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with KeePassDX.  If not, see <http://www.gnu.org/licenses/>.
 *
 */
package xyz.frentzel.custodian.database.element

import android.os.Parcel
import android.os.Parcelable
import android.util.Log
import xyz.frentzel.custodian.utils.readEnum
import xyz.frentzel.custodian.utils.writeEnum
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.ResolverStyle
import java.time.format.SignStyle
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit
import java.util.Locale


class DateInstant : Parcelable {

    private var mInstant: Instant = now()
    private var mType: Type = Type.DATE_TIME

    val instant: Instant
        get() = mInstant

    var type: Type
        get() = mType
        set(value) {
            mType = value
        }

    constructor(source: DateInstant) {
        this.mInstant = source.mInstant
        this.mType = source.mType
    }

    constructor(instant: Instant, type: Type = Type.DATE_TIME) {
        mInstant = instant.truncatedTo(ChronoUnit.SECONDS)
        mType = type
    }

    private fun parse(value: String, type: Type): Instant {
        return when (type) {
            Type.DATE_TIME -> LocalDateTime.parse(value, dateTimeFormat)
            Type.DATE -> LocalDate.parse(value, dateFormat).atStartOfDay()
            Type.TIME -> LocalTime.parse(value, timeFormat).atDate(LocalDate.ofEpochDay(0))
        }.toInstant(ZoneOffset.UTC)
    }

    constructor(string: String, type: Type = Type.DATE_TIME) {
        try {
            mInstant = parse(string, type)
            mType = type
        } catch (_: Exception) {
            // Retry with second format
            try {
                when (type) {
                    Type.TIME -> {
                        mInstant = parse(string, Type.DATE)
                        mType = Type.DATE
                    }
                    else -> {
                        mInstant = parse(string, Type.TIME)
                        mType = Type.TIME
                    }
                }
            } catch (_: Exception) {
                // Retry with third format
                when (type) {
                    Type.DATE, Type.TIME -> {
                        mInstant = parse(string, Type.DATE_TIME)
                        mType = Type.DATE_TIME
                    }
                    else -> {
                        mInstant = parse(string, Type.DATE)
                        mType = Type.DATE
                    }
                }
            }
        }
    }

    constructor(charArray: CharArray, type: Type = Type.DATE_TIME)
            : this(String(charArray), type)

    constructor(type: Type) {
        mType = type
    }

    constructor()

    constructor(parcel: Parcel) {
        mInstant = Instant.ofEpochMilli(parcel.readLong())
        mType = parcel.readEnum<Type>() ?: mType
    }

    override fun describeContents(): Int {
        return 0
    }

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeLong(mInstant.toEpochMilli())
        dest.writeEnum(mType)
    }

    private fun local(): ZonedDateTime = mInstant.atZone(ZoneId.systemDefault())

    fun setDate(year: Int, month: Int, day: Int) {
        mInstant = local()
            .with(LocalDate.of(year, month, day))
            .toInstant()
    }

    fun setTime(hour: Int, minute: Int) {
        mInstant = local()
            .withHour(hour)
            .withMinute(minute)
            .toInstant()
    }

    fun getYear(): Int {
        return local().year
    }

    fun getMonth(): Int {
        return local().monthValue
    }

    fun getDay(): Int {
        return local().dayOfMonth
    }

    fun getHour(): Int {
        return local().hour
    }

    fun getMinute(): Int {
        return local().minute
    }

    fun getSecond(): Int {
        return local().second
    }

    // If expireDate is before NEVER_EXPIRE date less 1 month (to be sure)
    // it is not expires
    fun isNeverExpires(): Boolean {
        return mInstant.isBefore(NEVER_EXPIRES.instant.minus(Duration.ofDays(30)))
    }

    fun isCurrentlyExpire(): Boolean {
        return when (type) {
            Type.DATE -> local().toLocalDate().isBefore(LocalDate.now())
            Type.TIME -> local().toLocalTime().isBefore(LocalTime.now())
            else -> local().toLocalDateTime().isBefore(LocalDateTime.now())
        }
    }

    /**
     * Returns:
     * the number of milliseconds since 1970-01-01T00:00:00Z
     */
    fun toMilliseconds(): Long {
        return mInstant.toEpochMilli()
    }

    override fun toString(): String {
        return when (type) {
            Type.DATE -> dateFormat.format(mInstant)
            Type.TIME -> timeFormat.format(mInstant)
            else -> dateTimeFormat.format(mInstant)
        }
    }

    fun toCharArray(): CharArray {
        return toString().toCharArray()
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DateInstant) return false

        if (mType != other.mType) return false
        if (mType == Type.DATE || mType == Type.DATE_TIME) {
            if (getYear() != other.getYear()) return false
            if (getMonth() != other.getMonth()) return false
            if (getDay() != other.getDay()) return false
            if (getHour() != other.getHour()) return false
        }
        if (mType == Type.TIME || mType == Type.DATE_TIME) {
            if (getMinute() != other.getMinute()) return false
            if (getSecond() != other.getSecond()) return false
        }
        return true
    }

    override fun hashCode(): Int {
        var result = mInstant.hashCode()
        result = 31 * result + mType.hashCode()
        return result
    }

    fun isBefore(dateInstant: DateInstant): Boolean {
        return this.mInstant.isBefore(dateInstant.mInstant)
    }

    fun isAfter(dateInstant: DateInstant): Boolean {
        return this.mInstant.isAfter(dateInstant.mInstant)
    }

    fun isEquals(dateInstant: DateInstant): Boolean {
        return this.mInstant == dateInstant.mInstant
    }

    fun compareTo(other: DateInstant): Int {
        return mInstant.compareTo(other.mInstant)
    }

    enum class Type {
        DATE_TIME, DATE, TIME
    }

    companion object {

        private val TAG = DateInstant::class.java.name

        // Seconds from 0001-01-01T00:00:00Z, the epoch of .NET, to 1970-01-01T00:00:00Z
        private const val EPOCH_OFFSET = 62135596800L
        // 9999-12-31T23:59:59Z, the last date of .NET, in seconds from 1970-01-01T00:00:00Z
        private const val LAST_SECOND = 253402300799L

        val NEVER_EXPIRES = DateInstant(Instant.parse("2999-11-28T23:59:59Z"))
        val IN_ONE_MONTH_DATE_TIME = DateInstant(
                Instant.now().plus(Duration.ofDays(30)), Type.DATE_TIME)
        val IN_ONE_MONTH_DATE = DateInstant(
                Instant.now().plus(Duration.ofDays(30)), Type.DATE)
        val IN_ONE_HOUR_TIME = DateInstant(
                Instant.now().plus(Duration.ofHours(1)), Type.TIME)

        private val dateFormat = dateFormatter { date().appendLiteral('Z') }
        private val timeFormat = dateFormatter { time().appendLiteral('Z') }
        private val dateTimeFormat = dateFormatter {
            date().appendLiteral('T').time().appendLiteral('Z')
        }
        private val ISO8601Format = dateFormatter {
            date().appendLiteral('T').time()
                .appendLiteral(':').appendValue(ChronoField.SECOND_OF_MINUTE, 2).appendLiteral('Z')
        }

        /** Always written in UTC with leading zeros, which can be missing when read */
        private fun dateFormatter(
            append: DateTimeFormatterBuilder.() -> DateTimeFormatterBuilder
        ): DateTimeFormatter {
            return DateTimeFormatterBuilder()
                .parseLenient()
                .parseCaseInsensitive()
                .append()
                .toFormatter(Locale.ROOT)
                .withZone(ZoneOffset.UTC)
                .withResolverStyle(ResolverStyle.STRICT)
        }

        private fun DateTimeFormatterBuilder.date() = this
            .appendValue(ChronoField.YEAR, 4, 9, SignStyle.NORMAL).appendLiteral('-')
            .appendValue(ChronoField.MONTH_OF_YEAR, 2).appendLiteral('-')
            .appendValue(ChronoField.DAY_OF_MONTH, 2)

        private fun DateTimeFormatterBuilder.time() = this
            .appendValue(ChronoField.HOUR_OF_DAY, 2).appendLiteral(':')
            .appendValue(ChronoField.MINUTE_OF_HOUR, 2)

        // A file stores whole seconds. With more here, a merge would take an entry for newer than itself.
        private fun now(): Instant = Instant.now().truncatedTo(ChronoUnit.SECONDS)

        fun Long.fromDotNetSeconds(): DateInstant {
            // Switch corrupted dates to a date that won't cause issues on the client
            val seconds = coerceIn(EPOCH_OFFSET, EPOCH_OFFSET + LAST_SECOND) - EPOCH_OFFSET
            return DateInstant(Instant.ofEpochSecond(seconds))
        }

        fun DateInstant.toDotNetSeconds(): Long {
            return mInstant.epochSecond + EPOCH_OFFSET
        }

        fun String.fromISO8601Format(): DateInstant {
            return DateInstant(try {
                LocalDateTime.parse(this, ISO8601Format).toInstant(ZoneOffset.UTC)
            } catch (e: Exception) {
                Log.e(TAG, "Unable to parse date time $this", e)
                now()
            })
        }

        fun DateInstant.toISO8601Format(): String {
            return ISO8601Format.format(this.instant)
        }

        @JvmField
        val CREATOR: Parcelable.Creator<DateInstant> = object : Parcelable.Creator<DateInstant> {
            override fun createFromParcel(parcel: Parcel): DateInstant {
                return DateInstant(parcel)
            }

            override fun newArray(size: Int): Array<DateInstant?> {
                return arrayOfNulls(size)
            }
        }
    }
}
