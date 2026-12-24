package com.reillyfarrell.stockroom.data

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.reillyfarrell.stockroom.data.food.MyFood
import com.reillyfarrell.stockroom.data.meal.Meal
import com.reillyfarrell.stockroom.data.meal.MealDao
import com.reillyfarrell.stockroom.data.measure.Measure
import com.reillyfarrell.stockroom.data.recipe.Recipe
import com.reillyfarrell.stockroom.data.recipe.RecipeDao
import com.reillyfarrell.stockroom.data.sync.SyncDao
import com.reillyfarrell.stockroom.data.sync.SyncProgress
import java.time.Instant
import java.time.LocalDate

@Database(
    entities = [
        LocationEntity::class,
        ItemEntity::class,
        SyncProgress::class,
        MyFood::class,
        Recipe::class,
        Measure::class,
        Meal::class,
    ],
    version = 6,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
    ],
)
@TypeConverters(DateConverters::class)
abstract class StockroomDatabase : RoomDatabase() {
    abstract fun dao(): StockroomDao

    abstract fun syncDao(): SyncDao

    abstract fun recipeDao(): RecipeDao

    abstract fun mealDao(): MealDao
}

/** Dates are stored as YYYY-MM-DD, which also sorts and compares correctly as text. */
class DateConverters {
    @TypeConverter
    fun toText(date: LocalDate?): String? = date?.toString()

    @TypeConverter
    fun toDate(text: String?): LocalDate? = text?.let(LocalDate::parse)

    @TypeConverter
    fun toMillis(instant: Instant?): Long? = instant?.toEpochMilli()

    @TypeConverter
    fun toInstant(millis: Long?): Instant? = millis?.let(Instant::ofEpochMilli)
}
