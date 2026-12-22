package com.reillyfarrell.stockroom.ui.scan

import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.LocalModel
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.custom.CustomImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/**
 * Looks for a barcode in each camera frame. If there isn't one, looks for
 * objects and printed words instead. It all runs on the phone.
 */
class FrameReader(
    private val onBarcode: (String) -> Unit,
    private val onSighting: (Sighting) -> Unit,
) : ImageAnalysis.Analyzer, AutoCloseable {
    private val barcodes = BarcodeScanning.getClient(
        // The kinds printed on products. Leaving out QR codes avoids adding links as items.
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E,
            )
            .build(),
    )
    private val objects = ImageLabeling.getClient(
        CustomImageLabelerOptions.Builder(
            LocalModel.Builder().setAssetFilePath("efficientnet_lite0.tflite").build(),
        )
            .setConfidenceThreshold(0.4f)
            .setMaxResultCount(3)
            .build(),
    )
    private val text = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(frame: ImageProxy) {
        val image = frame.image ?: return frame.close()
        val input = InputImage.fromMediaImage(image, frame.imageInfo.rotationDegrees)
        barcodes.process(input)
            .continueWithTask { found ->
                val barcode = found.resultOrNull()?.firstNotNullOfOrNull { it.rawValue }
                if (barcode != null) {
                    onBarcode(barcode)
                    Tasks.forResult(null)
                } else {
                    describe(input)
                }
            }
            // Closing the frame asks for the next one, so it must happen whatever went wrong.
            .addOnCompleteListener { frame.close() }
    }

    private fun describe(input: InputImage): Task<Void?> {
        val seen = objects.process(input)
        val read = text.process(input)
        return Tasks.whenAllComplete(seen, read).continueWith {
            onSighting(
                Sighting(
                    objects = seen.resultOrNull().orEmpty().map { it.text },
                    text = read.resultOrNull()?.textBlocks.orEmpty()
                        .flatMap { it.lines }
                        .map { TextLine(it.text, it.boundingBox?.height() ?: 0) },
                ),
            )
            null
        }
    }

    override fun close() {
        barcodes.close()
        objects.close()
        text.close()
    }

    private fun <T> Task<T>.resultOrNull(): T? {
        if (isSuccessful) return result
        Log.w("FrameReader", "Couldn't read a camera frame", exception)
        return null
    }
}
