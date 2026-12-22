package com.reillyfarrell.stockroom.ui.recipes

import android.net.Uri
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
import com.reillyfarrell.stockroom.data.recipe.RecipeImporter
import com.reillyfarrell.stockroom.data.recipe.RecipeRepository
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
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
    private val file = Uri.parse("content://files/soup.pdf")

    @Before
    fun setUp() {
        stockroom = StockroomRepository(rule.database.dao())
    }

    private fun list(importer: RecipeImporter = RecipeImporter { emptyList() }) =
        RecipesViewModel(stockroom, recipes, importer)

    private fun open(id: String) =
        RecipeViewModel(SavedStateHandle(mapOf("id" to id)), stockroom, recipes, TEST_CLOCK)

    @Test
    fun `importing saves what was found`() = runBlocking {
        val viewModel = list { listOf(RecipeDraft("Soup", listOf("1 onion"), "")) }
        assertEquals(ImportState.Idle, viewModel.importing.value)
        viewModel.import(file)
        assertEquals(ImportState.Added(1), viewModel.importing.await { it != ImportState.Reading })
        assertEquals("Soup", viewModel.recipes.await { it.isNotEmpty() }.single().recipe.name)
    }

    @Test
    fun `says when there's nothing in a file or it can't be opened`() = runBlocking {
        val empty = list()
        empty.import(file)
        assertEquals(ImportState.NothingFound, empty.importing.await { it != ImportState.Reading })

        val locked = list { throw IOException("Locked") }
        locked.import(file)
        assertEquals(ImportState.CantOpen, locked.importing.await { it != ImportState.Reading })
        assertTrue(recipes.recipes.first().isEmpty())
    }

    @Test
    fun `reads one file at a time`() = runBlocking {
        val finish = CompletableDeferred<Unit>()
        var reads = 0
        val viewModel = list {
            reads++
            finish.await()
            emptyList()
        }
        repeat(2) { viewModel.import(file) }
        assertEquals(ImportState.Reading, viewModel.importing.value)
        finish.complete(Unit)
        viewModel.importing.await { it == ImportState.NothingFound }
        assertEquals(1, reads)
    }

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

    private class FakeRecipes : RecipeRepository {
        private val saved = MutableStateFlow(emptyList<Recipe>())
        override val recipes = saved
        override fun recipe(id: String) = saved.map { all -> all.find { it.id == id } }
        override suspend fun add(drafts: List<RecipeDraft>) = saved.update { old ->
            old + drafts.map { Recipe(it.name, it.name, it.ingredients.joinToString("\n"), it.directions) }
        }

        override suspend fun update(recipe: Recipe) =
            saved.update { old -> old.map { if (it.id == recipe.id) recipe else it } }

        override suspend fun delete(id: String) = saved.update { old -> old.filter { it.id != id } }
    }
}
