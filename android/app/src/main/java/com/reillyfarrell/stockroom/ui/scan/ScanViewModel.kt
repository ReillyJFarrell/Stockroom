package com.reillyfarrell.stockroom.ui.scan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.reillyfarrell.stockroom.data.ItemWithLocation
import com.reillyfarrell.stockroom.data.LookupResult
import com.reillyfarrell.stockroom.data.ProductLookup
import com.reillyfarrell.stockroom.data.StockroomRepository
import com.reillyfarrell.stockroom.data.food.Foods
import com.reillyfarrell.stockroom.ui.ItemRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** How long a barcode must be out of sight before it can be scanned again. */
private const val RESCAN_AFTER_MILLIS = 1_500L

sealed interface ScanState {
    /** [added] is the item that just went up by one, for a short confirmation. */
    data class Scanning(val added: Added? = null) : ScanState

    data object LookingUp : ScanState

    data class AlreadyHave(val scanned: Scanned, val items: List<ItemWithLocation>) : ScanState

    /** The item form should open with these details filled in. */
    data class AddItem(val route: ItemRoute) : ScanState
}

/** What the person pointed the camera at. */
sealed interface Scanned {
    data class Barcode(val value: String) : Scanned

    data class Name(val value: String) : Scanned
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

    private val suggester = Suggestions()
    private val _suggestions = MutableStateFlow(emptyList<String>())

    /** Names for what's in view, best first. */
    val suggestions: StateFlow<List<String>> = _suggestions.asStateFlow()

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
        handle(Scanned.Barcode(barcode)) { repository.itemsWithBarcode(barcode) }
    }

    /** Called for every camera frame without a barcode. */
    fun onSighting(sighting: Sighting) {
        if (_state.value is ScanState.Scanning) _suggestions.value = suggester.add(sighting)
    }

    fun pickSuggestion(name: String) {
        if (_state.value !is ScanState.Scanning) return
        handle(Scanned.Name(name)) { repository.itemsNamed(name) }
    }

    fun addOne(row: ItemWithLocation) {
        viewModelScope.launch {
            repository.changeQuantity(row.item.id, 1)
            resume(Added(row.item.name, row.item.quantity + 1))
        }
    }

    fun addAsNew(scanned: Scanned) {
        _state.value = ScanState.LookingUp
        viewModelScope.launch { openForm(scanned) }
    }

    /** Goes back to scanning, after the form opened or the person backed out. */
    fun resume(added: Added? = null) {
        lastSeenAt = clock.millis()
        suggester.clear()
        _suggestions.value = emptyList()
        _state.value = ScanState.Scanning(added)
    }

    private fun handle(scanned: Scanned, findExisting: suspend () -> List<ItemWithLocation>) {
        _state.value = ScanState.LookingUp
        viewModelScope.launch {
            val items = findExisting()
            if (items.isEmpty()) openForm(scanned) else _state.value = ScanState.AlreadyHave(scanned, items)
        }
    }

    private suspend fun openForm(scanned: Scanned) {
        _state.value = ScanState.AddItem(
            when (scanned) {
                is Scanned.Name -> ItemRoute(name = scanned.value)
                is Scanned.Barcode -> lookUp(scanned.value)
            },
        )
    }

    private suspend fun lookUp(barcode: String): ItemRoute {
        val result = products.find(barcode)
        val product = result as? LookupResult.Found
        return ItemRoute(
            barcode = barcode,
            name = product?.name,
            food = product?.let { Foods.find(it.name, it.categories) }?.name,
            lookupFailed = result == LookupResult.Unavailable,
        )
    }
}
