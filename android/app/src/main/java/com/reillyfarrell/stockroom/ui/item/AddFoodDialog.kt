package com.reillyfarrell.stockroom.ui.item

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.reillyfarrell.stockroom.R
import com.reillyfarrell.stockroom.data.food.Estimate
import com.reillyfarrell.stockroom.data.food.Ingredient
import com.reillyfarrell.stockroom.data.food.Makeup

/** Asks what an unknown food is made of, and shows the guess as it changes. */
@Composable
fun AddFoodDialog(
    name: String,
    initial: Makeup,
    guess: (Makeup) -> Estimate?,
    onDismiss: () -> Unit,
    onSave: (Makeup) -> Unit,
) {
    var ingredients by rememberSaveable { mutableStateOf(initial.ingredients) }
    var sealed by rememberSaveable { mutableStateOf(initial.sealed) }
    val makeup = Makeup(ingredients, sealed)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.food_title, name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    CheckRow(stringResource(R.string.food_sealed), sealed) { sealed = it }
                    HorizontalDivider()
                    Ingredient.entries.forEach { ingredient ->
                        CheckRow(stringResource(ingredient.label), ingredient in ingredients) { checked ->
                            ingredients = if (checked) ingredients + ingredient else ingredients - ingredient
                        }
                    }
                }
                // Outside the scrolling part, so it's always in view.
                Text(
                    if (makeup.isEmpty) {
                        stringResource(R.string.food_hint)
                    } else {
                        guess(makeup)?.let { estimateText(it) } ?: stringResource(R.string.food_keep_cold)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(makeup) }, enabled = !makeup.isEmpty) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(checked, role = Role.Checkbox, onValueChange = onChange),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The whole row is the button, so the box itself doesn't take taps.
        Checkbox(checked, onCheckedChange = null)
        Text(label)
    }
}

@get:StringRes
private val Ingredient.label: Int
    get() = when (this) {
        Ingredient.RAW_MEAT -> R.string.ingredient_raw_meat
        Ingredient.RAW_FISH -> R.string.ingredient_raw_fish
        Ingredient.COOKED_MEAT -> R.string.ingredient_cooked_meat
        Ingredient.EGGS -> R.string.ingredient_eggs
        Ingredient.MILK -> R.string.ingredient_milk
        Ingredient.HARD_CHEESE -> R.string.ingredient_hard_cheese
        Ingredient.FRUIT -> R.string.ingredient_fruit
        Ingredient.VEGETABLES -> R.string.ingredient_vegetables
        Ingredient.COOKED_GRAINS -> R.string.ingredient_cooked_grains
        Ingredient.BREAD -> R.string.ingredient_bread
        Ingredient.DRY_GRAINS -> R.string.ingredient_dry_grains
        Ingredient.NUTS -> R.string.ingredient_nuts
        Ingredient.DRIED_FRUIT -> R.string.ingredient_dried_fruit
        Ingredient.OIL -> R.string.ingredient_oil
        Ingredient.SUGAR -> R.string.ingredient_sugar
    }
