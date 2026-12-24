package com.reillyfarrell.stockroom.data.sync

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reillyfarrell.stockroom.StockroomRule
import com.reillyfarrell.stockroom.TEST_CLOCK
import com.reillyfarrell.stockroom.TODAY
import com.reillyfarrell.stockroom.data.ItemDetails
import com.reillyfarrell.stockroom.data.StockroomRepository
import com.reillyfarrell.stockroom.data.food.Makeup
import com.reillyfarrell.stockroom.data.food.MyFood
import com.reillyfarrell.stockroom.data.meal.Macros
import com.reillyfarrell.stockroom.data.meal.Meal
import com.reillyfarrell.stockroom.data.recipe.RecipeDraft
import com.reillyfarrell.stockroom.data.recipe.RoomRecipeRepository
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Uses made-up answers, so unlike [SyncEngineTest] it doesn't need the API. */
@RunWith(AndroidJUnit4::class)
class SyncEngineOfflineTest {
    @get:Rule
    val rule = StockroomRule()
    private val server = MockWebServer()
    private lateinit var engine: SyncEngine
    private lateinit var repository: StockroomRepository
    private lateinit var recipes: RoomRecipeRepository

    @Before
    fun setUp() {
        server.start()
        engine = SyncEngine(rule.database, SyncApi(OkHttpClient(), server.url("/")), TEST_CLOCK)
        repository = StockroomRepository(rule.database.dao())
        recipes = RoomRecipeRepository(rule.database.recipeDao())
    }

    @After
    fun tearDown() = server.close()

    private fun answer(cursor: Int, locations: String = "", items: String = "", conflicts: String = "") =
        server.enqueue(MockResponse(body = """{"cursor":$cursor,"locations":[$locations],"items":[$items],"conflicts":[$conflicts]}"""))

    private suspend fun sync(account: String = "me") = engine.sync(account) { "token" }

    @Test
    fun `saves what the server sends and where it got to`() = runBlocking {
        answer(
            7,
            locations = """{"id":"l","version":6,"deleted":false,"name":"Fridge"}""",
            items = """{"id":"i","version":7,"deleted":false,"locationId":"l","name":"Milk","barcode":null,"quantity":2,
                "lowStockThreshold":1,"expiresOn":"2027-01-05"}""",
        )
        sync()
        val milk = repository.item("i")!!
        assertEquals("2027-01-05", milk.expiresOn.toString())
        assertEquals(7L, milk.sync.baseVersion)
        assertEquals(SyncProgress(accountId = "me", cursor = 7, syncedAt = TEST_CLOCK.instant()), engine.progress.first())
        assertEquals(0, engine.unsentCount.first())
    }

    @Test
    fun `a failed sync keeps the changes for next time`() = runBlocking {
        repository.addLocation("Pantry")
        server.enqueue(MockResponse(code = 503))
        assertThrows(IOException::class.java) { runBlocking { sync() } }
        assertEquals(1, engine.unsentCount.first())
        assertNull(engine.progress.first())
    }

    @Test
    fun `clearing removes recipes, meals and added foods too`() = runBlocking {
        stockEverything()
        engine.clear()
        assertNothingLeft()
    }

    @Test
    fun `someone else signing in doesn't see the last person's recipes, meals or foods`() = runBlocking {
        answer(1)
        sync("first")
        stockEverything()
        answer(1)
        sync("second")
        assertNothingLeft()
        assertEquals("second", engine.progress.first()?.accountId)
    }

    @Test
    fun `the same person keeps their recipes after a sync`() = runBlocking {
        recipes.add(listOf(RecipeDraft("Soup", listOf("onion"), "")))
        repeat(2) {
            answer(1)
            sync()
        }
        assertEquals(1, recipes.recipes.first().size)
    }

    @Test
    fun `a conflict takes the server's copy`() = runBlocking {
        val id = repository.addLocation("Pantry")
        answer(
            4,
            locations = """{"id":"$id","version":4,"deleted":false,"name":"Larder"}""",
            conflicts = """{"type":"location","id":"$id","reason":"stale"}""",
        )
        sync()
        assertEquals("Larder", repository.locations.first().single().name)
        assertEquals(0, engine.unsentCount.first())
    }

    @Test
    fun `things made and deleted before syncing don't come back`() = runBlocking {
        val pantry = repository.addLocation("Pantry")
        repository.deleteItem(repository.addItem(ItemDetails(pantry, "Rice")))
        assertTrue(repository.deleteLocation(pantry))
        answer(1)
        sync()
        assertEquals(0, engine.unsentCount.first())
        assertNull(rule.database.syncDao().location(pantry))
    }

    @Test
    fun `a location deleted elsewhere comes back if something was put in it here`() = runBlocking {
        val pantry = repository.addLocation("Pantry")
        answer(1, locations = """{"id":"$pantry","version":1,"deleted":false,"name":"Pantry"}""")
        sync()

        val rice = repository.addItem(ItemDetails(pantry, "Rice"))
        answer(
            2,
            locations = """{"id":"$pantry","version":2,"deleted":true,"name":"Pantry"}""",
            conflicts = """{"type":"item","id":"$rice","reason":"location_not_found"}""",
        )
        // The location is sent again, followed by the item.
        answer(
            4,
            locations = """{"id":"$pantry","version":3,"deleted":false,"name":"Pantry"}""",
            items = """{"id":"$rice","version":4,"deleted":false,"locationId":"$pantry","name":"Rice","barcode":null,
                "quantity":1,"lowStockThreshold":null,"expiresOn":null}""",
        )
        sync()

        assertEquals(1, repository.locations.first().single().itemCount)
        assertEquals(0, engine.unsentCount.first())
    }

    private suspend fun stockEverything() {
        repository.addItem(ItemDetails(repository.addLocation("Pantry"), "Rice"))
        repository.saveMyFood(MyFood("Bigos", Makeup(sealed = true)))
        recipes.add(listOf(RecipeDraft("Soup", listOf("onion"), "")))
        rule.database.mealDao().save(Meal("m", TODAY, TEST_CLOCK.instant(), "Soup", 300, Macros(), byteArrayOf(1)))
    }

    private suspend fun assertNothingLeft() {
        assertTrue(repository.locations.first().isEmpty())
        assertTrue(repository.inStock.first().isEmpty())
        assertTrue(repository.myFoods().isEmpty())
        assertTrue(recipes.recipes.first().isEmpty())
        assertTrue(rule.database.mealDao().observeDay(TODAY).first().isEmpty())
    }
}
