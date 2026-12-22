package com.reillyfarrell.stockroom.ui.locations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.reillyfarrell.stockroom.data.LocationWithCount
import com.reillyfarrell.stockroom.data.StockroomRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class LocationsViewModel @Inject constructor(private val repository: StockroomRepository) : ViewModel() {
    val locations: StateFlow<List<LocationWithCount>?> =
        repository.locations.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun add(name: String) {
        viewModelScope.launch { repository.addLocation(name.trim()) }
    }
}
