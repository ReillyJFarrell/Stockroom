package com.reillyfarrell.stockroom.ui.meals

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reillyfarrell.stockroom.R
import com.reillyfarrell.stockroom.data.meal.Macros
import com.reillyfarrell.stockroom.data.meal.Meal
import com.reillyfarrell.stockroom.ui.common.AddButton
import com.reillyfarrell.stockroom.ui.common.formatDate
import java.time.LocalDate

@Composable
fun MealsScreen(
    onAddMeal: (LocalDate) -> Unit,
    onOpenMeal: (String) -> Unit,
    viewModel: MealsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    MealsContent(state, viewModel::show, onAddMeal, onOpenMeal)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MealsContent(
    state: MealsState?,
    onShowDay: (LocalDate) -> Unit,
    onAddMeal: (LocalDate) -> Unit,
    onOpenMeal: (String) -> Unit,
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.meals)) }) },
        floatingActionButton = {
            if (state != null) AddButton(stringResource(R.string.meal_add)) { onAddMeal(state.day) }
        },
    ) { padding ->
        if (state == null) return@Scaffold
        Column(Modifier.padding(padding)) {
            DayPicker(state, onShowDay)
            // Leaves room to scroll the last row out from under the button.
            LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                item(key = "total") { Total(state) }
                if (state.meals.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            stringResource(R.string.meals_empty),
                            Modifier.padding(16.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(state.meals, key = { it.id }) { MealRow(it, onOpenMeal) }
            }
        }
    }
}

@Composable
private fun DayPicker(state: MealsState, onShowDay: (LocalDate) -> Unit) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    IconButton(onClick = { onShowDay(state.day.minusDays(1)) }) {
        Icon(painterResource(R.drawable.ic_previous), stringResource(R.string.meals_previous_day))
    }
    Text(
        dayText(state.day, state.today),
        Modifier.weight(1f),
        style = MaterialTheme.typography.titleMedium,
        textAlign = TextAlign.Center,
    )
    IconButton(onClick = { onShowDay(state.day.plusDays(1)) }, enabled = state.day < state.today) {
        Icon(painterResource(R.drawable.ic_next), stringResource(R.string.meals_next_day))
    }
}

@Composable
internal fun dayText(day: LocalDate, today: LocalDate): String = when (day) {
    today -> stringResource(R.string.meals_today)
    today.minusDays(1) -> stringResource(R.string.meals_yesterday)
    else -> formatDate(day)
}

@Composable
private fun Total(state: MealsState) = Card(
    Modifier.fillMaxWidth().padding(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
) {
    Column(Modifier.padding(16.dp)) {
        Text(
            pluralStringResource(R.plurals.meal_calories, state.calories, state.calories),
            style = MaterialTheme.typography.headlineMedium,
        )
        val macros = macroTexts(state.macros)
        if (macros.isNotEmpty()) Text(macros.joinToString(" · "), style = MaterialTheme.typography.titleMedium)
        if (state.uncounted > 0) {
            Text(
                pluralStringResource(R.plurals.meals_uncounted, state.uncounted, state.uncounted),
                Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun MealRow(meal: Meal, onOpenMeal: (String) -> Unit) = ListItem(
    modifier = Modifier.clickable { onOpenMeal(meal.id) },
    leadingContent = {
        val shape = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp))
        if (meal.photo != null) MealPhoto(meal.photo, shape, contentDescription = null) else FoodArt(meal.name, shape)
    },
    supportingContent = {
        val calories = meal.calories?.let { pluralStringResource(R.plurals.meal_calories, it, it) }
            ?: stringResource(R.string.meal_no_calories)
        Text((listOf(calories) + macroTexts(meal.macros)).joinToString(" · "))
    },
) { Text(meal.name.ifEmpty { stringResource(R.string.meal_unnamed) }) }

/** Leaves out what isn't known. */
@Composable
private fun macroTexts(macros: Macros): List<String> = listOfNotNull(
    macros.protein?.let { stringResource(R.string.meal_protein, it) },
    macros.carbs?.let { stringResource(R.string.meal_carbs, it) },
    macros.fat?.let { stringResource(R.string.meal_fat, it) },
    macros.fiber?.let { stringResource(R.string.meal_fiber, it) },
)

/** Shows nothing if the picture is damaged. */
@Composable
internal fun MealPhoto(jpeg: ByteArray, modifier: Modifier = Modifier, contentDescription: String?) {
    val picture = remember(jpeg) { BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)?.asImageBitmap() } ?: return
    Image(picture, contentDescription, modifier, contentScale = ContentScale.Crop)
}
