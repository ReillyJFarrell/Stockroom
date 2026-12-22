package com.reillyfarrell.stockroom.ui.recipes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reillyfarrell.stockroom.R
import com.reillyfarrell.stockroom.data.ItemWithLocation
import com.reillyfarrell.stockroom.data.recipe.CheckedIngredient
import com.reillyfarrell.stockroom.data.recipe.Match
import com.reillyfarrell.stockroom.ui.common.BackTopBar
import com.reillyfarrell.stockroom.ui.common.expiryText
import java.time.LocalDate

/** Dates further away than this don't affect what to cook. */
private const val SOON_DAYS = 7L

@Composable
fun RecipeScreen(onBack: () -> Unit, onCook: () -> Unit, viewModel: RecipeViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RecipeContent(state, onBack, viewModel::save, onDelete = { viewModel.delete(onBack) }, onCook)
}

@Composable
fun RecipeContent(
    state: RecipeState?,
    onBack: () -> Unit,
    onSave: (name: String, ingredients: String, directions: String) -> Unit,
    onDelete: () -> Unit,
    onCook: () -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = {
            BackTopBar(state?.checked?.recipe?.name.orEmpty(), onBack = { if (editing) editing = false else onBack() }) {
                if (state != null && !editing) {
                    TextButton(onClick = { editing = true }) { Text(stringResource(R.string.recipe_edit)) }
                    IconButton(onClick = onDelete) {
                        Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.delete))
                    }
                }
            }
        },
    ) { padding ->
        if (state == null) return@Scaffold
        Column(Modifier.padding(padding).imePadding().verticalScroll(rememberScrollState())) {
            if (editing) {
                val recipe = state.checked.recipe
                RecipeForm(recipe.name, recipe.ingredients, recipe.directions) { name, ingredients, directions ->
                    SaveButton(enabled = name.isNotBlank() && ingredients.isNotBlank()) {
                        onSave(name, ingredients, directions)
                        editing = false
                    }
                }
            } else {
                Button(onClick = onCook, modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(stringResource(R.string.cook_start))
                }
                Heading(stringResource(R.string.recipe_ingredients))
                state.checked.ingredients.forEach { IngredientRow(it, state.today) }
                Text(
                    stringResource(R.string.recipe_amounts_hint),
                    Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.checked.recipe.directions.isNotBlank()) {
                    Heading(stringResource(R.string.recipe_directions))
                    Text(state.checked.recipe.directions, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 32.dp))
                }
            }
        }
    }
}

@Composable
internal fun Heading(text: String) = Text(
    text,
    Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
    style = MaterialTheme.typography.titleMedium,
    color = MaterialTheme.colorScheme.primary,
)

@Composable
private fun IngredientRow(ingredient: CheckedIngredient, today: LocalDate) {
    val missing = ingredient.match == Match.Missing
    ListItem(
        supportingContent = {
            Text(
                when (val match = ingredient.match) {
                    is Match.Have -> stringResource(R.string.recipe_have, whichItem(match.row, today))
                    is Match.Similar -> stringResource(R.string.recipe_similar, whichItem(match.row, today))
                    Match.Assumed -> stringResource(R.string.recipe_assumed)
                    Match.Missing -> stringResource(R.string.recipe_not_in_stock)
                },
                color = if (missing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    ) { Text(ingredient.line) }
}

/** Such as "Milk, Fridge, expires tomorrow". */
@Composable
internal fun whichItem(row: ItemWithLocation, today: LocalDate): String {
    val expiry = row.item.expiresOn?.takeIf { it <= today.plusDays(SOON_DAYS) }?.let { expiryText(it, today) }
    return listOfNotNull(row.item.name, row.locationName, expiry).joinToString(" · ")
}

/** The fields of a recipe, with [buttons] below them that get what's typed. */
@Composable
fun RecipeForm(
    startName: String,
    startIngredients: String,
    startDirections: String,
    buttons: @Composable ColumnScope.(name: String, ingredients: String, directions: String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(startName) }
    var ingredients by rememberSaveable { mutableStateOf(startIngredients) }
    var directions by rememberSaveable { mutableStateOf(startDirections) }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.item_name)) },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = ingredients,
            onValueChange = { ingredients = it },
            label = { Text(stringResource(R.string.recipe_ingredients)) },
            supportingText = { Text(stringResource(R.string.recipe_one_per_line)) },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = directions,
            onValueChange = { directions = it },
            label = { Text(stringResource(R.string.recipe_directions)) },
            modifier = Modifier.fillMaxWidth(),
        )
        buttons(name, ingredients, directions)
    }
}

@Composable
fun SaveButton(enabled: Boolean, onClick: () -> Unit) =
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.save))
    }
