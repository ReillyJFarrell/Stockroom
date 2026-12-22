package com.reillyfarrell.stockroom.ui.recipes

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reillyfarrell.stockroom.StockroomRule
import com.reillyfarrell.stockroom.TEST_CLOCK
import com.reillyfarrell.stockroom.TODAY
import com.reillyfarrell.stockroom.await
import com.reillyfarrell.stockroom.data.ItemDetails
import com.reillyfarrell.stockroom.data.StockroomRepository
import com.reillyfarrell.stockroom.data.recipe.Recipe
import com.reillyfarrell.stockroom.data.recipe.RecipeDraft
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecipeViewModelsTest {
    @get:Rule
    val rule = StockroomRule()
    private lateinit var stockroom: StockroomRepository
    private val recipes = FakeRecipes()

    @Before
    fun setUp() {
        stockroom = StockroomRepository(rule.database.dao())
    }

    private fun list() = RecipesViewModel(stockroom, recipes)

    private fun open(id: String) =
        RecipeViewModel(SavedStateHandle(mapOf("id" to id)), stockroom, recipes, TEST_CLOCK)

    @Test
    fun `a recipe becomes ready once its ingredients are in stock`() = runBlocking {
        recipes.add(listOf(RecipeDraft("Omelette", listOf("3 eggs"), "")))
        val viewModel = list()
        assertEquals(false, viewModel.recipes.await().single().canCook)

        val eggs = stockroom.addItem(ItemDetails(stockroom.addLocation("Fridge"), "Eggs"))
        viewModel.recipes.await { it.single().canCook }

        stockroom.changeQuantity(eggs, -1)
        viewModel.recipes.await { !it.single().canCook }
        Unit
    }

    @Test
    fun `an opened recipe can be corrected and deleted`() = runBlocking {
        recipes.add(listOf(RecipeDraft("Omelet", listOf("3 eg9s"), "Fry.")))
        val id = recipes.recipes.first().single().id
        val viewModel = open(id)
        val before = viewModel.state.await()
        assertEquals(TODAY, before.today)
        assertEquals(1, before.checked.missing.size)

        viewModel.save(" Omelette ", "3 eggs\n", "Fry well. ")
        assertEquals(Recipe(id, "Omelette", "3 eggs", "Fry well."), recipes.recipes.first().single())

        var closed = false
        viewModel.delete { closed = true }
        assertTrue(closed)
        assertTrue(recipes.recipes.first().isEmpty())
    }
}
