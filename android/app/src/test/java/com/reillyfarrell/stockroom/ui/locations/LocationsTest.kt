package com.reillyfarrell.stockroom.ui.locations

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reillyfarrell.stockroom.StockroomRule
import com.reillyfarrell.stockroom.TEST_CLOCK
import com.reillyfarrell.stockroom.TODAY
import com.reillyfarrell.stockroom.await
import com.reillyfarrell.stockroom.data.ItemDetails
import com.reillyfarrell.stockroom.data.LocationWithCount
import com.reillyfarrell.stockroom.data.StockroomRepository
import com.reillyfarrell.stockroom.itemRow
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocationViewModelsTest {
    @get:Rule
    val rule = StockroomRule()
    private val repository by lazy { StockroomRepository(rule.database.dao()) }

    @Test
    fun `a new location has its name tidied`() = runBlocking {
        val viewModel = LocationsViewModel(repository)
        viewModel.add("  Pantry ")
        assertEquals("Pantry", viewModel.locations.await { it.isNotEmpty() }.single().name)
    }

    @Test
    fun `a location shows its items and changes how many there are`() = runBlocking {
        val pantry = repository.addLocation("Pantry")
        val rice = repository.addItem(ItemDetails(pantry, "Rice"))
        repository.addItem(ItemDetails(repository.addLocation("Garage"), "Paint"))
        val viewModel = LocationViewModel(SavedStateHandle(mapOf("id" to pantry)), repository, TEST_CLOCK)

        val state = viewModel.state.await()
        assertEquals("Pantry", state.name)
        assertEquals(TODAY, state.today)
        assertEquals(listOf("Rice"), state.items.map { it.name })

        viewModel.changeQuantity(rice, 2)
        assertEquals(3, viewModel.state.await { it.items.single().quantity != 1 }.items.single().quantity)
    }

    @Test
    fun `only an empty location is deleted`() = runBlocking {
        val pantry = repository.addLocation("Pantry")
        val rice = repository.addItem(ItemDetails(pantry, "Rice"))
        val viewModel = LocationViewModel(SavedStateHandle(mapOf("id" to pantry)), repository, TEST_CLOCK)

        viewModel.delete { error("There's still rice in it") }
        repository.deleteItem(rice)
        val deleted = CompletableDeferred<Unit>()
        viewModel.delete { deleted.complete(Unit) }

        withTimeout(5_000) { deleted.await() }
        assertEquals(emptyList<LocationWithCount>(), repository.locations.first())
    }
}

@RunWith(AndroidJUnit4::class)
class LocationScreensTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `locations can be opened and added`() {
        val taps = mutableListOf<String>()
        compose.setContent {
            LocationsContent(listOf(LocationWithCount("p", "Pantry", 1)), false, { taps += it }, { taps += "add $it" })
        }
        compose.onNodeWithText("1 item").assertExists()
        compose.onNodeWithText("Pantry").performClick()
        compose.onNodeWithText("Add location").performClick()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithText("Name").performTextInput("Garage")
        compose.onNodeWithText("Save").performClick()
        assertEquals(listOf("p", "add Garage"), taps)
    }

    @Test
    fun `using one, adding one and refusing to delete a full location`() {
        val changes = mutableListOf<Int>()
        val state = LocationState("Pantry", listOf(itemRow("Rice", TODAY.plusDays(1)).item, itemRow("Tea", quantity = 0).item), TODAY)
        compose.setContent {
            LocationContent(state, {}, {}, {}, {}, {}, { _, change -> changes += change }, { error("Not empty") })
        }
        compose.onNodeWithText("Expires tomorrow").assertExists()
        compose.onNodeWithContentDescription("Use one Rice").performClick()
        compose.onNodeWithContentDescription("Add one Rice").performClick()
        compose.onNodeWithContentDescription("Use one Tea").assertIsNotEnabled()
        assertEquals(listOf(-1, 1), changes)

        compose.onNodeWithContentDescription("Delete location").performClick()
        compose.onNodeWithText("Move or delete the items here first.").assertExists()
    }

    @Test
    fun `an empty location can be deleted`() {
        var deleted = false
        compose.setContent {
            LocationContent(LocationState("Pantry", emptyList(), TODAY), {}, {}, {}, {}, {}, { _, _ -> }, { deleted = true })
        }
        compose.onNodeWithText("Nothing here yet.").assertExists()
        compose.onNodeWithContentDescription("Delete location").performClick()
        assertEquals(true, deleted)
    }
}
