package com.reillyfarrell.stockroom.ui.recipes

import android.graphics.Bitmap
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reillyfarrell.stockroom.StockroomRule
import com.reillyfarrell.stockroom.data.document.OpenDocument
import com.reillyfarrell.stockroom.data.document.PagePart
import com.reillyfarrell.stockroom.data.document.PrintedDocument
import com.reillyfarrell.stockroom.data.document.PrintedLine
import com.reillyfarrell.stockroom.data.recipe.RecipeDraft
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HighlightViewModelTest {
    @get:Rule
    val rule = StockroomRule()
    private val recipes = FakeRecipes()
    private val document = FakeDocument()
    private val soup = RecipeDraft("Soup", listOf("1 onion"), "Boil.")
    private val tea = RecipeDraft("Tea", listOf("1 tea bag"), "")
    private val toast = RecipeDraft("Toast", listOf("bread"), "")
    private val part = PagePart(1, 0.1f, 0.2f, 0.5f, 0.6f)

    private fun open(vararg found: RecipeDraft) = HighlightViewModel(
        SavedStateHandle(mapOf("file" to "content://files/soup.pdf")),
        reader = { uri -> document.also { assertEquals("content://files/soup.pdf", uri.toString()) } },
        parser = { found.toList() },
        repository = recipes,
    )

    private val saved get() = recipes.recipes.value.map { it.name }

    @Test
    fun `what was scanned is only saved once it has been checked`() {
        val viewModel = open(soup)
        viewModel.highlight(part)
        viewModel.scan()
        assertEquals(listOf(part), document.lastRead)
        val review = viewModel.state.value.review!!
        assertEquals(soup, review.current)
        assertEquals(1, review.pictures.size)
        assertEquals(emptyList<String>(), saved)

        viewModel.save(soup.copy(name = "Onion soup"))
        assertEquals(listOf("Onion soup"), saved)
        val after = viewModel.state.value
        assertNull(after.review)
        assertEquals(ImportState.Added(1), after.importing)
        assertEquals(emptyMap<Int, PagePart>(), after.highlights)
    }

    @Test
    fun `a recipe can be highlighted across pages, in any order`() {
        val viewModel = open(soup)
        viewModel.highlight(part)
        viewModel.highlight(PagePart(0))
        viewModel.highlight(part.copy(right = 0.9f))
        viewModel.scan()
        assertEquals(listOf(PagePart(0), part.copy(right = 0.9f)), document.lastRead)
    }

    @Test
    fun `words that don't look like a recipe are still shown if they were highlighted`() {
        document.words = listOf("onion", "salt")
        val viewModel = open()
        viewModel.scan()
        assertEquals(ImportState.NothingFound, viewModel.state.value.importing)

        viewModel.highlight(part)
        viewModel.scan()
        assertEquals(RecipeDraft("", listOf("onion", "salt"), ""), viewModel.state.value.review?.current)
    }

    @Test
    fun `an empty highlight stays, to be changed or added manually`() {
        val viewModel = open()
        viewModel.highlight(part)
        viewModel.scan()
        assertEquals(ImportState.NothingFound, viewModel.state.value.importing)
        assertNull(viewModel.state.value.review)

        viewModel.addManually()
        val review = viewModel.state.value.review!!
        assertEquals(RecipeDraft("", emptyList(), ""), review.current)
        assertEquals(1, review.pictures.size)

        viewModel.stopReview()
        assertEquals(mapOf(1 to part), viewModel.state.value.highlights)
        assertEquals(emptyList<String>(), saved)
    }

    @Test
    fun `every recipe in a whole PDF can be saved or skipped`() {
        val viewModel = open(soup, tea, toast)
        viewModel.scan()
        assertEquals(listOf(PagePart(0), PagePart(1)), document.lastRead)
        viewModel.skip()
        viewModel.save(tea)
        assertEquals(toast, viewModel.state.value.review?.current)
        viewModel.stopReview()
        assertEquals(listOf("Tea"), saved)
        assertEquals(ImportState.Added(1), viewModel.state.value.importing)
    }

    @Test
    fun `the rest can be saved together`() {
        val viewModel = open(soup, tea, toast)
        viewModel.scan()
        viewModel.skip()
        viewModel.saveAll(tea.copy(name = "Green tea"))
        assertEquals(listOf("Green tea", "Toast"), saved)
        assertEquals(ImportState.Added(2), viewModel.state.value.importing)
    }

    @Test
    fun `scans once at a time and keeps the highlight meanwhile`() {
        val finish = CompletableDeferred<Unit>()
        document.beforeRead = { finish.await() }
        val viewModel = open(soup)
        viewModel.highlight(part)
        repeat(2) { viewModel.scan() }
        viewModel.highlight(PagePart(0))
        assertEquals(mapOf(1 to part), viewModel.state.value.highlights)
        finish.complete(Unit)
        assertEquals(1, document.reads)
        assertNotNull(viewModel.state.value.review)
    }

    @Test
    fun `turns pages within the document`() {
        val viewModel = open()
        assertNotNull(viewModel.state.value.picture)
        viewModel.showPage(1)
        viewModel.showPage(2)
        assertEquals(1, viewModel.state.value.page)
    }

    @Test
    fun `says when a file can't be opened or read`() {
        val locked = HighlightViewModel(
            SavedStateHandle(mapOf("file" to "content://files/soup.pdf")),
            { throw IOException("Locked") },
            { emptyList() },
            recipes,
        )
        assertEquals(ImportState.CantOpen, locked.state.value.importing)

        document.beforeRead = { throw IOException("Damaged") }
        val damaged = open(soup)
        damaged.scan()
        assertEquals(ImportState.CantOpen, damaged.state.value.importing)
    }

    private class FakeDocument : OpenDocument {
        var words = emptyList<String>()
        var beforeRead: suspend () -> Unit = {}
        var lastRead = emptyList<PagePart>()
        var reads = 0
        override val pageCount = 2
        override suspend fun picture(part: PagePart): Bitmap = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)
        override suspend fun read(parts: List<PagePart>): PrintedDocument {
            reads++
            lastRead = parts
            beforeRead()
            return PrintedDocument("soup", listOf(words.map { PrintedLine(it, 0, 0, 10, 10) }))
        }

        override fun close() = Unit
    }
}
