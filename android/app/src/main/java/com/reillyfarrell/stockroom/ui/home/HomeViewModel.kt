package com.reillyfarrell.stockroom.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.reillyfarrell.stockroom.account.Session
import com.reillyfarrell.stockroom.data.ItemWithLocation
import com.reillyfarrell.stockroom.data.StockroomRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

const val EXPIRING_SOON_DAYS = 7L

data class HomeState(
    val today: LocalDate,
    val hasLocations: Boolean,
    val expiringSoon: List<ItemWithLocation>,
    val runningLow: List<ItemWithLocation>,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    repository: StockroomRepository,
    session: Session,
    clock: Clock,
) : ViewModel() {
    val canSignIn = session.isAvailable

    /** Null until the first read finishes. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<HomeState?> =
        // Runs again each time the screen comes back, so the app picks up a new day.
        flow { emit(LocalDate.now(clock)) }
            .flatMapLatest { today ->
                combine(
                    repository.locations,
                    repository.expiringBy(today.plusDays(EXPIRING_SOON_DAYS)),
                    repository.runningLow,
                ) { locations, expiring, low ->
                    HomeState(today, locations.isNotEmpty(), expiring, low)
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
