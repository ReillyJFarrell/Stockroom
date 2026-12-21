package com.reillyfarrell.stockroom.ui.locations

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reillyfarrell.stockroom.R
import com.reillyfarrell.stockroom.data.LocationWithCount
import com.reillyfarrell.stockroom.ui.common.AddButton

/** The API allows the same length. */
private const val MAX_NAME_LENGTH = 100

@Composable
fun LocationsScreen(
    onOpenLocation: (String) -> Unit,
    startAdding: Boolean,
    viewModel: LocationsViewModel = hiltViewModel(),
) {
    val locations by viewModel.locations.collectAsStateWithLifecycle()
    LocationsContent(locations, startAdding, onOpenLocation, viewModel::add)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationsContent(
    locations: List<LocationWithCount>?,
    startAdding: Boolean,
    onOpenLocation: (String) -> Unit,
    onAdd: (String) -> Unit,
) {
    var adding by rememberSaveable { mutableStateOf(startAdding) }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.locations)) }) },
        floatingActionButton = {
            AddButton(stringResource(R.string.add_location), onClick = { adding = true })
        },
    ) { padding ->
        if (locations?.isEmpty() == true) {
            Text(
                stringResource(R.string.no_locations_body),
                Modifier.padding(padding).padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn(Modifier.padding(padding), contentPadding = PaddingValues(bottom = 88.dp)) {
            items(locations.orEmpty(), key = { it.id }) { location ->
                ListItem(
                    modifier = Modifier.clickable { onOpenLocation(location.id) },
                    trailingContent = {
                        Text(pluralStringResource(R.plurals.item_count, location.itemCount, location.itemCount))
                    },
                ) { Text(location.name) }
            }
        }
    }

    if (adding) {
        AddLocationDialog(
            onDismiss = { adding = false },
            onAdd = {
                adding = false
                onAdd(it)
            },
        )
    }
}

@Composable
private fun AddLocationDialog(onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_location)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(MAX_NAME_LENGTH) },
                label = { Text(stringResource(R.string.location_name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
        },
        confirmButton = {
            TextButton(onClick = { onAdd(name) }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}
