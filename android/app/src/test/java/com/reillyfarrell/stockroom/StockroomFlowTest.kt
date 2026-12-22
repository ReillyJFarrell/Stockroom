package com.reillyfarrell.stockroom

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Uses the real app, database included, the way someone would on day one. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class StockroomFlowTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun `stock a pantry and see what runs low`() {
        waitFor("Where do you keep things?")
        tap("Add location")
        compose.onNodeWithText("Name").performTextInput("Pantry")
        tap("Save")
        waitFor("0 items")

        tap("Pantry")
        waitFor("Nothing here yet.")
        compose.onNodeWithContentDescription("Add item").performClick()
        waitFor("Barcode")
        compose.onNodeWithText("Save").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Name").performTextInput("Rice")
        compose.onNodeWithText("Quantity").performTextReplacement("2")
        compose.onNodeWithText("Warn me when this many are left").performTextInput("1")
        compose.onNodeWithText("Save").performScrollTo().performClick()

        // The form shows "Rice" too, so wait for something only the list has.
        compose.waitUntilAtLeastOneExists(hasContentDescription("Use one Rice"), 5_000)
        compose.onNodeWithContentDescription("Use one Rice").performClick()
        waitFor("1")
        compose.onNodeWithContentDescription("Back").performClick()

        waitFor("1 item")
        tap("Home")
        waitFor("1 left")
        compose.onNodeWithText("Rice").assertIsDisplayed()
        compose.onNodeWithText("Nothing expires in the next 7 days.").assertIsDisplayed()
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    private fun waitFor(text: String) = compose.waitUntilAtLeastOneExists(hasText(text), 5_000)
}
