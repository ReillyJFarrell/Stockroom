package com.reillyfarrell.stockroom.ui.recipes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reillyfarrell.stockroom.R
import com.reillyfarrell.stockroom.data.document.PagePart
import com.reillyfarrell.stockroom.data.recipe.RecipeDraft
import com.reillyfarrell.stockroom.ui.common.BackTopBar

/** Drags smaller than this part of the page are taken for slips. */
private const val MIN_SIZE = 0.03f

/** Like a marker pen. Pages are always white, so it's the same in the dark theme. */
private val marker = Color(0xFFFFC107)

@Composable
fun HighlightScreen(onBack: () -> Unit, viewModel: HighlightViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val review = state.review
    if (review == null) {
        HighlightContent(
            state,
            onBack,
            onShowPage = viewModel::showPage,
            onHighlight = viewModel::highlight,
            onClear = viewModel::clearHighlights,
            onScan = viewModel::scan,
            onAddManually = viewModel::addManually,
        )
    } else {
        BackHandler(onBack = viewModel::stopReview)
        ReviewContent(
            review,
            onBack = viewModel::stopReview,
            onSave = viewModel::save,
            onSaveAll = viewModel::saveAll,
            onSkip = viewModel::skip,
        )
    }
}

@Composable
fun HighlightContent(
    state: HighlightState,
    onBack: () -> Unit,
    onShowPage: (Int) -> Unit,
    onHighlight: (PagePart) -> Unit,
    onClear: () -> Unit,
    onScan: () -> Unit,
    onAddManually: () -> Unit,
) {
    val reading = state.importing == ImportState.Reading
    val loading = state.picture == null && state.importing != ImportState.CantOpen
    Scaffold(topBar = { BackTopBar(stringResource(R.string.highlight_title), onBack) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (reading || loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            // The space at the sides keeps drags away from the edges, where they'd mean Back.
            Box(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (state.picture != null) Page(state, enabled = !reading, onHighlight)
            }
            if (state.pageCount > 1) PageButtons(state, onShowPage)
            Column(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(hint(state), style = MaterialTheme.typography.bodyMedium)
                if (state.pageCount == 0 || reading) return@Column
                if (state.highlights.isEmpty()) {
                    OutlinedButton(onClick = onScan, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.highlight_scan_all))
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onScan, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.highlight_auto_scan))
                        }
                        OutlinedButton(onClick = onAddManually, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.highlight_add_manually))
                        }
                    }
                    TextButton(onClick = onClear, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text(stringResource(R.string.highlight_clear))
                    }
                }
            }
        }
    }
}

@Composable
private fun hint(state: HighlightState): String = when (val importing = state.importing) {
    ImportState.Reading -> stringResource(R.string.recipe_reading)
    ImportState.CantOpen -> stringResource(R.string.recipe_cant_open)
    ImportState.NothingFound -> stringResource(
        if (state.highlights.isEmpty()) R.string.recipe_nothing_found else R.string.highlight_nothing_found,
    )
    is ImportState.Added -> pluralStringResource(R.plurals.recipes_added, importing.count, importing.count)
    ImportState.Idle -> if (state.highlights.isEmpty()) {
        stringResource(R.string.highlight_hint)
    } else {
        pluralStringResource(R.plurals.highlight_ready, state.highlights.size, state.highlights.size)
    }
}

@Composable
private fun PageButtons(state: HighlightState, onShowPage: (Int) -> Unit) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
) {
    TextButton(onClick = { onShowPage(state.page - 1) }, enabled = state.page > 0) {
        Text(stringResource(R.string.highlight_previous))
    }
    Text(stringResource(R.string.highlight_page, state.page + 1, state.pageCount))
    TextButton(onClick = { onShowPage(state.page + 1) }, enabled = state.page < state.pageCount - 1) {
        Text(stringResource(R.string.highlight_next))
    }
}

@Composable
private fun Page(state: HighlightState, enabled: Boolean, onHighlight: (PagePart) -> Unit) {
    val picture = state.picture ?: return
    val page = state.page
    val currentOnHighlight by rememberUpdatedState(onHighlight)
    var dragged by remember(page) { mutableStateOf<PagePart?>(null) }
    Box(
        Modifier
            .aspectRatio(picture.width.toFloat() / picture.height)
            // Also a way to highlight without dragging, for people using a screen reader.
            .clickable(
                interactionSource = null,
                indication = null,
                enabled = enabled,
                onClickLabel = stringResource(R.string.highlight_whole_page),
            ) { onHighlight(PagePart(page)) }
            .pointerInput(page, enabled) {
                if (!enabled) return@pointerInput
                // Starts where the finger touched. detectDragGestures starts where it first noticeably moved.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val moved = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                        ?: return@awaitEachGesture
                    dragged = partBetween(page, down.position, moved.position, size)
                    val finished = drag(moved.id) {
                        it.consume()
                        dragged = partBetween(page, down.position, it.position, size)
                    }
                    dragged
                        ?.takeIf { finished && it.right - it.left > MIN_SIZE && it.bottom - it.top > MIN_SIZE }
                        ?.let(currentOnHighlight)
                    dragged = null
                }
            },
    ) {
        Image(
            remember(picture) { picture.asImageBitmap() },
            contentDescription = stringResource(R.string.highlight_page, page + 1, state.pageCount),
            modifier = Modifier.fillMaxSize(),
        )
        val part = dragged ?: state.highlights[page]
        if (part != null) {
            Canvas(Modifier.fillMaxSize()) {
                val corner = Offset(part.left * size.width, part.top * size.height)
                val area = Size((part.right - part.left) * size.width, (part.bottom - part.top) * size.height)
                drawRect(marker.copy(alpha = 0.3f), corner, area)
                drawRect(marker, corner, area, style = Stroke(2.dp.toPx()))
            }
        }
    }
}

/** Works in whichever direction the finger went, and stops at the edges of the page. */
private fun partBetween(page: Int, a: Offset, b: Offset, size: IntSize): PagePart {
    fun across(x: Float) = (x / size.width).coerceIn(0f, 1f)
    fun down(y: Float) = (y / size.height).coerceIn(0f, 1f)
    return PagePart(
        page,
        left = across(minOf(a.x, b.x)),
        top = down(minOf(a.y, b.y)),
        right = across(maxOf(a.x, b.x)),
        bottom = down(maxOf(a.y, b.y)),
    )
}

/** Shows everything that was read, to correct or add to before it's saved. */
@Composable
fun ReviewContent(
    review: Review,
    onBack: () -> Unit,
    onSave: (RecipeDraft) -> Unit,
    onSaveAll: (RecipeDraft) -> Unit,
    onSkip: () -> Unit,
) {
    val several = review.drafts.size > 1
    val title = when {
        several -> stringResource(R.string.review_title_of, review.index + 1, review.drafts.size)
        review.scanned -> stringResource(R.string.review_title)
        else -> stringResource(R.string.highlight_add_manually)
    }
    Scaffold(topBar = { BackTopBar(title, onBack) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().imePadding()) {
            if (review.pictures.isNotEmpty()) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    review.pictures.forEach { picture ->
                        Image(
                            remember(picture) { picture.asImageBitmap() },
                            contentDescription = stringResource(R.string.review_picture),
                            modifier = Modifier.fillMaxWidth(),
                            contentScale = ContentScale.FillWidth,
                        )
                    }
                }
                HorizontalDivider()
            }
            // Each recipe starts with its own text, scrolled to the top.
            key(review.index) {
                Column(Modifier.weight(1.5f).verticalScroll(rememberScrollState())) {
                    if (review.scanned) {
                        Text(
                            stringResource(R.string.review_hint),
                            Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    RecipeForm(
                        review.current.name,
                        review.current.ingredients.joinToString("\n"),
                        review.current.directions,
                    ) { name, ingredients, directions ->
                        val ready = name.isNotBlank() && ingredients.isNotBlank()
                        val corrected = RecipeDraft(
                            name.trim(),
                            ingredients.lines().map(String::trim).filter(String::isNotEmpty),
                            directions.trim(),
                        )
                        SaveButton(ready) { onSave(corrected) }
                        if (several) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = onSkip, modifier = Modifier.weight(1f)) {
                                    Text(stringResource(R.string.review_skip))
                                }
                                if (review.index < review.drafts.lastIndex) {
                                    OutlinedButton(
                                        onClick = { onSaveAll(corrected) },
                                        enabled = ready,
                                        modifier = Modifier.weight(1f),
                                    ) { Text(stringResource(R.string.review_save_all)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
