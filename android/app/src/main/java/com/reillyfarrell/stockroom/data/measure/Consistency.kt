package com.reillyfarrell.stockroom.data.measure

import com.reillyfarrell.stockroom.data.food.Foods
import com.reillyfarrell.stockroom.data.food.normalized
import com.reillyfarrell.stockroom.data.food.wordsIn

/** What a food is like to measure, going by its name. */
enum class Consistency { LIQUID, SPICE, OTHER }

private val liquids = setOf(
    "milk", "buttermilk", "cream", "half and half", "coffee creamer", "egg white", "eggnog", "kefir", "plant milk",
    "evaporated milk", "broth", "coconut milk", "ketchup", "mustard", "mayonnaise", "barbecue sauce", "hot sauce",
    "soy sauce", "worcestershire sauce", "oyster sauce", "salad dressing", "vinegar", "syrup", "chocolate syrup",
    "honey", "olive oil", "canola oil", "coconut oil", "vanilla extract", "juice", "lemon juice", "soda",
    "coconut water", "wine", "pasta sauce",
)
private val liquidWords = normalized("oil vinegar sauce juice extract milk broth stock syrup wine water liqueur beer molasses")
private val spices = setOf("spices", "dried herbs")
private val spiceWords = normalized(
    "salt turmeric nutmeg allspice cardamom cayenne coriander curry masala saffron seasoning spice powder flakes " +
        "fennel sumac anise rub",
)

/** Dry things that aren't spices, in grams per milliliter. */
private val dryDensities = mapOf(
    "flour" to 0.53, "whole wheat flour" to 0.53, "rice" to 0.8, "brown rice" to 0.8, "oats" to 0.38, "butter" to 0.96,
    "margarine" to 0.96, "peanut butter" to 1.08, "yogurt" to 1.03, "sour cream" to 1.0, "cheese" to 0.48,
    "baking powder" to 0.9, "baking soda" to 0.95, "cornstarch" to 0.54,
)

fun consistencyOf(name: String): Consistency {
    val food = Foods.find(name)?.name
    // The last word says what a thing is: chili powder is a spice, and fish sauce isn't fish.
    val last = wordsIn(name.substringBefore(',')).lastOrNull()
    return when {
        food in spices -> Consistency.SPICE
        food in liquids -> Consistency.LIQUID
        food != null -> Consistency.OTHER
        last in spiceWords -> Consistency.SPICE
        last in liquidWords -> Consistency.LIQUID
        else -> Consistency.OTHER
    }
}

/** Roughly how many grams a milliliter weighs. Good enough to see when something runs low. */
fun densityOf(name: String): Double {
    val food = Foods.find(name)?.name
    val words = wordsIn(name)
    return dryDensities[food] ?: when {
        "honey" in words || "syrup" in words || "molass" in words || "molasse" in words -> 1.4
        "oil" in words -> 0.92
        "salt" in words -> 1.2
        "sugar" in words -> 0.85
        else -> when (consistencyOf(name)) {
            Consistency.LIQUID -> 1.0
            Consistency.SPICE -> 0.5
            Consistency.OTHER -> 0.6
        }
    }
}
