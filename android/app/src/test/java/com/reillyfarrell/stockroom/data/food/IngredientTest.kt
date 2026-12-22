package com.reillyfarrell.stockroom.data.food

import java.time.Period
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IngredientTest {
    private fun lasts(storage: Storage?, vararg ingredients: Ingredient) =
        Makeup(ingredients.toSet()).toFood("X").estimate(storage)?.let { it.lasts to it.storage }

    @Test
    fun `a mixture lasts as long as its shortest-lived part`() {
        assertEquals(
            Period.ofDays(3) to Storage.FRIDGE,
            lasts(Storage.FRIDGE, Ingredient.COOKED_MEAT, Ingredient.HARD_CHEESE, Ingredient.OIL),
        )
        assertEquals(
            Period.ofMonths(1) to Storage.FREEZER,
            lasts(Storage.FREEZER, Ingredient.COOKED_MEAT, Ingredient.COOKED_GRAINS),
        )
        assertEquals(Period.ofDays(28) to Storage.ROOM, lasts(Storage.ROOM, Ingredient.NUTS, Ingredient.SUGAR))
    }

    @Test
    fun `one part that must be kept cold rules out the pantry`() {
        assertNull(lasts(Storage.ROOM, Ingredient.DRY_GRAINS, Ingredient.EGGS))
        assertEquals(Period.ofDays(3) to Storage.FRIDGE, lasts(null, Ingredient.DRY_GRAINS, Ingredient.EGGS))
    }

    @Test
    fun `a sealed can keeps whatever is in it`() {
        val estimate = Makeup(setOf(Ingredient.COOKED_MEAT), sealed = true).toFood("Chili").estimate(Storage.ROOM)
        assertEquals(Estimate("Chili", Period.ofMonths(12), Storage.ROOM), estimate)
    }

    @Test
    fun `what was checked survives being saved`() {
        val makeups = listOf(Makeup(Ingredient.entries.toSet()), Makeup(sealed = true), Makeup(setOf(Ingredient.EGGS)))
        makeups.forEach { assertEquals(it, MyFood("X", it).makeup()) }
        assertEquals("nana's stew", MyFood.keyFor(" Nana's  STEW "))
    }
}
