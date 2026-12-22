package com.reillyfarrell.stockroom.data.recipe

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.core.graphics.createBitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.util.concurrent.ExecutionException
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Enough for small print, without using too much memory. */
private const val PICTURE_WIDTH = 1_600
private const val MAX_PICTURE_HEIGHT = 4 * PICTURE_WIDTH

/** How much bigger a small part is drawn than it would be on a whole page. */
private const val MAX_ZOOM = 2f

/**
 * Reads a PDF by looking at pictures of its pages. That works for
 * scans as well as for text, and it all runs on the phone.
 */
class PdfDocumentReader @Inject constructor(@param:ApplicationContext private val context: Context) : DocumentReader {
    override suspend fun open(uri: Uri): OpenDocument = reading {
        // The renderer needs a real file, and cloud storage apps don't always give one.
        val copy = File.createTempFile("recipe", ".pdf", context.cacheDir)
        try {
            val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Nothing to read")
            input.use { from -> copy.outputStream().use { from.copyTo(it) } }
            OpenPdf(copy, fileName(uri), copy.render { it.pageCount })
        } catch (e: Exception) {
            copy.delete()
            throw e
        }
    }

    private fun fileName(uri: Uri): String {
        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
        return name.orEmpty().removeSuffix(".pdf").ifBlank { "Recipe" }
    }
}

/** Opens the renderer for each request, so it's safe to close while one is still running. */
private class OpenPdf(
    private val file: File,
    private val name: String,
    override val pageCount: Int,
) : OpenDocument {
    override suspend fun picture(part: PagePart): Bitmap = reading { file.render { it.draw(part) } }

    override suspend fun read(parts: List<PagePart>): PrintedDocument = reading {
        val pages = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).use { recognizer ->
            file.render { pdf ->
                parts.map { part ->
                    ensureActive()
                    val bitmap = pdf.draw(part)
                    try {
                        Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0))).textBlocks
                            .flatMap { it.lines }
                            .mapNotNull { line ->
                                line.boundingBox?.let { PrintedLine(line.text, it.left, it.top, it.right, it.bottom) }
                            }
                    } finally {
                        bitmap.recycle()
                    }
                }
            }
        }
        PrintedDocument(name, pages)
    }

    override fun close() {
        file.delete()
    }

    private fun PdfRenderer.draw(part: PagePart): Bitmap = openPage(part.page).use { page ->
        val width = (part.right - part.left) * page.width
        val height = (part.bottom - part.top) * page.height
        val scale = minOf(
            PICTURE_WIDTH / width,
            MAX_ZOOM * PICTURE_WIDTH / page.width,
            MAX_PICTURE_HEIGHT / height,
        )
        val bitmap = createBitmap((width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1))
        // Pages are see-through where nothing is printed.
        bitmap.eraseColor(Color.WHITE)
        val placement = Matrix().apply {
            setScale(scale, scale)
            postTranslate(-part.left * page.width * scale, -part.top * page.height * scale)
        }
        page.render(bitmap, null, placement, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        bitmap
    }
}

private inline fun <T> File.render(use: (PdfRenderer) -> T): T =
    PdfRenderer(ParcelFileDescriptor.open(this, ParcelFileDescriptor.MODE_READ_ONLY)).use(use)

private suspend fun <T> reading(read: suspend CoroutineScope.() -> T): T = withContext(Dispatchers.IO) {
    try {
        read()
    } catch (e: SecurityException) {
        throw IOException("The file is locked", e)
    } catch (e: ExecutionException) {
        throw IOException("Couldn't read a page", e)
    }
}
