package com.reillyfarrell.stockroom.data.recipe

/** A recipe compared with what's at home. */
data class CheckedRecipe(val recipe: Recipe, val ingredients: List<CheckedIngredient>) {
    val missing: List<CheckedIngredient> get() = ingredients.filter { it.match == Match.Missing }

    /** How many ingredients there's only something similar for. */
    val swaps: Int get() = ingredients.count { it.match is Match.Similar }

    val canCook: Boolean get() = ingredients.isNotEmpty() && missing.isEmpty()
}

fun Pantry.check(recipe: Recipe) = CheckedRecipe(recipe, recipe.ingredientLines.map(::check))

/** What can be cooked now comes first, then what needs the least shopping. */
fun Pantry.rank(recipes: List<Recipe>): List<CheckedRecipe> = recipes.map(::check)
    .sortedWith(compareBy({ !it.canCook }, { it.missing.size }, { it.swaps }, { it.recipe.name.lowercase() }))
