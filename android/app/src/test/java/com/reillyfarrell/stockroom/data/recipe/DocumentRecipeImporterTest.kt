package com.reillyfarrell.stockroom.data.recipe

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DocumentRecipeImporterTest {
    private val file = Uri.parse("content://files/soup.pdf")

    @Test
    fun `gives what the reader read to the parser`() = runBlocking {
        val document = PrintedDocument("soup", listOf(listOf(PrintedLine("1 onion", 0, 0, 10, 10))))
        val drafts = listOf(RecipeDraft("Soup", listOf("1 onion"), ""))
        val importer = DocumentRecipeImporter(
            reader = { uri -> document.also { assertEquals(file, uri) } },
            parser = { read -> drafts.also { assertEquals(document, read) } },
        )
        assertEquals(drafts, importer.recipesIn(file))
    }

    @Test
    fun `a file that can't be opened is reported`() {
        val importer = DocumentRecipeImporter({ throw IOException("Locked") }, { emptyList() })
        assertThrows(IOException::class.java) { runBlocking { importer.recipesIn(file) } }
    }
}
