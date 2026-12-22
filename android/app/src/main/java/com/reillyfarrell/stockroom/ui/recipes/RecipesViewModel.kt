package com.reillyfarrell.stockroom.ui.recipes

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.reillyfarrell.stockroom.data.StockroomRepository
import com.reillyfarrell.stockroom.data.recipe.CheckedRecipe
import com.reillyfarrell.stockroom.data.recipe.Pantry
import com.reillyfarrell.stockroom.data.recipe.RecipeImporter
import com.reillyfarrell.stockroom.data.recipe.RecipeRepository
import com.reillyfarrell.stockroom.data.recipe.rank
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ImportState {
    data object Idle : ImportState

    data object Reading : ImportState

    data class Added(val count: Int) : ImportState

    data object NothingFound : ImportState

    data object CantOpen : ImportState
}

@HiltViewModel
class RecipesViewModel @Inject constructor(
    stockroom: StockroomRepository,
    private val repository: RecipeRepository,
    private val importer: RecipeImporter,
) : ViewModel() {
    /** The ones that can be cooked now come first. Null until they've loaded. */
    val recipes: StateFlow<List<CheckedRecipe>?> =
        combine(repository.recipes, stockroom.inStock) { recipes, stock -> Pantry(stock).rank(recipes) }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _importing = MutableStateFlow<ImportState>(ImportState.Idle)
    val importing: StateFlow<ImportState> = _importing.asStateFlow()

    fun import(file: Uri) {
        if (_importing.value == ImportState.Reading) return
        _importing.value = ImportState.Reading
        viewModelScope.launch {
            _importing.value = try {
                val found = importer.recipesIn(file)
                repository.add(found)
                if (found.isEmpty()) ImportState.NothingFound else ImportState.Added(found.size)
            } catch (_: IOException) {
                ImportState.CantOpen
            }
        }
    }
}
