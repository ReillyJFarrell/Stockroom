package com.reillyfarrell.stockroom.data.food

import java.text.Normalizer
import java.time.Period

/** Somewhere food is kept. */
enum class Storage {
    ROOM,
    FRIDGE,
    FREEZER,
    ;

    companion object {
        /** Null if the name doesn't settle it. A kitchen has a fridge and cupboards. */
        fun of(locationName: String): Storage? {
            val words = wordsIn(locationName).toSet()
            return when {
                words.any { it in fridgeWords } -> FRIDGE
                words.any { it in freezerWords } -> FREEZER
                words.any { it in roomWords } -> ROOM
                else -> null
            }
        }

        private val fridgeWords = normalized("fridge refrigerator icebox")
        private val freezerWords = normalized("freezer")
        private val roomWords = normalized("pantry cupboard cabinet shelf larder cellar basement garage counter")
    }
}

data class Estimate(val food: String, val lasts: Period, val storage: Storage)

class Food internal constructor(val name: String, private val times: Map<Storage, Period>) {
    /** Null if this isn't something to keep there. */
    fun estimate(kept: Storage?): Estimate? {
        val storage = when (kept) {
            // Not knowing where it goes, the shorter time is the safer guess.
            null -> listOf(Storage.ROOM, Storage.FRIDGE)
                .filter { it in times }
                .minByOrNull { times.getValue(it).roughDays() }
            // Food that's fine in a cupboard keeps at least as long somewhere colder.
            else -> listOf(kept, Storage.ROOM).firstOrNull { it in times }
        } ?: return null
        return Estimate(name, times.getValue(storage), storage)
    }
}

/** Works out which food something is from its name. */
object Foods {
    private class Phrase(val words: List<String>, val food: Food)

    private val phrases = foodTable.lines()
        .filter { it.isNotBlank() && !it.startsWith("#") }
        .flatMap(::parse)
        // Longest first, so "peanut butter" is tried before "butter".
        .sortedByDescending { it.words.size }

    private val byName = phrases.associate { it.food.name to it.food }

    /** Words that can follow a food without changing what it is, as in "Milk 1 gallon". */
    private val sizeWords = normalized(
        "oz fl lb g kg ml l ct count pack pk gallon gal quart pint organic large medium small original classic",
    )

    /** Things that borrow the names of food, as in "Dish soap lemon". */
    private val notFoodWords = normalized(
        "dog cat pet puppy kitten soap shampoo conditioner detergent cleaner lotion balm candle " +
            "scented freshener wipes toothpaste vitamin cough medicine toy",
    )

    private val breaks = Regex("""[,;:()|–—]|\s-\s|\b(?:with|in|for|from)\b""", RegexOption.IGNORE_CASE)

    fun named(name: String): Food? = byName[name]

    /**
     * [categories] are Open Food Facts tags, from broad to exact. They're trusted
     * over the name, which often leaves out that something is canned or dried.
     */
    fun find(name: String, categories: List<String> = emptyList()): Food? {
        val tags = categories.filter { it.startsWith("en:") }.map { it.removePrefix("en:").replace('-', ' ') }
        // Without this, a can of corn whose last tag is just "corn" would be fresh corn.
        val preserved = tags.filter { tag -> wordsIn(tag).any { it in preservedWords } }
        return (preserved.asReversed() + tags.asReversed()).firstNotNullOfOrNull(::findExact)
            ?: findExact(name)
            ?: if (categories.isEmpty()) null else findAnywhere(name)
    }

    private val preservedWords = normalized("canned tinned dried frozen")

    /**
     * In English the last word says what a thing is: chocolate milk is milk, and
     * a coffee pot isn't coffee. So the food has to come last.
     */
    private fun findExact(text: String): Food? = text.split(breaks).firstNotNullOfOrNull { part ->
        val words = wordsIn(part).dropLastWhile { it in sizeWords }
        phrases.firstOrNull { words.endsWith(it.words) }?.takeIf { isFood(text, it) }?.food
    }

    /** For products known to be food, where the last word may be a flavor or a slogan. */
    private fun findAnywhere(text: String): Food? {
        val words = wordsIn(text)
        return words.indices.reversed().firstNotNullOfOrNull { last ->
            phrases.firstOrNull { words.take(last + 1).endsWith(it.words) }
        }?.takeIf { isFood(text, it) }?.food
    }

    private fun isFood(text: String, match: Phrase) =
        wordsIn(text).none { it in notFoodWords && it !in match.words }

    private fun <T> List<T>.endsWith(end: List<T>) = size >= end.size && takeLast(end.size) == end

    private fun parse(line: String): List<Phrase> {
        val (names, room, fridge, freezer) = line.split('|').map(String::trim)
        val aliases = names.removeSuffix("*").split(',').map(String::trim)
        val times = mapOf(Storage.ROOM to room, Storage.FRIDGE to fridge, Storage.FREEZER to freezer)
            .filterValues { it != "-" }
            .mapValues { (_, time) -> parseTime(time) }
        val food = Food(aliases.first(), times)
        return aliases.map { Phrase(wordsIn(it), food) }
    }
}

internal fun Period.roughDays() = toTotalMonths() * 30 + days

/** Reads times written like "3d" or "6m". */
internal fun parseTime(text: String): Period = Period.parse("P$text")

private val accents = Regex("""\p{M}+""")
private val notLetters = Regex("[^a-z]+")

/** Lowercase words without accents or plurals, so "Jalapeños" and "jalapeno" are the same. */
internal fun wordsIn(text: String): List<String> =
    Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(accents, "")
        .lowercase()
        .split(notLetters)
        .filter { it.isNotEmpty() }
        .map(::singular)

/** Only has to treat both forms alike. The result needn't be a real word. */
private fun singular(word: String): String = when {
    word.length <= 3 -> word.removeSuffix("s").ifEmpty { word }
    word.endsWith("ies") -> word.dropLast(3) + "y"
    word.endsWith("ie") -> word.dropLast(2) + "y"
    word.endsWith("oes") || word.endsWith("ches") || word.endsWith("shes") || word.endsWith("xes") -> word.dropLast(2)
    word.endsWith("s") && !word.endsWith("ss") -> word.dropLast(1)
    else -> word
}

internal fun normalized(words: String): Set<String> = wordsIn(words).toSet()
