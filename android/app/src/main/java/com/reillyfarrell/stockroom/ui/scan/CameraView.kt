package com.reillyfarrell.stockroom.ui.scan

import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation

/** Shows the back camera and reports every barcode it sees. */
@Composable
fun CameraView(onBarcode: (String) -> Unit, onUnavailable: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnBarcode by rememberUpdatedState(onBarcode)
    val currentOnUnavailable by rememberUpdatedState(onUnavailable)
    var surfaceRequest by remember { mutableStateOf<SurfaceRequest?>(null) }

    LaunchedEffect(lifecycleOwner) {
        val reader = BarcodeReader { currentOnBarcode(it) }
        try {
            val preview = Preview.Builder().build().apply {
                setSurfaceProvider { surfaceRequest = it }
            }
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(frameSize)
                .build()
                .apply { setAnalyzer(ContextCompat.getMainExecutor(context), reader) }
            val provider = ProcessCameraProvider.awaitInstance(context)
            try {
                provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis,
                )
                awaitCancellation()
            } finally {
                provider.unbind(preview, analysis)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Thrown when the phone has no back camera, or it can't be opened.
            currentOnUnavailable()
        } finally {
            reader.close()
        }
    }

    surfaceRequest?.let { CameraXViewfinder(it, modifier) }
}

/** The default of 640x480 is too coarse for small barcodes. */
private val frameSize = ResolutionSelector.Builder()
    .setResolutionStrategy(
        ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
    )
    .build()

private class BarcodeReader(private val onBarcode: (String) -> Unit) : ImageAnalysis.Analyzer, AutoCloseable {
    private val scanner: BarcodeScanner = BarcodeScanning.getClient(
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

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(frame: ImageProxy) {
        val image = frame.image ?: return frame.close()
        // Reading happens off the main thread. Closing the frame asks for the next one.
        scanner.process(InputImage.fromMediaImage(image, frame.imageInfo.rotationDegrees))
            .addOnSuccessListener { found -> found.firstNotNullOfOrNull { it.rawValue }?.let(onBarcode) }
            .addOnCompleteListener { frame.close() }
    }

    override fun close() = scanner.close()
}
