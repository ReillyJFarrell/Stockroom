package com.reillyfarrell.stockroom.ui.locations

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.reillyfarrell.stockroom.data.ItemEntity
import com.reillyfarrell.stockroom.data.StockroomRepository
import com.reillyfarrell.stockroom.ui.LocationRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class LocationState(val name: String, val items: List<ItemEntity>, val today: LocalDate)

@HiltViewModel
class LocationViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repository: StockroomRepository,
    clock: Clock,
) : ViewModel() {
    val locationId: String = savedState.toRoute<LocationRoute>().id

    val state: StateFlow<LocationState?> =
        combine(repository.location(locationId), repository.itemsIn(locationId)) { location, items ->
            location?.let { LocationState(it.name, items, LocalDate.now(clock)) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun changeQuantity(itemId: String, change: Int) {
        viewModelScope.launch { repository.changeQuantity(itemId, change) }
    }

    fun delete(onDeleted: () -> Unit) {
        viewModelScope.launch { if (repository.deleteLocation(locationId)) onDeleted() }
    }
}
