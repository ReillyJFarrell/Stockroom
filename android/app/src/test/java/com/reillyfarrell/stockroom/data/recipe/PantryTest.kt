package com.reillyfarrell.stockroom.data.recipe

import com.reillyfarrell.stockroom.data.ItemEntity
import com.reillyfarrell.stockroom.data.ItemWithLocation
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class PantryTest {
    private fun item(name: String, expiresOn: LocalDate? = null) =
        ItemWithLocation(ItemEntity(name, "home", name, null, 1, null, expiresOn), "Home")

    /** "=X" for having X, "~X" for something similar. */
    private fun check(line: String, vararg stock: String): String =
        when (val match = Pantry(stock.map { item(it) }).check(line).match) {
            is Match.Have -> "=" + match.row.item.name
            is Match.Similar -> "~" + match.row.item.name
            Match.Assumed -> "assumed"
            Match.Missing -> "missing"
        }

    @Test
    fun `finds the item however the recipe puts it`() {
        assertEquals("=Eggs", check("2 large eggs, beaten", "Eggs"))
        assertEquals("=Gold Medal All-Purpose Flour", check("2 1/2 cups flour", "Gold Medal All-Purpose Flour"))
        assertEquals("=Flour", check("1 cup all-purpose flour, sifted", "Flour"))
        assertEquals("=Tyson Chicken Breasts", check("1 lb boneless skinless chicken breast", "Tyson Chicken Breasts"))
        assertEquals("=Canned black beans", check("1 (15 oz) can black beans, drained", "Canned black beans"))
        assertEquals("=Garlic", check("3 cloves garlic, minced", "Garlic"))
        assertEquals("=Capers", check("1 tbsp capers", "Capers"))
        assertEquals("=Margarine", check("¼ cup butter or margarine", "Margarine"))
    }

    @Test
    fun `does not mix up foods that share a word`() {
        assertEquals("missing", check("1 tbsp butter", "Peanut butter"))
        assertEquals("missing", check("1 cup milk", "Coconut milk", "Milk chocolate"))
        assertEquals("missing", check("1 cup rice", "Rice vinegar"))
    }

    @Test
    fun `offers something similar without calling it the same`() {
        assertEquals("~Limes", check("1 lemon", "Limes"))
        assertEquals("~Mozzarella cheese", check("1 cup cheddar cheese", "Mozzarella cheese"))
        assertEquals("missing", check("1 tsp cumin", "Cinnamon"))
    }

    @Test
    fun `assumes salt, pepper and water, but not a whole pepper`() {
        assertEquals("assumed", check("Salt and freshly ground black pepper, to taste"))
        assertEquals("assumed", check("1/2 tsp pepper"))
        assertEquals("assumed", check("2 cups water"))
        assertEquals("missing", check("1 pepper, diced"))
        assertEquals("missing", check("1 red bell pepper"))
    }

    @Test
    fun `uses the salt and pepper that are in stock`() {
        assertEquals("=Sea salt", check("1 tsp salt", "Garlic salt", "Sea salt"))
        assertEquals("=Black pepper", check("1/2 tsp pepper", "Peppers", "Black pepper"))
        assertEquals("assumed", check("2 cups water", "Coconut water", "Sparkling water"))
    }

    @Test
    fun `uses up what expires first`() {
        val soon = item("Whole milk", LocalDate.of(2027, 1, 1))
        val pantry = Pantry(listOf(item("Milk"), item("Skim milk", LocalDate.of(2027, 2, 1)), soon))
        assertEquals(Match.Have(soon), pantry.check("1 cup milk").match)
        assertEquals("milk", pantry.check("1 cup milk").name)
    }
}
