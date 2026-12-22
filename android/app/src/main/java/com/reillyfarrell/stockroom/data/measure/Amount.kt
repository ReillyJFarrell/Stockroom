package com.reillyfarrell.stockroom.data.measure

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

enum class Kind { VOLUME, WEIGHT, COUNT }

/**
 * [inBase] is how many milliliters or grams it is.
 *
 * The names are saved on the phone, so renaming one forgets it.
 */
enum class MeasureUnit(val kind: Kind, internal val inBase: Double, internal val metric: Boolean = false) {
    TEASPOON(Kind.VOLUME, 4.92892),
    TABLESPOON(Kind.VOLUME, 14.7868),
    FLUID_OUNCE(Kind.VOLUME, 29.5735),
    CUP(Kind.VOLUME, 236.588),
    PINT(Kind.VOLUME, 473.176),
    QUART(Kind.VOLUME, 946.353),
    GALLON(Kind.VOLUME, 3785.41),
    MILLILITER(Kind.VOLUME, 1.0, metric = true),
    LITER(Kind.VOLUME, 1000.0, metric = true),
    OUNCE(Kind.WEIGHT, 28.3495),
    POUND(Kind.WEIGHT, 453.592),
    GRAM(Kind.WEIGHT, 1.0, metric = true),
    KILOGRAM(Kind.WEIGHT, 1000.0, metric = true),

    /** Single things, such as the eggs in a carton. */
    EACH(Kind.COUNT, 1.0),
}

@Serializable
data class Amount(val value: Double, val unit: MeasureUnit) {
    /**
     * [density] is in grams per milliliter, for going between cups and ounces.
     * Null if one of them is a number of things and the other isn't.
     */
    fun convertTo(other: MeasureUnit, density: Double): Amount? {
        val base = value * unit.inBase
        val converted = when {
            unit.kind == other.kind -> base
            unit.kind == Kind.COUNT || other.kind == Kind.COUNT -> return null
            unit.kind == Kind.VOLUME -> base * density
            else -> base / density
        }
        return Amount(converted / other.inBase, other)
    }

    /** The same amount in the unit a person would pick for it. */
    fun friendly(): Amount {
        val base = value * unit.inBase
        val best = when {
            unit.kind == Kind.COUNT -> MeasureUnit.EACH
            unit.metric && unit.kind == Kind.VOLUME -> if (base < 1000) MeasureUnit.MILLILITER else MeasureUnit.LITER
            unit.metric -> if (base < 1000) MeasureUnit.GRAM else MeasureUnit.KILOGRAM
            unit.kind == Kind.WEIGHT -> if (base < MeasureUnit.POUND.inBase * 0.99) MeasureUnit.OUNCE else MeasureUnit.POUND
            // Nobody thinks of flour in gallons, so only what's sold that way is shown that way.
            unit == MeasureUnit.GALLON && value >= 0.99 -> MeasureUnit.GALLON
            else -> listOf(
                MeasureUnit.CUP to 0.24,
                MeasureUnit.TABLESPOON to 0.99,
            ).firstOrNull { (unit, least) -> base >= unit.inBase * least }?.first ?: MeasureUnit.TEASPOON
        }
        return Amount(base / best.inBase, best)
    }

    /** The number alone, as a cook would write it: "1½" cups, but "350" ml. */
    fun number(): String {
        if (value >= if (unit.metric) 10 else 20) return value.roundToInt().toString()
        if (unit.metric) return ((value * 10).roundToInt() / 10.0).toString().removeSuffix(".0")
        val whole = floor(value)
        val (part, symbol) = fractions.minBy { (part, _) -> abs(value - whole - part) }
        return when {
            part == 1.0 -> (whole.toInt() + 1).toString()
            whole > 0 -> "${whole.toInt()}$symbol"
            // Never says there's nothing when there's a little.
            else -> symbol.ifEmpty { if (value > 0) "⅛" else "0" }
        }
    }
}

private val fractions = listOf(
    0.0 to "", 0.125 to "⅛", 0.25 to "¼", 1 / 3.0 to "⅓", 0.5 to "½", 2 / 3.0 to "⅔", 0.75 to "¾", 1.0 to "",
)

private const val SYMBOLS = "½¼¾⅓⅔⅛⅜⅝⅞"
private val symbolValues = SYMBOLS.toList().zip(listOf(0.5, 0.25, 0.75, 1 / 3.0, 2 / 3.0, 0.125, 0.375, 0.625, 0.875)).toMap()

private const val NUMBER = """(?:\d+\s+)?\d+\s*[/⁄]\s*\d+|\d*\s*[$SYMBOLS]|\d+(?:[.,]\d+)?"""
private val numberAtStart = Regex("""^\s*($NUMBER)(?:\s*(?:-|–|to)\s*(?:$NUMBER))?""")
private val oneAtStart = Regex("""^\s*(an?|one)\s""", RegexOption.IGNORE_CASE)

/** Reads "1 1/2", "1½", "0.5" and so on. Null if it isn't a number above zero. */
fun parseNumber(text: String): Double? {
    val trimmed = text.trim()
    val value = when {
        '/' in trimmed || '⁄' in trimmed -> {
            val parts = trimmed.split(Regex("""[\s/⁄]+""")).map { it.toDoubleOrNull() ?: return null }
            when {
                parts.last() == 0.0 -> null
                parts.size == 3 -> parts[0] + parts[1] / parts[2]
                parts.size == 2 -> parts[0] / parts[1]
                else -> null
            }
        }
        trimmed.lastOrNull() in symbolValues -> {
            val whole = trimmed.dropLast(1).trim()
            (if (whole.isEmpty()) 0.0 else whole.toDoubleOrNull())?.plus(symbolValues.getValue(trimmed.last()))
        }
        else -> trimmed.replace(',', '.').toDoubleOrNull()
    }
    return value?.takeIf { it > 0 && it.isFinite() }
}

/** How much of something one line of a recipe calls for. */
sealed interface Need {
    data class Measured(val amount: Amount) : Need

    /** Whole things or packages, such as 3 eggs or 1 can. */
    data class Whole(val count: Double) : Need

    /** No amount, or a part of something, such as 2 cloves of garlic. */
    data object Unclear : Need
}

private val measureWords: Map<String, Amount> = buildMap {
    fun add(unit: MeasureUnit, words: String, times: Double = 1.0) = words.split(' ').forEach { put(it, Amount(times, unit)) }
    add(MeasureUnit.TEASPOON, "teaspoon teaspoons tsp tsps")
    add(MeasureUnit.TEASPOON, "dash dashes", 0.125)
    add(MeasureUnit.TEASPOON, "pinch pinches", 0.0625)
    add(MeasureUnit.TABLESPOON, "tablespoon tablespoons tbsp tbsps tbs")
    // The first half of "fl oz" and "fluid ounces".
    add(MeasureUnit.FLUID_OUNCE, "fl fluid")
    add(MeasureUnit.CUP, "cup cups c")
    add(MeasureUnit.PINT, "pint pints pt")
    add(MeasureUnit.QUART, "quart quarts qt")
    add(MeasureUnit.GALLON, "gallon gallons gal")
    add(MeasureUnit.MILLILITER, "ml milliliter milliliters millilitre millilitres")
    add(MeasureUnit.LITER, "l liter liters litre litres")
    add(MeasureUnit.OUNCE, "oz ounce ounces")
    // Butter is the only thing sold in sticks of a known size.
    add(MeasureUnit.OUNCE, "stick sticks", 4.0)
    add(MeasureUnit.POUND, "lb lbs pound pounds")
    add(MeasureUnit.GRAM, "g gram grams")
    add(MeasureUnit.KILOGRAM, "kg kilogram kilograms")
}
private val partWords = "clove cloves slice slices sprig sprigs stalk stalks piece pieces leaf leaves handful handfuls strip strips"
    .split(' ').toSet()
private val brackets = Regex("""\([^)]*\)?""")
private val word = Regex("""\p{L}+""")
private val bullet = Regex("""^[^\p{L}\p{N}$SYMBOLS]+""")

/** One capital matters: "T" is a tablespoon and "t" a teaspoon. */
private fun measureNamed(word: String): Amount? = when (word) {
    "T" -> Amount(1.0, MeasureUnit.TABLESPOON)
    "t" -> Amount(1.0, MeasureUnit.TEASPOON)
    else -> measureWords[word.lowercase()]
}

fun needIn(line: String): Need {
    val text = line.replace(brackets, " ").replace(bullet, "")
    val found = numberAtStart.find(text)
    val number = found?.let { parseNumber(it.groupValues[1]) } ?: if (oneAtStart.containsMatchIn(text)) 1.0 else null
    val rest = if (found != null) text.substring(found.range.last + 1) else text.replace(oneAtStart, "")
    // The unit can come after a description, as in "2 heaping tablespoons" or "1 garlic clove".
    val words = word.findAll(rest.substringBefore(',')).take(3).map { it.value }.toList()
    val measure = (if (number == null) words.take(1) else words).firstNotNullOfOrNull(::measureNamed)
    return when {
        // "Pinch of salt" has a unit without a number. "Cup noodles" does too, but isn't an amount.
        number == null -> measure?.takeIf { it.value < 1 }?.let(Need::Measured) ?: Need.Unclear
        measure != null -> Need.Measured(Amount(number * measure.value, measure.unit))
        words.any { it.lowercase() in partWords } -> Need.Unclear
        else -> Need.Whole(number)
    }
}

private val sizeInName = Regex("""($NUMBER)\s*-?\s*(\p{L}+)""")
private val countWords = setOf("ct", "count", "pk", "pack")

/** The size in a product's name, such as "Milk 1 gallon" or "Eggs 12 ct". */
fun sizeIn(name: String): Amount? = sizeInName.findAll(name).firstNotNullOfOrNull { match ->
    val number = parseNumber(match.groupValues[1]) ?: return@firstNotNullOfOrNull null
    val unit = match.groupValues[2]
    if (unit.lowercase() in countWords) return@firstNotNullOfOrNull Amount(number, MeasureUnit.EACH)
    measureNamed(unit.lowercase())?.let { Amount(number * it.value, it.unit) }
}
