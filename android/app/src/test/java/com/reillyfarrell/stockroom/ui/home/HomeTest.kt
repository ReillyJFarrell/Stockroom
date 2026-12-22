package com.reillyfarrell.stockroom.ui.home

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reillyfarrell.stockroom.FakeSession
import com.reillyfarrell.stockroom.StockroomRule
import com.reillyfarrell.stockroom.TEST_CLOCK
import com.reillyfarrell.stockroom.TODAY
import com.reillyfarrell.stockroom.await
import com.reillyfarrell.stockroom.data.ItemDetails
import com.reillyfarrell.stockroom.data.StockroomRepository
import com.reillyfarrell.stockroom.itemRow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeViewModelTest {
    @get:Rule
    val rule = StockroomRule()

    @Test
    fun `shows a week of expiring food and what's running low`() = runBlocking {
        val repository = StockroomRepository(rule.database.dao())
        val viewModel = HomeViewModel(repository, FakeSession(), TEST_CLOCK)
        assertTrue(viewModel.canSignIn)
        assertEquals(HomeState(TODAY, false, emptyList(), emptyList()), viewModel.state.await())

        val pantry = repository.addLocation("Pantry")
        repository.addItem(ItemDetails(pantry, "In a week", expiresOn = TODAY.plusDays(7)))
        repository.addItem(ItemDetails(pantry, "Later", expiresOn = TODAY.plusDays(8)))
        repository.addItem(ItemDetails(pantry, "Low", quantity = 1, lowStockThreshold = 1))

        val state = viewModel.state.await { it.runningLow.isNotEmpty() && it.expiringSoon.isNotEmpty() }
        assertTrue(state.hasLocations)
        assertEquals(listOf("In a week"), state.expiringSoon.map { it.item.name })
        assertEquals(listOf("Low"), state.runningLow.map { it.item.name })
    }
}

@RunWith(AndroidJUnit4::class)
class HomeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val taps = mutableListOf<String>()

    private fun show(state: HomeState?, account: Boolean = true) = compose.setContent {
        HomeContent(
            state,
            onAddItem = { taps += "item" },
            onScan = { taps += "scan" },
            onAddReceipt = { taps += "receipt" },
            onAddLocation = { taps += "location" },
            onOpenItem = { taps += it },
            onOpenAccount = if (account) ({ taps += "account" }) else null,
        )
    }

    @Test
    fun `starts by asking for a location`() {
        show(HomeState(TODAY, false, emptyList(), emptyList()), account = false)
        compose.onNodeWithContentDescription("Account").assertDoesNotExist()
        compose.onNodeWithText("Scan").assertDoesNotExist()
        compose.onNodeWithText("Add location").performClick()
        assertEquals(listOf("location"), taps)
    }

    @Test
    fun `lists items with why they're there`() {
        show(HomeState(TODAY, true, listOf(itemRow("Milk", TODAY)), listOf(itemRow("Rice", quantity = 0), itemRow("Tea", quantity = 2))))
        compose.onNodeWithText("Expires today").assertExists()
        compose.onNodeWithText("None left").assertExists()
        compose.onNodeWithText("2 left").assertExists()
        listOf("Milk", "Scan").forEach { compose.onNodeWithText(it).performClick() }
        listOf("Add item", "Add from a receipt", "Account").forEach { compose.onNodeWithContentDescription(it).performClick() }
        assertEquals(listOf("Milk", "scan", "item", "receipt", "account"), taps)
    }

    @Test
    fun `an item can be in both lists`() {
        val milk = itemRow("Milk", TODAY.plusDays(2))
        show(HomeState(TODAY, true, listOf(milk), listOf(milk)))
        compose.onAllNodesWithText("Milk").assertCountEquals(2)
    }

    @Test
    fun `says when there's nothing to do`() {
        show(HomeState(TODAY, true, emptyList(), emptyList()))
        compose.onNodeWithText("Nothing expires in the next 7 days.").assertExists()
        compose.onNodeWithText("Nothing is running low.").assertExists()
    }
}
