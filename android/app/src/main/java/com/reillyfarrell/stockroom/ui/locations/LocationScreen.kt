package com.reillyfarrell.stockroom.ui.locations

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reillyfarrell.stockroom.R
import com.reillyfarrell.stockroom.ui.common.AddItemButtons
import com.reillyfarrell.stockroom.ui.common.BackTopBar
import com.reillyfarrell.stockroom.ui.common.QuantityStepper
import com.reillyfarrell.stockroom.ui.common.expiryText
import kotlinx.coroutines.launch

@Composable
fun LocationScreen(
    onBack: () -> Unit,
    onAddItem: (locationId: String) -> Unit,
    onScan: (locationId: String) -> Unit,
    onAddReceipt: (locationId: String) -> Unit,
    onOpenItem: (String) -> Unit,
    viewModel: LocationViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LocationContent(
        state = state,
        onBack = onBack,
        onAddItem = { onAddItem(viewModel.locationId) },
        onScan = { onScan(viewModel.locationId) },
        onAddReceipt = { onAddReceipt(viewModel.locationId) },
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
    onAddReceipt: () -> Unit,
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
            AddItemButtons(onScan, onAddReceipt, onAddItem)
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
        LazyColumn(Modifier.padding(padding), contentPadding = PaddingValues(bottom = 204.dp)) {
            items(state.items, key = { it.id }) { item ->
                ListItem(
                    modifier = Modifier.clickable { onOpenItem(item.id) },
                    supportingContent = item.expiresOn?.let { { Text(expiryText(it, state.today)) } },
                    trailingContent = { QuantityStepper(item.name, item.quantity) { onChangeQuantity(item.id, it) } },
                ) { Text(item.name) }
            }
        }
    }
}
