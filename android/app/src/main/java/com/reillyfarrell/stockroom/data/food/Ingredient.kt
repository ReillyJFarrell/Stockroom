package com.reillyfarrell.stockroom.data.food

import java.time.Period

/**
 * What a food the app doesn't know is made of, for guessing how long it keeps.
 * The times follow the same rules as [foodTable]. No [room] time means it has
 * to be kept cold, and no [fridge] time means a fridge makes no difference.
 *
 * The names are saved on the phone, so renaming one forgets it.
 */
enum class Ingredient(room: String?, fridge: String?, freezer: String) {
    RAW_MEAT(null, "1d", "3m"),
    RAW_FISH(null, "1d", "2m"),
    COOKED_MEAT(null, "3d", "2m"),
    EGGS(null, "3d", "2m"),
    MILK(null, "7d", "3m"),
    HARD_CHEESE(null, "1m", "3m"),
    FRUIT("1d", "3d", "8m"),
    VEGETABLES(null, "3d", "8m"),
    COOKED_GRAINS(null, "3d", "1m"),
    BREAD("3d", null, "2m"),
    DRY_GRAINS("6m", null, "6m"),
    NUTS("4w", null, "6m"),
    DRIED_FRUIT("6m", null, "6m"),
    OIL("6m", null, "6m"),
    SUGAR("12m", null, "12m"),
    ;

    internal val room = room?.let(::parseTime)
    internal val fridge = fridge?.let(::parseTime) ?: this.room
    internal val freezer = parseTime(freezer)
}

/** What a person said about a food. */
data class Makeup(
    val ingredients: Set<Ingredient> = emptySet(),
    /** Sealed so that it keeps in a cupboard, whatever is inside. */
    val sealed: Boolean = false,
) {
    val isEmpty get() = ingredients.isEmpty() && !sealed

    /** A mixture only lasts as long as the first part of it to go off. */
    fun toFood(name: String): Food {
        if (sealed) return Food(name, mapOf(Storage.ROOM to Period.ofMonths(12)))
        fun shortest(time: (Ingredient) -> Period?): Period? {
            val times = ingredients.map { time(it) ?: return null }
            return times.minByOrNull { it.roughDays() }
        }
        return Food(
            name,
            buildMap {
                shortest { it.room }?.let { put(Storage.ROOM, it) }
                shortest { it.fridge }?.let { put(Storage.FRIDGE, it) }
                shortest { it.freezer }?.let { put(Storage.FREEZER, it) }
            },
        )
    }
}
