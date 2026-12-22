package com.reillyfarrell.stockroom.ui.cook

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reillyfarrell.stockroom.TODAY
import com.reillyfarrell.stockroom.data.measure.Amount
import com.reillyfarrell.stockroom.data.measure.Measure
import com.reillyfarrell.stockroom.data.measure.MeasureUnit
import com.reillyfarrell.stockroom.data.recipe.Pantry
import com.reillyfarrell.stockroom.data.recipe.Recipe
import com.reillyfarrell.stockroom.data.recipe.rank
import com.reillyfarrell.stockroom.itemRow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CookScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()
    private var measured: Measure? = null
    private val milk = itemRow("Milk")
    private val cup = Amount(1.0, MeasureUnit.CUP)
    private var state by mutableStateOf(
        CookState(
            "Pancakes",
            "Mix it all.",
            listOf(
                CookIngredient(CookLine("1 cup milk", "Milk", amount = cup), milk, Measure("Milk", 1.0, MeasureUnit.GALLON)),
                CookIngredient(CookLine("1 tsp cumin", "Cumin", amount = Amount(1.0, MeasureUnit.TEASPOON)), itemRow("Cumin")),
                CookIngredient(CookLine("2 eggs", "Eggs", amount = Amount(2.0, MeasureUnit.EACH)), itemRow("Eggs", quantity = 6)),
                CookIngredient(CookLine("1 leek")),
            ),
            CookStep.COOKING,
            TODAY,
        ),
    )

    private val actions = object : CookActions {
        override fun use(index: Int, amount: Amount, measure: Measure?) {
            calls += "use $index ${amount.value}"
            measured = measure
        }

        override fun undo(index: Int) { calls += "undo $index" }
        override fun setAmount(index: Int, amount: Amount) { calls += "amount $index ${amount.value}" }
        override fun setCount(index: Int, count: Int) { calls += "count $index $count" }
        override fun setIncluded(index: Int, include: Boolean) { calls += "include $index $include" }
        override fun setMeasure(index: Int, measure: Measure) { calls += "measure $index ${measure.size}" }
        override fun finish() { calls += "finish" }
        override fun keepCooking() { calls += "back" }
        override fun save() { calls += "save" }
    }

    private fun show() = compose.setContent { CookContent(state, actions) { calls += "done" } }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    private fun change(index: Int, change: (CookLine) -> CookLine) {
        state = state.copy(ingredients = state.ingredients.mapIndexed { i, it -> if (i == index) it.copy(line = change(it.line)) else it })
    }

    @Test
    fun `measured things are used with one tap`() {
        show()
        compose.onNodeWithText("About 16 cups left").assertExists()
        compose.onNodeWithText("Not in stock").assertExists()
        compose.onNodeWithText("Mix it all.").assertExists()
        tap("Use 1 cup")
        change(0) { it.copy(taken = Amount(0.5, MeasureUnit.PINT)) }
        compose.onNodeWithText("Used 1 cup").assertExists()
        tap("Undo")
        assertEquals(listOf("use 0 1.0", "undo 0"), calls)
    }

    @Test
    fun `asks how much there is the first time`() {
        show()
        compose.onNodeWithText("Use 1 tsp").performScrollTo().performClick()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithText("Amount").performTextReplacement("2 1/2")
        compose.onNodeWithContentDescription("The open one is about 100% full")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        tap("Save")
        assertEquals(listOf("use 1 1.0"), calls)
        assertEquals(2.5, measured!!.size, 0.0)
        assertEquals(1.25, measured!!.left, 0.01)
        assertEquals(MeasureUnit.OUNCE, measured!!.unit)
    }

    @Test
    fun `everything else is checked at the end`() {
        state = state.copy(step = CookStep.FINISHING)
        show()
        compose.onNodeWithContentDescription("Subtract Milk").performClick()
        tap("Use 1 cup")
        compose.onNodeWithText("Amount").performTextReplacement("½")
        tap("Save")
        compose.onNodeWithContentDescription("Used one more Eggs").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Used one less Eggs").assertIsNotEnabled()
        tap("Update what I have")
        compose.onNodeWithContentDescription("Back").performClick()
        assertEquals(listOf("include 0 false", "amount 0 0.5", "count 2 1", "save", "back"), calls)

        state = state.copy(step = CookStep.DONE)
        compose.onNodeWithText("6 left").assertExists()
        tap("Close")
        assertEquals("done", calls.last())
    }

    @Test
    fun `warns before leaving halfway`() {
        show()
        compose.onNodeWithContentDescription("Back").performClick()
        assertEquals(listOf("done"), calls)
        change(0) { it.copy(taken = cup) }
        compose.onNodeWithContentDescription("Back").performClick()
        tap("Keep cooking")
        assertEquals(1, calls.size)
        compose.onNodeWithContentDescription("Back").performClick()
        tap("Stop")
        assertEquals(2, calls.size)
    }

    @Test
    fun `lists what can be cooked, then what almost can`() {
        val pantry = Pantry(listOf(itemRow("Eggs")))
        val all = pantry.rank(
            listOf(
                Recipe("a", "Omelette", "3 eggs", ""),
                Recipe("b", "Cake", "2 eggs\n1 cup flour", ""),
                Recipe("c", "Stew", "beef\nleeks\ncarrots", ""),
            ),
        )
        compose.setContent { CookListContent(all, {}) { calls += it } }
        compose.onNodeWithText("You can make these now").assertExists()
        compose.onNodeWithText("Almost there").assertExists()
        compose.onNodeWithText("Stew").assertDoesNotExist()
        tap("Omelette")
        assertEquals(listOf("a"), calls)
    }
}
