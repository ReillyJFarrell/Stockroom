package com.reillyfarrell.stockroom.data.document

import android.graphics.Bitmap
import android.net.Uri
import java.io.Closeable
import java.io.IOException

/** A line of print and where it is on its page. */
data class PrintedLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val height get() = bottom - top
    val middle get() = (top + bottom) / 2
}

/** The words of a document, whatever kind of file they came from. */
data class PrintedDocument(val name: String, val pages: List<List<PrintedLine>>)

/** A page or a box on it. The sides are fractions of the page's width and height. */
data class PagePart(
    val page: Int,
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
)

/** An opened file. Reading from it throws an [IOException] if that part is damaged. */
interface OpenDocument : Closeable {
    val pageCount: Int

    suspend fun picture(part: PagePart): Bitmap

    /** The print in each part, as if each were a page of its own. */
    suspend fun read(parts: List<PagePart>): PrintedDocument
}

fun interface DocumentReader {
    /** Throws an [IOException] if the file can't be opened, for example because it has a password. */
    suspend fun open(uri: Uri): OpenDocument
}
