package com.reillyfarrell.stockroom.data.document

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Opens pictures and PDFs. */
class FileReader @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val pdfs: PdfDocumentReader,
    private val pictures: PictureDocumentReader,
) : DocumentReader {
    override suspend fun open(uri: Uri): OpenDocument {
        val isPicture = context.contentResolver.getType(uri)?.startsWith("image/") == true
        return if (isPicture) pictures.open(uri) else pdfs.open(uri)
    }
}
