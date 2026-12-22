package com.reillyfarrell.stockroom.ui.scan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.reillyfarrell.stockroom.data.ItemWithLocation
import com.reillyfarrell.stockroom.data.LookupResult
import com.reillyfarrell.stockroom.data.ProductLookup
import com.reillyfarrell.stockroom.data.StockroomRepository
import com.reillyfarrell.stockroom.ui.ItemRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Clock
import javax.inject.Inject

/** How long a barcode must be out of sight before it can be scanned again. */
private const val RESCAN_AFTER_MILLIS = 1_500L

sealed interface ScanState {
    /** [added] is the item that just went up by one, for a short confirmation. */
    data class Scanning(val added: Added? = null) : ScanState

    data object LookingUp : ScanState

    data class AlreadyHave(val barcode: String, val items: List<ItemWithLocation>) : ScanState

    /** The item form should open with these details filled in. */
    data class AddItem(val route: ItemRoute) : ScanState
}

data class Added(val name: String, val quantity: Int)

@HiltViewModel
class ScanViewModel @Inject constructor(
    private val repository: StockroomRepository,
    private val products: ProductLookup,
    private val clock: Clock,
) : ViewModel() {
    private val _state = MutableStateFlow<ScanState>(ScanState.Scanning())
    val state: StateFlow<ScanState> = _state.asStateFlow()

    private var lastBarcode: String? = null
    private var lastSeenAt = 0L

    /** Called for every camera frame that has a barcode in it. */
    fun onBarcode(barcode: String) {
        val now = clock.millis()
        // The product is usually still in view after it's handled. Without this,
        // it would be scanned again straight away.
        val stillInView = barcode == lastBarcode && now - lastSeenAt < RESCAN_AFTER_MILLIS
        if (barcode == lastBarcode) lastSeenAt = now
        if (stillInView || _state.value !is ScanState.Scanning) return

        lastBarcode = barcode
        lastSeenAt = now
        _state.value = ScanState.LookingUp
        viewModelScope.launch {
            val items = repository.itemsWithBarcode(barcode)
            if (items.isEmpty()) lookUp(barcode) else _state.value = ScanState.AlreadyHave(barcode, items)
        }
    }

    fun addOne(row: ItemWithLocation) {
        viewModelScope.launch {
            repository.changeQuantity(row.item.id, 1)
            resume(Added(row.item.name, row.item.quantity + 1))
        }
    }

    fun addAsNew(barcode: String) {
        _state.value = ScanState.LookingUp
        viewModelScope.launch { lookUp(barcode) }
    }

    /** Goes back to scanning, after the form opened or the person backed out. */
    fun resume(added: Added? = null) {
        lastSeenAt = clock.millis()
        _state.value = ScanState.Scanning(added)
    }

    private suspend fun lookUp(barcode: String) {
        val result = products.find(barcode)
        _state.value = ScanState.AddItem(
            ItemRoute(
                barcode = barcode,
                name = (result as? LookupResult.Found)?.name,
                lookupFailed = result == LookupResult.Unavailable,
            ),
        )
    }
}
