package com.reillyfarrell.stockroom.ui.meals

import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.reillyfarrell.stockroom.R
import com.reillyfarrell.stockroom.data.document.CameraPhoto
import com.reillyfarrell.stockroom.data.document.DocumentReader
import com.reillyfarrell.stockroom.data.document.PagePart
import com.reillyfarrell.stockroom.data.meal.Macros
import com.reillyfarrell.stockroom.data.meal.Meal
import com.reillyfarrell.stockroom.data.meal.MealDao
import com.reillyfarrell.stockroom.data.meal.toMealPhoto
import com.reillyfarrell.stockroom.ui.MealRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val MAX_NAME_LENGTH = 200
private const val MAX_DIGITS = 5

private const val NAME = "typed_name"
private const val CALORIES = "typed_calories"
private const val PROTEIN = "typed_protein"
private const val CARBS = "typed_carbs"
private const val FAT = "typed_fat"
private const val FIBER = "typed_fiber"

/** Numbers are kept as typed, so a field can be empty while it's being edited. */
data class MealState(
    val isNew: Boolean,
    val today: LocalDate,
    val day: LocalDate,
    /** Until the meal has loaded. */
    val loading: Boolean = true,
    val name: String = "",
    val calories: String = "",
    val protein: String = "",
    val carbs: String = "",
    val fat: String = "",
    val fiber: String = "",
    val photo: ByteArray? = null,
    /** A new photo is being shrunk. */
    val readingPhoto: Boolean = false,
    @param:StringRes val problem: Int? = null,
    /** The meal is saved or deleted, so the screen can close. */
    val done: Boolean = false,
) {
    /** A photo alone is enough, so a meal can be recorded now and filled in later. */
    val canSave: Boolean
        get() = !loading && !readingPhoto && (name.isNotBlank() || calories.isNotEmpty() || photo != null)
}

@HiltViewModel
class MealViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val meals: MealDao,
    private val reader: DocumentReader,
    private val camera: CameraPhoto,
    private val clock: Clock,
) : ViewModel() {
    private val route = savedState.toRoute<MealRoute>()
    private val today = LocalDate.now(clock)
    private val _state = MutableStateFlow(
        MealState(route.id == null, today, route.day?.let(LocalDate::parse) ?: today),
    )
    val state: StateFlow<MealState> = _state.asStateFlow()

    /** The meal being edited, or null for a new one. */
    private var saved: Meal? = null

    /** Set once, so a double tap can't add the meal twice. */
    private var closing = false

    private val loading = viewModelScope.launch {
        val meal = route.id?.let { meals.get(it) }
        saved = meal
        // Android may have closed Stockroom while the camera was open, so what was typed comes first.
        _state.update {
            it.copy(
                loading = false,
                day = meal?.day ?: it.day,
                name = savedState[NAME] ?: meal?.name.orEmpty(),
                calories = savedState[CALORIES] ?: meal?.calories?.toString().orEmpty(),
                protein = savedState[PROTEIN] ?: meal?.macros?.protein?.toString().orEmpty(),
                carbs = savedState[CARBS] ?: meal?.macros?.carbs?.toString().orEmpty(),
                fat = savedState[FAT] ?: meal?.macros?.fat?.toString().orEmpty(),
                fiber = savedState[FIBER] ?: meal?.macros?.fiber?.toString().orEmpty(),
                photo = meal?.photo,
                done = route.id != null && meal == null,
            )
        }
    }

    fun setName(text: String) {
        val name = text.take(MAX_NAME_LENGTH)
        savedState[NAME] = name
        _state.update { it.copy(name = name) }
    }

    fun setCalories(text: String) {
        val calories = digitsIn(text)
        savedState[CALORIES] = calories
        _state.update { it.copy(calories = calories) }
    }

    fun setProtein(text: String) {
        val protein = digitsIn(text)
        savedState[PROTEIN] = protein
        _state.update { it.copy(protein = protein) }
    }

    fun setCarbs(text: String) {
        val carbs = digitsIn(text)
        savedState[CARBS] = carbs
        _state.update { it.copy(carbs = carbs) }
    }

    fun setFat(text: String) {
        val fat = digitsIn(text)
        savedState[FAT] = fat
        _state.update { it.copy(fat = fat) }
    }

    fun setFiber(text: String) {
        val fiber = digitsIn(text)
        savedState[FIBER] = fiber
        _state.update { it.copy(fiber = fiber) }
    }

    private fun digitsIn(text: String) = text.filter { it in '0'..'9' }.take(MAX_DIGITS)

    /** Where the camera app should put the next photo. */
    fun preparePhoto(): Uri = camera.prepare()

    /** The full-size photo is deleted once it has been shrunk. */
    fun onPhoto(taken: Boolean) {
        if (taken) usePicture(camera.uri, after = camera::delete) else camera.delete()
    }

    fun usePicture(uri: Uri, after: () -> Unit = {}) {
        _state.update { it.copy(readingPhoto = true, problem = null) }
        viewModelScope.launch {
            // Otherwise the old photo could replace this one.
            loading.join()
            try {
                val photo = reader.open(uri).use { it.picture(PagePart(0)).toMealPhoto() }
                _state.update { it.copy(photo = photo) }
            } catch (_: IOException) {
                _state.update { it.copy(problem = R.string.meal_cant_open) }
            } finally {
                after()
                _state.update { it.copy(readingPhoto = false) }
            }
        }
    }

    fun removePhoto() = _state.update { it.copy(photo = null) }

    fun onCameraProblem(@StringRes problem: Int) = _state.update { it.copy(problem = problem) }

    fun save() {
        val state = _state.value
        if (closing || !state.canSave) return
        closing = true
        viewModelScope.launch {
            meals.save(
                Meal(
                    id = saved?.id ?: UUID.randomUUID().toString(),
                    day = state.day,
                    addedAt = saved?.addedAt ?: clock.instant(),
                    name = state.name.trim(),
                    calories = state.calories.toIntOrNull(),
                    macros = Macros(
                        protein = state.protein.toIntOrNull(),
                        carbs = state.carbs.toIntOrNull(),
                        fat = state.fat.toIntOrNull(),
                        fiber = state.fiber.toIntOrNull(),
                    ),
                    photo = state.photo,
                ),
            )
            _state.update { it.copy(done = true) }
        }
    }

    fun delete() {
        val id = saved?.id ?: return
        if (closing) return
        closing = true
        viewModelScope.launch {
            meals.delete(id)
            _state.update { it.copy(done = true) }
        }
    }
}
