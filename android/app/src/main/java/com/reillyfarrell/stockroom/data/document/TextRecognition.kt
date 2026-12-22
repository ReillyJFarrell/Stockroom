package com.reillyfarrell.stockroom.data.document

import android.graphics.Bitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.IOException
import java.util.concurrent.ExecutionException
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class Corner(val x: Float, val y: Float)

/** A line of print that may be at an angle. The corners go clockwise from where the text starts. */
internal data class SlantedLine(val text: String, val corners: List<Corner>) {
    val angle get() = atan2(corners[1].y - corners[0].y, corners[1].x - corners[0].x)
}

internal fun recognizer(): TextRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

/** Waits for the result, so it can't be called on the main thread. */
internal fun TextRecognizer.linesIn(bitmap: Bitmap): List<PrintedLine> = straighten(
    Tasks.await(process(InputImage.fromBitmap(bitmap, 0))).textBlocks.flatMap { it.lines }.mapNotNull { line ->
        line.cornerPoints?.let { points -> SlantedLine(line.text, points.map { Corner(it.x.toFloat(), it.y.toFloat()) }) }
    },
)

/**
 * Turns the whole page so its text is level. In a tilted photo, the two ends
 * of a row would otherwise seem to be on different rows.
 */
internal fun straighten(lines: List<SlantedLine>): List<PrintedLine> {
    if (lines.isEmpty()) return emptyList()
    // The middle angle ignores a few lines that were measured badly.
    val turn = -lines.map { it.angle }.sorted()[lines.size / 2]
    return lines.map { line ->
        val across = line.corners.map { it.x * cos(turn) - it.y * sin(turn) }
        val down = line.corners.map { it.x * sin(turn) + it.y * cos(turn) }
        PrintedLine(
            line.text,
            left = across.min().roundToInt(),
            top = down.min().roundToInt(),
            right = across.max().roundToInt(),
            bottom = down.max().roundToInt(),
        )
    }
}

/** Runs off the main thread, and reports every way a file can be bad as an [IOException]. */
internal suspend fun <T> reading(read: suspend CoroutineScope.() -> T): T = withContext(Dispatchers.IO) {
    try {
        read()
    } catch (e: SecurityException) {
        throw IOException("The file is locked", e)
    } catch (e: ExecutionException) {
        throw IOException("Couldn't read a page", e)
    }
}
