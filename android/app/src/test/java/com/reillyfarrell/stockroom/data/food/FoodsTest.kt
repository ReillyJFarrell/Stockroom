package com.reillyfarrell.stockroom.data.food

import java.time.Period
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FoodsTest {
    private fun check(vararg expected: Pair<String, String?>) =
        expected.forEach { (name, food) -> assertEquals(name, food, Foods.find(name)?.name) }

    @Test
    fun `the last words say what a food is`() = check(
        "Bananas" to "bananas",
        "Horizon Organic Chocolate Milk" to "milk",
        "Milk chocolate" to "chocolate",
        "Jif Peanut Butter" to "peanut butter",
        "Strawberry yogurt" to "yogurt",
        "Tomato soup" to "soup",
        "Vanilla ice cream" to "ice cream",
        "Dr Pepper" to "soda",
        "Jalapeños" to "peppers",
        "Chocolate chip cookie" to "cookies",
    )

    @Test
    fun `sizes and descriptions after the food are ignored`() = check(
        "2% Milk 1 gallon" to "milk",
        "Eggs, large, 12 ct" to "eggs",
        "Tuna in water" to "tuna",
        "Hot dogs" to "hot dog",
    )

    @Test
    fun `things that only sound like food get no answer`() = check(
        "Coffee pot" to null,
        "Water bottle" to null,
        "Apple watch" to null,
        "Dish soap, lemon" to null,
        "Cat treats salmon" to null,
        "Batteries" to null,
        "" to null,
    )

    @Test
    fun `categories beat the name`() {
        assertEquals(
            "chocolate spread",
            Foods.find("Nutella", listOf("en:spreads", "en:chocolate-spreads", "fr:pates-a-tartiner"))?.name,
        )
        assertEquals(
            "canned food",
            Foods.find("Sweet Corn", listOf("en:canned-foods", "en:canned-vegetables", "en:corn"))?.name,
        )
    }

    @Test
    fun `a known food can be found anywhere in the name`() {
        assertNull(Foods.find("Yogurt Smooth Vanilla"))
        assertEquals("yogurt", Foods.find("Yogurt Smooth Vanilla", listOf("en:snacks"))?.name)
    }

    @Test
    fun `location names say how food is stored`() {
        assertEquals(Storage.FRIDGE, Storage.of("Garage fridge"))
        assertEquals(Storage.FREEZER, Storage.of("Chest Freezer"))
        assertEquals(Storage.ROOM, Storage.of("Pantry"))
        assertNull(Storage.of("Kitchen"))
    }

    @Test
    fun `the time depends on where it is kept`() {
        fun lasts(food: String, storage: Storage?) = Foods.find(food)?.estimate(storage)?.let { it.lasts to it.storage }

        assertEquals(Period.ofDays(1) to Storage.FRIDGE, lasts("Chicken", Storage.FRIDGE))
        assertEquals(Period.ofMonths(9) to Storage.FREEZER, lasts("Chicken", Storage.FREEZER))
        assertNull(lasts("Chicken", Storage.ROOM))
        assertNull(lasts("Eggs", Storage.FREEZER))
        // Rice doesn't need a fridge, but it's no worse off in one.
        assertEquals(Period.ofYears(2) to Storage.ROOM, lasts("Rice", Storage.FRIDGE))
        // It could be a can or a pot of leftovers.
        assertEquals(Period.ofDays(3) to Storage.FRIDGE, lasts("Soup", null))
    }

    @Test
    fun `every name in the table finds its own row`() {
        foodTable.lines().filter { '|' in it }.forEach { line ->
            val names = line.substringBefore('|').trim().removeSuffix("*").split(',').map(String::trim)
            names.forEach { assertEquals(it, names.first(), Foods.find(it)?.name) }
        }
    }
}
