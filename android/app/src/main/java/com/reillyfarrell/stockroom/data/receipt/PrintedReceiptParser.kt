package com.reillyfarrell.stockroom.data.receipt

import com.reillyfarrell.stockroom.data.document.PrintedDocument
import com.reillyfarrell.stockroom.data.document.PrintedLine
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt

/** Something that was bought. [printed] is its name exactly as it was on the receipt. */
data class ReceiptLine(val name: String, val quantity: Int, val printed: String)

/**
 * Finds what was bought on a receipt. Stores all print them differently, but
 * nearly always with a price at the end of the row and a total after the last item.
 */
class PrintedReceiptParser @Inject constructor() {
    private val currency = "[$€£]?"

    /** The price at the end of a row, and perhaps letters that say how it's taxed. A size such as 1.75L isn't one. */
    private val lastPrice = Regex(
        """(-\s?)?$currency\s?(?<![\d.,/])(\d{0,4})\s?[.,]\s?(\d{2})(?!\d)(?!\s?(?:lbs?|kg|oz|lt|ml|g|l)\b)(\s?-)?\s?[A-Z*]{0,2}$""",
        RegexOption.IGNORE_CASE,
    )
    private val earlierPrice = Regex("""\s$currency(\d{1,4})[.,](\d{2})$""")

    /** Such as "2 @ 1.99", "3 x 0.50", "2 @ 2/5.00", "1.32 lb @ 0.59 /lb" and "2.34 lb @ 1 lb /0.54". */
    private val multiple = Regex(
        """(?<![\p{L}\d.,])(\d+(?:[.,]\d+)?)\s*(lbs?|kg|oz|g|ea)?\s*(?:@|x|at)\s*""" +
            """(?:(\d+)\s*(?:lbs?|kg|ea)?\s*(?:/|for)\s*)?$currency\s*(\d*[.,]\d{2})(?!\d)(?:\s*/?\s*(?:lbs?|kg|each|ea)\b)?""",
        RegexOption.IGNORE_CASE,
    )

    private val total = Regex(
        """\W*(sub\s?-?total|((grand|order|net) )?total( (due|sale|amount))?|(balance|amount) due)\W*""",
        RegexOption.IGNORE_CASE,
    )
    private val notAnItem = Regex(
        """\b(sub\s?-?total|(sales )?tax|vat|gst|hst|cash|change|visa|master\s?card|amex|debit|credit|tendered|savings?|""" +
            """saved|coupons?|discounts?|promo(tion)?|rewards?|loyalty|membership|refund|amount|payment|purchase|approved|""" +
            """deposit|crv|fees?|gratuity|reg(ular)? price|you pay|balance due|total due)\b|""" +
            """^\W*(tip|tender|((order|grand|net|estimated) )?total|delivery|shipping|was|now|card|items?|price|balance)\b\W*[\d.,$€£\s]*$""",
        RegexOption.IGNORE_CASE,
    )

    private val timesFirst = Regex("""^(\d{1,2})\s*[x×]\s+(?=\p{L})""", RegexOption.IGNORE_CASE)
    private val labeledCount = Regex("""\bqty\W{0,2}(\d{1,3})\b""", RegexOption.IGNORE_CASE)
    private val countFirst = Regex("""^(\d{1,2})\s+(?=\p{L}{2})""")
    private val countLast = Regex("""\s(\d{1,3})$""")

    /** A product number, with any letter the store puts after it. */
    private val code = Regex("""(?<!\S)#?\d{4,}[A-Z]{0,2}(?!\S)(\s+[A-Z]{1,2}$)?""")
    private val flagFirst = Regex("""^(E|WT)\s+(?=[\p{L}\d]{2})""")
    private val flagLast = Regex("""\s+(NF|FN|TF|FS|F|N|T|X|O)$""")
    private val misreadOunces = Regex("""(?<=\d)(\s?)0z\b""", RegexOption.IGNORE_CASE)
    private val edges = Regex("""^[^\p{L}\p{N}]+|[^\p{L}\p{N}%)]+$""")
    private val spaces = Regex("""\s+""")

    /** How many were bought and what they cost together, in cents. Food sold by weight counts as one. */
    private data class Multiple(val count: Int, val cents: Int) {
        fun costs(other: Int) = abs(cents - other) <= 1
    }

    private data class Row(val text: String, val name: String, val multiple: Multiple?, val count: Int?, val cents: Int?) {
        val hasName = name.count(Char::isLetter) >= 2
    }

    /** [count] is null until the receipt says how many. */
    private data class Found(val name: String, val count: Int?, val cents: Int)

    fun parse(document: PrintedDocument): List<ReceiptLine> {
        val rows = document.pages.flatMap(::rowsOn).map(::read)
        val end = rows.indexOfFirst { total.matches(it.name) }
        val found = itemsIn(if (end < 0) rows else rows.take(end))
            // Some online orders start with the total.
            .ifEmpty { itemsIn(rows) }
        return withCountColumn(found)
            .map { ReceiptLine(readable(it.name), it.count ?: 1, it.name) }
            .groupBy { it.name.lowercase() }
            .map { (_, same) -> same.first().copy(quantity = same.sumOf { it.quantity }) }
    }

    /** Names and prices are far apart, so they're usually read as separate lines. */
    private fun rowsOn(page: List<PrintedLine>): List<String> {
        val rows = mutableListOf<MutableList<PrintedLine>>()
        for (line in page.sortedBy { it.middle }) {
            val first = rows.lastOrNull()?.first()
            if (first != null && line.middle - first.middle < minOf(first.height, line.height) / 2) {
                rows.last().add(line)
            } else {
                rows.add(mutableListOf(line))
            }
        }
        return rows.map { row -> row.sortedBy { it.left }.joinToString(" ") { it.text }.replace(spaces, " ").trim() }
    }

    private fun read(text: String): Row {
        val times = multiple.find(text)
        var rest = if (times == null) text else text.removeRange(times.range).trim()
        val price = lastPrice.find(rest)
        val cents = price?.let {
            val amount = cents(it.groupValues[2], it.groupValues[3])
            if (it.groupValues[1].isEmpty() && it.groupValues[4].isEmpty()) amount else -amount
        }
        if (price != null) rest = rest.removeRange(price.range).trim()

        var count = labeledCount.find(rest)?.let {
            rest = rest.removeRange(it.range).trim()
            it.groupValues[1].toInt()
        }
        // Columns for how many, the price of each and the price of all.
        val each = earlierPrice.find(rest)
        if (each != null) {
            rest = rest.removeRange(each.range)
            val number = countLast.find(rest)
            val counted = number?.groupValues?.get(1)?.toInt()
            if (counted != null && counted * cents(each.groupValues[1], each.groupValues[2]) == cents) {
                rest = rest.removeRange(number.range)
                count = counted
            }
        }
        timesFirst.find(rest)?.let {
            rest = rest.removeRange(it.range)
            count = it.groupValues[1].toInt()
        }
        return Row(text, tidy(rest), times?.let(::readMultiple), count?.takeIf { it > 0 }, cents)
    }

    private fun readMultiple(match: MatchResult): Multiple? {
        val (amount, unit, groupOf, price) = match.destructured
        val number = amount.replace(',', '.').toDoubleOrNull() ?: return null
        val cost = price.replace(',', '.').toDoubleOrNull() ?: return null
        val weighed = '.' in amount || ',' in amount || unit.isNotEmpty() && !unit.equals("ea", ignoreCase = true)
        val count = if (weighed || number !in 1.0..999.0) 1 else number.toInt()
        return Multiple(count, (number * cost * 100 / (groupOf.toIntOrNull()?.takeIf { it > 0 } ?: 1)).roundToInt())
    }

    private fun cents(whole: String, part: String) = (whole.toIntOrNull() ?: 0) * 100 + part.toInt()

    private fun tidy(text: String) = text
        .replace(code, " ").trim()
        .replace(edges, "")
        .replace(flagFirst, "")
        .replace(flagLast, "")
        .replace(misreadOunces, "$1oz")
        .replace(edges, "")
        .replace(spaces, " ")

    private fun itemsIn(rows: List<Row>): List<Found> {
        val items = mutableListOf<Found>()
        // Some stores put the name, the count and the price on different rows.
        var name: String? = null
        var multipleAbove: Multiple? = null
        for (row in rows) {
            if (notAnItem.containsMatchIn(row.text) || row.cents != null && row.cents < 0) {
                name = null
                multipleAbove = null
                continue
            }
            val cents = row.cents ?: row.multiple?.cents
            val last = items.lastOrNull()
            when {
                row.hasName && cents != null -> {
                    val count = row.count ?: row.multiple?.count ?: multipleAbove?.takeIf { it.costs(cents) }?.count
                    items += Found(row.name, count, cents)
                    name = null
                    multipleAbove = null
                }
                row.hasName -> name = row.name
                name != null && cents != null -> {
                    items += Found(name, row.multiple?.count, cents)
                    name = null
                }
                // It can be for the item above or below, but only the right one has this price.
                row.multiple != null -> if (last != null && last.count == null && row.multiple.costs(last.cents)) {
                    items[items.lastIndex] = last.copy(count = row.multiple.count)
                } else {
                    multipleAbove = row.multiple
                }
            }
        }
        return items
    }

    /** One name starting with a number could be 7 Up, but if most do, the numbers are how many were bought. */
    private fun withCountColumn(items: List<Found>): List<Found> {
        val numbered = items.count { countFirst.containsMatchIn(it.name) }
        if (numbered < 2 || numbered * 2 < items.size) return items
        return items.map { item ->
            val number = countFirst.find(item.name) ?: return@map item
            item.copy(
                name = item.name.removeRange(number.range),
                count = item.count ?: number.groupValues[1].toInt().coerceAtLeast(1),
            )
        }
    }

    /** "GV WHL MILK" becomes "Whole milk". Names that aren't all capitals are left alone. */
    private fun readable(name: String): String {
        if (name.any(Char::isLowerCase)) return name
        val words = name.lowercase().split(' ')
        val withoutBrand = if (words.size > 1 && words.first() in storeBrands) words.drop(1) else words
        return withoutBrand.joinToString(" ") { shortWords[it] ?: it }.replaceFirstChar(Char::uppercase)
    }
}

/** Great Value, Kirkland Signature, Kroger, Good & Gather, Market Pantry and Member's Mark. */
private val storeBrands = setOf("gv", "ks", "kro", "gg", "mp", "mm")

/** Only those that nearly always mean the same thing. The rest are left for the person to correct. */
private val shortWords = mapOf(
    "avoc" to "avocado",
    "bf" to "beef",
    "bnls" to "boneless",
    "brd" to "bread",
    "brocc" to "broccoli",
    "brst" to "breast",
    "btr" to "butter",
    "bttr" to "butter",
    "ched" to "cheddar",
    "chedr" to "cheddar",
    "chkn" to "chicken",
    "choc" to "chocolate",
    "chs" to "cheese",
    "chz" to "cheese",
    "crm" to "cream",
    "frsh" to "fresh",
    "frzn" to "frozen",
    "grn" to "green",
    "grnd" to "ground",
    "jce" to "juice",
    "lett" to "lettuce",
    "mlk" to "milk",
    "mozz" to "mozzarella",
    "org" to "organic",
    "orgnc" to "organic",
    "orng" to "orange",
    "pb" to "peanut butter",
    "saus" to "sausage",
    "sce" to "sauce",
    "shrd" to "shredded",
    "sknls" to "skinless",
    "swt" to "sweet",
    "tom" to "tomato",
    "trky" to "turkey",
    "unslt" to "unsalted",
    "veg" to "vegetable",
    "whl" to "whole",
    "ww" to "whole wheat",
    "ygrt" to "yogurt",
    "yog" to "yogurt",
)
