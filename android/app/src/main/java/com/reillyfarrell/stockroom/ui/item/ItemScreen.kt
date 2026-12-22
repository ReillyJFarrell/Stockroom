package com.reillyfarrell.stockroom.ui.item

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reillyfarrell.stockroom.R
import com.reillyfarrell.stockroom.data.food.Estimate
import com.reillyfarrell.stockroom.data.food.Makeup
import com.reillyfarrell.stockroom.data.food.Storage
import com.reillyfarrell.stockroom.data.measure.Amount
import com.reillyfarrell.stockroom.data.measure.Measure
import com.reillyfarrell.stockroom.ui.common.BackTopBar
import com.reillyfarrell.stockroom.ui.common.LocationField
import com.reillyfarrell.stockroom.ui.common.MeasureDialog
import com.reillyfarrell.stockroom.ui.common.amountText
import com.reillyfarrell.stockroom.ui.common.formatDate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun ItemScreen(onDone: () -> Unit, viewModel: ItemViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onDone() }

    Scaffold(
        topBar = {
            BackTopBar(
                stringResource(if (state.isNew) R.string.add_item else R.string.edit_item),
                onBack = onDone,
            ) {
                if (!state.isNew) {
                    IconButton(onClick = viewModel::delete) {
                        Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.delete))
                    }
                }
            }
        },
    ) { padding ->
        val form = state.form ?: return@Scaffold
        Column(
            Modifier.padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = form.name,
                onValueChange = viewModel::setName,
                label = { Text(stringResource(R.string.item_name)) },
                supportingText = state.nameHint?.takeIf { form.name.isBlank() }?.let { { Text(stringResource(it)) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            LocationField(form.locationId, state.locations, viewModel::setLocation)
            NumberField(form.quantity, viewModel::setQuantity, stringResource(R.string.item_quantity))
            MeasureField(form.name, form.measure, viewModel::setMeasure)
            ExpiryField(form.expiresOn, form.estimate, viewModel::setExpiry)
            form.makeup?.let { AddFood(form.name.trim(), it, viewModel::guess, viewModel::addFood) }
            NumberField(
                form.lowStockThreshold,
                viewModel::setLowStockThreshold,
                stringResource(R.string.item_low_stock),
                hint = stringResource(R.string.item_low_stock_hint),
            )
            OutlinedTextField(
                value = form.barcode,
                onValueChange = viewModel::setBarcode,
                label = { Text(stringResource(R.string.item_barcode)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = viewModel::save,
                enabled = form.toDetails() != null,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.save)) }
        }
    }
}

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: String, hint: String? = null) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        supportingText = hint?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** For things used a little at a time, which a quantity alone can't keep track of. */
@Composable
private fun MeasureField(name: String, measure: Measure?, onChange: (Measure?) -> Unit) {
    var asking by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.measure_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                if (measure == null) {
                    stringResource(R.string.measure_off)
                } else {
                    stringResource(
                        R.string.measure_left_of,
                        amountText(Amount(measure.left, measure.unit).friendly()),
                        amountText(Amount(measure.size, measure.unit)),
                    )
                },
            )
        }
        if (measure != null) {
            TextButton(onClick = { onChange(null) }) { Text(stringResource(R.string.measure_stop)) }
        }
        TextButton(onClick = { asking = true }, enabled = name.isNotBlank()) {
            Text(stringResource(if (measure == null) R.string.measure_set else R.string.cook_change))
        }
    }
    if (asking) {
        MeasureDialog(name.trim(), measure, wanted = null, onDismiss = { asking = false }) {
            asking = false
            onChange(it)
        }
    }
}

@Composable
private fun ExpiryField(date: LocalDate?, estimate: Estimate?, onChange: (LocalDate?) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.item_expiry),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(date?.let(::formatDate) ?: stringResource(R.string.item_no_expiry))
            if (estimate != null) {
                Text(
                    estimateText(estimate),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (date != null) {
            TextButton(onClick = { onChange(null) }) { Text(stringResource(R.string.item_clear_date)) }
        }
        TextButton(onClick = { picking = true }) { Text(stringResource(R.string.item_set_date)) }
    }
    if (picking) {
        ExpiryPicker(
            date,
            onDismiss = { picking = false },
            onPick = {
                picking = false
                onChange(it)
            },
        )
    }
}

/** Offers to work out a date for a food the app doesn't know, or to correct an earlier answer. */
@Composable
private fun AddFood(name: String, makeup: Makeup, guess: (Makeup) -> Estimate?, onSave: (Makeup) -> Unit) {
    var asking by rememberSaveable { mutableStateOf(false) }
    Column {
        if (makeup.isEmpty) {
            Text(stringResource(R.string.food_unknown), style = MaterialTheme.typography.bodyMedium)
        }
        OutlinedButton(onClick = { asking = true }) {
            Text(stringResource(if (makeup.isEmpty) R.string.food_add else R.string.food_change))
        }
    }
    if (asking) {
        AddFoodDialog(
            name,
            makeup,
            guess,
            onDismiss = { asking = false },
            onSave = {
                asking = false
                onSave(it)
            },
        )
    }
}

@Composable
internal fun estimateText(estimate: Estimate): String {
    val lasts = estimate.lasts
    val (unit, count) = when {
        lasts.years > 0 -> R.plurals.years to lasts.years
        lasts.months > 0 -> R.plurals.months to lasts.months
        else -> R.plurals.days to lasts.days
    }
    val text = when (estimate.storage) {
        Storage.ROOM -> R.string.item_estimate_room
        Storage.FRIDGE -> R.string.item_estimate_fridge
        Storage.FREEZER -> R.string.item_estimate_freezer
    }
    return stringResource(text, estimate.food, pluralStringResource(unit, count, count))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpiryPicker(date: LocalDate?, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    // The picker works in UTC milliseconds, so both conversions must use UTC too.
    val state = rememberDatePickerState(
        initialSelectedDateMillis = date?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let {
                        onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                },
                enabled = state.selectedDateMillis != null,
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    ) { DatePicker(state) }
}
