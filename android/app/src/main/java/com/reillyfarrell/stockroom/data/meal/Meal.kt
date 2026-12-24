package com.reillyfarrell.stockroom.data.meal

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/** In grams. Each is null until the person fills it in. */
data class Macros(val protein: Int? = null, val carbs: Int? = null, val fat: Int? = null, val fiber: Int? = null)

/** Something that was eaten. It stays on this phone. */
@Entity(tableName = "meals", indices = [Index("day")])
class Meal(
    @PrimaryKey val id: String,
    val day: LocalDate,
    @ColumnInfo(name = "added_at") val addedAt: Instant,
    /** Can be empty, because a photo may say enough. */
    val name: String,
    /** Null until the person fills it in, which isn't the same as zero. */
    val calories: Int?,
    @Embedded val macros: Macros,
    /**
     * A small JPEG. It's kept here and not in a file, so that it's always deleted
     * together with the meal.
     */
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val photo: ByteArray?,
)

@Dao
interface MealDao {
    @Query("SELECT * FROM meals WHERE day = :day ORDER BY added_at, id")
    fun observeDay(day: LocalDate): Flow<List<Meal>>

    @Query("SELECT * FROM meals WHERE id = :id")
    suspend fun get(id: String): Meal?

    @Upsert
    suspend fun save(meal: Meal)

    @Query("DELETE FROM meals WHERE id = :id")
    suspend fun delete(id: String)
}
