package com.reillyfarrell.stockroom.ui.meals

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reillyfarrell.stockroom.R
import com.reillyfarrell.stockroom.ui.common.BackTopBar
import com.reillyfarrell.stockroom.ui.common.rememberCamera

@Composable
fun MealScreen(onDone: () -> Unit, viewModel: MealViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onDone() }

    val openCamera = rememberCamera(viewModel::preparePhoto, viewModel::onPhoto, viewModel::onCameraProblem)
    val pictures = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { viewModel.usePicture(it) }
    }
    MealContent(
        state = state,
        onBack = onDone,
        onTakePhoto = openCamera,
        onUpload = { pictures.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onRemovePhoto = viewModel::removePhoto,
        onName = viewModel::setName,
        onCalories = viewModel::setCalories,
        onProtein = viewModel::setProtein,
        onCarbs = viewModel::setCarbs,
        onFat = viewModel::setFat,
        onFiber = viewModel::setFiber,
        onSave = viewModel::save,
        onDelete = viewModel::delete,
    )
}

@Composable
fun MealContent(
    state: MealState,
    onBack: () -> Unit,
    onTakePhoto: () -> Unit,
    onUpload: () -> Unit,
    onRemovePhoto: () -> Unit,
    onName: (String) -> Unit,
    onCalories: (String) -> Unit,
    onProtein: (String) -> Unit,
    onCarbs: (String) -> Unit,
    onFat: (String) -> Unit,
    onFiber: (String) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    Scaffold(
        topBar = {
            BackTopBar(stringResource(if (state.isNew) R.string.meal_add else R.string.meal_edit), onBack) {
                if (!state.isNew) {
                    IconButton(onClick = onDelete) {
                        Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.delete))
                    }
                }
            }
        },
    ) { padding ->
        if (state.loading) return@Scaffold
        Column(
            Modifier.padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(dayText(state.day, state.today), style = MaterialTheme.typography.titleMedium)
            Photo(state, onTakePhoto, onUpload, onRemovePhoto)
            OutlinedTextField(
                value = state.name,
                onValueChange = onName,
                label = { Text(stringResource(R.string.meal_name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.calories,
                onValueChange = onCalories,
                label = { Text(stringResource(R.string.meal_calories_label)) },
                supportingText = { Text(stringResource(R.string.meal_calories_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.meal_macros),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MacroField(state.protein, onProtein, R.string.meal_protein_label, Modifier.weight(1f))
                    MacroField(state.carbs, onCarbs, R.string.meal_carbs_label, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MacroField(state.fat, onFat, R.string.meal_fat_label, Modifier.weight(1f))
                    MacroField(state.fiber, onFiber, R.string.meal_fiber_label, Modifier.weight(1f))
                }
            }
            Button(onClick = onSave, enabled = state.canSave, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.save))
            }
            Text(
                stringResource(R.string.meal_privacy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MacroField(value: String, onChange: (String) -> Unit, @StringRes label: Int, modifier: Modifier) = OutlinedTextField(
    value = value,
    onValueChange = onChange,
    label = { Text(stringResource(label)) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    modifier = modifier,
)

@Composable
private fun Photo(state: MealState, onTakePhoto: () -> Unit, onUpload: () -> Unit, onRemovePhoto: () -> Unit) = Column(
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    state.photo?.let {
        MealPhoto(
            it,
            Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(12.dp)),
            stringResource(R.string.meal_photo),
        )
    }
    if (state.readingPhoto) LinearProgressIndicator(Modifier.fillMaxWidth())
    state.problem?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val take = if (state.photo == null) R.string.meal_take_photo else R.string.meal_retake_photo
        FilledTonalButton(onClick = onTakePhoto, enabled = !state.readingPhoto, modifier = Modifier.weight(1f)) {
            Text(stringResource(take))
        }
        OutlinedButton(onClick = onUpload, enabled = !state.readingPhoto, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.meal_upload))
        }
    }
    if (state.photo != null) {
        TextButton(onClick = onRemovePhoto, enabled = !state.readingPhoto) {
            Text(stringResource(R.string.meal_remove_photo))
        }
    }
}
