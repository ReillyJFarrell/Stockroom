package com.reillyfarrell.stockroom.data.document

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject

/** Enough for a whole receipt in one photo. Bigger pictures are shrunk to save memory. */
private const val MAX_PIXELS = 16_000_000L

/** Treats a picture as a document with one page. It all runs on the phone. */
class PictureDocumentReader @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : DocumentReader {
    override suspend fun open(uri: Uri): OpenDocument = reading {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        read(uri) { BitmapFactory.decodeStream(it, null, size) }
        val options = BitmapFactory.Options().apply {
            inSampleSize = 1
            while (size.outWidth.toLong() * size.outHeight / (inSampleSize * inSampleSize) > MAX_PIXELS) inSampleSize *= 2
        }
        val picture = read(uri) { BitmapFactory.decodeStream(it, null, options) } ?: throw IOException("Not a picture")
        OpenPicture(picture.turned(read(uri, ::rotation)))
    }

    private fun <T> read(uri: Uri, use: (InputStream) -> T): T =
        (context.contentResolver.openInputStream(uri) ?: throw IOException("Nothing to read")).use(use)

    /** Cameras save pictures sideways, with a note of which way is up. */
    private fun rotation(input: InputStream): Float =
        when (ExifInterface(input).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }

    private fun Bitmap.turned(degrees: Float): Bitmap {
        if (degrees == 0f) return this
        return Bitmap.createBitmap(this, 0, 0, width, height, Matrix().apply { postRotate(degrees) }, true)
            .also { recycle() }
    }
}

private class OpenPicture(private val whole: Bitmap) : OpenDocument {
    override val pageCount = 1

    override suspend fun picture(part: PagePart): Bitmap = reading {
        val left = (part.left * whole.width).toInt()
        val top = (part.top * whole.height).toInt()
        Bitmap.createBitmap(
            whole,
            left,
            top,
            (part.right * whole.width).toInt() - left,
            (part.bottom * whole.height).toInt() - top,
        )
    }

    override suspend fun read(parts: List<PagePart>): PrintedDocument = reading {
        PrintedDocument("", recognizer().use { recognizer -> parts.map { recognizer.linesIn(picture(it)) } })
    }

    /** Leaves the memory to be freed later, because a picture that was handed out may be this same one. */
    override fun close() = Unit
}
