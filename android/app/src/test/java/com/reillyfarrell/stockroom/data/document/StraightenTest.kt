package com.reillyfarrell.stockroom.data.document

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StraightenTest {
    /** A line that was level before the page was turned. */
    private fun line(text: String, left: Float, top: Float, degrees: Int): SlantedLine {
        val angle = Math.toRadians(degrees.toDouble()).toFloat()
        val corners = listOf(left to top, left + 200 to top, left + 200 to top + 30, left to top + 30)
        return SlantedLine(text, corners.map { (x, y) -> Corner(x * cos(angle) - y * sin(angle), x * sin(angle) + y * cos(angle)) })
    }

    @Test
    fun `rows line up again however the photo was turned`() {
        for (degrees in listOf(0, 8, -8, 90, 180, -90)) {
            val (milk, price, eggs) = straighten(
                listOf(line("Milk", 0f, 100f, degrees), line("3.49", 900f, 100f, degrees), line("Eggs", 0f, 140f, degrees)),
            )
            assertTrue("$degrees", abs(milk.middle - price.middle) <= 1)
            assertTrue("$degrees", price.left > milk.right && eggs.top > milk.middle)
            assertEquals(30f, milk.height.toFloat(), 1f)
        }
    }

    @Test
    fun `an empty page stays empty`() = assertEquals(emptyList<PrintedLine>(), straighten(emptyList()))
}
