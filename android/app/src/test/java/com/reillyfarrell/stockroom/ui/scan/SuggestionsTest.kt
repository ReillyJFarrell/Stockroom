package com.reillyfarrell.stockroom.ui.scan

import org.junit.Assert.assertEquals
import org.junit.Test

class SuggestionsTest {
    private val suggestions = Suggestions()

    private fun see(times: Int, sighting: Sighting): List<String> =
        List(times) { suggestions.add(sighting) }.last()

    @Test
    fun `an object is offered once it shows up in several frames`() {
        val banana = Sighting(objects = listOf("banana"))
        assertEquals(emptyList<String>(), see(2, banana))
        assertEquals(listOf("Bananas"), see(1, banana))
    }

    @Test
    fun `things that aren't kept at home are never offered`() {
        assertEquals(emptyList<String>(), see(5, Sighting(objects = listOf("grey fox", "castle"))))
    }

    @Test
    fun `the biggest print on a package is offered, not the small print`() {
        val carton = Sighting(
            text = listOf(
                TextLine("Shake well before use", 10),
                TextLine("OATLY", 90),
                TextLine("Oat drink", 60),
                TextLine("Barista edition", 40),
                TextLine("1000 ml", 80),
                TextLine("7394376616037", 70),
            ),
        )
        assertEquals(listOf("Barista edition", "Oat drink", "Oatly"), see(3, carton))
    }

    @Test
    fun `names fade after the camera moves away`() {
        see(3, Sighting(objects = listOf("hammer")))
        assertEquals(emptyList<String>(), see(10, Sighting()))
    }
}
