package com.reillyfarrell.stockroom.ui.scan

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reillyfarrell.stockroom.data.ItemDetails
import com.reillyfarrell.stockroom.data.ProductLookup
import com.reillyfarrell.stockroom.data.StockroomDatabase
import com.reillyfarrell.stockroom.data.StockroomRepository
import com.reillyfarrell.stockroom.ui.ItemRoute
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

private const val NUTELLA = "3017620422003"

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ScanViewModelTest {
    private val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        StockroomDatabase::class.java,
    ).build()
    private val repository = StockroomRepository(database.dao())
    private val server = MockWebServer()
    private val clock = FakeClock()
    private lateinit var viewModel: ScanViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        server.start()
        viewModel = ScanViewModel(repository, ProductLookup(OkHttpClient(), server.url("/")), clock)
    }

    @After
    fun tearDown() {
        server.close()
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `a new product opens the form with its name`() = runBlocking {
        respondWith("""{"product":{"product_name":"Nutella"}}""")
        viewModel.onBarcode(NUTELLA)
        assertEquals(ItemRoute(barcode = NUTELLA, name = "Nutella"), await<ScanState.AddItem>().route)
    }

    @Test
    fun `a food product opens the form knowing what it is`() = runBlocking {
        respondWith("""{"product":{"product_name":"Nutella","categories_tags":["en:chocolate-spreads"]}}""")
        viewModel.onBarcode(NUTELLA)
        assertEquals("chocolate spread", await<ScanState.AddItem>().route.food)
    }

    @Test
    fun `an unknown product still opens the form with its barcode`() = runBlocking {
        respondWith("""{"status":0}""")
        viewModel.onBarcode(NUTELLA)
        assertEquals(ItemRoute(barcode = NUTELLA), await<ScanState.AddItem>().route)
    }

    @Test
    fun `without a connection the form says the lookup failed`() = runBlocking {
        server.close()
        viewModel.onBarcode(NUTELLA)
        assertEquals(ItemRoute(barcode = NUTELLA, lookupFailed = true), await<ScanState.AddItem>().route)
    }

    @Test
    fun `scanning something you already have offers to add one`() = runBlocking {
        val pantry = repository.addLocation("Pantry")
        val id = repository.addItem(ItemDetails(pantry, "Nutella", quantity = 2, barcode = NUTELLA))
        viewModel.onBarcode(NUTELLA)

        viewModel.addOne(await<ScanState.AlreadyHave>().items.single())

        assertEquals(ScanState.Scanning(Added("Nutella", 3)), await<ScanState.Scanning>())
        assertEquals(3, repository.item(id)?.quantity)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `tapping a suggestion opens the form, or offers to add one`() = runBlocking {
        viewModel.pickSuggestion("Bananas")
        assertEquals(ItemRoute(name = "Bananas"), await<ScanState.AddItem>().route)

        repository.addItem(ItemDetails(repository.addLocation("Kitchen"), "bananas"))
        viewModel.resume()
        viewModel.pickSuggestion("Bananas")
        assertEquals("Kitchen", await<ScanState.AlreadyHave>().items.single().locationName)
    }

    @Test
    fun `suggestions are cleared once something is handled`() = runBlocking {
        repeat(3) { viewModel.onSighting(Sighting(objects = listOf("banana"))) }
        assertEquals(listOf("Bananas"), viewModel.suggestions.value)
        viewModel.resume()
        assertEquals(emptyList<String>(), viewModel.suggestions.value)
    }

    @Test
    fun `a product left in view is not scanned again until it goes away`() = runBlocking {
        repeat(2) { respondWith("""{"product":{"product_name":"Nutella"}}""") }
        viewModel.onBarcode(NUTELLA)
        await<ScanState.AddItem>()
        viewModel.resume()

        repeat(5) {
            clock.advance(1_000)
            viewModel.onBarcode(NUTELLA)
        }
        assertEquals(ScanState.Scanning(), viewModel.state.value)

        clock.advance(2_000)
        viewModel.onBarcode(NUTELLA)
        await<ScanState.AddItem>()
        assertEquals(2, server.requestCount)
    }

    private fun respondWith(body: String) = server.enqueue(MockResponse(body = body))

    private suspend inline fun <reified T : ScanState> await(): T =
        withTimeout(5_000) { viewModel.state.first { it is T } as T }

    private class FakeClock : Clock() {
        private var now = Instant.parse("2026-12-22T12:00:00Z")

        fun advance(millis: Long) {
            now = now.plusMillis(millis)
        }

        override fun instant(): Instant = now
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
    }
}
