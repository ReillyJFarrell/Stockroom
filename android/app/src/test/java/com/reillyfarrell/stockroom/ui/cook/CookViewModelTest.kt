package com.reillyfarrell.stockroom.ui.cook

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reillyfarrell.stockroom.StockroomRule
import com.reillyfarrell.stockroom.TEST_CLOCK
import com.reillyfarrell.stockroom.await
import com.reillyfarrell.stockroom.data.ItemDetails
import com.reillyfarrell.stockroom.data.StockroomRepository
import com.reillyfarrell.stockroom.data.measure.Amount
import com.reillyfarrell.stockroom.data.measure.Measure
import com.reillyfarrell.stockroom.data.measure.MeasureUnit.CUP
import com.reillyfarrell.stockroom.data.measure.MeasureUnit.EACH
import com.reillyfarrell.stockroom.data.measure.MeasureUnit.GALLON
import com.reillyfarrell.stockroom.data.measure.MeasureUnit.LITER
import com.reillyfarrell.stockroom.data.measure.MeasureUnit.MILLILITER
import com.reillyfarrell.stockroom.data.measure.MeasureUnit.OUNCE
import com.reillyfarrell.stockroom.data.measure.MeasureUnit.TEASPOON
import com.reillyfarrell.stockroom.data.recipe.RecipeDraft
import com.reillyfarrell.stockroom.ui.recipes.FakeRecipes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CookViewModelTest {
    @get:Rule
    val rule = StockroomRule()
    private val stockroom by lazy { StockroomRepository(rule.database.dao()) }
    private val recipes = FakeRecipes()
    private lateinit var kitchen: String

    @Before
    fun setUp() = runBlocking { kitchen = stockroom.addLocation("Kitchen") }

    private suspend fun stock(name: String, quantity: Int = 1, measure: Measure? = null): String {
        val id = stockroom.addItem(ItemDetails(kitchen, name, quantity))
        measure?.let { stockroom.saveMeasure(it.copy(itemId = id)) }
        return id
    }

    private suspend fun cook(vararg lines: String): CookViewModel {
        recipes.add(listOf(RecipeDraft("Dinner", lines.toList(), "Cook.")))
        return open(SavedStateHandle(mapOf("id" to "Dinner")))
    }

    private suspend fun open(saved: SavedStateHandle) =
        CookViewModel(saved, stockroom, recipes, TEST_CLOCK).also { it.state.await() }

    private suspend fun quantity(id: String) = stockroom.item(id)?.quantity

    private suspend fun CookViewModel.saved() {
        finish()
        save()
        state.await { it.step == CookStep.DONE }
    }

    @Test
    fun `a liquid is subtracted while cooking and can be put back`() = runBlocking {
        val milk = stock("Milk", 2, Measure("", 16.0, CUP, 0.5))
        val viewModel = cook("1 cup milk")
        assertTrue(viewModel.state.await().ingredients.single().canUseNow)

        viewModel.use(0, Amount(1.0, CUP))
        val used = viewModel.state.await { it.ingredients[0].line.taken != null && it.ingredients[0].row?.item?.quantity == 1 }
        assertTrue(used.startedUsing)
        assertFalse(used.ingredients.single().canUseNow)
        assertEquals(15.5, stockroom.measure(milk)!!.left, 0.001)

        viewModel.undo(0)
        viewModel.state.await { !it.startedUsing && it.ingredients[0].row?.item?.quantity == 2 }
        assertEquals(0.5, stockroom.measure(milk)!!.left, 0.001)
    }

    @Test
    fun `a metric recipe can use a US container, and the other way around`() = runBlocking {
        val milk = stock("Milk", 1, Measure("", 1.0, GALLON))
        val juice = stock("Orange juice", 1, Measure("", 1.0, LITER))
        val viewModel = cook("200 ml milk", "1 cup orange juice")
        viewModel.use(0, Amount(200.0, MILLILITER))
        viewModel.state.await { it.ingredients[0].line.taken != null }
        viewModel.use(1, Amount(1.0, CUP))
        viewModel.state.await { it.ingredients[1].line.taken != null }
        assertEquals(3785.4 - 200, stockroom.measure(milk)!!.left * 3785.4, 0.5)
        assertEquals(1000 - 236.6, stockroom.measure(juice)!!.left * 1000, 0.5)
    }

    @Test
    fun `a spice is measured the first time it's used`() = runBlocking {
        val cumin = stock("Ground cumin")
        val viewModel = cook("2 tsp cumin")
        viewModel.use(0, Amount(2.0, TEASPOON), Measure("", 2.0, OUNCE, 1.0))
        viewModel.state.await { it.startedUsing }
        // A teaspoon of a spice weighs about 2.5 grams.
        assertEquals(1 - 2 * 2.46 / 28.35, stockroom.measure(cumin)!!.left, 0.01)
    }

    @Test
    fun `nothing used while cooking is subtracted again at the end`() = runBlocking {
        val milk = stock("Milk", 1, Measure("", 16.0, CUP))
        val butter = stock("Butter", 1, Measure("", 16.0, OUNCE))
        val onions = stock("Onions", 5)
        val viewModel = cook("1 cup milk", "4 oz butter", "2 onions", "1 leek")
        viewModel.use(0, Amount(1.0, CUP))
        viewModel.state.await { it.startedUsing }
        viewModel.saved()
        viewModel.save()
        assertEquals(15.0, stockroom.measure(milk)!!.left, 0.001)
        assertEquals(12.0, stockroom.measure(butter)!!.left, 0.001)
        assertEquals(3, quantity(onions))
        assertFalse(viewModel.state.await().startedUsing)
    }

    @Test
    fun `doesn't guess when the recipe counts differently`() = runBlocking {
        val eggs = stock("Eggs")
        stock("Canned black beans", 2)
        val limes = stock("Limes", 3)
        val viewModel = cook("1 egg", "1 (15 oz) can black beans", "1 lemon", "3 cloves garlic")
        val lines = viewModel.state.await().ingredients.map { it.line }
        assertEquals(listOf(0, 1, 0, 0), lines.map { it.count })
        assertTrue(lines[2].swap && !lines[2].include)
        assertNull(lines[3].itemId)

        // Once it's known that a carton holds 12, one can be taken out.
        viewModel.setMeasure(0, Measure("", 12.0, EACH))
        viewModel.state.await { it.ingredients[0].measured }
        viewModel.setAmount(0, Amount(3.0, EACH))
        viewModel.setCount(2, 2)
        viewModel.saved()
        assertEquals(1, quantity(eggs))
        assertEquals(9.0, stockroom.measure(eggs)!!.left, 0.001)
        assertEquals(1, quantity(limes))
    }

    @Test
    fun `quick taps are neither lost nor counted twice`() = runBlocking {
        val milk = stock("Milk", 1, Measure("", 16.0, CUP))
        val eggs = stock("Eggs")
        val viewModel = cook("1 cup milk", "1 egg")
        repeat(2) { viewModel.use(0, Amount(1.0, CUP)) }
        viewModel.setMeasure(1, Measure("", 12.0, EACH))
        viewModel.setAmount(1, Amount(3.0, EACH))
        viewModel.finish()
        repeat(2) { viewModel.save() }
        viewModel.state.await { it.step == CookStep.DONE }
        assertEquals(15.0, stockroom.measure(milk)!!.left, 0.001)
        assertEquals(9.0, stockroom.measure(eggs)!!.left, 0.001)
    }

    @Test
    fun `undoing twice only puts it back once`() = runBlocking {
        val milk = stock("Milk", 1, Measure("", 16.0, CUP, 8.0))
        val viewModel = cook("1 cup milk")
        viewModel.use(0, Amount(1.0, CUP))
        repeat(2) { viewModel.undo(0) }
        viewModel.saved()
        assertEquals(7.0, stockroom.measure(milk)!!.left, 0.001)
    }

    @Test
    fun `unchecked amounts are left alone`() = runBlocking {
        val milk = stock("Milk", 1, Measure("", 16.0, CUP))
        val viewModel = cook("1 cup milk")
        viewModel.setIncluded(0, false)
        viewModel.saved()
        assertEquals(16.0, stockroom.measure(milk)!!.left, 0.0)
    }

    @Test
    fun `running out takes what there is, and the next one starts full`() = runBlocking {
        val milk = stock("Milk", 1, Measure("", 16.0, CUP, 0.5))
        val viewModel = cook("1 cup milk")
        assertTrue(viewModel.state.await().ingredients.single().short)
        viewModel.use(0, Amount(1.0, CUP))
        val after = viewModel.state.await { it.startedUsing && it.ingredients[0].row?.item?.quantity == 0 }
        assertEquals(0.5, after.ingredients.single().line.taken!!.value, 0.001)

        stockroom.stockUp(listOf(ItemDetails(kitchen, "Milk")))
        assertEquals(1, quantity(milk))
        assertEquals(16.0, stockroom.measure(milk)!!.left, 0.0)
    }

    @Test
    fun `carries on where it was if Android closed the app`() = runBlocking {
        val milk = stock("Milk", 1, Measure("", 16.0, CUP, 1.0))
        recipes.add(listOf(RecipeDraft("Dinner", listOf("1 cup milk"), "")))
        val saved = SavedStateHandle(mapOf("id" to "Dinner"))
        val first = open(saved)
        first.use(0, Amount(1.0, CUP))
        first.state.await { it.startedUsing }

        val again = open(SavedStateHandle(saved.keys().associateWith { saved.get<Any>(it) }))
        assertTrue(again.state.await().startedUsing)
        assertEquals("Milk", again.state.await().ingredients.single().row?.item?.name)
        again.saved()
        assertEquals(0, quantity(milk))
    }

    @Test
    fun `oil without an amount can still be used`() = runBlocking {
        stock("Olive oil")
        stock("Chicken breast")
        val ingredients = cook("Olive oil for frying", "Chicken breast").state.await().ingredients
        assertEquals(listOf(true, false), ingredients.map { it.canUseNow })
    }

    @Test
    fun `measures go away with their item`() = runBlocking {
        val milk = stock("Milk", 1, Measure("", 16.0, CUP))
        rule.database.syncDao().removeItem(milk)
        assertEquals(emptyList<Measure>(), stockroom.measures.first())
    }
}
