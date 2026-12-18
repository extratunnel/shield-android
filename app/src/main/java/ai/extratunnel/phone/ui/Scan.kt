// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui

import ai.extratunnel.phone.core.QrDecoder
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun ScanScreen(onBack: () -> Unit, onType: () -> Unit, onFound: (String) -> Unit) {
    val c = Et.c
    val context = LocalContext.current
    val activity = context as ComponentActivity
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var asked by rememberSaveable { mutableStateOf(false) }
    var problem by rememberSaveable { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        asked = true
    }
    // After a refusal Android stops showing its dialog; then only Settings can turn the camera on.
    val blocked = asked && !granted && !activity.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)

    Screen(title = "Scan the QR code", onBack = onBack) {
        Text("On your computer, open ExtraTunnel and choose Add a phone, then point this phone at the code.",
            color = c.muted, style = MaterialTheme.typography.bodyLarge)
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(20.dp))
                .background(c.surface)
                .border(1.dp, c.line, RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (granted) {
                CameraPreview(onFound = { text ->
                    if (text.lowercase().startsWith("extratunnel://")) onFound(text)
                    else problem = "That QR code is not an ExtraTunnel pairing code."
                })
                Corners()
            } else {
                Text(
                    "ExtraTunnel uses the camera only to read the QR code on your computer's screen. Nothing is recorded or sent.",
                    color = c.muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(28.dp),
                )
            }
        }
        if (problem != null) Note(problem!!, warn = true)
        if (!granted) {
            if (blocked) {
                Note("The camera is turned off for ExtraTunnel. Turn it on in Settings > Apps > ExtraTunnel > Permissions, or type the code in instead.", warn = true)
                PrimaryButton("Open Settings", Modifier.fillMaxWidth()) {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)))
                }
            } else {
                PrimaryButton("Allow the camera", Modifier.fillMaxWidth()) { launcher.launch(Manifest.permission.CAMERA) }
            }
        }
        SecondaryButton("Type it in instead", Modifier.fillMaxWidth(), onClick = onType)
    }
}

@Composable
fun Corners() {
    val ink = Et.c.ink
    val accent = Et.c.accent
    Canvas(Modifier.fillMaxSize().padding(36.dp)) {
        val l = 28.dp.toPx()
        val w = 3.dp.toPx()
        val (x0, y0, x1, y1) = listOf(0f, 0f, size.width, size.height)
        for ((x, y, dx, dy) in listOf(listOf(x0, y0, 1f, 1f), listOf(x1, y0, -1f, 1f), listOf(x0, y1, 1f, -1f), listOf(x1, y1, -1f, -1f))) {
            drawLine(ink, Offset(x, y), Offset(x + l * dx, y), w, StrokeCap.Square)
            drawLine(ink, Offset(x, y), Offset(x, y + l * dy), w, StrokeCap.Square)
        }
        val s = 10.dp.toPx()
        drawRect(accent, Offset(size.width / 2 - s / 2, size.height / 2 - s / 2), androidx.compose.ui.geometry.Size(s, s), alpha = .8f)
    }
}

@Composable
fun CameraPreview(onFound: (String) -> Unit) {
    val context = LocalContext.current
    val owner = context as ComponentActivity
    val done = remember { AtomicBoolean(false) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    DisposableEffect(Unit) {
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        future.addListener({
            try {
                val p = future.get()
                provider = p
                val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor) { image ->
                    try {
                        if (!done.get()) {
                            val plane = image.planes[0]
                            val text = QrDecoder.decodeLuminance(plane.buffer, plane.rowStride, image.width, image.height)
                            if (text != null && done.compareAndSet(false, true)) {
                                ContextCompat.getMainExecutor(context).execute {
                                    onFound(text)
                                    // Let a wrong code be scanned past: look again in a moment.
                                    previewView.postDelayed({ done.set(false) }, 2500)
                                }
                            }
                        }
                    } finally {
                        image.close()
                    }
                }
                p.unbindAll()
                p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            } catch (e: Exception) {
                Log.w("ExtraTunnel", "camera", e)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            provider?.unbindAll()
            executor.shutdown()
        }
    }
    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
}
