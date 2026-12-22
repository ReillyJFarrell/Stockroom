package com.reillyfarrell.stockroom.ui.locations

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reillyfarrell.stockroom.R
import com.reillyfarrell.stockroom.data.ItemEntity
import com.reillyfarrell.stockroom.ui.common.AddItemButtons
import com.reillyfarrell.stockroom.ui.common.BackTopBar
import com.reillyfarrell.stockroom.ui.common.expiryText
import kotlinx.coroutines.launch

@Composable
fun LocationScreen(
    onBack: () -> Unit,
    onAddItem: (locationId: String) -> Unit,
    onScan: (locationId: String) -> Unit,
    onOpenItem: (String) -> Unit,
    viewModel: LocationViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LocationContent(
        state = state,
        onBack = onBack,
        onAddItem = { onAddItem(viewModel.locationId) },
        onScan = { onScan(viewModel.locationId) },
        onOpenItem = onOpenItem,
        onChangeQuantity = viewModel::changeQuantity,
        onDelete = { viewModel.delete(onDeleted = onBack) },
    )
}

@Composable
fun LocationContent(
    state: LocationState?,
    onBack: () -> Unit,
    onAddItem: () -> Unit,
    onScan: () -> Unit,
    onOpenItem: (String) -> Unit,
    onChangeQuantity: (id: String, change: Int) -> Unit,
    onDelete: () -> Unit,
) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val notEmpty = stringResource(R.string.location_not_empty)

    Scaffold(
        topBar = {
            BackTopBar(state?.name.orEmpty(), onBack) {
                IconButton(
                    onClick = {
                        if (state?.items?.isEmpty() == true) {
                            onDelete()
                        } else {
                            scope.launch { snackbar.showSnackbar(notEmpty) }
                        }
                    },
                ) {
                    Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.delete_location))
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            AddItemButtons(onScan, onAddItem)
        },
    ) { padding ->
        if (state == null) return@Scaffold
        if (state.items.isEmpty()) {
            Text(
                stringResource(R.string.location_is_empty),
                Modifier.padding(padding).padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn(Modifier.padding(padding), contentPadding = PaddingValues(bottom = 152.dp)) {
            items(state.items, key = { it.id }) { item ->
                ListItem(
                    modifier = Modifier.clickable { onOpenItem(item.id) },
                    supportingContent = item.expiresOn?.let { { Text(expiryText(it, state.today)) } },
                    trailingContent = { QuantityStepper(item, onChangeQuantity) },
                ) { Text(item.name) }
            }
        }
    }
}

@Composable
private fun QuantityStepper(item: ItemEntity, onChange: (id: String, change: Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onChange(item.id, -1) }, enabled = item.quantity > 0) {
            Icon(painterResource(R.drawable.ic_remove), stringResource(R.string.use_one, item.name))
        }
        Text(
            item.quantity.toString(),
            Modifier.widthIn(min = 24.dp),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        IconButton(onClick = { onChange(item.id, 1) }) {
            Icon(painterResource(R.drawable.ic_add), stringResource(R.string.add_one, item.name))
        }
    }
}
