package com.reillyfarrell.stockroom.data.recipe

import android.content.Context
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.core.graphics.createBitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.util.concurrent.ExecutionException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Enough for small print, without using too much memory. */
private const val PAGE_WIDTH = 1_600
private const val MAX_PAGES = 60

/**
 * Reads a PDF by looking at pictures of its pages. That works for
 * scans as well as for text, and it all runs on the phone.
 */
class PdfDocumentReader @Inject constructor(@param:ApplicationContext private val context: Context) : DocumentReader {
    override suspend fun read(uri: Uri): PrintedDocument = withContext(Dispatchers.IO) {
        // The renderer needs a real file, and cloud storage apps don't always give one.
        val copy = File.createTempFile("recipe", ".pdf", context.cacheDir)
        try {
            val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Nothing to read")
            input.use { from -> copy.outputStream().use { from.copyTo(it) } }

            val pages = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).use { recognizer ->
                PdfRenderer(ParcelFileDescriptor.open(copy, ParcelFileDescriptor.MODE_READ_ONLY)).use { pdf ->
                    (0 until minOf(pdf.pageCount, MAX_PAGES)).map { number ->
                        ensureActive()
                        pdf.openPage(number).use { read(it, recognizer) }
                    }
                }
            }
            PrintedDocument(fileName(uri), pages)
        } catch (e: SecurityException) {
            throw IOException("The file is locked", e)
        } catch (e: ExecutionException) {
            throw IOException("Couldn't read a page", e)
        } finally {
            copy.delete()
        }
    }

    private fun read(page: PdfRenderer.Page, recognizer: TextRecognizer): List<PrintedLine> {
        val height = PAGE_WIDTH.toLong() * page.height / page.width
        val bitmap = createBitmap(PAGE_WIDTH, height.toInt().coerceIn(1, 4 * PAGE_WIDTH))
        try {
            // Pages are see-through where nothing is printed.
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            return Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0))).textBlocks
                .flatMap { it.lines }
                .mapNotNull { line ->
                    line.boundingBox?.let { PrintedLine(line.text, it.left, it.top, it.right, it.bottom) }
                }
        } finally {
            bitmap.recycle()
        }
    }

    private fun fileName(uri: Uri): String {
        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
        return name.orEmpty().removeSuffix(".pdf").ifBlank { "Recipe" }
    }
}
