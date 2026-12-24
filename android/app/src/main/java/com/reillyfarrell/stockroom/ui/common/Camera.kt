package com.reillyfarrell.stockroom.ui.common

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.reillyfarrell.stockroom.R

/** Lets the camera app save to the address it's given, and nowhere else. */
private class TakePhoto : ActivityResultContracts.TakePicture() {
    override fun createIntent(context: Context, input: Uri): Intent = super.createIntent(context, input).apply {
        clipData = ClipData.newRawUri(null, input)
        addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

/**
 * Returns what opens the camera app. [prepare] says where the photo should go, and
 * [onPhoto] is told whether one was taken. [onProblem] gets a message to show.
 */
@Composable
fun rememberCamera(prepare: () -> Uri, onPhoto: (taken: Boolean) -> Unit, onProblem: (Int) -> Unit): () -> Unit {
    val context = LocalContext.current
    val camera = rememberLauncherForActivityResult(remember { TakePhoto() }, onPhoto)
    val openCamera = {
        try {
            camera.launch(prepare())
        } catch (_: ActivityNotFoundException) {
            onProblem(R.string.camera_none)
        }
    }
    // Android only asks for this because scanning barcodes needs it too.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) openCamera() else onProblem(R.string.camera_not_allowed)
    }
    return {
        val allowed = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
        if (allowed == PackageManager.PERMISSION_GRANTED) openCamera() else permission.launch(Manifest.permission.CAMERA)
    }
}
