package com.reillyfarrell.stockroom.ui.cook

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reillyfarrell.stockroom.R
import com.reillyfarrell.stockroom.data.ItemWithLocation
import com.reillyfarrell.stockroom.data.measure.Amount
import com.reillyfarrell.stockroom.data.measure.Measure
import com.reillyfarrell.stockroom.data.measure.MeasureUnit
import com.reillyfarrell.stockroom.data.measure.densityOf
import com.reillyfarrell.stockroom.ui.common.AmountDialog
import com.reillyfarrell.stockroom.ui.common.BackTopBar
import com.reillyfarrell.stockroom.ui.common.MeasureDialog
import com.reillyfarrell.stockroom.ui.common.QuantityStepper
import com.reillyfarrell.stockroom.ui.common.amountText
import com.reillyfarrell.stockroom.ui.common.leftText
import com.reillyfarrell.stockroom.ui.recipes.Heading
import com.reillyfarrell.stockroom.ui.recipes.whichItem

/** What can be done to one ingredient, by its place in the recipe. */
interface CookActions {
    fun use(index: Int, amount: Amount, measure: Measure? = null)
    fun undo(index: Int)
    fun setAmount(index: Int, amount: Amount)
    fun setCount(index: Int, count: Int)
    fun setIncluded(index: Int, include: Boolean)
    fun setMeasure(index: Int, measure: Measure)
    fun finish()
    fun keepCooking()
    fun save()
}

@Composable
fun CookScreen(onDone: () -> Unit, viewModel: CookViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Nobody wants to unlock a phone with flour on their hands.
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    CookContent(state, viewModel, onDone)
}

@Composable
fun CookContent(state: CookState?, actions: CookActions, onDone: () -> Unit) {
    var leaving by rememberSaveable { mutableStateOf(false) }
    val back = {
        when {
            state?.step == CookStep.FINISHING -> actions.keepCooking()
            state?.startedUsing == true -> leaving = true
            else -> onDone()
        }
    }
    BackHandler(onBack = back)
    val title = when (state?.step) {
        CookStep.FINISHING -> stringResource(R.string.cook_finish_title)
        CookStep.DONE -> stringResource(R.string.cook_done_title)
        else -> state?.name.orEmpty()
    }
    Scaffold(topBar = { BackTopBar(title, back) }) { padding ->
        if (state == null) return@Scaffold
        Column(Modifier.padding(padding).fillMaxSize()) {
            // Each step starts at the top.
            key(state.step) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    when (state.step) {
                        CookStep.COOKING -> Cooking(state, actions)
                        CookStep.FINISHING -> Finishing(state, actions)
                        CookStep.DONE -> Leftovers(state)
                    }
                }
            }
            val (label, action) = when (state.step) {
                CookStep.COOKING -> R.string.cook_finish to actions::finish
                CookStep.FINISHING -> R.string.cook_save to actions::save
                CookStep.DONE -> R.string.cook_close to onDone
            }
            Button(onClick = { action() }, modifier = Modifier.fillMaxWidth().padding(16.dp)) { Text(stringResource(label)) }
        }
    }
    if (leaving) {
        AlertDialog(
            onDismissRequest = { leaving = false },
            title = { Text(stringResource(R.string.cook_stop_title)) },
            text = { Text(stringResource(R.string.cook_stop_body)) },
            confirmButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.cook_stop)) } },
            dismissButton = {
                TextButton(onClick = { leaving = false }) { Text(stringResource(R.string.cook_keep_going)) }
            },
        )
    }
}

@Composable
private fun ColumnScope.Cooking(state: CookState, actions: CookActions) {
    Heading(stringResource(R.string.recipe_ingredients))
    state.ingredients.forEachIndexed { index, ingredient ->
        CookingRow(index, ingredient, state, actions)
        HorizontalDivider()
    }
    if (state.directions.isNotBlank()) {
        Heading(stringResource(R.string.recipe_directions))
        Text(
            state.directions,
            Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun CookingRow(index: Int, ingredient: CookIngredient, state: CookState, actions: CookActions) = Column(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
) {
    val (line, row) = ingredient
    var measuring by rememberSaveable { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    // Saved apart from the line, because it's only used once the size is known.
    var number by rememberSaveable { mutableStateOf<Double?>(null) }
    var unit by rememberSaveable { mutableStateOf(MeasureUnit.TEASPOON) }

    Text(line.text, style = MaterialTheme.typography.titleMedium)
    Text(
        when {
            row == null -> stringResource(if (line.assumed) R.string.recipe_assumed else R.string.recipe_not_in_stock)
            line.swap -> stringResource(R.string.recipe_similar, whichItem(row, state.today))
            else -> stringResource(R.string.recipe_have, whichItem(row, state.today))
        },
        style = MaterialTheme.typography.bodyMedium,
        color = if (row == null && !line.assumed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (row == null) return@Column
    if (ingredient.left != null) {
        Text(
            leftText(row.item.quantity, ingredient.left),
            style = MaterialTheme.typography.bodyMedium,
            color = if (ingredient.short) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    fun useIt(amount: Amount) {
        if (ingredient.measure == null) {
            number = amount.value
            unit = amount.unit
            measuring = true
        } else {
            actions.use(index, amount)
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (line.taken != null) {
            Text(stringResource(R.string.cook_used, amountText(shownTaken(line, row.item.name))), Modifier.weight(1f, fill = false))
            TextButton(onClick = { actions.undo(index) }) { Text(stringResource(R.string.cook_undo)) }
        } else if (ingredient.canUseNow) {
            val amount = line.amount
            if (amount == null) {
                FilledTonalButton(onClick = { choosing = true }) { Text(stringResource(R.string.cook_use_some)) }
            } else {
                FilledTonalButton(onClick = { useIt(amount) }) { Text(stringResource(R.string.cook_use, amountText(amount))) }
                TextButton(onClick = { choosing = true }) { Text(stringResource(R.string.cook_change)) }
            }
        }
    }

    if (choosing) {
        AmountDialog(
            row.item.name,
            line.amount ?: Amount(1.0, MeasureUnit.TEASPOON),
            onDismiss = { choosing = false },
            onSave = {
                choosing = false
                useIt(it)
            },
        )
    }
    if (measuring) {
        val amount = number?.let { Amount(it, unit) }
        MeasureDialog(
            row.item.name,
            ingredient.measure,
            amount,
            onDismiss = { measuring = false },
            onSave = {
                measuring = false
                if (amount != null) actions.use(index, amount, it)
            },
        )
    }
}

/** In the recipe's own unit, which is easier to recognize than ounces of cumin. */
private fun shownTaken(line: CookLine, name: String): Amount {
    val taken = line.taken ?: return Amount(0.0, MeasureUnit.EACH)
    return line.amount?.let { taken.convertTo(it.unit, densityOf(name)) } ?: taken.friendly()
}

@Composable
private fun ColumnScope.Finishing(state: CookState, actions: CookActions) {
    val found = state.ingredients.withIndex().filter { it.value.row != null }
    Text(
        stringResource(if (found.isEmpty()) R.string.cook_nothing_to_update else R.string.cook_finish_hint),
        Modifier.padding(16.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    found.forEach { (index, ingredient) ->
        FinishingRow(index, ingredient, ingredient.row ?: return@forEach, actions)
        HorizontalDivider()
    }
}

@Composable
private fun FinishingRow(index: Int, ingredient: CookIngredient, row: ItemWithLocation, actions: CookActions) {
    val line = ingredient.line
    val name = row.item.name
    var choosing by rememberSaveable { mutableStateOf(false) }
    var measuring by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            Text(
                line.text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(leftText(row.item.quantity, ingredient.left), style = MaterialTheme.typography.bodyMedium)
            if (line.taken == null && !ingredient.measured && ingredient.measure == null && line.amount != null && line.count == 0) {
                TextButton(onClick = { measuring = true }) { Text(stringResource(R.string.cook_measure)) }
            }
        }
        when {
            line.taken != null -> Text(stringResource(R.string.cook_used, amountText(shownTaken(line, row.item.name))))
            ingredient.measured && line.amount != null -> {
                TextButton(onClick = { choosing = true }) { Text(stringResource(R.string.cook_use, amountText(line.amount))) }
                val include = stringResource(R.string.cook_subtract, name)
                Checkbox(
                    checked = line.include,
                    onCheckedChange = { actions.setIncluded(index, it) },
                    modifier = Modifier.semantics { contentDescription = include },
                )
            }
            else -> QuantityStepper(
                line.count,
                less = stringResource(R.string.cook_used_less, name),
                more = stringResource(R.string.cook_used_more, name),
                range = 0..row.item.quantity,
            ) { actions.setCount(index, line.count + it) }
        }
    }
    if (choosing && line.amount != null) {
        AmountDialog(name, line.amount, onDismiss = { choosing = false }) {
            choosing = false
            actions.setAmount(index, it)
        }
    }
    if (measuring) {
        MeasureDialog(name, ingredient.measure, line.amount, onDismiss = { measuring = false }) {
            measuring = false
            actions.setMeasure(index, it)
        }
    }
}

/** What's left of everything the recipe used. */
@Composable
private fun ColumnScope.Leftovers(state: CookState) {
    Heading(stringResource(R.string.cook_what_is_left))
    state.ingredients.filter { it.row != null }.distinctBy { it.row?.item?.id }.forEach { ingredient ->
        val item = ingredient.row?.item ?: return@forEach
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.SpaceBetween) {
            Text(item.name, Modifier.weight(1f))
            Text(leftText(item.quantity, ingredient.left))
        }
    }
}
