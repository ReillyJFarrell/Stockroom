package com.reillyfarrell.stockroom.data.recipe

import com.reillyfarrell.stockroom.data.document.PrintedDocument
import com.reillyfarrell.stockroom.data.document.PrintedLine
import javax.inject.Inject
import kotlin.math.abs

fun interface RecipeParser {
    fun parse(document: PrintedDocument): List<RecipeDraft>
}

/** Goes by headings, amounts and the size of the print. */
class PrintedRecipeParser @Inject constructor() : RecipeParser {
    private val ingredientsHeading = Regex("""\W*(the )?ingredients?( list)?\W*""", RegexOption.IGNORE_CASE)
    private val directionsHeading = Regex(
        """\W*(directions?|instructions?|methods?|preparation|procedure|steps|how to make( it)?)\W*""",
        RegexOption.IGNORE_CASE,
    )
    private val endHeading = Regex(
        """\W*((recipe |cook'?s )?(notes?|tips)|nutrition( facts| information)?)\W*""",
        RegexOption.IGNORE_CASE,
    )

    /** An amount, but not a numbered step such as "1. Heat the oven". */
    private val amount = Regex("""^(?!\d+[.)]\s)[\d½¼¾⅓⅔⅛⅜⅝⅞].*\p{L}.*""")
    private val bullet = Regex("""^[^\p{L}\p{N}½¼¾⅓⅔⅛⅜⅝⅞(]+""")

    /** Ends in the middle of something, so the next line belongs to it. */
    private val unfinished = Regex(""".*(,|\(|\b(and|or|with|of))$""", RegexOption.IGNORE_CASE)

    /** An amount with nothing after it, which happens when amounts have their own column. */
    private val onlyAmount = Regex("""[\d\s/.½¼¾⅓⅔⅛⅜⅝⅞–-]+\p{L}{0,11}\.?""")

    private data class Line(val page: Int, val print: PrintedLine) {
        val text = print.text.trim()
    }

    /** Recipes without a title get the name of the document. */
    override fun parse(document: PrintedDocument): List<RecipeDraft> {
        val lines = document.pages.flatMapIndexed { page, printed -> inReadingOrder(printed).map { Line(page, it) } }
        val starts = lines.indices.filter { ingredientsHeading.matches(lines[it].text) }
        if (starts.isEmpty()) return listOfNotNull(withoutHeadings(lines, document.name))

        val titles = starts.mapIndexed { i, start -> findTitle(lines, after = starts.getOrElse(i - 1) { -1 }, start) }
        return starts.mapIndexedNotNull { i, start ->
            val end = titles.getOrNull(i + 1)?.first ?: starts.getOrNull(i + 1) ?: lines.size
            val body = lines.subList(start + 1, maxOf(end, start + 1))
            val split = body.indexOfFirst { directionsHeading.matches(it.text) || endHeading.matches(it.text) }
            val ingredients = tidy(if (split < 0) body else body.take(split))
            if (ingredients.isEmpty()) return@mapIndexedNotNull null
            RecipeDraft(
                name = titles[i]?.let { range -> lines.slice(range).joinToString(" ") { it.text } } ?: document.name,
                ingredients = ingredients,
                directions = directionsIn(body),
            )
        }
    }

    /** Goes across each row, or down each column if ingredients and directions are side by side. */
    private fun inReadingOrder(page: List<PrintedLine>): List<PrintedLine> {
        val first = page.find { ingredientsHeading.matches(it.text) }
        val second = page.find { directionsHeading.matches(it.text) }
        val sideBySide = first != null && second != null &&
            abs(first.middle - second.middle) < 3 * first.height &&
            (first.right < second.left || second.right < first.left)
        if (!sideBySide) return byRow(page)

        val top = minOf(first.top, second.top)
        val (above, below) = page.partition { it.bottom <= top }
        // Text in the right column can start slightly before its heading does.
        val divide = maxOf(first.left, second.left) - first.height
        val (left, right) = below.partition { it.left < divide }
        return byRow(above) + byRow(left) + byRow(right)
    }

    private fun byRow(lines: List<PrintedLine>): List<PrintedLine> {
        val rows = mutableListOf<MutableList<PrintedLine>>()
        for (line in lines.sortedBy { it.middle }) {
            val row = rows.lastOrNull()
            if (row != null && line.middle < row.first().bottom) row.add(line) else rows.add(mutableListOf(line))
        }
        return rows.flatMap { row -> row.sortedBy { it.left } }
    }

    /** The title is the biggest print above the ingredients, on the same page if there is any. */
    private fun findTitle(lines: List<Line>, after: Int, before: Int): IntRange? {
        val candidates = (after + 1 until before).filter { i ->
            val text = lines[i].text
            text.count(Char::isLetter) >= 3 && !directionsHeading.matches(text) && !endHeading.matches(text)
        }
        val page = candidates.filter { lines[it].page == lines[before].page }
            .ifEmpty { candidates.filter { lines[it].page == lines[before].page - 1 } }
        val first = page.maxByOrNull { lines[it].print.height } ?: return null
        // A long title runs onto a second line in the same size.
        val next = first + 1
        val continues = next in page && lines[next].print.height >= lines[first].print.height * 0.85 &&
            lines[next].print.top - lines[first].print.bottom < lines[first].print.height
        return if (continues) first..next else first..first
    }

    private fun directionsIn(body: List<Line>): String {
        val start = body.indexOfFirst { directionsHeading.matches(it.text) }
        if (start < 0) return ""
        return body.drop(start + 1).takeWhile { !endHeading.matches(it.text) }.joinToString("\n") { it.text }
    }

    private fun tidy(lines: List<Line>): List<String> {
        val result = mutableListOf<String>()
        for (line in lines) {
            val text = line.text.replace(bullet, "").trim()
            // Headings such as "For the sauce:" and page numbers aren't ingredients.
            if (text.none(Char::isLetter) && !onlyAmount.matches(text) || text.endsWith(":")) continue
            val last = result.lastOrNull()
            if (last != null && (unfinished.matches(last) || onlyAmount.matches(last) && !amount.matches(text))) {
                result[result.lastIndex] = "$last $text"
            } else {
                result.add(text)
            }
        }
        return result.filter { it.any(Char::isLetter) }
    }

    /** Without headings, the ingredients are the longest run of lines that start with an amount. */
    private fun withoutHeadings(lines: List<Line>, fallbackName: String): RecipeDraft? {
        var best = IntRange.EMPTY
        var start = -1
        for (i in 0..lines.size) {
            val isAmount = i < lines.size && amount.matches(lines[i].text.replace(bullet, ""))
            if (isAmount && start < 0) start = i
            if (!isAmount && start >= 0) {
                if (i - start > best.count()) best = start until i
                start = -1
            }
        }
        if (best.count() < 2) return null
        val title = findTitle(lines, -1, best.first)
        return RecipeDraft(
            name = title?.let { range -> lines.slice(range).joinToString(" ") { it.text } } ?: fallbackName,
            ingredients = tidy(lines.slice(best)),
            directions = lines.drop(best.last + 1).joinToString("\n") { it.text },
        )
    }
}
