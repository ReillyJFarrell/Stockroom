package com.reillyfarrell.stockroom.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reillyfarrell.stockroom.data.food.Ingredient
import com.reillyfarrell.stockroom.data.food.Makeup
import com.reillyfarrell.stockroom.data.food.MyFood
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StockroomRepositoryTest {
    private val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        StockroomDatabase::class.java,
    ).build()
    private val dao = database.dao()
    private val repository = StockroomRepository(dao)

    @After
    fun close() = database.close()

    @Test
    fun `expiring items include the last day and anything already expired`() = runTest {
        val pantry = repository.addLocation("Pantry")
        suspend fun add(name: String, date: String?, quantity: Int = 1) = repository.addItem(
            ItemDetails(pantry, name, quantity, expiresOn = date?.let(LocalDate::parse)),
        )
        add("Later", "2026-12-29")
        add("On the day", "2026-12-28")
        add("Old", "2026-12-01")
        add("Never", null)
        add("Used up", "2026-12-20", quantity = 0)

        val expiring = repository.expiringBy(LocalDate.parse("2026-12-28")).first()

        assertEquals(listOf("Old", "On the day"), expiring.map { it.item.name })
        assertEquals("Pantry", expiring.first().locationName)
    }

    @Test
    fun `running low means at or below the item's own threshold`() = runTest {
        val garage = repository.addLocation("Garage")
        repository.addItem(ItemDetails(garage, "At", quantity = 2, lowStockThreshold = 2))
        repository.addItem(ItemDetails(garage, "Above", quantity = 3, lowStockThreshold = 2))
        repository.addItem(ItemDetails(garage, "No threshold", quantity = 0))

        assertEquals(listOf("At"), repository.runningLow.first().map { it.item.name })
    }

    @Test
    fun `quantity never goes below zero`() = runTest {
        val id = repository.addItem(ItemDetails(repository.addLocation("Pantry"), "Rice"))
        repository.changeQuantity(id, -5)
        assertEquals(0, repository.item(id)?.quantity)
        repository.changeQuantity(id, 2)
        assertEquals(2, repository.item(id)?.quantity)
    }

    @Test
    fun `a location can only be deleted once it is empty`() = runTest {
        val pantry = repository.addLocation("Pantry")
        val rice = repository.addItem(ItemDetails(pantry, "Rice"))
        assertEquals(1, repository.locations.first().single().itemCount)
        assertFalse(repository.deleteLocation(pantry))

        repository.deleteItem(rice)
        assertNull(repository.item(rice))
        assertEquals(0, repository.locations.first().single().itemCount)

        assertTrue(repository.deleteLocation(pantry))
        assertEquals(emptyList<LocationWithCount>(), repository.locations.first())
    }

    @Test
    fun `editing a synced item keeps its version and marks it unsent`() = runTest {
        val pantry = repository.addLocation("Pantry")
        val id = repository.addItem(ItemDetails(pantry, "Rice"))
        val synced = SyncState(baseVersion = 7, dirty = false)
        dao.saveItem(repository.item(id)!!.copy(sync = synced))

        repository.updateItem(id, ItemDetails(pantry, "Brown rice"))

        assertEquals(SyncState(baseVersion = 7, dirty = true), repository.item(id)?.sync)
    }

    @Test
    fun `finds items by barcode or by name in any capitals`() = runTest {
        val pantry = repository.addLocation("Pantry")
        val rice = repository.addItem(ItemDetails(pantry, "Rice", barcode = "123"))
        repository.addItem(ItemDetails(pantry, "Brown rice"))

        assertEquals(listOf(rice), repository.itemsWithBarcode("123").map { it.item.id })
        assertEquals(listOf(rice), repository.itemsNamed("RICE").map { it.item.id })

        repository.deleteItem(rice)
        assertEquals(emptyList<ItemWithLocation>(), repository.itemsWithBarcode("123") + repository.itemsNamed("Rice"))
    }

    @Test
    fun `in stock leaves out what is used up or deleted`() = runTest {
        val pantry = repository.addLocation("Pantry")
        repository.addItem(ItemDetails(pantry, "Tea"))
        repository.addItem(ItemDetails(pantry, "beans"))
        repository.addItem(ItemDetails(pantry, "Used up", quantity = 0))
        repository.deleteItem(repository.addItem(ItemDetails(pantry, "Deleted")))

        assertEquals(listOf("beans", "Tea"), repository.inStock.first().map { it.item.name })
    }

    @Test
    fun `an added food replaces the last one with that name`() = runTest {
        repository.saveMyFood(MyFood("Bigos", Makeup(sealed = true)))
        repository.saveMyFood(MyFood(" bigos", Makeup(setOf(Ingredient.EGGS))))
        assertEquals(Makeup(setOf(Ingredient.EGGS)), repository.myFoods().single().makeup())
    }

    @Test
    fun `updating an item that is gone does nothing`() = runTest {
        repository.updateItem("gone", ItemDetails(repository.addLocation("Pantry"), "Rice"))
        assertNull(repository.item("gone"))
    }
}
