package com.reillyfarrell.stockroom.ui.item

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.reillyfarrell.stockroom.R
import com.reillyfarrell.stockroom.data.ItemDetails
import com.reillyfarrell.stockroom.data.LocationWithCount
import com.reillyfarrell.stockroom.data.StockroomRepository
import com.reillyfarrell.stockroom.data.food.Estimate
import com.reillyfarrell.stockroom.data.food.Foods
import com.reillyfarrell.stockroom.data.food.Makeup
import com.reillyfarrell.stockroom.data.food.MyFood
import com.reillyfarrell.stockroom.data.food.Storage
import com.reillyfarrell.stockroom.data.measure.Measure
import com.reillyfarrell.stockroom.ui.ItemRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The API's limits, so an item made offline is never refused later. */
private const val MAX_NAME_LENGTH = 200
private const val MAX_COUNT = 1_000_000
private const val MAX_BARCODE_LENGTH = 64

/** Numbers are kept as typed, so a field can be empty while it's being edited. */
data class ItemForm(
    val name: String = "",
    val locationId: String? = null,
    val quantity: String = "1",
    val lowStockThreshold: String = "",
    val expiresOn: LocalDate? = null,
    /** Where [expiresOn] came from, if the app worked it out. */
    val estimate: Estimate? = null,
    /** Null unless the person can say what the food is made of. Empty until they have. */
    val makeup: Makeup? = null,
    val barcode: String = "",
    /** How full it is, for things used a little at a time. */
    val measure: Measure? = null,
) {
    /** Null while something required is missing. */
    fun toDetails(): ItemDetails? {
        return ItemDetails(
            locationId = locationId ?: return null,
            name = name.trim().ifEmpty { return null },
            quantity = quantity.toIntOrNull() ?: return null,
            barcode = barcode.ifEmpty { null },
            lowStockThreshold = lowStockThreshold.toIntOrNull(),
            expiresOn = expiresOn,
        )
    }
}

data class ItemState(
    val isNew: Boolean,
    /** Shown until there is a name. */
    @param:StringRes val nameHint: Int? = null,
    val locations: List<LocationWithCount> = emptyList(),
    /** Null until the item has loaded. */
    val form: ItemForm? = null,
    /** The item is saved or deleted, so the screen can close. */
    val done: Boolean = false,
)

@HiltViewModel
class ItemViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repository: StockroomRepository,
    private val clock: Clock,
) : ViewModel() {
    private val route = savedState.toRoute<ItemRoute>()
    private val _state = MutableStateFlow(ItemState(isNew = route.id == null, nameHint = nameHint()))
    val state: StateFlow<ItemState> = _state.asStateFlow()

    /** Set once, so a double tap can't add the same item twice. */
    private var closing = false

    /** Only new items get estimates, and only until the person sets or clears the date. */
    private var estimating = route.id == null

    /** Foods the person has added, by [MyFood.name]. */
    private var myFoods = emptyMap<String, Makeup>()

    init {
        viewModelScope.launch {
            val locations = repository.locations.first()
            val item = route.id?.let { repository.item(it) }
            myFoods = repository.myFoods().associate { it.name to it.makeup() }
            val form = if (item == null) {
                ItemForm(
                    name = route.name.orEmpty().take(MAX_NAME_LENGTH),
                    locationId = route.locationId ?: locations.firstOrNull()?.id,
                    barcode = route.barcode.orEmpty(),
                )
            } else {
                ItemForm(
                    name = item.name,
                    locationId = item.locationId,
                    quantity = item.quantity.toString(),
                    lowStockThreshold = item.lowStockThreshold?.toString().orEmpty(),
                    expiresOn = item.expiresOn,
                    barcode = item.barcode.orEmpty(),
                    measure = repository.measure(item.id),
                )
            }
            _state.update { it.copy(locations = locations, form = form.withEstimate(locations)) }
        }
    }

    fun setName(name: String) = edit { copy(name = name.take(MAX_NAME_LENGTH)) }

    fun setLocation(id: String) = edit { copy(locationId = id) }

    fun setQuantity(text: String) = edit { copy(quantity = asCount(text) ?: quantity) }

    fun setLowStockThreshold(text: String) =
        edit { copy(lowStockThreshold = asCount(text) ?: lowStockThreshold) }

    fun setExpiry(date: LocalDate?) {
        estimating = false
        edit { copy(expiresOn = date, estimate = null, makeup = null) }
    }

    /** What the date would be based on if the food were made of this. */
    fun guess(makeup: Makeup): Estimate? {
        val state = _state.value
        return state.form?.let { makeup.toFood(it.name.trim()).estimate(it.storage(state.locations)) }
    }

    /** Remembers the food, so it's recognized from now on. */
    fun addFood(makeup: Makeup) {
        val food = MyFood(_state.value.form?.name ?: return, makeup)
        myFoods = myFoods + (food.name to makeup)
        edit { this }
        viewModelScope.launch { repository.saveMyFood(food) }
    }

    fun setBarcode(text: String) = edit {
        copy(barcode = text.filter { it in '0'..'9' || it in 'a'..'z' || it in 'A'..'Z' || it == '-' }.take(MAX_BARCODE_LENGTH))
    }

    /** Null stops measuring it. */
    fun setMeasure(measure: Measure?) = edit { copy(measure = measure) }

    fun save() {
        val form = _state.value.form ?: return
        val details = form.toDetails() ?: return
        finishWith {
            val id = route.id?.also { repository.updateItem(it, details) } ?: repository.addItem(details)
            if (form.measure == null) repository.removeMeasure(id) else repository.saveMeasure(form.measure.copy(itemId = id))
        }
    }

    fun delete() {
        val id = route.id ?: return
        finishWith { repository.deleteItem(id) }
    }

    private fun nameHint(): Int? = when {
        route.barcode == null || route.name != null -> null
        route.lookupFailed -> R.string.item_name_offline
        else -> R.string.item_name_not_found
    }

    private fun finishWith(write: suspend () -> Unit) {
        if (closing) return
        closing = true
        viewModelScope.launch {
            write()
            _state.update { it.copy(done = true) }
        }
    }

    private fun edit(change: ItemForm.() -> ItemForm) =
        _state.update { it.copy(form = it.form?.change()?.withEstimate(it.locations)) }

    /** Counts from today, the day the item was scanned or typed in. */
    private fun ItemForm.withEstimate(locations: List<LocationWithCount>): ItemForm {
        if (!estimating) return this
        val known = route.food?.let(Foods::named) ?: Foods.find(name)
        val mine = myFoods[MyFood.keyFor(name)]
        val estimate = (known ?: mine?.toFood(name.trim()))?.estimate(storage(locations))
        return copy(
            expiresOn = estimate?.let { LocalDate.now(clock).plus(it.lasts) },
            estimate = estimate,
            makeup = if (known == null && name.isNotBlank()) mine ?: Makeup() else null,
        )
    }

    private fun ItemForm.storage(locations: List<LocationWithCount>): Storage? =
        locations.find { it.id == locationId }?.let { Storage.of(it.name) }

    /** Null if the text isn't a count the API would accept. */
    private fun asCount(text: String): String? =
        text.takeIf { it.isEmpty() || (it.toIntOrNull() ?: -1) in 0..MAX_COUNT }
}
