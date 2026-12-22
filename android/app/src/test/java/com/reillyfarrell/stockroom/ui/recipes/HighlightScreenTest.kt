package com.reillyfarrell.stockroom.ui.recipes

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reillyfarrell.stockroom.data.document.PagePart
import com.reillyfarrell.stockroom.data.recipe.RecipeDraft
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HighlightScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val picture = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
    private var state by mutableStateOf(HighlightState(pageCount = 2, picture = picture))
    private val taps = mutableListOf<String>()

    private fun showPages() = compose.setContent {
        HighlightContent(
            state,
            onBack = {},
            onShowPage = { taps += "page $it" },
            onHighlight = { state = state.copy(highlights = mapOf(it.page to it)) },
            onClear = { state = state.copy(highlights = emptyMap()) },
            onScan = { taps += "scan" },
            onAddManually = { taps += "manual" },
        )
    }

    @Test
    fun `highlighting offers to scan or add manually`() {
        showPages()
        compose.onNodeWithText("Auto scan").assertDoesNotExist()
        // Upwards and to the left, which should work too.
        compose.onNodeWithContentDescription("Page 1 of 2").performTouchInput {
            swipe(percentOffset(0.8f, 0.6f), percentOffset(0.2f, 0.1f))
        }
        val part = state.highlights.getValue(0)
        assertEquals(0.2f, part.left, 0.02f)
        assertEquals(0.1f, part.top, 0.02f)
        assertEquals(0.8f, part.right, 0.02f)
        assertEquals(0.6f, part.bottom, 0.02f)

        compose.onNodeWithText("Auto scan").performClick()
        compose.onNodeWithText("Add manually").performClick()
        assertEquals(listOf("scan", "manual"), taps)
        compose.onNodeWithText("Clear highlight").performClick()
        compose.onNodeWithText("Scan the whole PDF").assertExists()
    }

    @Test
    fun `a tap highlights the page and the buttons turn pages`() {
        showPages()
        compose.onNodeWithContentDescription("Page 1 of 2").performClick()
        assertEquals(mapOf(0 to PagePart(0)), state.highlights)
        compose.onNodeWithText("Previous").assertIsNotEnabled()
        compose.onNodeWithText("Next").performClick()
        assertEquals(listOf("page 1"), taps)
    }

    @Test
    fun `what was found can be corrected and added to`() {
        val saved = mutableListOf<RecipeDraft>()
        val review = Review(listOf(RecipeDraft("Soup", listOf("1 on1on"), "Boil.")), listOf(picture), scanned = true)
        compose.setContent { ReviewContent(review, {}, { saved += it }, {}, {}) }
        compose.onNodeWithText("Check the recipe").assertExists()
        compose.onNodeWithText("Boil.").assertExists()
        compose.onNodeWithText("Skip").assertDoesNotExist()
        compose.onNodeWithText("1 on1on").performTextReplacement("1 onion\n\n 2 leeks")
        compose.onNodeWithText("Save").performScrollTo().performClick()
        assertEquals(listOf(RecipeDraft("Soup", listOf("1 onion", "2 leeks"), "Boil.")), saved)
    }

    @Test
    fun `each recipe of several shows its own text`() {
        val drafts = listOf(RecipeDraft("Soup", listOf("onion"), ""), RecipeDraft("Tea", listOf("tea bag"), ""))
        var review by mutableStateOf(Review(drafts, emptyList(), scanned = true))
        compose.setContent {
            ReviewContent(review, {}, {}, {}, onSkip = { review = review.copy(index = review.index + 1) })
        }
        compose.onNodeWithText("Check recipe 1 of 2").assertExists()
        compose.onNodeWithText("Save all the rest").assertExists()
        compose.onNodeWithText("Skip").performScrollTo().performClick()
        compose.onNodeWithText("tea bag").assertExists()
        compose.onNodeWithText("onion").assertDoesNotExist()
        compose.onNodeWithText("Save all the rest").assertDoesNotExist()
    }
}
