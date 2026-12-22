package com.reillyfarrell.stockroom.ui.common

import androidx.annotation.PluralsRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.reillyfarrell.stockroom.R
import com.reillyfarrell.stockroom.data.food.Foods
import com.reillyfarrell.stockroom.data.measure.Amount
import com.reillyfarrell.stockroom.data.measure.Consistency
import com.reillyfarrell.stockroom.data.measure.Kind
import com.reillyfarrell.stockroom.data.measure.Measure
import com.reillyfarrell.stockroom.data.measure.MeasureUnit
import com.reillyfarrell.stockroom.data.measure.consistencyOf
import com.reillyfarrell.stockroom.data.measure.parseNumber
import com.reillyfarrell.stockroom.data.measure.sizeIn
import kotlin.math.roundToInt

/** Null for single things, which are just a number. */
@get:PluralsRes
private val MeasureUnit.label: Int?
    get() = when (this) {
        MeasureUnit.TEASPOON -> R.plurals.unit_teaspoons
        MeasureUnit.TABLESPOON -> R.plurals.unit_tablespoons
        MeasureUnit.FLUID_OUNCE -> R.plurals.unit_fluid_ounces
        MeasureUnit.CUP -> R.plurals.unit_cups
        MeasureUnit.PINT -> R.plurals.unit_pints
        MeasureUnit.QUART -> R.plurals.unit_quarts
        MeasureUnit.GALLON -> R.plurals.unit_gallons
        MeasureUnit.MILLILITER -> R.plurals.unit_milliliters
        MeasureUnit.LITER -> R.plurals.unit_liters
        MeasureUnit.OUNCE -> R.plurals.unit_ounces
        MeasureUnit.POUND -> R.plurals.unit_pounds
        MeasureUnit.GRAM -> R.plurals.unit_grams
        MeasureUnit.KILOGRAM -> R.plurals.unit_kilograms
        MeasureUnit.EACH -> null
    }

/** Such as "1½ cups". */
@Composable
fun amountText(amount: Amount): String {
    val number = amount.number()
    return amount.unit.label?.let { pluralStringResource(it, if (amount.value < 1 || number == "1") 1 else 2, number) } ?: number
}

/** Without a number, for choosing from. */
@Composable
private fun unitName(unit: MeasureUnit): String =
    unit.label?.let { pluralStringResource(it, 2, "").trim() } ?: stringResource(R.string.unit_each)

/** What's left of an item, in the unit it's used in if that's known. */
@Composable
fun leftText(quantity: Int, left: Amount?): String = when {
    quantity == 0 -> stringResource(R.string.none_left)
    left?.unit == MeasureUnit.EACH -> stringResource(R.string.measure_count_left, left.number())
    left != null -> stringResource(R.string.measure_left, amountText(left.friendly()))
    else -> stringResource(R.string.quantity_left, quantity)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AmountFields(number: String, onNumber: (String) -> Unit, unit: MeasureUnit, onUnit: (MeasureUnit) -> Unit) = Row(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    OutlinedTextField(
        value = number,
        onValueChange = onNumber,
        label = { Text(stringResource(R.string.measure_amount)) },
        singleLine = true,
        modifier = Modifier.weight(1f),
    )
    var open by rememberSaveable { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }, modifier = Modifier.weight(1.2f)) {
        OutlinedTextField(
            value = unitName(unit),
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.measure_unit)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            MeasureUnit.entries.forEach { choice ->
                DropdownMenuItem(
                    text = { Text(unitName(choice)) },
                    onClick = {
                        onUnit(choice)
                        open = false
                    },
                )
            }
        }
    }
}

/** Asks how much was used, starting from [start]. */
@Composable
fun AmountDialog(name: String, start: Amount, onDismiss: () -> Unit, onSave: (Amount) -> Unit) {
    var number by rememberSaveable { mutableStateOf(start.number()) }
    var unit by rememberSaveable { mutableStateOf(start.unit) }
    val value = parseNumber(number)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.measure_how_much, name)) },
        text = { AmountFields(number, { number = it }, unit, { unit = it }) },
        confirmButton = {
            TextButton(onClick = { value?.let { onSave(Amount(it, unit)) } }, enabled = value != null) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Asks how much a full one holds and how full it is now. [wanted] is what a recipe needs, to suggest a unit. */
@Composable
fun MeasureDialog(
    name: String,
    current: Measure?,
    wanted: Amount?,
    onDismiss: () -> Unit,
    onSave: (Measure) -> Unit,
) {
    val suggested = current?.let { Amount(it.size, it.unit) } ?: sizeIn(name)
    var number by rememberSaveable {
        mutableStateOf(suggested?.number() ?: if (Foods.find(name)?.name == "eggs") "12" else "")
    }
    var unit by rememberSaveable { mutableStateOf(suggested?.unit ?: usualUnit(name, wanted)) }
    var full by rememberSaveable { mutableFloatStateOf(current?.let { (it.left / it.size).toFloat() } ?: 1f) }
    // Keeps the exact size unless it was edited, because the text is rounded.
    val size = if (suggested != null && number == suggested.number()) suggested.value else parseNumber(number)
    val percent = stringResource(R.string.measure_percent, (full * 100).roundToInt())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.measure_title, name)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.measure_hint))
                AmountFields(number, { number = it }, unit, { unit = it })
                Text(percent)
                Slider(
                    value = full,
                    onValueChange = { full = it },
                    // In steps of 5%. An empty one isn't in stock.
                    valueRange = 0.05f..1f,
                    steps = 18,
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = percent },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { size?.let { onSave(Measure(current?.itemId.orEmpty(), it, unit, it * full)) } },
                enabled = size != null,
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** The unit that's most likely on the package. */
private fun usualUnit(name: String, wanted: Amount?): MeasureUnit {
    val liquid = consistencyOf(name) == Consistency.LIQUID
    val metric = wanted?.unit in listOf(MeasureUnit.MILLILITER, MeasureUnit.LITER, MeasureUnit.GRAM, MeasureUnit.KILOGRAM)
    return when {
        wanted?.unit?.kind == Kind.COUNT || Foods.find(name)?.name == "eggs" -> MeasureUnit.EACH
        liquid -> if (metric) MeasureUnit.MILLILITER else MeasureUnit.FLUID_OUNCE
        else -> if (metric) MeasureUnit.GRAM else MeasureUnit.OUNCE
    }
}
