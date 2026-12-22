package com.reillyfarrell.stockroom.ui.item

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reillyfarrell.stockroom.StockroomRule
import com.reillyfarrell.stockroom.TEST_CLOCK
import com.reillyfarrell.stockroom.data.ItemDetails
import com.reillyfarrell.stockroom.data.StockroomRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class ItemScreenTest {
    @get:Rule(order = 0)
    val rule = StockroomRule()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val repository by lazy { StockroomRepository(rule.database.dao()) }
    private var closed = false

    private fun open(vararg route: Pair<String, Any?>) {
        val viewModel = ItemViewModel(SavedStateHandle(mapOf(*route)), repository, TEST_CLOCK)
        compose.setContent { ItemScreen({ closed = true }, viewModel) }
        waitFor("Quantity")
    }

    private fun waitFor(text: String) = compose.waitUntilAtLeastOneExists(hasText(text), 5_000)

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    /** The form behind the dialog has a Save button too. */
    private fun saveDialog() = compose.onNode(hasText("Save") and hasAnyAncestor(isDialog())).performClick()

    @Test
    fun `an unknown food gets a date from its ingredients`() {
        val fridge = runBlocking { repository.addLocation("Fridge") }
        open("locationId" to fridge)
        compose.onNodeWithText("Save").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Add this food").assertDoesNotExist()

        compose.onNodeWithText("Name").performScrollTo().performTextInput("Bigos")
        tap("Add this food")
        tap("Cooked meat, poultry or fish")
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Dec 25, 2026").assertDoesNotExist()

        tap("Add this food")
        tap("Cooked meat, poultry or fish")
        saveDialog()
        waitFor("Dec 25, 2026")
        compose.onNodeWithText("Change what's in it").assertExists()

        tap("Clear date")
        compose.onNodeWithText("No expiry date").assertExists()
        compose.onNodeWithText("Save").performScrollTo().assertIsEnabled().performClick()
        compose.waitUntil(5_000) { closed }
        val saved = runBlocking { repository.itemsIn(fridge).first() }.single()
        assertEquals("Bigos", saved.name)
        assertNull(saved.expiresOn)
    }

    @Test
    fun `moving an item to another place changes its estimate`() {
        val fridge = runBlocking {
            repository.addLocation("Freezer")
            repository.addLocation("Fridge")
        }
        open("locationId" to fridge, "name" to "Chicken")
        waitFor("Dec 23, 2026")
        tap("Fridge")
        compose.onNodeWithText("Freezer").performClick()
        waitFor("Sep 22, 2027")
    }

    @Test
    fun `picking a date keeps the day that was shown`() {
        val fridge = runBlocking { repository.addLocation("Fridge") }
        open("locationId" to fridge, "name" to "Milk")
        waitFor("Dec 29, 2026")
        tap("Set date")
        saveDialog()
        waitFor("Dec 29, 2026")
        compose.onNodeWithText("Estimate", substring = true).assertDoesNotExist()
    }

    @Test
    fun `a saved item can be deleted`() {
        val id = runBlocking { repository.addItem(ItemDetails(repository.addLocation("Pantry"), "Rice")) }
        open("id" to id)
        compose.onNodeWithText("Edit item").assertExists()
        compose.onNodeWithContentDescription("Delete").performClick()
        compose.waitUntil(5_000) { closed }
        assertNull(runBlocking { repository.item(id) })
    }
}
