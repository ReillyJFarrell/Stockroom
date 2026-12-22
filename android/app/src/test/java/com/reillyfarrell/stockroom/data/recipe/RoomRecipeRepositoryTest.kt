package com.reillyfarrell.stockroom.data.recipe

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reillyfarrell.stockroom.StockroomRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomRecipeRepositoryTest {
    @get:Rule
    val stockroom = StockroomRule()
    private lateinit var repository: RecipeRepository

    @Before
    fun setUp() {
        repository = RoomRecipeRepository(stockroom.database.recipeDao())
    }

    @Test
    fun `saved recipes come back complete and in order of name`() = runBlocking {
        repository.add(listOf(RecipeDraft("toast", listOf("bread", "butter"), "Toast."), RecipeDraft("Soup", listOf("onion"), "")))

        val saved = repository.recipes.first()

        assertEquals(listOf("Soup", "toast"), saved.map { it.name })
        assertEquals(listOf("bread", "butter"), saved.last().ingredientLines)
        assertEquals("Toast.", saved.last().directions)
        assertEquals(saved.last(), repository.recipe(saved.last().id).first())
    }

    @Test
    fun `two recipes can have the same name`() = runBlocking {
        repeat(2) { repository.add(listOf(RecipeDraft("Soup", listOf("onion"), ""))) }
        assertEquals(2, repository.recipes.first().size)
    }

    @Test
    fun `updating replaces and deleting removes just that recipe`() = runBlocking {
        repository.add(listOf(RecipeDraft("A", listOf("onion"), ""), RecipeDraft("B", listOf("leek"), "")))
        val (a, b) = repository.recipes.first()

        repository.update(a.copy(ingredients = "garlic\n\n leek"))
        assertEquals(listOf("garlic", " leek"), repository.recipe(a.id).first()?.ingredientLines)

        repository.delete(a.id)
        assertNull(repository.recipe(a.id).first())
        assertEquals(listOf(b), repository.recipes.first())
    }
}
