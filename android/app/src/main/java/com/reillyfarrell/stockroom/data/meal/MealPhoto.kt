package com.reillyfarrell.stockroom.data.meal

import android.graphics.Bitmap
import androidx.core.graphics.scale
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The longest side. Sharp enough to fill a phone's width, at around 100 KB. */
internal const val MEAL_PHOTO_SIZE = 800

private const val JPEG_QUALITY = 75

/** Shrinks a picture enough to keep one for every meal. */
suspend fun Bitmap.toMealPhoto(): ByteArray = withContext(Dispatchers.Default) {
    var small = this@toMealPhoto
    // Halving first keeps fine detail from turning into speckles.
    while (maxOf(small.width, small.height) >= MEAL_PHOTO_SIZE * 2) small = small.scaledBy(0.5f)
    val longest = maxOf(small.width, small.height)
    if (longest > MEAL_PHOTO_SIZE) small = small.scaledBy(MEAL_PHOTO_SIZE.toFloat() / longest)
    ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }.toByteArray()
}

private fun Bitmap.scaledBy(factor: Float): Bitmap =
    scale((width * factor).roundToInt().coerceAtLeast(1), (height * factor).roundToInt().coerceAtLeast(1))
