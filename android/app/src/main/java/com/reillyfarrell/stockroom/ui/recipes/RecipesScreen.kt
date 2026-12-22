package com.reillyfarrell.stockroom.ui.recipes

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reillyfarrell.stockroom.R
import com.reillyfarrell.stockroom.data.recipe.CheckedRecipe
import com.reillyfarrell.stockroom.ui.common.AddButton

@Composable
fun RecipesScreen(
    onOpenRecipe: (String) -> Unit,
    onOpenPdf: (Uri) -> Unit,
    onCook: () -> Unit,
    viewModel: RecipesViewModel = hiltViewModel(),
) {
    val recipes by viewModel.recipes.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { pdf ->
        if (pdf != null) onOpenPdf(pdf)
    }
    RecipesContent(recipes, onOpenRecipe, onAddPdf = { picker.launch(arrayOf("application/pdf")) }, onCook)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipesContent(
    recipes: List<CheckedRecipe>?,
    onOpenRecipe: (String) -> Unit,
    onAddPdf: () -> Unit,
    onCook: () -> Unit,
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.recipes)) }) },
        floatingActionButton = { AddButton(stringResource(R.string.recipe_import), onClick = onAddPdf) },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            if (recipes?.isEmpty() == true) {
                Text(
                    stringResource(R.string.recipes_empty),
                    Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!recipes.isNullOrEmpty()) {
                FilledTonalButton(onClick = onCook, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Text(stringResource(R.string.cook_title))
                }
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                items(recipes.orEmpty(), key = { it.recipe.id }) { checked ->
                    ListItem(
                        modifier = Modifier.clickable { onOpenRecipe(checked.recipe.id) },
                        supportingContent = {
                            Text(
                                readiness(checked),
                                color = if (checked.canCook) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        },
                    ) { Text(checked.recipe.name) }
                }
            }
        }
    }
}

@Composable
internal fun readiness(recipe: CheckedRecipe): String = when {
    recipe.ingredients.isEmpty() -> stringResource(R.string.recipe_no_ingredients)
    recipe.missing.isNotEmpty() -> pluralStringResource(
        R.plurals.recipe_missing,
        recipe.missing.size,
        recipe.missing.size,
        recipe.missing.joinToString { it.name },
    )
    recipe.swaps > 0 -> pluralStringResource(R.plurals.recipe_ready_with_swaps, recipe.swaps, recipe.swaps)
    else -> stringResource(R.string.recipe_ready)
}
