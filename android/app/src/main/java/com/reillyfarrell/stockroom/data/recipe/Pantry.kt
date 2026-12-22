package com.reillyfarrell.stockroom.data.recipe

import com.reillyfarrell.stockroom.data.ItemWithLocation
import com.reillyfarrell.stockroom.data.food.Food
import com.reillyfarrell.stockroom.data.food.Foods
import com.reillyfarrell.stockroom.data.food.normalized
import com.reillyfarrell.stockroom.data.food.wordsIn

/** Whether there's something at home for one line of a recipe. */
sealed interface Match {
    data class Have(val row: ItemWithLocation) : Match

    /** The same kind of food, such as limes for lemons. */
    data class Similar(val row: ItemWithLocation) : Match

    /** Salt, pepper and water, which hardly anyone keeps track of. */
    data object Assumed : Match

    data object Missing : Match
}

data class CheckedIngredient(
    /** As the recipe has it, with the amount. */
    val line: String,
    /** Just the food, for short lists. */
    val name: String,
    val match: Match,
)

/** Everything in stock, ready to compare with recipes. Amounts aren't compared. */
class Pantry(rows: List<ItemWithLocation>) {
    private val stock = rows
        // The first to expire is the first to use up.
        .sortedWith(compareBy(nullsLast()) { it.item.expiresOn })
        .map { it to Product.of(it.item.name) }

    fun check(line: String): CheckedIngredient {
        val options = line.replace(brackets, " ").split(or).map(Product::of).filter { it.words.isNotEmpty() }
        val name = options.firstOrNull()?.label ?: line
        val match = when {
            options.isEmpty() -> Match.Missing
            isAssumed(line, options.first()) -> findSeasoning(options.first())?.let(Match::Have) ?: Match.Assumed
            else -> options.firstNotNullOfOrNull(::find)?.let(Match::Have)
                ?: options.firstNotNullOfOrNull(::findSimilar)?.let(Match::Similar)
                ?: Match.Missing
        }
        return CheckedIngredient(line, name, match)
    }

    /**
     * One name has to contain the other: "Kraft cheddar cheese" and "cheddar" are
     * the same, but "mozzarella cheese" isn't. They must also be the same food,
     * or "butter" would match "peanut butter".
     */
    private fun find(wanted: Product) = stock.firstOrNull { (_, have) ->
        have.words.isNotEmpty() && have.food === wanted.food &&
            (have.words.containsAll(wanted.words) || wanted.words.containsAll(have.words))
    }?.first

    private fun findSimilar(wanted: Product) = wanted.food
        ?.takeIf { it.name !in tooVaried }
        ?.let { food -> stock.firstOrNull { (_, have) -> have.food === food }?.first }

    /** Salt or pepper, for the people who do keep track of it. */
    private fun findSeasoning(wanted: Product) = stock.firstOrNull { (_, have) ->
        have.food?.name != "peppers" && seasoningWords.containsAll(have.words) &&
            have.words.any { it in tracked && it in wanted.words }
    }?.first

    private fun isAssumed(line: String, product: Product): Boolean {
        val words = product.words
        if (!seasoningWords.containsAll(words)) return false
        if (words.any { it in alwaysAround }) return true
        // "1 pepper" is the vegetable. "1 tsp pepper" and "black pepper" aren't.
        return words.size > 1 || line.none(Char::isDigit) || wordsIn(line).any { it in units }
    }

    /** The words of a name that say what the thing is. */
    private class Product(val label: String, val words: Set<String>, val food: Food?) {
        companion object {
            fun of(text: String): Product {
                val kept = word.findAll(text.replace(brackets, " ").split(breaks).firstOrNull { it.any(Char::isLetter) }.orEmpty())
                    .map { it.value to wordsIn(it.value).filter { part -> part.length > 1 } }
                    .filter { (_, parts) -> parts.isNotEmpty() && parts.none { it in units || it in descriptions } }
                    .toList()
                val label = kept.joinToString(" ") { it.first }
                return Product(label, kept.flatMap { it.second }.toSet(), Foods.find(label))
            }
        }
    }

    private companion object {
        val word = Regex("""[\p{L}\p{M}'’]+""")
        val brackets = Regex("""\([^)]*\)?""")
        val breaks = Regex("""[,;:|–—]|\s-\s|\b(?:with|in|for|from)\b""", RegexOption.IGNORE_CASE)
        val or = Regex("""\bor\b""", RegexOption.IGNORE_CASE)

        val units = normalized(
            "cup tablespoon tbsp tbs teaspoon tsp ounce oz fl pound lb gram kg ml liter litre pint quart gallon " +
                "can tin jar package pkg packet bag box bunch clove stick slice pinch dash sprig head stalk piece " +
                "handful container bottle carton ct pack",
        )
        val descriptions = normalized(
            "canned tinned fresh freshly chopped diced minced sliced shredded grated crushed peeled seeded melted " +
                "softened warm cooked uncooked beaten packed finely coarsely thinly roughly boneless skinless " +
                "optional organic ripe extra virgin unsalted salted kosher about approximately plus more of an a " +
                "the to taste needed as divided drained rinsed cubed halved quartered toasted large medium small " +
                "all purpose low reduced sodium fat heaping level scant",
        )
        val alwaysAround = normalized("salt water ice")
        val tracked = normalized("salt pepper")
        val seasoningWords = alwaysAround + normalized("pepper black white sea ground table cracked and cube boiling cold hot")

        /** Rows of the food table whose foods can't stand in for each other. */
        val tooVaried = setOf("spices", "dried herbs", "cilantro", "canned food")
    }
}
