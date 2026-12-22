package com.reillyfarrell.stockroom.data.recipe

import com.reillyfarrell.stockroom.data.document.PrintedDocument
import com.reillyfarrell.stockroom.data.document.PrintedLine
import org.junit.Assert.assertEquals
import org.junit.Test

class PrintedRecipeParserTest {
    /** Lines down a page. Those starting with # are in big print. */
    private fun page(vararg lines: String, left: Int = 100, top: Int = 100) = lines.mapIndexed { i, text ->
        val y = top + i * 60
        PrintedLine(text.removePrefix("#"), left, y, left + 400, y + if (text.startsWith("#")) 50 else 25)
    }

    private fun parse(vararg pages: List<PrintedLine>) = PrintedRecipeParser().parse(PrintedDocument("file", pages.toList()))

    @Test
    fun `reads a plain recipe`() {
        val recipe = parse(
            page(
                "My Kitchen Blog", "#Pancakes", "Serves 4", "Ingredients:", "• 2 cups flour", "- 2 eggs", "For the top:",
                "1 cup milk or", "buttermilk", "Directions", "1. Mix it all.", "2. Fry.", "Notes", "Good cold.",
            ),
        ).single()
        assertEquals("Pancakes", recipe.name)
        assertEquals(listOf("2 cups flour", "2 eggs", "1 cup milk or buttermilk"), recipe.ingredients)
        assertEquals("1. Mix it all.\n2. Fry.", recipe.directions)
    }

    @Test
    fun `reads ingredients and directions printed side by side`() {
        val recipe = parse(
            page("#Omelette") +
                page("INGREDIENTS", "3 eggs", "1 tbsp butter", top = 200) +
                page("METHOD", "Beat the eggs.", "Melt the butter.", left = 700, top = 200),
        ).single()
        assertEquals(listOf("3 eggs", "1 tbsp butter"), recipe.ingredients)
        assertEquals("Beat the eggs.\nMelt the butter.", recipe.directions)
    }

    @Test
    fun `joins amounts that have their own column`() {
        val recipe = parse(
            page("#Rice", "Ingredients", "2 cups", "1", top = 100) + page("rice", "onion", left = 600, top = 220),
        ).single()
        assertEquals(listOf("2 cups rice", "1 onion"), recipe.ingredients)
    }

    @Test
    fun `finds every recipe in a cookbook`() {
        val recipes = parse(
            page("#Toast", "Ingredients", "1 slice bread", "Directions", "Toast it.", "#Tea", "Ingredients", "1 tea bag"),
            page("Directions", "Add water.", "#Soup", "Ingredients", "1 onion"),
        )
        assertEquals(listOf("Toast", "Tea", "Soup"), recipes.map { it.name })
        assertEquals(listOf("Toast it.", "Add water.", ""), recipes.map { it.directions })
    }

    @Test
    fun `manages without headings`() {
        val recipe = parse(page("#Shake", "1 banana", "½ cup milk", "1. Blend.", "2. Pour.")).single()
        assertEquals("Shake", recipe.name)
        assertEquals(listOf("1 banana", "½ cup milk"), recipe.ingredients)
    }

    @Test
    fun `a file that is not a recipe has none`() {
        assertEquals(emptyList<RecipeDraft>(), parse(page("#Invoice", "Total due", "Thank you")))
        assertEquals(emptyList<RecipeDraft>(), parse(emptyList()))
    }
}
