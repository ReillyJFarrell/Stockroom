package com.reillyfarrell.stockroom.ui.receipt

import android.graphics.Bitmap
import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reillyfarrell.stockroom.R
import com.reillyfarrell.stockroom.StockroomRule
import com.reillyfarrell.stockroom.TEST_CLOCK
import com.reillyfarrell.stockroom.TODAY
import com.reillyfarrell.stockroom.await
import com.reillyfarrell.stockroom.data.ItemDetails
import com.reillyfarrell.stockroom.data.StockroomRepository
import com.reillyfarrell.stockroom.data.document.OpenDocument
import com.reillyfarrell.stockroom.data.document.PagePart
import com.reillyfarrell.stockroom.data.document.PrintedDocument
import com.reillyfarrell.stockroom.data.document.PrintedLine
import com.reillyfarrell.stockroom.data.receipt.PrintedReceiptParser
import com.reillyfarrell.stockroom.data.receipt.ReceiptPhoto
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReceiptViewModelTest {
    @get:Rule
    val rule = StockroomRule()
    private val photo = FakePhoto()
    private val repository by lazy { StockroomRepository(rule.database.dao()) }
    private lateinit var fridge: String
    private lateinit var pantry: String

    /** What each file says. Any other file can't be opened. */
    private val files = mutableMapOf<Uri, List<String>>()
    private val file = "content://files/receipt.pdf".toUri()

    @Before
    fun setUp() = runBlocking {
        pantry = repository.addLocation("A pantry")
        fridge = repository.addLocation("Fridge")
        files[file] = listOf("WHL MILK 3.48", "RICE 2.00")
    }

    private fun open(locationId: String? = null): ReceiptViewModel = runBlocking {
        ReceiptViewModel(
            SavedStateHandle(mapOf("locationId" to locationId)),
            { uri -> FakeReceipt(files[uri] ?: throw IOException("Missing")) },
            PrintedReceiptParser(),
            photo,
            repository,
            TEST_CLOCK,
        ).also { model -> model.state.await { it.locationId != null } }
    }

    private suspend fun ReceiptViewModel.finished() = state.await { !it.reading }

    private suspend fun stock(location: String) =
        repository.itemsIn(location).first().map { Triple(it.name, it.quantity, it.expiresOn) }

    @Test
    fun `everything goes in the fridge unless told otherwise`() = runBlocking {
        val viewModel = open()
        viewModel.read(listOf(file))
        val (milk, rice) = viewModel.finished().items
        assertEquals("WHL MILK", milk.printed)
        assertEquals(TODAY.plusDays(7), milk.expiresOn)
        assertEquals(emptyList<Any>(), stock(fridge))

        viewModel.change(milk.copy(quantity = 2))
        viewModel.change(rice.copy(locationId = pantry))
        repeat(2) { viewModel.save() }
        assertEquals(fridge, viewModel.state.await { it.addedTo != null }.addedTo)
        assertEquals(listOf(Triple("Whole milk", 2, TODAY.plusDays(7))), stock(fridge))
        assertEquals("Rice", stock(pantry).single().first)
    }

    @Test
    fun `starts with the location it was opened from`() = assertEquals(pantry, open(pantry).state.value.locationId)

    @Test
    fun `unchecked and nameless items are left out`() = runBlocking {
        val viewModel = open()
        viewModel.read(listOf(file))
        val rice = viewModel.finished().items.last()
        viewModel.change(rice.copy(included = false))
        viewModel.addBlank()
        assertEquals(listOf("Whole milk"), viewModel.state.value.ready.map { it.name })

        viewModel.change(viewModel.state.value.items.last().copy(name = "Eggs"))
        assertEquals(TODAY.plusWeeks(3), viewModel.state.value.items.last().expiresOn)
        viewModel.save()
        viewModel.state.await { it.addedTo != null }
        assertEquals(listOf("Eggs", "Whole milk"), stock(fridge).map { it.first })
    }

    @Test
    fun `buying more adds to what's there and keeps the earlier date`() = runBlocking {
        repository.addItem(ItemDetails(fridge, "whole milk", 1, lowStockThreshold = 1, expiresOn = TODAY.plusDays(2)))
        repository.addItem(ItemDetails(fridge, "Rice", 0, expiresOn = TODAY.minusDays(9)))
        val viewModel = open()
        viewModel.read(listOf(file))
        val riceExpires = viewModel.finished().items.last().expiresOn
        viewModel.save()
        viewModel.state.await { it.addedTo != null }
        assertEquals(listOf(Triple("Rice", 1, riceExpires), Triple("whole milk", 2, TODAY.plusDays(2))), stock(fridge))
    }

    @Test
    fun `a long receipt can be read in parts`() = runBlocking {
        val viewModel = open()
        val rest = "content://files/rest.jpg".toUri()
        files[rest] = listOf("EGGS 2.99")
        viewModel.read(listOf(file))
        viewModel.finished()
        viewModel.read(listOf(rest))
        assertEquals(listOf("Whole milk", "Rice", "Eggs"), viewModel.finished().items.map { it.name })
        assertEquals(3, viewModel.state.value.items.map { it.key }.distinct().size)
    }

    @Test
    fun `says what went wrong and keeps what was read`() = runBlocking {
        val viewModel = open()
        files["content://files/letter".toUri()] = listOf("Dear Sam")
        viewModel.read(listOf("content://files/letter".toUri()))
        assertEquals(R.string.receipt_nothing_found, viewModel.finished().problem)

        viewModel.read(listOf(file, "content://files/broken".toUri()))
        assertEquals(R.string.receipt_cant_open, viewModel.finished().problem)
        assertEquals(2, viewModel.state.value.items.size)

        viewModel.read(listOf(file))
        assertNull(viewModel.finished().problem)
    }

    @Test
    fun `photos are deleted after they're read, or if none was taken`() = runBlocking {
        val viewModel = open()
        files[viewModel.preparePhoto()] = listOf("MILK 3.48")
        viewModel.onPhoto(taken = true)
        assertEquals("Milk", viewModel.finished().items.single().name)
        assertFalse(photo.exists)

        viewModel.preparePhoto()
        viewModel.onPhoto(taken = false)
        assertFalse(photo.exists)
        assertTrue(viewModel.state.value.items.size == 1)
    }

    private class FakePhoto : ReceiptPhoto {
        var exists = false
        override val uri = "content://photos/photo.jpg".toUri()
        override fun prepare() = uri.also { exists = true }
        override fun delete() {
            exists = false
        }
    }

    private class FakeReceipt(private val rows: List<String>) : OpenDocument {
        override val pageCount = 1
        override suspend fun picture(part: PagePart): Bitmap = error("Not needed")
        override suspend fun read(parts: List<PagePart>) =
            PrintedDocument("", listOf(rows.mapIndexed { i, text -> PrintedLine(text, 0, i * 40, 400, i * 40 + 30) }))

        override fun close() = Unit
    }
}
