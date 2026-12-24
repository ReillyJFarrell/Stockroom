package com.reillyfarrell.stockroom.ui.meals

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reillyfarrell.stockroom.StockroomRule
import com.reillyfarrell.stockroom.TEST_CLOCK
import com.reillyfarrell.stockroom.TODAY
import com.reillyfarrell.stockroom.await
import com.reillyfarrell.stockroom.data.meal.Macros
import com.reillyfarrell.stockroom.data.meal.Meal
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private fun meal(name: String, calories: Int?, macros: Macros = Macros(), day: LocalDate = TODAY) =
    Meal(name, day, TEST_CLOCK.instant(), name, calories, macros, null)

@RunWith(AndroidJUnit4::class)
class MealsViewModelTest {
    @get:Rule
    val rule = StockroomRule()

    @Test
    fun `adds up each day on its own`() = runBlocking {
        val meals = rule.database.mealDao()
        listOf(meal("Eggs", 200, Macros(12, 1, fiber = 2)), meal("Toast", 150, Macros(4, 28, fiber = 3)), meal("Snack", null), meal("Old", 900, day = TODAY.minusDays(1)))
            .forEach { meals.save(it) }
        val viewModel = MealsViewModel(meals, TEST_CLOCK)

        val today = viewModel.state.await()
        assertEquals(listOf(TODAY, 350, Macros(16, 29, null, 5), 1), listOf(today.day, today.calories, today.macros, today.uncounted))

        viewModel.show(TODAY.minusDays(1))
        val yesterday = viewModel.state.await { it.day != TODAY }
        assertEquals(900, yesterday.calories)
        assertEquals(Macros(), yesterday.macros)

        viewModel.show(TODAY.plusDays(1))
        assertEquals(350, viewModel.state.await { it.day == TODAY }.calories)
    }
}

@RunWith(AndroidJUnit4::class)
class MealScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val taps = mutableListOf<Any>()

    private fun show(state: MealsState) =
        compose.setContent { MealsContent(state, { taps += it }, { taps += "add $it" }, { taps += it }) }

    private fun show(state: MealState) = compose.setContent {
        MealContent(
            state,
            onBack = {},
            onTakePhoto = { taps += "photo" },
            onUpload = { taps += "upload" },
            onRemovePhoto = {},
            onName = {},
            onCalories = {},
            onProtein = {},
            onCarbs = {},
            onFat = {},
            onFiber = {},
            onSave = { taps += "save" },
            onDelete = { taps += "delete" },
        )
    }

    @Test
    fun `lists a day's meals and their total`() {
        show(MealsState(TODAY, TODAY, listOf(meal("Eggs", 1200, Macros(12, fat = 9, fiber = 3)), meal("Snack", null))))
        compose.onNodeWithText("1,200 calories").assertExists()
        compose.onNodeWithText("1,200 calories · 12 g protein · 9 g fat · 3 g fiber").assertExists()
        compose.onNodeWithText("No calories yet").assertExists()
        compose.onNodeWithText("1 meal has no calories yet, so it isn't counted.").assertExists()

        compose.onNodeWithContentDescription("Next day").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Previous day").performClick()
        compose.onNodeWithText("Eggs").performClick()
        compose.onNodeWithText("Add meal").performClick()
        assertEquals(listOf<Any>(TODAY.minusDays(1), "Eggs", "add $TODAY"), taps)
    }

    @Test
    fun `an empty day says so`() {
        show(MealsState(TODAY, TODAY.minusDays(1), emptyList()))
        compose.onNodeWithText("Yesterday").assertExists()
        compose.onNodeWithText("0 calories").assertExists()
        compose.onNodeWithText("Nothing recorded for this day.").assertExists()
        compose.onNodeWithContentDescription("Next day").assertIsEnabled()
    }

    @Test
    fun `a new meal starts empty and can't be saved yet`() {
        show(MealState(isNew = true, today = TODAY, day = TODAY, loading = false))
        compose.onNodeWithContentDescription("Delete").assertDoesNotExist()
        compose.onNodeWithText("Take a photo").performClick()
        compose.onNodeWithText("Upload a picture").performClick()
        compose.onNodeWithText("Save").performScrollTo().assertIsNotEnabled()
        assertEquals(listOf<Any>("photo", "upload"), taps)
    }

    @Test
    fun `a meal can be saved again or deleted`() {
        show(MealState(isNew = false, today = TODAY, day = TODAY, loading = false, name = "Eggs"))
        compose.onNodeWithText("Save").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Delete").performClick()
        assertEquals(listOf<Any>("save", "delete"), taps)
    }
}
