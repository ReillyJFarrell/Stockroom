package com.reillyfarrell.stockroom.data.document

import android.content.Context
import android.graphics.Bitmap
import android.media.ExifInterface
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PictureDocumentReaderTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val reader = PictureDocumentReader(context)
    private val file = File(context.cacheDir, "photo.jpg")

    private fun takePhoto(width: Int, height: Int) = file.outputStream().use {
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 80, it)
    }

    @Test
    fun `turns a sideways photo the right way up`() = runBlocking {
        takePhoto(40, 20)
        ExifInterface(file.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }
        val document = reader.open(file.toUri())
        assertEquals(1, document.pageCount)
        val whole = document.picture(PagePart(0))
        assertEquals(20 to 40, whole.width to whole.height)
        val part = document.picture(PagePart(0, top = 0.5f))
        assertEquals(20 to 20, part.width to part.height)
    }

    @Test
    fun `shrinks huge photos`() = runBlocking {
        takePhoto(6000, 4000)
        assertEquals(3000, reader.open(file.toUri()).picture(PagePart(0)).width)
    }

    @Test
    fun `refuses broken and missing files`() {
        file.writeText("not a picture")
        assertThrows(IOException::class.java) { runBlocking { reader.open(file.toUri()) } }
        file.delete()
        assertThrows(IOException::class.java) { runBlocking { reader.open(file.toUri()) } }
    }
}
