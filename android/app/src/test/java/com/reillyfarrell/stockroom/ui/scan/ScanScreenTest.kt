package com.reillyfarrell.stockroom.ui.scan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reillyfarrell.stockroom.itemRow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScanScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var state by mutableStateOf<ScanState>(ScanState.Scanning())
    private val taps = mutableListOf<String>()

    @Test
    fun `follows a scan from start to finish`() {
        compose.setContent {
            ScanContent(
                state,
                suggestions = listOf("Bananas"),
                onPickSuggestion = { taps += it },
                onBack = {},
                onTypeInstead = { taps += "type" },
                onAddOne = { taps += "one ${it.item.name}" },
                onAddAsNew = { taps += "new" },
                onDismiss = {},
                camera = {},
            )
        }
        compose.onNodeWithText("Point at a barcode, or tap a name when one appears").assertExists()
        compose.onNodeWithText("Bananas").performClick()
        compose.onNodeWithText("Type it instead").performClick()

        state = ScanState.LookingUp
        compose.onNodeWithText("Looking up this product…").assertExists()
        compose.onNodeWithText("Bananas").assertDoesNotExist()

        state = ScanState.AlreadyHave(Scanned.Barcode("1"), listOf(itemRow("Rice", quantity = 2)))
        compose.onNodeWithText("Pantry, 2 here").assertExists()
        compose.onNodeWithText("Add one").performClick()
        compose.onNodeWithText("Add as a new item").performClick()

        state = ScanState.Scanning(Added("Rice", 3))
        compose.onNodeWithText("Rice: now 3").assertExists()
        assertEquals(listOf("Bananas", "type", "one Rice", "new"), taps)
    }
}
