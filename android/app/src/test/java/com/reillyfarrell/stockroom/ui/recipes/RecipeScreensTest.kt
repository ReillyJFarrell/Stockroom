package com.reillyfarrell.stockroom.ui.recipes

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
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reillyfarrell.stockroom.TODAY
import com.reillyfarrell.stockroom.data.recipe.Pantry
import com.reillyfarrell.stockroom.data.recipe.Recipe
import com.reillyfarrell.stockroom.data.recipe.check
import com.reillyfarrell.stockroom.itemRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecipeScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val pantry = Pantry(listOf(itemRow("Eggs", TODAY.plusDays(1)), itemRow("Limes")))

    private fun recipe(name: String, vararg ingredients: String, directions: String = "") =
        pantry.check(Recipe(name, name, ingredients.joinToString("\n"), directions))

    private fun see(text: String) = compose.onNodeWithText(text).assertExists()

    @Test
    fun `the list says what each recipe still needs`() {
        var opened = ""
        compose.setContent {
            RecipesContent(
                listOf(recipe("Eggs", "eggs"), recipe("Curd", "lemon"), recipe("Soup", "1 leek", "cream"), recipe("Blank")),
                ImportState.Idle,
                onOpenRecipe = { opened = it },
                onImport = {},
            )
        }
        see("You can cook this")
        see("You can cook this with 1 swap")
        see("Missing 2: leek, cream")
        see("No ingredients listed")
        compose.onNodeWithText("Curd").performClick()
        assertEquals("Curd", opened)
    }

    @Test
    fun `the list reports how an import went`() {
        var importing by mutableStateOf<ImportState>(ImportState.Idle)
        var imports = 0
        compose.setContent { RecipesContent(emptyList(), importing, {}, { imports++ }) }
        see("Add a PDF of a recipe, and Stockroom checks which ingredients you have.")
        compose.onNodeWithText("Add PDF").performClick()
        assertEquals(1, imports)

        importing = ImportState.Reading
        see("Reading the PDF…")
        compose.onNodeWithText("Add PDF").assertDoesNotExist()
        importing = ImportState.Added(2)
        see("Added 2 recipes. Check the amounts against the PDF, because fractions can be misread.")
        importing = ImportState.NothingFound
        see("No list of ingredients was found in that PDF.")
        importing = ImportState.CantOpen
        see("That PDF couldn't be opened. It may be damaged or have a password.")
    }

    @Test
    fun `a recipe shows where each ingredient is`() {
        val state = RecipeState(recipe("Curd", "3 eggs", "1 lemon", "salt", "1 cup cream", directions = "Stir."), TODAY)
        var deleted = false
        compose.setContent { RecipeContent(state, {}, { _, _, _ -> }, { deleted = true }) }
        see("You have: Eggs · Pantry · Expires tomorrow")
        see("Possible swap: Limes · Pantry")
        see("Most kitchens have this")
        see("Not in stock")
        see("Stir.")
        compose.onNodeWithContentDescription("Delete").performClick()
        assertTrue(deleted)
    }

    @Test
    fun `a recipe can be corrected`() {
        val saved = mutableListOf<List<String>>()
        val state = RecipeState(recipe("Curd", "3 eg9s"), TODAY)
        compose.setContent {
            RecipeContent(state, {}, { name, lines, steps -> saved.add(listOf(name, lines, steps)) }, {})
        }
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithText("3 eg9s").performTextReplacement("")
        compose.onNodeWithText("Save").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Ingredients").performTextReplacement("3 eggs")
        compose.onNodeWithText("Directions").performTextReplacement("Whisk.")
        compose.onNodeWithText("Save").performScrollTo().performClick()
        assertEquals(listOf(listOf("Curd", "3 eggs", "Whisk.")), saved)
        see("Edit")
    }

    @Test
    fun `back leaves editing before it leaves the recipe`() {
        var left = false
        val state = RecipeState(recipe("Curd", "eggs"), TODAY)
        compose.setContent { RecipeContent(state, { left = true }, { _, _, _ -> }, {}) }
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        assertEquals(false, left)
        compose.onNodeWithContentDescription("Back").performClick()
        assertEquals(true, left)
    }
}
