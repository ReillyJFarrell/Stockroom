package com.reillyfarrell.stockroom.ui.recipes

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.reillyfarrell.stockroom.data.StockroomRepository
import com.reillyfarrell.stockroom.data.recipe.CheckedRecipe
import com.reillyfarrell.stockroom.data.recipe.Pantry
import com.reillyfarrell.stockroom.data.recipe.RecipeRepository
import com.reillyfarrell.stockroom.data.recipe.check
import com.reillyfarrell.stockroom.ui.RecipeRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RecipeState(val checked: CheckedRecipe, val today: LocalDate)

@HiltViewModel
class RecipeViewModel @Inject constructor(
    savedState: SavedStateHandle,
    stockroom: StockroomRepository,
    private val repository: RecipeRepository,
    clock: Clock,
) : ViewModel() {
    private val id = savedState.toRoute<RecipeRoute>().id

    /** Null until it has loaded, and after it's deleted. */
    val state: StateFlow<RecipeState?> =
        combine(repository.recipe(id), stockroom.inStock) { recipe, stock ->
            recipe?.let { RecipeState(Pantry(stock).check(it), LocalDate.now(clock)) }
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun save(name: String, ingredients: String, directions: String) {
        val recipe = state.value?.checked?.recipe ?: return
        viewModelScope.launch {
            repository.update(
                recipe.copy(name = name.trim(), ingredients = ingredients.trim(), directions = directions.trim()),
            )
        }
    }

    fun delete(onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.delete(id)
            onDeleted()
        }
    }
}
