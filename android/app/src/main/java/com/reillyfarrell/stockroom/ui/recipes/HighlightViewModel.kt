package com.reillyfarrell.stockroom.ui.recipes

import android.graphics.Bitmap
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.reillyfarrell.stockroom.data.document.DocumentReader
import com.reillyfarrell.stockroom.data.document.OpenDocument
import com.reillyfarrell.stockroom.data.document.PagePart
import com.reillyfarrell.stockroom.data.recipe.RecipeDraft
import com.reillyfarrell.stockroom.data.recipe.RecipeParser
import com.reillyfarrell.stockroom.data.recipe.RecipeRepository
import com.reillyfarrell.stockroom.ui.HighlightRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Scanning more pages than this at once takes too long. */
private const val MAX_PAGES = 60

sealed interface ImportState {
    data object Idle : ImportState

    data object Reading : ImportState

    data class Added(val count: Int) : ImportState

    data object NothingFound : ImportState

    data object CantOpen : ImportState
}

/** Recipes waiting for someone to check them. None are saved until then. */
data class Review(
    val drafts: List<RecipeDraft>,
    /** The highlighted parts, to compare with. Empty after scanning a whole PDF. */
    val pictures: List<Bitmap>,
    /** False if the person is typing it in themselves. */
    val scanned: Boolean,
    val index: Int = 0,
    val saved: Int = 0,
) {
    val current get() = drafts[index]
}

data class HighlightState(
    val pageCount: Int = 0,
    val page: Int = 0,
    /** Null while the page is loading. */
    val picture: Bitmap? = null,
    /** At most one on each page, so a recipe can run onto the next. */
    val highlights: Map<Int, PagePart> = emptyMap(),
    val importing: ImportState = ImportState.Idle,
    val review: Review? = null,
)

@HiltViewModel
class HighlightViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val reader: DocumentReader,
    private val parser: RecipeParser,
    private val repository: RecipeRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(HighlightState())
    val state: StateFlow<HighlightState> = _state.asStateFlow()

    private var document: OpenDocument? = null
    private var loadingPage: Job? = null

    init {
        viewModelScope.launch {
            try {
                val opened = reader.open(savedState.toRoute<HighlightRoute>().file.toUri())
                document = opened
                _state.update { it.copy(pageCount = opened.pageCount) }
                showPage(0)
            } catch (_: IOException) {
                _state.update { it.copy(importing = ImportState.CantOpen) }
            }
        }
    }

    fun showPage(page: Int) {
        val document = document ?: return
        if (page !in 0 until document.pageCount) return
        loadingPage?.cancel()
        _state.update { it.copy(page = page, picture = null) }
        loadingPage = viewModelScope.launch {
            try {
                val picture = document.picture(PagePart(page))
                _state.update { it.copy(picture = picture) }
            } catch (_: IOException) {
                _state.update { it.copy(importing = ImportState.CantOpen) }
            }
        }
    }

    fun highlight(part: PagePart) = _state.update {
        if (it.importing == ImportState.Reading) return@update it
        it.copy(highlights = it.highlights + (part.page to part), importing = ImportState.Idle)
    }

    fun clearHighlights() = _state.update { it.copy(highlights = emptyMap(), importing = ImportState.Idle) }

    /** Scans what's highlighted, or the whole PDF if nothing is. */
    fun scan() = read { document ->
        val parts = highlighted()
        val printed = document.read(parts.ifEmpty { List(minOf(document.pageCount, MAX_PAGES)) { PagePart(it) } })
        val found = parser.parse(printed).ifEmpty {
            // Someone said there's a recipe here, so show them the words even if they don't look like one.
            val words = printed.pages.flatten().map { it.text }
            if (parts.isEmpty() || words.isEmpty()) emptyList() else listOf(RecipeDraft("", words, ""))
        }
        if (found.isEmpty()) null else Review(found, parts.map { document.picture(it) }, scanned = true)
    }

    fun addManually() = read { document ->
        Review(listOf(RecipeDraft("", emptyList(), "")), highlighted().map { document.picture(it) }, scanned = false)
    }

    private fun highlighted() = _state.value.highlights.values.sortedBy { it.page }

    private fun read(find: suspend (OpenDocument) -> Review?) {
        val document = document ?: return
        if (_state.value.importing == ImportState.Reading) return
        _state.update { it.copy(importing = ImportState.Reading) }
        viewModelScope.launch {
            val result = try {
                val review = find(document)
                _state.update { it.copy(review = review) }
                if (review == null) ImportState.NothingFound else ImportState.Idle
            } catch (_: IOException) {
                ImportState.CantOpen
            }
            _state.update { it.copy(importing = result) }
        }
    }

    /** Saves the recipe on screen as corrected, then shows the next one. */
    fun save(corrected: RecipeDraft) {
        val review = _state.value.review ?: return
        moveOn(review.copy(index = review.index + 1, saved = review.saved + 1))
        add(listOf(corrected))
    }

    /** Also saves the ones that haven't been looked at. */
    fun saveAll(corrected: RecipeDraft) {
        val review = _state.value.review ?: return
        val rest = listOf(corrected) + review.drafts.drop(review.index + 1)
        moveOn(review.copy(index = review.drafts.size, saved = review.saved + rest.size))
        add(rest)
    }

    fun skip() {
        val review = _state.value.review ?: return
        moveOn(review.copy(index = review.index + 1))
    }

    /** Leaves out this recipe and the ones after it. */
    fun stopReview() {
        val review = _state.value.review ?: return
        moveOn(review.copy(index = review.drafts.size))
    }

    private fun add(recipes: List<RecipeDraft>) {
        viewModelScope.launch { repository.add(recipes) }
    }

    private fun moveOn(review: Review) = _state.update {
        when {
            review.index < review.drafts.size -> it.copy(review = review)
            // Keeps the highlight, to try again.
            review.saved == 0 -> it.copy(review = null)
            else -> it.copy(review = null, highlights = emptyMap(), importing = ImportState.Added(review.saved))
        }
    }

    override fun onCleared() {
        document?.close()
    }
}
