package com.reillyfarrell.stockroom.data.recipe

import com.reillyfarrell.stockroom.itemRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckedRecipeTest {
    private val pantry = Pantry(listOf(itemRow("Eggs"), itemRow("Butter"), itemRow("Limes")))

    private fun recipe(name: String, vararg ingredients: String) =
        Recipe(name, name, ingredients.joinToString("\n"), "")

    @Test
    fun `counts what is missing and what could be swapped`() {
        val checked = pantry.check(recipe("Curd", "3 eggs", "1 lemon", "1/2 cup cream", "a pinch of salt"))
        assertEquals(listOf("cream"), checked.missing.map { it.name })
        assertEquals(1, checked.swaps)
        assertFalse(checked.canCook)
        assertTrue(pantry.check(recipe("Omelette", "3 eggs", "1 tbsp butter")).canCook)
    }

    @Test
    fun `a recipe without ingredients doesn't count as ready`() {
        assertFalse(pantry.check(recipe("Empty")).canCook)
    }

    @Test
    fun `ranks by what needs the least shopping, then fewest swaps, then name`() {
        val ranked = pantry.rank(
            listOf(
                recipe("Empty"),
                recipe("Two missing", "leek", "cream"),
                recipe("One missing", "leek"),
                recipe("Swap", "1 lemon"),
                recipe("b ready", "eggs"),
                recipe("A ready", "butter"),
            ),
        )
        assertEquals(
            listOf("A ready", "b ready", "Swap", "Empty", "One missing", "Two missing"),
            ranked.map { it.recipe.name },
        )
    }
}
