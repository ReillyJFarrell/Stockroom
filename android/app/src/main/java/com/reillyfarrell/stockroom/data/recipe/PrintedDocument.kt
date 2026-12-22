package com.reillyfarrell.stockroom.data.recipe

import android.net.Uri
import java.io.IOException

/** A line of print and where it is on its page. */
data class PrintedLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val height get() = bottom - top
    val middle get() = (top + bottom) / 2
}

/** The words of a document, whatever kind of file they came from. */
data class PrintedDocument(val name: String, val pages: List<List<PrintedLine>>)

fun interface DocumentReader {
    /** Throws an [IOException] if the file can't be opened, for example because it has a password. */
    suspend fun read(uri: Uri): PrintedDocument
}
