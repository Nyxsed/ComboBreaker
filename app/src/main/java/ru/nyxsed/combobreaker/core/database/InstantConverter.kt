package ru.nyxsed.combobreaker.core.database

import androidx.room.TypeConverter
import java.time.Instant

/** Stores [Instant] as epoch milliseconds (INTEGER). */
class InstantConverter {
    @TypeConverter
    fun fromEpochMillis(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)

    @TypeConverter
    fun toEpochMillis(instant: Instant?): Long? = instant?.toEpochMilli()
}
