package com.reillyfarrell.stockroom.ui.item

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reillyfarrell.stockroom.data.food.Ingredient
import com.reillyfarrell.stockroom.data.food.Makeup
import com.reillyfarrell.stockroom.data.food.Storage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AddFoodDialogTest {
    @get:Rule
    val compose = createComposeRule()

    private val saved = mutableListOf<Makeup>()

    private fun show(initial: Makeup, storage: Storage) = compose.setContent {
        AddFoodDialog("Stew", initial, { it.toFood("Stew").estimate(storage) }, {}, { saved += it })
    }

    private fun check(label: String) = compose.onNodeWithText(label).performScrollTo().performClick()

    @Test
    fun `the guess follows what's checked`() {
        show(Makeup(), Storage.FRIDGE)
        compose.onNodeWithText("Check everything that applies.").assertExists()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        check("Hard cheese or butter")
        compose.onNodeWithText("Estimate for Stew: about 1 month in the fridge. If the package has a date, use that.").assertExists()
        check("Eggs")
        compose.onNodeWithText("Estimate for Stew: about 3 days in the fridge. If the package has a date, use that.").assertExists()
        check("Eggs")
        compose.onNodeWithText("Save").assertIsEnabled().performClick()
        assertEquals(listOf(Makeup(setOf(Ingredient.HARD_CHEESE))), saved)
    }

    @Test
    fun `explains why there's no date in a pantry, unless it's sealed`() {
        show(Makeup(setOf(Ingredient.COOKED_MEAT)), Storage.ROOM)
        compose.onNodeWithText("Cooked meat, poultry or fish").assertIsOn()
        compose.onNodeWithText("This usually needs a fridge or freezer, so there's no date for where it is now.").assertExists()
        check("Sealed can, jar or pouch that doesn't need a fridge")
        compose.onNodeWithText("Estimate for Stew: about 12 months at room temperature. If the package has a date, use that.").assertExists()
    }
}
