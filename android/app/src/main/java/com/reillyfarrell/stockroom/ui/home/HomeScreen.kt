package com.reillyfarrell.stockroom.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reillyfarrell.stockroom.R
import com.reillyfarrell.stockroom.data.ItemWithLocation
import com.reillyfarrell.stockroom.ui.common.AddItemButtons
import com.reillyfarrell.stockroom.ui.common.expiryText

@Composable
fun HomeScreen(
    onAddItem: () -> Unit,
    onScan: () -> Unit,
    onAddReceipt: () -> Unit,
    onAddLocation: () -> Unit,
    onOpenItem: (String) -> Unit,
    onOpenAccount: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HomeContent(
        state,
        onAddItem,
        onScan,
        onAddReceipt,
        onAddLocation,
        onOpenItem,
        onOpenAccount.takeIf { viewModel.canSignIn },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeContent(
    state: HomeState?,
    onAddItem: () -> Unit,
    onScan: () -> Unit,
    onAddReceipt: () -> Unit,
    onAddLocation: () -> Unit,
    onOpenItem: (String) -> Unit,
    /** Null hides the account button. */
    onOpenAccount: (() -> Unit)?,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    if (onOpenAccount != null) {
                        IconButton(onOpenAccount) {
                            Icon(painterResource(R.drawable.ic_account), stringResource(R.string.account))
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (state?.hasLocations == true) {
                AddItemButtons(onScan, onAddReceipt, onAddItem)
            }
        },
    ) { padding ->
        when {
            state == null -> Unit
            !state.hasLocations -> FirstLocation(onAddLocation, Modifier.padding(padding))
            else -> LazyColumn(
                Modifier.padding(padding),
                // Leaves room to scroll the last row out from under the buttons.
                contentPadding = PaddingValues(bottom = 204.dp),
            ) {
                section(R.string.expiring_soon, R.string.nothing_expiring, state.expiringSoon, onOpenItem) {
                    it.item.expiresOn?.let { date -> expiryText(date, state.today) }.orEmpty()
                }
                section(R.string.running_low, R.string.nothing_low, state.runningLow, onOpenItem) {
                    if (it.item.quantity == 0) {
                        stringResource(R.string.none_left)
                    } else {
                        stringResource(R.string.quantity_left, it.item.quantity)
                    }
                }
            }
        }
    }
}

private fun LazyListScope.section(
    title: Int,
    emptyText: Int,
    rows: List<ItemWithLocation>,
    onOpenItem: (String) -> Unit,
    detail: @Composable (ItemWithLocation) -> String,
) {
    item(key = title) {
        Text(
            stringResource(title),
            Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    if (rows.isEmpty()) {
        item(key = "$title-empty") {
            Text(
                stringResource(emptyText),
                Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    // An item can be in both sections, so the key includes the section.
    items(rows, key = { "$title-${it.item.id}" }) { row ->
        ListItem(
            modifier = Modifier.clickable { onOpenItem(row.item.id) },
            supportingContent = { Text(row.locationName) },
            trailingContent = { Text(detail(row), style = MaterialTheme.typography.labelLarge) },
        ) { Text(row.item.name) }
    }
}

@Composable
private fun FirstLocation(onAddLocation: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.no_locations_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.no_locations_body),
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = onAddLocation) { Text(stringResource(R.string.add_location)) }
    }
}
