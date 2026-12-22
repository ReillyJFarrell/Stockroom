package com.reillyfarrell.stockroom.data

import com.reillyfarrell.stockroom.data.food.MyFood
import com.reillyfarrell.stockroom.data.measure.Amount
import com.reillyfarrell.stockroom.data.measure.Measure
import com.reillyfarrell.stockroom.data.measure.Use
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

/** The parts of an item that a person fills in. */
data class ItemDetails(
    val locationId: String,
    val name: String,
    val quantity: Int = 1,
    val barcode: String? = null,
    val lowStockThreshold: Int? = null,
    val expiresOn: LocalDate? = null,
)

/**
 * Everything the screens read and write. It all goes through the phone's own
 * database, so the app works the same with or without a connection.
 */
@Singleton
class StockroomRepository @Inject constructor(private val dao: StockroomDao) {
    val locations: Flow<List<LocationWithCount>> = dao.observeLocations()
    val runningLow: Flow<List<ItemWithLocation>> = dao.observeRunningLow()
    val inStock: Flow<List<ItemWithLocation>> = dao.observeInStock()

    fun location(id: String): Flow<LocationEntity?> = dao.observeLocation(id)

    fun itemsIn(locationId: String): Flow<List<ItemEntity>> = dao.observeItemsIn(locationId)

    fun expiringBy(lastDay: LocalDate): Flow<List<ItemWithLocation>> = dao.observeExpiringBy(lastDay)

    suspend fun addLocation(name: String): String {
        val id = UUID.randomUUID().toString()
        dao.saveLocation(LocationEntity(id, name))
        return id
    }

    /** Returns false if the location still holds items, and leaves it alone. */
    suspend fun deleteLocation(id: String): Boolean = dao.deleteLocationIfEmpty(id)

    suspend fun itemsWithBarcode(barcode: String): List<ItemWithLocation> = dao.findByBarcode(barcode)

    suspend fun itemsNamed(name: String): List<ItemWithLocation> = dao.findByName(name)

    suspend fun item(id: String): ItemEntity? = dao.getItem(id)

    suspend fun addItem(details: ItemDetails): String {
        val id = UUID.randomUUID().toString()
        dao.saveItem(details.toEntity(id, SyncState()))
        return id
    }

    /** Adds to what's already there, so buying something again doesn't list it twice. */
    suspend fun stockUp(items: List<ItemDetails>) =
        dao.stockUp(items.map { it.toEntity(UUID.randomUUID().toString(), SyncState()) })

    suspend fun updateItem(id: String, details: ItemDetails) {
        val current = dao.getItem(id) ?: return
        dao.saveItem(details.toEntity(id, current.sync.copy(dirty = true)))
        dao.refillEmpty()
    }

    suspend fun deleteItem(id: String) = dao.markItemDeleted(id)

    suspend fun changeQuantity(id: String, change: Int) = dao.changeQuantity(id, change)

    val measures: Flow<List<Measure>> = dao.observeMeasures()

    suspend fun measure(itemId: String): Measure? = dao.getMeasure(itemId)

    suspend fun saveMeasure(measure: Measure) = dao.saveMeasure(measure)

    suspend fun removeMeasure(itemId: String) = dao.removeMeasure(itemId)

    /** Includes items that have run out. */
    fun items(ids: List<String>): Flow<List<ItemWithLocation>> = dao.observeItems(ids)

    /** Subtracts what was cooked with, and says how much of each amount there really was. */
    suspend fun use(uses: List<Use>): List<Amount?> = dao.use(uses)

    suspend fun myFoods(): List<MyFood> = dao.getMyFoods()

    /** Replaces what was saved under the same name. */
    suspend fun saveMyFood(food: MyFood) = dao.saveMyFood(food)
}

private fun ItemDetails.toEntity(id: String, sync: SyncState) = ItemEntity(
    id = id,
    locationId = locationId,
    name = name,
    barcode = barcode,
    quantity = quantity,
    lowStockThreshold = lowStockThreshold,
    expiresOn = expiresOn,
    sync = sync,
)
