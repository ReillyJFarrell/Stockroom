package com.reillyfarrell.stockroom.ui.meals

import com.reillyfarrell.stockroom.R
import org.junit.Assert.assertEquals
import org.junit.Test

class FoodArtTest {
    @Test
    fun `picks a drawing by what the meal is`() {
        mapOf(
            "Tomato soup" to R.drawable.food_soup,
            "Turkey SANDWICHES" to R.drawable.food_sandwich,
            "Apple" to R.drawable.food_fruit,
            "Strawberries" to R.drawable.food_fruit,
            "Apple juice" to R.drawable.food_drink,
            "Potatoes" to R.drawable.food_vegetable,
            "2 eggs" to R.drawable.food_egg,
            "Salad with salmon" to R.drawable.food_vegetable,
            "Strawberry ice cream" to R.drawable.food_sweet,
            "Pasta" to R.drawable.food_plate,
            "" to R.drawable.food_plate,
        ).forEach { (name, drawing) -> assertEquals(name, drawing, drawingFor(name)) }
    }
}
