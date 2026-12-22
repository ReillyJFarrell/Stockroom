package com.reillyfarrell.stockroom.data.receipt

import com.reillyfarrell.stockroom.data.document.PrintedDocument
import com.reillyfarrell.stockroom.data.document.PrintedLine
import org.junit.Assert.assertEquals
import org.junit.Test

class PrintedReceiptParserTest {
    /** Rows of a receipt. Two spaces or more leave a gap, which the reader sees as separate lines. */
    private fun page(receipt: String) = receipt.trimIndent().lines().flatMapIndexed { row, text ->
        Regex("""\S+( \S+)*""").findAll(text).map {
            // The right side is slightly lower, as in a photo that isn't quite level.
            val top = 100 + row * 40 + it.range.first / 5
            PrintedLine(it.value, it.range.first * 20, top, it.range.last * 20 + 20, top + 30)
        }
    }

    private fun parse(vararg pages: String) =
        PrintedReceiptParser().parse(PrintedDocument("", pages.map(::page))).map { it.name to it.quantity }

    @Test
    fun `reads product numbers, weights and tax letters`() = assertEquals(
        listOf("Whole milk" to 1, "Bananas" to 1, "Boneless chicken breast" to 1, "Paper towels" to 1),
        parse(
            """
            WALMART SUPERCENTER
            704-555-0100  MGR JO SMITH
            ST# 01234 OP# 009041 TE# 41 TR# 05912
            GV WHL MILK  007874235186 F  3.48 N
            BANANAS  000000004011KF
              2.34 lb @ 1 lb /0.54  1.26 N
            BNLS CHKN BRST  020505000000 F  11.42 N
            PAPER TOWELS  003700074734  8.97 X
              SUBTOTAL  25.13
              TAX 1 7.250 %  0.65
              TOTAL  25.78
              VISA TEND  25.78
            # ITEMS SOLD 4
            12/22/26  14:02:11
            """,
        ),
    )

    @Test
    fun `reads how many from the row below`() = assertEquals(
        listOf("Greek yogurt" to 4, "Large eggs" to 1, "Sparkling water" to 2),
        parse(
            """
            GROCERY
            284020012  GG GREEK YOGURT NF  ${'$'}5.16
            4 @ ${'$'}1.29 ea
            284000077  LARGE EGGS NF  ${'$'}2.99
            SPARKLING WATER  ${'$'}5.00
            2 @ 2/${'$'}5.00
            Circle Savings  -${'$'}1.00
            SUBTOTAL  ${'$'}13.15
            """,
        ),
    )

    @Test
    fun `reads how many from the row above`() = assertEquals(
        listOf("Bread" to 1, "Organic butter" to 2, "Tri tip" to 1, "Bananas" to 1),
        parse(
            """
            E 1234567 BREAD  5.99
            2 @ 7.49
            E 96716 ORG BTR  14.98 A
            TRI TIP  21.10 F
            1.32 lb @ 0.59 /lb
            WT BANANAS  0.78 F
            SC KROGER SAVINGS  1.00-
            TAX  0.00
            **** BALANCE  42.85
            """,
        ),
    )

    @Test
    fun `reads online orders, even with the total first`() = assertEquals(
        listOf("Organic Whole Milk" to 2, "Sourdough Bread" to 1, "Baby Spinach, 5 oz" to 3),
        parse(
            """
            Order total  ${'$'}26.43
            Organic Whole Milk  2  ${'$'}4.99  ${'$'}9.98
            Sourdough Bread  1  ${'$'}5.50  ${'$'}5.50
            3 x Baby Spinach, 5 0z  ${'$'}10.95
            Delivery  ${'$'}0.00
            """,
        ),
    )

    @Test
    fun `tells a column of counts from names that start with a number`() {
        assertEquals(listOf("Milk" to 1, "Eggs" to 2, "Rice" to 1), parse("1 MILK  3.49\n2 EGGS  5.98\n1 RICE  2.00"))
        assertEquals(listOf("7 up" to 1, "Eggs" to 1, "Rice" to 1), parse("7 UP  1.99\nEGGS  5.98\nRICE  2.00"))
    }

    @Test
    fun `keeps sizes, decimal commas and names that sound like payments`() = assertEquals(
        listOf("Orange juice 1.75l" to 1, "2% milk" to 1, "Total 0% yogurt" to 1, "Cashews" to 1, "Käse" to 1, "Chicken tenders" to 1),
        parse(
            """
            ORANGE JUICE 1.75L  4.99
            2% MILK  3. 49 F
            TOTAL 0% YOGURT  5.49
            CASHEWS  7.99
            KÄSE  2,49 A
            CHICKEN TENDERS  8.00
            CASH  40.00
            CHANGE  7.55
            """,
        ),
    )

    @Test
    fun `adds up something rung up twice, across pages`() =
        assertEquals(listOf("Limes" to 3, "Salsa" to 1), parse("LIMES  0.50\nSALSA  3.00\nLIMES  0.50", "LIMES  0.50\nTOTAL  4.50"))

    @Test
    fun `keeps what was printed, to compare with`() =
        assertEquals("GV WHL MILK", PrintedReceiptParser().parse(PrintedDocument("", listOf(page("GV WHL MILK  3.48")))).single().printed)

    @Test
    fun `finds nothing on something that isn't a receipt`() {
        assertEquals(emptyList<Pair<String, Int>>(), parse("Dear Sam,\nThank you for coming.\n12"))
        assertEquals(emptyList<ReceiptLine>(), PrintedReceiptParser().parse(PrintedDocument("", listOf(emptyList()))))
    }
}
