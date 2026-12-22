package com.reillyfarrell.stockroom.data.recipe

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A saved recipe. Kept on this phone only. */
@Entity(tableName = "recipes")
data class Recipe(
    @PrimaryKey val id: String,
    val name: String,
    /** One per line, as printed. */
    val ingredients: String,
    val directions: String,
) {
    val ingredientLines: List<String> get() = ingredients.lines().filter { it.isNotBlank() }
}

/** A recipe that was found somewhere but isn't saved yet. */
data class RecipeDraft(val name: String, val ingredients: List<String>, val directions: String)
