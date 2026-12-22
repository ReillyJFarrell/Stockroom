package com.reillyfarrell.stockroom.ui.item

import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reillyfarrell.stockroom.data.ItemDetails
import com.reillyfarrell.stockroom.data.StockroomDatabase
import com.reillyfarrell.stockroom.data.StockroomRepository
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ItemViewModelTest {
    private val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        StockroomDatabase::class.java,
    ).build()
    private val repository = StockroomRepository(database.dao())
    private val clock = Clock.fixed(Instant.parse("2026-12-22T12:00:00Z"), ZoneOffset.UTC)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    private suspend fun open(vararg route: Pair<String, Any?>): ItemViewModel {
        val viewModel = ItemViewModel(SavedStateHandle(mapOf(*route)), repository, clock)
        withTimeout(5_000) { viewModel.state.first { it.form != null } }
        return viewModel
    }

    private val ItemViewModel.form get() = checkNotNull(state.value.form)

    @Test
    fun `a scanned food gets a date counted from today, which follows its location`() = runBlocking {
        val fridge = repository.addLocation("Fridge")
        val freezer = repository.addLocation("Freezer")
        val viewModel = open("name" to "Brand X", "food" to "chicken", "locationId" to fridge)
        assertEquals(LocalDate.of(2026, 12, 23), viewModel.form.expiresOn)

        viewModel.setLocation(freezer)
        assertEquals(LocalDate.of(2027, 9, 22), viewModel.form.expiresOn)
    }

    @Test
    fun `a typed name gets a date, and loses it when it stops being food`() = runBlocking {
        val viewModel = open("locationId" to repository.addLocation("Fridge"))
        assertNull(viewModel.form.expiresOn)
        viewModel.setName("Milk")
        assertEquals(LocalDate.of(2026, 12, 29), viewModel.form.expiresOn)
        viewModel.setName("Milk frother")
        assertNull(viewModel.form.expiresOn)
    }

    @Test
    fun `a date the person set or cleared is left alone`() = runBlocking {
        val fridge = repository.addLocation("Fridge")
        val chosen = LocalDate.of(2027, 1, 5)
        val viewModel = open("name" to "Milk", "locationId" to fridge)
        assertNotNull(viewModel.form.estimate)

        viewModel.setExpiry(chosen)
        viewModel.setName("Eggs")
        assertEquals(chosen, viewModel.form.expiresOn)
        assertNull(viewModel.form.estimate)

        viewModel.setExpiry(null)
        viewModel.setName("Butter")
        assertNull(viewModel.form.expiresOn)
    }

    @Test
    fun `an item that is already saved gets no estimate`() = runBlocking {
        val id = repository.addItem(ItemDetails(repository.addLocation("Fridge"), "Milk"))
        val viewModel = open("id" to id)
        viewModel.setName("Eggs")
        assertNull(viewModel.form.expiresOn)
    }
}
