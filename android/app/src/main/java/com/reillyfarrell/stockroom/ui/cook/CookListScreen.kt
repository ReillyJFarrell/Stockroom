package com.reillyfarrell.stockroom.ui.cook

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reillyfarrell.stockroom.R
import com.reillyfarrell.stockroom.data.recipe.CheckedRecipe
import com.reillyfarrell.stockroom.ui.common.BackTopBar
import com.reillyfarrell.stockroom.ui.recipes.Heading
import com.reillyfarrell.stockroom.ui.recipes.RecipesViewModel
import com.reillyfarrell.stockroom.ui.recipes.readiness

/** Recipes missing more than this aren't worth suggesting. */
private const val ALMOST = 2

/** What can be cooked with what's at home. */
@Composable
fun CookListScreen(onBack: () -> Unit, onCook: (String) -> Unit, viewModel: RecipesViewModel = hiltViewModel()) {
    val recipes by viewModel.recipes.collectAsStateWithLifecycle()
    CookListContent(recipes, onBack, onCook)
}

@Composable
fun CookListContent(recipes: List<CheckedRecipe>?, onBack: () -> Unit, onCook: (String) -> Unit) {
    Scaffold(topBar = { BackTopBar(stringResource(R.string.cook_title), onBack) }) { padding ->
        if (recipes == null) return@Scaffold
        val ready = recipes.filter { it.canCook }
        val almost = recipes.filter { !it.canCook && it.missing.size in 1..ALMOST }
        LazyColumn(Modifier.padding(padding)) {
            section(R.string.cook_ready, ready, onCook)
            if (ready.isEmpty()) {
                item(key = "none") {
                    Text(
                        stringResource(if (recipes.isEmpty()) R.string.recipes_empty else R.string.cook_none_ready),
                        Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (almost.isNotEmpty()) section(R.string.cook_almost, almost, onCook)
        }
    }
}

private fun LazyListScope.section(@StringRes title: Int, recipes: List<CheckedRecipe>, onCook: (String) -> Unit) {
    item(key = title) { Heading(stringResource(title)) }
    items(recipes, key = { it.recipe.id }) { checked ->
        ListItem(
            modifier = Modifier.clickable { onCook(checked.recipe.id) },
            supportingContent = { Text(readiness(checked)) },
        ) { Text(checked.recipe.name) }
    }
}
