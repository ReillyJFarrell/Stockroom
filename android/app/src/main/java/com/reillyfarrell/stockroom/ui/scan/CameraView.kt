package com.reillyfarrell.stockroom.ui.scan

import android.util.Size
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation

/** Shows the back camera and reports what it sees. */
@Composable
fun CameraView(
    onBarcode: (String) -> Unit,
    onSighting: (Sighting) -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnBarcode by rememberUpdatedState(onBarcode)
    val currentOnSighting by rememberUpdatedState(onSighting)
    val currentOnUnavailable by rememberUpdatedState(onUnavailable)
    var surfaceRequest by remember { mutableStateOf<SurfaceRequest?>(null) }

    LaunchedEffect(lifecycleOwner) {
        val reader = FrameReader({ currentOnBarcode(it) }, { currentOnSighting(it) })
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
