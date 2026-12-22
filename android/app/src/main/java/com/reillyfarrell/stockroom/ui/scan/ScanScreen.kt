package com.reillyfarrell.stockroom.ui.scan

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reillyfarrell.stockroom.R
import com.reillyfarrell.stockroom.data.ItemWithLocation
import com.reillyfarrell.stockroom.ui.ItemRoute
import com.reillyfarrell.stockroom.ui.common.BackTopBar

@Composable
fun ScanScreen(onBack: () -> Unit, onAddItem: (ItemRoute) -> Unit, viewModel: ScanViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    LaunchedEffect(state) {
        (state as? ScanState.AddItem)?.let {
            onAddItem(it.route)
            viewModel.resume()
        }
    }
    ScanContent(
        state = state,
        suggestions = suggestions,
        onPickSuggestion = viewModel::pickSuggestion,
        onBack = onBack,
        onTypeInstead = { onAddItem(ItemRoute()) },
        onAddOne = viewModel::addOne,
        onAddAsNew = viewModel::addAsNew,
        onDismiss = { viewModel.resume() },
    ) {
        CameraPermission {
            var unavailable by remember { mutableStateOf(false) }
            if (unavailable) {
                Message(stringResource(R.string.scan_no_camera))
            } else {
                CameraView(
                    onBarcode = viewModel::onBarcode,
                    onSighting = viewModel::onSighting,
                    onUnavailable = { unavailable = true },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanContent(
    state: ScanState,
    suggestions: List<String>,
    onPickSuggestion: (String) -> Unit,
    onBack: () -> Unit,
    onTypeInstead: () -> Unit,
    onAddOne: (ItemWithLocation) -> Unit,
    onAddAsNew: (Scanned) -> Unit,
    onDismiss: () -> Unit,
    camera: @Composable () -> Unit,
) {
    Scaffold(topBar = { BackTopBar(stringResource(R.string.scan), onBack) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth().background(Color.Black), Alignment.Center) {
                camera()
            }
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when {
                    state is ScanState.LookingUp -> {
                        CircularProgressIndicator()
                        Text(stringResource(R.string.scan_looking_up))
                    }
                    state is ScanState.Scanning && state.added != null -> Text(
                        stringResource(R.string.scan_added, state.added.name, state.added.quantity),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    else -> Text(
                        stringResource(R.string.scan_hint),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                }
                // Always takes up a row, so the camera picture doesn't jump as names come and go.
                Row(
                    Modifier.heightIn(min = 48.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state is ScanState.Scanning) {
                        suggestions.forEach { name ->
                            SuggestionChip(onClick = { onPickSuggestion(name) }, label = { Text(name) })
                        }
                    }
                }
                TextButton(onClick = onTypeInstead) { Text(stringResource(R.string.scan_type_instead)) }
                Text(
                    stringResource(R.string.scan_source),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (state is ScanState.AlreadyHave) {
        ModalBottomSheet(onDismissRequest = onDismiss) {
            Text(
                stringResource(R.string.scan_already_have),
                Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.titleLarge,
            )
            state.items.forEach { row ->
                ListItem(
                    supportingContent = {
                        Text(stringResource(R.string.scan_where_and_count, row.locationName, row.item.quantity))
                    },
                    trailingContent = {
                        Button(onClick = { onAddOne(row) }) { Text(stringResource(R.string.scan_add_one)) }
                    },
                ) { Text(row.item.name) }
            }
            TextButton(
                onClick = { onAddAsNew(state.scanned) },
                Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp),
            ) { Text(stringResource(R.string.scan_add_new)) }
        }
    }
}

/** Shows [content] once the camera is allowed, and explains why it's needed until then. */
@Composable
private fun CameraPermission(content: @Composable () -> Unit) {
    val context = LocalContext.current
    fun isAllowed() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED

    var allowed by remember { mutableStateOf(isAllowed()) }
    var refused by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = it
        refused = !it
    }
    // Picks up a change made in the phone's settings.
    LifecycleResumeEffect(Unit) {
        allowed = isAllowed()
        onPauseOrDispose {}
    }
    LaunchedEffect(Unit) { if (!allowed && !refused) request.launch(Manifest.permission.CAMERA) }

    when {
        allowed -> content()
        // Android stops showing its prompt after two refusals, so point to settings.
        refused -> Message(
            stringResource(R.string.scan_needs_camera),
            stringResource(R.string.scan_open_settings),
        ) {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                ),
            )
        }
        else -> Message(
            stringResource(R.string.scan_needs_camera),
            stringResource(R.string.scan_allow_camera),
        ) { request.launch(Manifest.permission.CAMERA) }
    }
}

@Composable
private fun Message(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text, textAlign = TextAlign.Center)
            if (action != null) Button(onClick = onAction) { Text(action) }
        }
    }
}
