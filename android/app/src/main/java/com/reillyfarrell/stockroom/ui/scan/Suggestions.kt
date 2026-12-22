package com.reillyfarrell.stockroom.ui.scan

/** A line of text on a package, with its height in the picture. */
data class TextLine(val text: String, val height: Int)

/** What the camera saw in one frame, apart from barcodes. */
data class Sighting(val objects: List<String> = emptyList(), val text: List<TextLine> = emptyList())

private const val FRAMES_KEPT = 10
private const val FRAMES_NEEDED = 3
private const val MAX_SUGGESTIONS = 4
private const val MAX_LINES_PER_FRAME = 3
private val LINE_LENGTH = 3..40

/**
 * Turns what the camera sees into a few names to pick from.
 *
 * A single frame is often wrong, so a name has to turn up in several recent
 * frames before it's offered.
 */
class Suggestions {
    private val frames = ArrayDeque<Set<String>>()

    fun add(sighting: Sighting): List<String> {
        frames.addLast(namesIn(sighting))
        if (frames.size > FRAMES_KEPT) frames.removeFirst()

        return frames.flatten()
            .groupingBy { it }
            .eachCount()
            .filterValues { it >= FRAMES_NEEDED }
            .entries
            // Ties go in order of name, so buttons don't swap places between frames.
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(MAX_SUGGESTIONS)
            .map { it.key }
    }

    fun clear() = frames.clear()

    private fun namesIn(sighting: Sighting): Set<String> {
        val objects = sighting.objects.mapNotNull(householdNames::get)
        // The brand and product name are nearly always the biggest print on a package.
        val lines = sighting.text
            .filter(::looksLikeName)
            .sortedByDescending { it.height }
            .take(MAX_LINES_PER_FRAME)
            .map { tidy(it.text) }
        return (objects + lines).toSet()
    }

    private fun looksLikeName(line: TextLine): Boolean {
        val text = line.text.trim()
        return text.length in LINE_LENGTH && text.count(Char::isLetter) >= text.length * 0.7
    }

    /** Packages shout. "OAT DRINK" becomes "Oat drink", and "iPhone" stays as it is. */
    private fun tidy(text: String): String {
        val line = text.trim()
        return if (line.none(Char::isLowerCase)) {
            line.lowercase().replaceFirstChar(Char::uppercase)
        } else {
            line
        }
    }
}
