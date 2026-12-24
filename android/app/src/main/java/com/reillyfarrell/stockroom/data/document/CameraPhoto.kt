package com.reillyfarrell.stockroom.data.document

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject

/** A photo from the camera app, kept only until it has been read. */
interface CameraPhoto {
    val uri: Uri

    /** Makes room for a new photo, and says where the camera app should put it. */
    fun prepare(): Uri

    fun delete()
}

/**
 * It's always in the same place, so the photo can still be found if Android
 * closed Stockroom while the camera was open.
 */
class CachedCameraPhoto @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : CameraPhoto {
    // Must match photo_paths.xml.
    private val file = File(context.cacheDir, "camera/photo.jpg")

    override val uri: Uri get() = FileProvider.getUriForFile(context, "${context.packageName}.photos", file)

    override fun prepare(): Uri {
        delete()
        file.parentFile?.mkdirs()
        return uri
    }

    override fun delete() {
        file.delete()
    }
}
