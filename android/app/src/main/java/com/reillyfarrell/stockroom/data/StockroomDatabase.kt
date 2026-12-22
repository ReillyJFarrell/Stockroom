package com.reillyfarrell.stockroom.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import java.time.LocalDate

@Database(entities = [LocationEntity::class, ItemEntity::class], version = 1)
@TypeConverters(DateConverters::class)
abstract class StockroomDatabase : RoomDatabase() {
    abstract fun dao(): StockroomDao
}

/** Stored as YYYY-MM-DD, which also sorts and compares correctly as text. */
class DateConverters {
    @TypeConverter
    fun toText(date: LocalDate?): String? = date?.toString()

    @TypeConverter
    fun toDate(text: String?): LocalDate? = text?.let(LocalDate::parse)
}
