package com.reillyfarrell.stockroom.data.sync

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import com.reillyfarrell.stockroom.data.ItemEntity
import com.reillyfarrell.stockroom.data.LocationEntity
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/** The table's only row. It's missing until the first sync finishes. */
@Entity(tableName = "sync_progress")
data class SyncProgress(
    @PrimaryKey val id: Int = 0,
    /** Whose data is on this phone. */
    @ColumnInfo(name = "account_id") val accountId: String,
    /** To send with the next sync. */
    val cursor: Long,
    @ColumnInfo(name = "synced_at") val syncedAt: Instant,
)

@Dao
interface SyncDao {
    @Query("SELECT * FROM sync_progress")
    suspend fun progress(): SyncProgress?

    @Query("SELECT * FROM sync_progress")
    fun observeProgress(): Flow<SyncProgress?>

    @Upsert
    suspend fun saveProgress(progress: SyncProgress)

    @Query("SELECT * FROM locations WHERE dirty = 1 LIMIT :limit")
    suspend fun unsentLocations(limit: Int): List<LocationEntity>

    @Query("SELECT * FROM items WHERE dirty = 1 LIMIT :limit")
    suspend fun unsentItems(limit: Int): List<ItemEntity>

    @Query("SELECT (SELECT COUNT(*) FROM locations WHERE dirty = 1) + (SELECT COUNT(*) FROM items WHERE dirty = 1)")
    fun observeUnsentCount(): Flow<Int>

    /** Unlike the screens' queries, these include rows marked as deleted. */
    @Query("SELECT * FROM locations WHERE id = :id")
    suspend fun location(id: String): LocationEntity?

    @Query("SELECT * FROM items WHERE id = :id")
    suspend fun item(id: String): ItemEntity?

    @Upsert
    suspend fun saveLocation(location: LocationEntity)

    @Upsert
    suspend fun saveItem(item: ItemEntity)

    @Query("DELETE FROM items WHERE id = :id")
    suspend fun removeItem(id: String)

    @Query("SELECT COUNT(*) FROM items WHERE location_id = :id AND deleted = 0")
    suspend fun countItems(id: String): Int

    /** Drops deleted locations once the API knows and nothing points at them. */
    @Query(
        """
        DELETE FROM locations
        WHERE deleted = 1 AND dirty = 0 AND id NOT IN (SELECT location_id FROM items)
        """,
    )
    suspend fun removeDeletedLocations()

    @Query("DELETE FROM items")
    suspend fun clearItems()

    @Query("DELETE FROM locations")
    suspend fun clearLocations()

    @Query("DELETE FROM my_foods")
    suspend fun clearMyFoods()

    @Query("DELETE FROM recipes")
    suspend fun clearRecipes()

    @Query("DELETE FROM meals")
    suspend fun clearMeals()

    @Query("DELETE FROM sync_progress")
    suspend fun clearProgress()
}
