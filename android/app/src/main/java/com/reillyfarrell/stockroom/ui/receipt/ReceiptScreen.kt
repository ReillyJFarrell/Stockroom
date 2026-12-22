package com.reillyfarrell.stockroom.ui.receipt

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reillyfarrell.stockroom.R
import com.reillyfarrell.stockroom.data.LocationWithCount
import com.reillyfarrell.stockroom.ui.common.BackTopBar
import com.reillyfarrell.stockroom.ui.common.LocationField
import com.reillyfarrell.stockroom.ui.common.QuantityStepper
import com.reillyfarrell.stockroom.ui.common.expiryText

/** Lets the camera app save to the address it's given, and nowhere else. */
private class TakePhoto : ActivityResultContracts.TakePicture() {
    override fun createIntent(context: Context, input: Uri): Intent = super.createIntent(context, input).apply {
        clipData = ClipData.newRawUri(null, input)
        addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

@Composable
fun ReceiptScreen(
    onBack: () -> Unit,
    onAdded: (locationId: String) -> Unit,
    viewModel: ReceiptViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.addedTo) { state.addedTo?.let(onAdded) }

    val context = LocalContext.current
    val camera = rememberLauncherForActivityResult(remember { TakePhoto() }, viewModel::onPhoto)
    val openCamera = {
        try {
            camera.launch(viewModel.preparePhoto())
        } catch (_: ActivityNotFoundException) {
            viewModel.onCameraProblem(R.string.receipt_no_camera)
        }
    }
    // Android only asks for this because scanning barcodes needs it too.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) openCamera() else viewModel.onCameraProblem(R.string.receipt_needs_camera)
    }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { viewModel.read(it) }

    ReceiptContent(
        state = state,
        onBack = onBack,
        onTakePhoto = {
            val allowed = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
            if (allowed == PackageManager.PERMISSION_GRANTED) openCamera() else permission.launch(Manifest.permission.CAMERA)
        },
        onUpload = { files.launch(arrayOf("image/*", "application/pdf")) },
        onSetLocation = viewModel::setLocation,
        onChange = viewModel::change,
        onAddBlank = viewModel::addBlank,
        onSave = viewModel::save,
    )
}

@Composable
fun ReceiptContent(
    state: ReceiptState,
    onBack: () -> Unit,
    onTakePhoto: () -> Unit,
    onUpload: () -> Unit,
    onSetLocation: (String) -> Unit,
    onChange: (ReceiptItem) -> Unit,
    onAddBlank: () -> Unit,
    onSave: () -> Unit,
) {
    val checking = state.items.isNotEmpty()
    val title = stringResource(if (checking) R.string.receipt_check else R.string.receipt_title)
    Scaffold(topBar = { BackTopBar(title, onBack) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().imePadding()) {
            if (state.reading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (checking) {
                CheckItems(state, onTakePhoto, onUpload, onSetLocation, onChange, onAddBlank, Modifier.weight(1f))
                val count = state.ready.sumOf { it.quantity }
                Button(
                    onClick = onSave,
                    enabled = count > 0 && state.locationId != null && !state.reading,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                ) { Text(pluralStringResource(R.plurals.receipt_add, count, count)) }
            } else {
                ChooseReceipt(state, onTakePhoto, onUpload)
            }
        }
    }
}

@Composable
private fun ChooseReceipt(state: ReceiptState, onTakePhoto: () -> Unit, onUpload: () -> Unit) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Text(
        stringResource(if (state.reading) R.string.receipt_reading else R.string.receipt_intro),
        style = MaterialTheme.typography.titleMedium,
        textAlign = TextAlign.Center,
    )
    Problem(state)
    Button(onClick = onTakePhoto, enabled = !state.reading, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.receipt_take_photo))
    }
    OutlinedButton(onClick = onUpload, enabled = !state.reading, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.receipt_upload))
    }
    Text(
        stringResource(R.string.receipt_privacy),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun Problem(state: ReceiptState) {
    state.problem?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
}

@Composable
private fun CheckItems(
    state: ReceiptState,
    onTakePhoto: () -> Unit,
    onUpload: () -> Unit,
    onSetLocation: (String) -> Unit,
    onChange: (ReceiptItem) -> Unit,
    onAddBlank: () -> Unit,
    modifier: Modifier = Modifier,
) = LazyColumn(modifier) {
    item(key = "top") {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.receipt_check_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
            LocationField(state.locationId, state.locations, onSetLocation, stringResource(R.string.receipt_location))
        }
    }
    items(state.items, key = { it.key }) { ItemRow(it, state, onChange) }
    item(key = "more") {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Problem(state)
            TextButton(onClick = onAddBlank) { Text(stringResource(R.string.receipt_add_missing)) }
            TextButton(onClick = onTakePhoto, enabled = !state.reading) { Text(stringResource(R.string.receipt_photo_more)) }
            TextButton(onClick = onUpload, enabled = !state.reading) { Text(stringResource(R.string.receipt_upload_more)) }
        }
    }
}

@Composable
private fun ItemRow(item: ReceiptItem, state: ReceiptState, onChange: (ReceiptItem) -> Unit) = Row(
    Modifier.padding(start = 4.dp, end = 16.dp, bottom = 16.dp),
) {
    val include = stringResource(R.string.receipt_include, item.name)
    Checkbox(
        checked = item.included,
        onCheckedChange = { onChange(item.copy(included = it)) },
        modifier = Modifier.padding(top = 8.dp).semantics { contentDescription = include },
    )
    Column(Modifier.weight(1f)) {
        OutlinedTextField(
            value = item.name,
            onValueChange = { onChange(item.copy(name = it)) },
            enabled = item.included,
            label = { Text(stringResource(R.string.item_name)) },
            supportingText = item.printed.takeIf { !it.equals(item.name, ignoreCase = true) && it.isNotEmpty() }
                ?.let { { Text(stringResource(R.string.receipt_printed, it)) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )
        if (item.included) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                QuantityStepper(item.name, item.quantity, min = 1) { onChange(item.copy(quantity = item.quantity + it)) }
                LocationMenu(item.locationId ?: state.locationId, state.locations) { onChange(item.copy(locationId = it)) }
            }
            item.expiresOn?.let {
                Text(
                    stringResource(R.string.receipt_estimate, expiryText(it, state.today)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** For moving one item somewhere else. */
@Composable
private fun LocationMenu(selectedId: String?, locations: List<LocationWithCount>, onSelect: (String) -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    val name = locations.find { it.id == selectedId }?.name.orEmpty()
    TextButton(onClick = { open = true }) { Text(stringResource(R.string.receipt_goes_in, name)) }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        locations.forEach { location ->
            DropdownMenuItem(
                text = { Text(location.name) },
                onClick = {
                    open = false
                    onSelect(location.id)
                },
            )
        }
    }
}
