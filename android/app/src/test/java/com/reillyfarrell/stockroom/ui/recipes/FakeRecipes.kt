package com.reillyfarrell.stockroom.ui.recipes

import com.reillyfarrell.stockroom.data.recipe.Recipe
import com.reillyfarrell.stockroom.data.recipe.RecipeDraft
import com.reillyfarrell.stockroom.data.recipe.RecipeRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeRecipes : RecipeRepository {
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
