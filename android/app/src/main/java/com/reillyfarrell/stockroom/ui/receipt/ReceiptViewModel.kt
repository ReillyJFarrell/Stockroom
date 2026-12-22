package com.reillyfarrell.stockroom.ui.receipt

import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.reillyfarrell.stockroom.R
import com.reillyfarrell.stockroom.data.ItemDetails
import com.reillyfarrell.stockroom.data.LocationWithCount
import com.reillyfarrell.stockroom.data.StockroomRepository
import com.reillyfarrell.stockroom.data.document.DocumentReader
import com.reillyfarrell.stockroom.data.document.PagePart
import com.reillyfarrell.stockroom.data.food.Foods
import com.reillyfarrell.stockroom.data.food.Makeup
import com.reillyfarrell.stockroom.data.food.MyFood
import com.reillyfarrell.stockroom.data.food.Storage
import com.reillyfarrell.stockroom.data.receipt.PrintedReceiptParser
import com.reillyfarrell.stockroom.data.receipt.ReceiptLine
import com.reillyfarrell.stockroom.data.receipt.ReceiptPhoto
import com.reillyfarrell.stockroom.ui.ReceiptRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The API's limit, so an item made offline is never refused later. */
private const val MAX_NAME_LENGTH = 200

/** More than any receipt has. */
private const val MAX_PAGES = 20

/** Something to add, waiting to be checked. */
data class ReceiptItem(
    val key: Int,
    val name: String,
    val quantity: Int = 1,
    /** As it was on the receipt, or empty if the person added it. */
    val printed: String = "",
    val included: Boolean = true,
    /** Null means it goes in the same place as the rest. */
    val locationId: String? = null,
    /** An estimate, if the app knows this food. */
    val expiresOn: LocalDate? = null,
)

data class ReceiptState(
    val today: LocalDate,
    val locations: List<LocationWithCount> = emptyList(),
    /** Where everything goes, unless an item says otherwise. */
    val locationId: String? = null,
    val reading: Boolean = false,
    @param:StringRes val problem: Int? = null,
    /** Empty until a receipt has been read. */
    val items: List<ReceiptItem> = emptyList(),
    /** Set to where the items went once they're saved, so the screen can close. */
    val addedTo: String? = null,
) {
    val ready: List<ReceiptItem> get() = items.filter { it.included && it.name.isNotBlank() }
}

@HiltViewModel
class ReceiptViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val reader: DocumentReader,
    private val parser: PrintedReceiptParser,
    private val photo: ReceiptPhoto,
    private val repository: StockroomRepository,
    private val clock: Clock,
) : ViewModel() {
    private val _state = MutableStateFlow(ReceiptState(LocalDate.now(clock)))
    val state: StateFlow<ReceiptState> = _state.asStateFlow()

    private var myFoods = emptyMap<String, Makeup>()
    private var nextKey = 0

    /** Set once, so a double tap can't add everything twice. */
    private var closing = false

    init {
        viewModelScope.launch {
            myFoods = repository.myFoods().associate { it.name to it.makeup() }
            val locations = repository.locations.first()
            val chosen = savedState.toRoute<ReceiptRoute>().locationId
                ?: (locations.find { Storage.of(it.name) == Storage.FRIDGE } ?: locations.firstOrNull())?.id
            _state.update { it.copy(locations = locations, locationId = chosen).withEstimates() }
        }
    }

    /** Where the camera app should put the next photo. */
    fun preparePhoto(): Uri = photo.prepare()

    /** The photo is deleted once it has been read. */
    fun onPhoto(taken: Boolean) {
        if (taken) read(listOf(photo.uri), after = photo::delete) else photo.delete()
    }

    /** What's found is added to the list, so a long receipt can be read in parts. */
    fun read(files: List<Uri>, after: () -> Unit = {}) {
        if (files.isEmpty() || _state.value.reading) return
        _state.update { it.copy(reading = true, problem = null) }
        viewModelScope.launch {
            var problem: Int? = null
            val found = mutableListOf<ReceiptLine>()
            try {
                for (file in files) found += linesIn(file)
                if (found.isEmpty()) problem = R.string.receipt_nothing_found
            } catch (_: IOException) {
                problem = R.string.receipt_cant_open
            } finally {
                after()
            }
            val items = found.map { ReceiptItem(nextKey++, it.name.take(MAX_NAME_LENGTH), it.quantity, it.printed) }
            _state.update { it.copy(reading = false, problem = problem, items = it.items + items).withEstimates() }
        }
    }

    private suspend fun linesIn(file: Uri): List<ReceiptLine> = reader.open(file).use { document ->
        parser.parse(document.read(List(minOf(document.pageCount, MAX_PAGES)) { PagePart(it) }))
    }

    fun onCameraProblem(@StringRes problem: Int) = _state.update { it.copy(problem = problem) }

    fun setLocation(id: String) = _state.update { it.copy(locationId = id).withEstimates() }

    /** Replaces the item with the same key. */
    fun change(item: ReceiptItem) = _state.update { state ->
        val changed = item.copy(name = item.name.take(MAX_NAME_LENGTH)).withEstimate(state)
        state.copy(items = state.items.map { if (it.key == item.key) changed else it })
    }

    /** For something the receipt didn't show clearly. */
    fun addBlank() = _state.update { it.copy(items = it.items + ReceiptItem(nextKey++, "")) }

    fun save() {
        val state = _state.value
        val location = state.locationId ?: return
        if (closing || state.ready.isEmpty()) return
        closing = true
        viewModelScope.launch {
            repository.stockUp(
                state.ready.map {
                    ItemDetails(it.locationId ?: location, it.name.trim(), it.quantity, expiresOn = it.expiresOn)
                },
            )
            _state.update { it.copy(addedTo = location) }
        }
    }

    private fun ReceiptState.withEstimates() = copy(items = items.map { it.withEstimate(this) })

    private fun ReceiptItem.withEstimate(state: ReceiptState): ReceiptItem {
        val kept = state.locations.find { it.id == (locationId ?: state.locationId) }?.let { Storage.of(it.name) }
        val food = Foods.find(name) ?: myFoods[MyFood.keyFor(name)]?.toFood(name.trim())
        return copy(expiresOn = food?.estimate(kept)?.let { state.today.plus(it.lasts) })
    }
}
