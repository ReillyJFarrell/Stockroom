package com.reillyfarrell.stockroom.ui.meals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.reillyfarrell.stockroom.data.meal.Macros
import com.reillyfarrell.stockroom.data.meal.Meal
import com.reillyfarrell.stockroom.data.meal.MealDao
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class MealsState(val today: LocalDate, val day: LocalDate, val meals: List<Meal>) {
    val calories: Int get() = meals.sumOf { it.calories ?: 0 }

    /** Each is null if no meal says how much it has. */
    val macros: Macros get() = Macros(total { it.protein }, total { it.carbs }, total { it.fat }, total { it.fiber })

    private fun total(of: (Macros) -> Int?): Int? = meals.mapNotNull { of(it.macros) }.takeIf { it.isNotEmpty() }?.sum()

    /** How many meals the calories leave out. */
    val uncounted: Int get() = meals.count { it.calories == null }
}

@HiltViewModel
class MealsViewModel @Inject constructor(meals: MealDao, private val clock: Clock) : ViewModel() {
    /** Null follows today, even after midnight. */
    private val chosenDay = MutableStateFlow<LocalDate?>(null)

    /** Null until the first read finishes. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<MealsState?> =
        // Runs again each time the screen comes back, so the app picks up a new day.
        chosenDay.flatMapLatest { chosen ->
            val today = LocalDate.now(clock)
            val day = chosen ?: today
            meals.observeDay(day).map { MealsState(today, day, it) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Goes no further than today. */
    fun show(day: LocalDate) {
        chosenDay.value = day.takeIf { it < LocalDate.now(clock) }
    }
}
