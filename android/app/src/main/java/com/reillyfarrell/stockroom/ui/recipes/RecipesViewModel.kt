package com.reillyfarrell.stockroom.ui.recipes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.reillyfarrell.stockroom.data.StockroomRepository
import com.reillyfarrell.stockroom.data.recipe.CheckedRecipe
import com.reillyfarrell.stockroom.data.recipe.Pantry
import com.reillyfarrell.stockroom.data.recipe.RecipeRepository
import com.reillyfarrell.stockroom.data.recipe.rank
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class RecipesViewModel @Inject constructor(
    stockroom: StockroomRepository,
    repository: RecipeRepository,
) : ViewModel() {
    /** The ones that can be cooked now come first. Null until they've loaded. */
    val recipes: StateFlow<List<CheckedRecipe>?> =
        combine(repository.recipes, stockroom.inStock) { recipes, stock -> Pantry(stock).rank(recipes) }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
