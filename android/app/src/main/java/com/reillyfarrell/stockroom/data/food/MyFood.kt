package com.reillyfarrell.stockroom.data.food

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** A food the person added because the app didn't know it. Kept on this phone only. */
@Entity(tableName = "my_foods")
data class MyFood(
    /** From [keyFor], so capitals and extra spaces don't matter. */
    @PrimaryKey val name: String,
    /** Names of [Ingredient]s, separated by commas. */
    val ingredients: String,
    @ColumnInfo(name = "is_sealed") val sealed: Boolean,
) {
    constructor(name: String, makeup: Makeup) :
        this(keyFor(name), makeup.ingredients.joinToString(",") { it.name }, makeup.sealed)

    fun makeup(): Makeup {
        val names = ingredients.split(',').toSet()
        return Makeup(Ingredient.entries.filter { it.name in names }.toSet(), sealed)
    }

    companion object {
        fun keyFor(name: String): String = name.trim().lowercase().replace(Regex("\\s+"), " ")
    }
}
