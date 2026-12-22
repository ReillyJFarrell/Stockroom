package com.reillyfarrell.stockroom.data.sync

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reillyfarrell.stockroom.data.ItemDetails
import com.reillyfarrell.stockroom.data.StockroomDatabase
import com.reillyfarrell.stockroom.data.StockroomRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.time.Clock
import java.time.LocalDate

/**
 * Two phones on one account, syncing through the real API. Start it first with
 * `npm run test-server` in api/, then set STOCKROOM_TEST_API=http://127.0.0.1:3999.
 * Without that the tests are skipped.
 */
@RunWith(AndroidJUnit4::class)
class SyncEngineTest {
    private val apiUrl = System.getenv("STOCKROOM_TEST_API")
    private val phones = mutableListOf<Phone>()
    private lateinit var token: String
    private lateinit var alice: Phone
    private lateinit var bob: Phone

    inner class Phone {
        /** Runs after the API has answered but before the phone hears about it. */
        var beforeResponse: (suspend () -> Unit)? = null
        var losesResponse = false

        val database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            StockroomDatabase::class.java,
        ).build()
        val repository = StockroomRepository(database.dao())
        private val client = OkHttpClient.Builder().addInterceptor(
            Interceptor { chain ->
                val response = chain.proceed(chain.request())
                beforeResponse?.let { runBlocking { it() } }
                beforeResponse = null
                if (losesResponse) {
                    losesResponse = false
                    response.close()
                    throw IOException("Connection lost")
                }
                response
            },
        ).build()
        private val engine = SyncEngine(database, SyncApi(client, apiUrl!!.toHttpUrl()), Clock.systemUTC())

        init {
            phones += this
        }

        suspend fun sync(accessToken: String = token, accountId: String = "me") =
            engine.sync(accountId) { accessToken }

        suspend fun clear() = engine.clear()

        suspend fun unsent() = database.syncDao().observeUnsentCount().first()

        suspend fun locationNames() = repository.locations.first().map { it.name }

        suspend fun items() = repository.locations.first()
            .flatMap { repository.itemsIn(it.id).first() }
            .associate { it.name to it.quantity }
    }

    @Before
    fun setUp() {
        assumeNotNull(apiUrl)
        token = newToken()
        alice = Phone()
        bob = Phone()
    }

    @After
    fun close() = phones.forEach { it.database.close() }

    @Test
    fun `everything made offline reaches the other phone`() = runBlocking {
        val pantry = alice.repository.addLocation("Pantry")
        val details = ItemDetails(pantry, "Milk", 2, "3017620422003", 1, LocalDate.parse("2027-01-05"))
        val milk = alice.repository.addItem(details)
        assertEquals(2, alice.unsent())

        alice.sync()
        bob.sync()

        assertEquals(0, alice.unsent())
        val copy = bob.repository.item(milk)!!
        assertEquals(alice.repository.item(milk), copy)
        assertEquals(LocalDate.parse("2027-01-05"), copy.expiresOn)
    }

    @Test
    fun `deletes reach the other phone and leave nothing behind`() = runBlocking {
        val (pantry, milk) = stockBothPhones()
        alice.repository.deleteItem(milk)
        assertTrue(alice.repository.deleteLocation(pantry))

        alice.sync()
        bob.sync()

        assertEquals(emptyList<String>(), bob.locationNames())
        for (phone in phones) {
            assertNull(phone.database.syncDao().item(milk))
            assertNull(phone.database.syncDao().location(pantry))
        }
    }

    @Test
    fun `when both phones edit an item, the first to sync wins`() = runBlocking {
        val (_, milk) = stockBothPhones()
        alice.repository.changeQuantity(milk, 4)
        bob.repository.changeQuantity(milk, 1)

        alice.sync()
        bob.sync()

        assertEquals(mapOf("Milk" to 5), bob.items())
        assertEquals(0, bob.unsent())
    }

    @Test
    fun `an edit made during a sync is kept and sent too`() = runBlocking {
        val (_, milk) = stockBothPhones()
        alice.repository.changeQuantity(milk, 1)
        alice.beforeResponse = { alice.repository.changeQuantity(milk, 1) }

        alice.sync()
        bob.sync()

        assertEquals(mapOf("Milk" to 3), alice.items())
        assertEquals(0, alice.unsent())
        assertEquals(mapOf("Milk" to 3), bob.items())
    }

    @Test
    fun `a lost response is recovered from by syncing again`() = runBlocking {
        val pantry = alice.repository.addLocation("Pantry")
        alice.repository.addItem(ItemDetails(pantry, "Milk"))
        alice.losesResponse = true
        assertThrows(IOException::class.java) { runBlocking { alice.sync() } }
        assertEquals(2, alice.unsent())

        alice.sync()
        assertEquals(0, alice.unsent())
        assertEquals(mapOf("Milk" to 1), alice.items())
    }

    @Test
    fun `adding to a location that was deleted elsewhere brings it back`() = runBlocking {
        val (pantry, milk) = stockBothPhones()
        alice.repository.deleteItem(milk)
        alice.repository.deleteLocation(pantry)
        alice.sync()
        bob.repository.addItem(ItemDetails(pantry, "Rice"))

        bob.sync()
        alice.sync()

        assertEquals(0, bob.unsent())
        assertEquals(listOf("Pantry"), alice.locationNames())
        assertEquals(mapOf("Rice" to 1), alice.items())
    }

    @Test
    fun `a location deleted here comes back if another phone put something in it`() = runBlocking {
        val (pantry, milk) = stockBothPhones()
        alice.repository.addItem(ItemDetails(pantry, "Rice"))
        alice.sync()
        bob.repository.deleteItem(milk)
        bob.repository.deleteLocation(pantry)

        bob.sync()

        assertEquals(mapOf("Rice" to 1), bob.items())
        assertEquals(0, bob.unsent())
    }

    @Test
    fun `something added and deleted before the first sync disappears`() = runBlocking {
        val pantry = alice.repository.addLocation("Pantry")
        val milk = alice.repository.addItem(ItemDetails(pantry, "Milk"))
        alice.repository.deleteItem(milk)
        alice.repository.deleteLocation(pantry)

        alice.sync()

        assertEquals(0, alice.unsent())
        assertNull(alice.database.syncDao().item(milk))
        assertNull(alice.database.syncDao().location(pantry))
    }

    @Test
    fun `more changes than fit in one request are all sent`() = runBlocking {
        val pantry = alice.repository.addLocation("Pantry")
        repeat(MAX_ROWS_PER_SYNC + 5) { alice.repository.addItem(ItemDetails(pantry, "Item $it")) }

        alice.sync()
        bob.sync()

        assertEquals(0, alice.unsent())
        assertEquals(MAX_ROWS_PER_SYNC + 5, bob.items().size)
    }

    @Test
    fun `clearing the phone leaves the account's data alone`() = runBlocking {
        stockBothPhones()
        alice.clear()
        assertEquals(emptyList<String>(), alice.locationNames())

        alice.sync()
        assertEquals(mapOf("Milk" to 1), alice.items())
    }

    @Test
    fun `signing in as someone else doesn't give them the last person's things`() = runBlocking {
        val (_, milk) = stockBothPhones()
        alice.repository.changeQuantity(milk, 1)
        val someoneElse = newToken()

        alice.sync(someoneElse, accountId = "someone else")

        assertEquals(emptyList<String>(), alice.locationNames())
        assertEquals(mapOf("Milk" to 1), bob.items())
    }

    @Test
    fun `a bad token is reported as signed out`() {
        assertThrows(SignedOutException::class.java) { runBlocking { alice.sync("expired") } }
    }

    /** For a new account each time. */
    private fun newToken() = OkHttpClient().newCall(Request.Builder().url("$apiUrl/test-token").build())
        .execute().use { it.body.string() }

    private suspend fun stockBothPhones(): Pair<String, String> {
        val pantry = alice.repository.addLocation("Pantry")
        val milk = alice.repository.addItem(ItemDetails(pantry, "Milk"))
        alice.sync()
        bob.sync()
        return pantry to milk
    }
}
