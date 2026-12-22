package com.reillyfarrell.stockroom.ui.receipt

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reillyfarrell.stockroom.R
import com.reillyfarrell.stockroom.TODAY
import com.reillyfarrell.stockroom.data.LocationWithCount
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReceiptScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var state by mutableStateOf(
        ReceiptState(TODAY, listOf(LocationWithCount("f", "Fridge", 0), LocationWithCount("p", "Pantry", 0)), "f"),
    )
    private val taps = mutableListOf<String>()

    private fun show() = compose.setContent {
        ReceiptContent(
            state,
            onBack = {},
            onTakePhoto = { taps += "photo" },
            onUpload = { taps += "upload" },
            onSetLocation = { taps += it },
            onChange = { changed -> state = state.copy(items = state.items.map { if (it.key == changed.key) changed else it }) },
            onAddBlank = { taps += "blank" },
            onSave = { taps += "save" },
        )
    }

    @Test
    fun `starts with a photo or a file`() {
        show()
        compose.onNodeWithText("Take a photo").performClick()
        compose.onNodeWithText("Upload a picture or PDF").performClick()
        assertEquals(listOf("photo", "upload"), taps)

        state = state.copy(problem = R.string.receipt_nothing_found)
        compose.onNodeWithText("No items were found", substring = true).assertExists()
        state = state.copy(reading = true, problem = null)
        compose.onNodeWithText("Reading the receipt…").assertExists()
        compose.onNodeWithText("Take a photo").assertIsNotEnabled()
    }

    @Test
    fun `items can be corrected before they're added`() {
        state = state.copy(
            items = listOf(
                ReceiptItem(1, "Whole milk", printed = "WHL MILK", expiresOn = TODAY.plusDays(7)),
                ReceiptItem(2, "Rice", printed = "RICE"),
            ),
        )
        show()
        compose.onNodeWithText("On the receipt: WHL MILK").assertExists()
        compose.onNodeWithText("On the receipt: RICE").assertDoesNotExist()
        compose.onNodeWithText("Expires in 7 days (estimate)").assertExists()

        compose.onNodeWithContentDescription("Use one Whole milk").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Add one Whole milk").performClick()
        compose.onNodeWithText("Add 3 items").assertExists()

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Add a missing item"))
        compose.onNodeWithText("Add a missing item").performClick()
        compose.onNodeWithContentDescription("Include Rice").performClick()
        compose.onNodeWithText("Add 2 items").performClick()
        assertEquals(listOf("blank", "save"), taps)

        compose.onNodeWithText("In Fridge").performClick()
        compose.onNodeWithText("Pantry").performClick()
        assertEquals("p", state.items.first().locationId)

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription("Include Whole milk"))
        compose.onNodeWithContentDescription("Include Whole milk").performClick()
        compose.onNodeWithText("Add 0 items").assertIsNotEnabled()
    }
}
