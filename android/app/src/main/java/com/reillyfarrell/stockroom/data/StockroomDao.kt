package com.reillyfarrell.stockroom.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.reillyfarrell.stockroom.data.food.MyFood
import java.time.LocalDate
import com.reillyfarrell.stockroom.data.measure.Amount
import com.reillyfarrell.stockroom.data.measure.Measure
import com.reillyfarrell.stockroom.data.measure.Use
import com.reillyfarrell.stockroom.data.measure.densityOf
import kotlinx.coroutines.flow.Flow

@Dao
interface StockroomDao {
    @Query(
        """
        SELECT l.id, l.name, COUNT(i.id) AS item_count
        FROM locations l
        LEFT JOIN items i ON i.location_id = l.id AND i.deleted = 0
        WHERE l.deleted = 0
        GROUP BY l.id
        ORDER BY l.name COLLATE NOCASE, l.id
        """,
    )
    fun observeLocations(): Flow<List<LocationWithCount>>

    @Query("SELECT * FROM locations WHERE id = :id AND deleted = 0")
    fun observeLocation(id: String): Flow<LocationEntity?>

    @Query("SELECT * FROM locations WHERE id = :id AND deleted = 0")
    suspend fun getLocation(id: String): LocationEntity?

    @Upsert
    suspend fun saveLocation(location: LocationEntity)

    @Query("SELECT COUNT(*) FROM items WHERE location_id = :id AND deleted = 0")
    suspend fun countItems(id: String): Int

    @Query("UPDATE locations SET deleted = 1, dirty = 1 WHERE id = :id")
    suspend fun markLocationDeleted(id: String)

    /** Returns false, and deletes nothing, if the location still holds items. */
    @Transaction
    suspend fun deleteLocationIfEmpty(id: String): Boolean {
        if (countItems(id) > 0) return false
        markLocationDeleted(id)
        return true
    }

    @Query(
        """
        SELECT * FROM items WHERE location_id = :locationId AND deleted = 0
        ORDER BY name COLLATE NOCASE, id
        """,
    )
    fun observeItemsIn(locationId: String): Flow<List<ItemEntity>>

    /** Includes items that have already expired. */
    @Query(
        """
        SELECT i.*, l.name AS location_name
        FROM items i JOIN locations l ON l.id = i.location_id
        WHERE i.deleted = 0 AND i.expires_on <= :lastDay AND i.quantity > 0
        ORDER BY i.expires_on, i.name COLLATE NOCASE, i.id
        """,
    )
    fun observeExpiringBy(lastDay: LocalDate): Flow<List<ItemWithLocation>>

    @Query(
        """
        SELECT i.*, l.name AS location_name
        FROM items i JOIN locations l ON l.id = i.location_id
        WHERE i.deleted = 0 AND i.quantity <= i.low_stock_threshold
        ORDER BY i.quantity, i.name COLLATE NOCASE, i.id
        """,
    )
    fun observeRunningLow(): Flow<List<ItemWithLocation>>

    @Query(
        """
        SELECT i.*, l.name AS location_name
        FROM items i JOIN locations l ON l.id = i.location_id
        WHERE i.deleted = 0 AND i.barcode = :barcode
        ORDER BY l.name COLLATE NOCASE, i.name COLLATE NOCASE, i.id
        """,
    )
    suspend fun findByBarcode(barcode: String): List<ItemWithLocation>

    @Query(
        """
        SELECT i.*, l.name AS location_name
        FROM items i JOIN locations l ON l.id = i.location_id
        WHERE i.deleted = 0 AND i.name = :name COLLATE NOCASE
        ORDER BY l.name COLLATE NOCASE, i.id
        """,
    )
    suspend fun findByName(name: String): List<ItemWithLocation>

    @Query("SELECT * FROM items WHERE id = :id AND deleted = 0")
    suspend fun getItem(id: String): ItemEntity?

    @Upsert
    suspend fun saveItem(item: ItemEntity)

    @Query("UPDATE items SET deleted = 1, dirty = 1 WHERE id = :id")
    suspend fun markItemDeleted(id: String)

    @Query(
        """
        UPDATE items SET quantity = MAX(0, quantity + :change), dirty = 1
        WHERE id = :id AND deleted = 0
        """,
    )
    suspend fun addToQuantity(id: String, change: Int)

    /** Stops at zero. */
    @Transaction
    suspend fun changeQuantity(id: String, change: Int) {
        refillEmpty()
        addToQuantity(id, change)
        refillEmpty()
    }

    /** When something runs out, the next one starts full. */
    @Query("UPDATE measures SET `left` = size WHERE item_id IN (SELECT id FROM items WHERE quantity = 0)")
    suspend fun refillEmpty()

    @Query("SELECT * FROM measures")
    fun observeMeasures(): Flow<List<Measure>>

    @Query("SELECT * FROM measures WHERE item_id = :itemId")
    suspend fun getMeasure(itemId: String): Measure?

    @Upsert
    suspend fun saveMeasure(measure: Measure)

    @Query("DELETE FROM measures WHERE item_id = :itemId")
    suspend fun removeMeasure(itemId: String)

    /** Includes items that have run out. */
    @Query(
        """
        SELECT i.*, l.name AS location_name
        FROM items i JOIN locations l ON l.id = i.location_id
        WHERE i.deleted = 0 AND i.id IN (:ids)
        """,
    )
    fun observeItems(ids: List<String>): Flow<List<ItemWithLocation>>

    /**
     * Subtracts everything together, stopping at zero. For each amount, returns how
     * much was really taken, or null if the item is gone or isn't measured that way.
     * A negative amount puts something back.
     */
    @Transaction
    suspend fun use(uses: List<Use>): List<Amount?> = uses.map { use ->
        val item = getItem(use.itemId) ?: return@map null
        if (use.count > 0) changeQuantity(item.id, -use.count)
        val measure = getMeasure(item.id)
        if (use.amount == null || measure == null) return@map null
        val wanted = use.amount.convertTo(measure.unit, densityOf(item.name)) ?: return@map null
        val had = measure.total(item.quantity).value
        val taken = minOf(wanted.value, had)
        val (quantity, now) = measure.withTotal(had - taken)
        if (quantity != item.quantity) addToQuantity(item.id, quantity - item.quantity)
        saveMeasure(now)
        Amount(taken, measure.unit)
    }

    /**
     * Adds each item, or raises the quantity of one with the same name in the same
     * place. Its expiry date stays, since that's the one to use first, unless it had run out.
     */
    @Transaction
    suspend fun stockUp(items: List<ItemEntity>) {
        refillEmpty()
        items.forEach { bought ->
            val have = findByName(bought.name).map { it.item }.filter { it.locationId == bought.locationId }.maxByOrNull { it.quantity }
            saveItem(
                have?.copy(
                    quantity = have.quantity + bought.quantity,
                    expiresOn = if (have.quantity == 0) bought.expiresOn else have.expiresOn,
                    sync = have.sync.copy(dirty = true),
                ) ?: bought,
            )
        }
    }

    @Query("SELECT * FROM my_foods")
    suspend fun getMyFoods(): List<MyFood>

    @Upsert
    suspend fun saveMyFood(food: MyFood)

    @Query(
        """
        SELECT i.*, l.name AS location_name
        FROM items i JOIN locations l ON l.id = i.location_id
        WHERE i.deleted = 0 AND i.quantity > 0
        ORDER BY i.name COLLATE NOCASE, i.id
        """,
    )
    fun observeInStock(): Flow<List<ItemWithLocation>>
}
