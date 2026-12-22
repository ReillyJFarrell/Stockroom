package com.reillyfarrell.stockroom.ui.cook

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.reillyfarrell.stockroom.data.ItemWithLocation
import com.reillyfarrell.stockroom.data.StockroomRepository
import com.reillyfarrell.stockroom.data.food.Foods
import com.reillyfarrell.stockroom.data.measure.Amount
import com.reillyfarrell.stockroom.data.measure.Consistency
import com.reillyfarrell.stockroom.data.measure.Kind
import com.reillyfarrell.stockroom.data.measure.Measure
import com.reillyfarrell.stockroom.data.measure.MeasureUnit
import com.reillyfarrell.stockroom.data.measure.Need
import com.reillyfarrell.stockroom.data.measure.Use
import com.reillyfarrell.stockroom.data.measure.consistencyOf
import com.reillyfarrell.stockroom.data.measure.densityOf
import com.reillyfarrell.stockroom.data.measure.needIn
import com.reillyfarrell.stockroom.data.recipe.CheckedIngredient
import com.reillyfarrell.stockroom.data.recipe.Match
import com.reillyfarrell.stockroom.data.recipe.Pantry
import com.reillyfarrell.stockroom.data.recipe.Recipe
import com.reillyfarrell.stockroom.data.recipe.RecipeRepository
import com.reillyfarrell.stockroom.ui.CookRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlin.math.ceil
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val PROGRESS = "progress"

/** With fewer packages than this, "3 eggs" can't be 3 of what's in stock. */
private const val FEW = 4

/** Foods that recipes count one by one but stores sell many of together. */
private val soldTogether = setOf("eggs", "bread", "bagels", "tortillas", "corn tortillas", "cookies", "crackers", "sliced cheese")

enum class CookStep { COOKING, FINISHING, DONE }

/** One line of the recipe, and what was decided about it. */
@Serializable
data class CookLine(
    val text: String,
    /** The item it's taken from, which stays the same however little is left. */
    val itemId: String? = null,
    val swap: Boolean = false,
    val assumed: Boolean = false,
    /** What the recipe calls for, unless the person changed it. */
    val amount: Amount? = null,
    /** How many whole ones were used up, for items that aren't measured. */
    val count: Int = 0,
    /** Whether to subtract [amount] at the end, if it wasn't done while cooking. */
    val include: Boolean = true,
    /** What has already been subtracted. */
    val taken: Amount? = null,
)

/** Saved with the screen, so nothing is subtracted twice if Android closes the app halfway. */
@Serializable
private data class Progress(
    val name: String,
    val directions: String,
    val lines: List<CookLine>,
    val step: CookStep = CookStep.COOKING,
)

data class CookIngredient(val line: CookLine, val row: ItemWithLocation? = null, val measure: Measure? = null) {
    /** What's left of the item, in the unit the recipe uses if possible. Null if it isn't measured. */
    val left: Amount? = if (row == null || measure == null) {
        null
    } else {
        measure.total(row.item.quantity).let { total ->
            line.amount?.let { total.convertTo(it.unit, densityOf(row.item.name)) } ?: total
        }
    }

    /** The recipe's amount can be subtracted as it is. */
    val measured: Boolean = row != null && measure != null && line.amount != null &&
        line.amount.convertTo(measure.unit, densityOf(row.item.name)) != null

    /** Can be subtracted while cooking. Things that are only counted wait until the end. */
    val canUseNow: Boolean = when {
        row == null || row.item.quantity == 0 || line.taken != null -> false
        measured -> true
        line.amount == null -> consistencyOf(row.item.name) != Consistency.OTHER
        else -> measure == null && line.amount.unit.kind != Kind.COUNT
    }

    /** There's less than the recipe calls for. */
    val short: Boolean = measured && line.taken == null && left != null && line.amount != null &&
        left.unit == line.amount.unit && left.value < line.amount.value * 0.99
}

data class CookState(
    val name: String,
    val directions: String,
    val ingredients: List<CookIngredient>,
    val step: CookStep,
    val today: LocalDate,
) {
    val startedUsing: Boolean get() = step != CookStep.DONE && ingredients.any { it.line.taken != null }
}

private fun ingredients(lines: List<CookLine>, rows: List<ItemWithLocation>, measures: List<Measure>) = lines.map { line ->
    val row = rows.find { it.item.id == line.itemId }
    CookIngredient(line, row, measures.find { it.itemId == row?.item?.id })
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CookViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val stockroom: StockroomRepository,
    recipes: RecipeRepository,
    clock: Clock,
) : ViewModel(), CookActions {
    private val progress = MutableStateFlow(savedState.get<String>(PROGRESS)?.let { Json.decodeFromString<Progress>(it) })

    private val writing = Mutex()

    val state: StateFlow<CookState?> = progress.filterNotNull()
        .map { now -> now.lines.mapNotNull { it.itemId }.distinct() }
        .distinctUntilChanged()
        .flatMapLatest { ids ->
            combine(progress.filterNotNull(), stockroom.items(ids), stockroom.measures) { now, rows, measures ->
                CookState(
                    now.name,
                    now.directions,
                    ingredients(now.lines, rows, measures),
                    now.step,
                    LocalDate.now(clock),
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        if (progress.value == null) {
            viewModelScope.launch {
                val recipe = recipes.recipe(savedState.toRoute<CookRoute>().id).first() ?: return@launch
                start(recipe, Pantry(stockroom.inStock.first()))
            }
        }
    }

    private fun start(recipe: Recipe, pantry: Pantry) =
        remember(Progress(recipe.name, recipe.directions, recipe.ingredientLines.map { plan(pantry.check(it)) }))

    private fun plan(checked: CheckedIngredient): CookLine {
        val swap = checked.match is Match.Similar
        val row = when (val match = checked.match) {
            is Match.Have -> match.row
            is Match.Similar -> match.row
            else -> null
        }
        val need = needIn(checked.line)
        return CookLine(
            text = checked.line,
            itemId = row?.item?.id,
            swap = swap,
            assumed = checked.match == Match.Assumed,
            amount = when (need) {
                is Need.Measured -> need.amount
                is Need.Whole -> Amount(need.count, MeasureUnit.EACH)
                Need.Unclear -> null
            },
            count = if (need is Need.Whole && row != null && !swap) likelyCount(need.count, row) else 0,
            // It isn't certain that a swap was used.
            include = !swap,
        )
    }

    /** Zero if the recipe seems to count something other than what's counted in stock. */
    private fun likelyCount(wanted: Double, row: ItemWithLocation): Int {
        val count = ceil(wanted).toInt()
        val inPackages = Foods.find(row.item.name)?.name in soldTogether && row.item.quantity < FEW
        return if (inPackages || count > row.item.quantity) 0 else count
    }

    /** Subtracts [amount] straight away. With a [measure], first saves how full the item was. */
    override fun use(index: Int, amount: Amount, measure: Measure?) = change(index) { line, itemId ->
        if (line.taken != null) return@change { it }
        if (measure != null) stockroom.saveMeasure(measure.copy(itemId = itemId))
        val taken = stockroom.use(listOf(Use(itemId, amount))).single();
        // If it can't be subtracted, such as pieces from a gallon, keep it for the end.
        { it.copy(amount = amount, taken = taken) }
    }

    override fun undo(index: Int) = change(index) { line, itemId ->
        line.taken?.let { stockroom.use(listOf(Use(itemId, it.copy(value = -it.value)))) };
        { it.copy(taken = null) }
    }

    override fun setMeasure(index: Int, measure: Measure) = change(index) { _, itemId ->
        stockroom.saveMeasure(measure.copy(itemId = itemId));
        { it.copy(include = true) }
    }

    override fun setAmount(index: Int, amount: Amount) = edit(index) { it.copy(amount = amount) }

    override fun setCount(index: Int, count: Int) = edit(index) { it.copy(count = count) }

    override fun setIncluded(index: Int, include: Boolean) = edit(index) { it.copy(include = include) }

    override fun finish() = goTo(CookStep.FINISHING)

    override fun keepCooking() = goTo(CookStep.COOKING)

    /** Subtracts everything that wasn't subtracted while cooking. */
    override fun save() = write {
        val now = progress.value?.takeIf { it.step == CookStep.FINISHING } ?: return@write
        // Not from the state, which can be a moment behind.
        val rows = stockroom.items(now.lines.mapNotNull { it.itemId }.distinct()).first()
        val uses = ingredients(now.lines, rows, stockroom.measures.first()).mapNotNull { ingredient ->
            val (line, row) = ingredient
            when {
                row == null || line.taken != null -> null
                ingredient.measured -> Use(row.item.id, line.amount).takeIf { line.include }
                else -> Use(row.item.id, count = line.count).takeIf { line.count > 0 }
            }
        }
        stockroom.use(uses)
        goTo(CookStep.DONE)
    }

    private fun goTo(step: CookStep) = update { it.copy(step = step) }

    private fun edit(index: Int, change: (CookLine) -> CookLine) = update { now ->
        now.copy(lines = now.lines.mapIndexed { i, line -> if (i == index) change(line) else line })
    }

    /** Synchronized so that two changes at once can't undo each other. */
    @Synchronized
    private fun update(change: (Progress) -> Progress) {
        progress.value?.let { remember(change(it)) }
    }

    /** [update] says how to change the line, because the person may have edited it in the meantime. */
    private fun change(index: Int, update: suspend (CookLine, itemId: String) -> (CookLine) -> CookLine) = write {
        val line = progress.value?.lines?.getOrNull(index) ?: return@write
        val itemId = line.itemId ?: return@write
        edit(index, update(line, itemId))
    }

    /** One at a time and in order, so each sees what the last one did. */
    private fun write(action: suspend () -> Unit) {
        viewModelScope.launch { writing.withLock { action() } }
    }

    private fun remember(now: Progress) {
        savedState[PROGRESS] = Json.encodeToString(now)
        progress.value = now
    }
}
