package com.reillyfarrell.stockroom.data.measure

import com.reillyfarrell.stockroom.data.measure.MeasureUnit.CUP
import com.reillyfarrell.stockroom.data.measure.MeasureUnit.EACH
import com.reillyfarrell.stockroom.data.measure.MeasureUnit.FLUID_OUNCE
import com.reillyfarrell.stockroom.data.measure.MeasureUnit.GALLON
import com.reillyfarrell.stockroom.data.measure.MeasureUnit.GRAM
import com.reillyfarrell.stockroom.data.measure.MeasureUnit.MILLILITER
import com.reillyfarrell.stockroom.data.measure.MeasureUnit.OUNCE
import com.reillyfarrell.stockroom.data.measure.MeasureUnit.POUND
import com.reillyfarrell.stockroom.data.measure.MeasureUnit.TABLESPOON
import com.reillyfarrell.stockroom.data.measure.MeasureUnit.TEASPOON
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AmountTest {
    private fun measured(value: Double, unit: MeasureUnit) = Need.Measured(Amount(value, unit))

    @Test
    fun `reads amounts however they're printed`() {
        assertEquals(measured(1.5, CUP), needIn("1 1/2 cups milk"))
        assertEquals(measured(1.5, CUP), needIn("1½ cups milk"))
        assertEquals(measured(0.5, TEASPOON), needIn("• ½ tsp. cumin"))
        assertEquals(measured(2.0, TABLESPOON), needIn("2 heaping tablespoons flour"))
        assertEquals(measured(1.0, TABLESPOON), needIn("1 T oil"))
        assertEquals(measured(1.0, TEASPOON), needIn("1 t salt"))
        assertEquals(measured(200.0, GRAM), needIn("200g flour"))
        assertEquals(measured(0.5, MILLILITER), needIn("0,5 ml vanilla"))
        assertEquals(measured(8.0, FLUID_OUNCE), needIn("8 fl oz cream"))
        assertEquals(measured(2.0, TABLESPOON), needIn("2-3 tbsp olive oil"))
        assertEquals(measured(1.0, CUP), needIn("a cup of rice"))
        assertEquals(measured(0.0625, TEASPOON), needIn("Pinch of salt"))
        assertEquals(measured(4.0, OUNCE), needIn("1 stick butter"))
    }

    @Test
    fun `tells whole things from parts and from no amount`() {
        assertEquals(Need.Whole(3.0), needIn("3 large eggs, beaten"))
        assertEquals(Need.Whole(1.0), needIn("1 (15 oz) can black beans, drained"))
        assertEquals(Need.Whole(1.0), needIn("1 onion, cut to fill a cup"))
        assertEquals(Need.Unclear, needIn("3 cloves garlic"))
        assertEquals(Need.Unclear, needIn("Olive oil for frying"))
        assertEquals(Need.Unclear, needIn("Cup noodles"))
        assertEquals(Need.Unclear, needIn("1/0 cup milk"))
    }

    @Test
    fun `converts, but not between cups and eggs`() {
        assertEquals(16.0, Amount(1.0, GALLON).convertTo(CUP, 1.0)!!.value, 0.01)
        assertEquals(0.0869, Amount(1.0, TEASPOON).convertTo(OUNCE, 0.5)!!.value, 0.001)
        assertEquals(1.0, Amount(0.0869, OUNCE).convertTo(TEASPOON, 0.5)!!.value, 0.01)
        assertNull(Amount(1.0, CUP).convertTo(EACH, 1.0))
    }

    @Test
    fun `goes between metric and US units`() {
        assertEquals(236.6, Amount(1.0, CUP).convertTo(MILLILITER, 1.0)!!.value, 0.1)
        assertEquals(3.785, Amount(1.0, GALLON).convertTo(MeasureUnit.LITER, 1.0)!!.value, 0.001)
        assertEquals(453.6, Amount(1.0, POUND).convertTo(GRAM, 1.0)!!.value, 0.1)
        assertEquals(2.205, Amount(1.0, MeasureUnit.KILOGRAM).convertTo(POUND, 1.0)!!.value, 0.001)
        // A cup of flour is about 125 grams.
        assertEquals(125.0, Amount(1.0, CUP).convertTo(GRAM, densityOf("Flour"))!!.value, 1.0)
    }

    @Test
    fun `picks a unit people would use`() {
        fun show(value: Double, unit: MeasureUnit) = Amount(value, unit).friendly().let { it.number() to it.unit }
        assertEquals("14½" to CUP, show(14.5 / 16, GALLON))
        assertEquals("1" to GALLON, show(1.0, GALLON))
        assertEquals("16" to CUP, show(16.0, CUP))
        assertEquals("2" to TABLESPOON, show(0.125, CUP))
        assertEquals("1½" to TEASPOON, show(0.5, TABLESPOON))
        assertEquals("1" to POUND, show(16.0, OUNCE))
        assertEquals("⅛" to TEASPOON, show(0.01, TEASPOON))
        assertEquals("1.5" to MeasureUnit.LITER, show(1500.0, MILLILITER))
        assertEquals("2" to CUP, show(1.99, CUP))
    }

    @Test
    fun `finds the size in a name`() {
        assertEquals(Amount(1.0, GALLON), sizeIn("Whole milk 1 gallon"))
        assertEquals(Amount(5.0, OUNCE), sizeIn("Baby Spinach, 5 oz"))
        assertEquals(Amount(12.0, EACH), sizeIn("Eggs 12 ct"))
        assertEquals(Amount(1.75, MeasureUnit.LITER), sizeIn("Orange juice 1.75l"))
        assertNull(sizeIn("7 up"))
    }

    @Test
    fun `knows liquids and spices`() {
        listOf("Whole milk", "Olive oil", "Fish sauce", "Honey").forEach { assertEquals(it, Consistency.LIQUID, consistencyOf(it)) }
        listOf("Ground cumin", "Turmeric", "Sea salt", "Dried oregano").forEach { assertEquals(it, Consistency.SPICE, consistencyOf(it)) }
        listOf("Eggs", "Flour", "Chicken breast").forEach { assertEquals(it, Consistency.OTHER, consistencyOf(it)) }
    }

    @Test
    fun `shares what's left between containers`() {
        val milk = Measure("m", 16.0, CUP, 4.0)
        assertEquals(20.0, milk.total(2).value, 0.0)
        assertEquals(2 to milk.copy(left = 3.0), milk.withTotal(19.0))
        assertEquals(1 to milk.copy(left = 15.0), milk.withTotal(15.0))
        assertEquals(1 to milk.copy(left = 16.0), milk.withTotal(16.0))
        assertEquals(0 to milk.copy(left = 16.0), milk.withTotal(0.0001))
        assertEquals(0.0, milk.total(0).value, 0.0)
    }
}
